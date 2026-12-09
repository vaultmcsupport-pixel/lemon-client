package net.lemonclient.mod.module;

import net.lemonclient.mod.Config;
import net.lemonclient.mod.ui.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.util.ArrayList;
import java.util.List;

/**
 * Attack cooldown and other timers under the crosshair: a bar, a ring or a percentage, with the
 * item's icon. Each kind of held item and each extra timer can be switched on or off.
 * Replaces vanilla's attack indicator while it is on.
 */
public final class AttackIndicatorHud extends HudModule {
	public static AttackIndicatorHud INSTANCE;

	static final String G = "General", A = "Attack cooldowns", C = "Custom indicators";
	public static final Setting MODE = Module.choice("mode", "Display mode", 0, "Progress bar", "Ring", "Percentage", "Icon only").in(G);
	public static final Setting HORIZONTAL = Module.toggle("horizontal", "Horizontal", true).in(G);
	public static final Setting ALWAYS = Module.toggle("always", "Always show", false).in(G);
	public static final Setting ICON = Module.toggle("icon", "Render icon", true).in(G);
	public static final Setting DYNAMIC = Module.toggle("dynamic", "Dynamic colour", false).in(G);
	public static final Setting BG = Module.toggle("bg", "Show background", true).in(G);
	public static final Setting READY = Module.toggle("ready", "Flash when ready", true).in(G);
	public static final Setting LENGTH = Module.slider("length", "Bar length", 12, 60, 1, 24, "px").in(G);

	public static final Setting SWORDS = Module.toggle("swords", "Swords", true).in(A);
	public static final Setting AXES = Module.toggle("axes", "Axes", true).in(A);
	public static final Setting TRIDENTS = Module.toggle("tridents", "Tridents", true).in(A);
	public static final Setting SPEARS = Module.toggle("spears", "Spears", true).in(A);
	public static final Setting PICKAXES = Module.toggle("pickaxes", "Pickaxes", true).in(A);
	public static final Setting SHOVELS = Module.toggle("shovels", "Shovels", true).in(A);
	public static final Setting HOES = Module.toggle("hoes", "Hoes", true).in(A);
	public static final Setting MACE = Module.toggle("mace", "Mace", true).in(A);
	public static final Setting OTHER = Module.toggle("other", "Non weapon cooldowns", false).in(A);
	public static final Setting SOUND = Module.choice("sound", "Cooldown sound", 0, "None", "Ding", "Click", "Orb", "Pling").in(A);

	public static final Setting SLEEP = Module.toggle("sleep", "Sleep progress", false).in(C);
	public static final Setting PEARL = Module.toggle("pearl", "Ender pearl", true).in(C);
	public static final Setting CHORUS = Module.toggle("chorus", "Chorus fruit", true).in(C);
	public static final Setting WIND = Module.toggle("wind", "Wind charge", true).in(C);
	public static final Setting BOWS = Module.toggle("bows", "Bows and crossbows", true).in(C);
	public static final Setting SHIELD = Module.toggle("shield", "Shields", true).in(C);
	public static final Setting EAT = Module.toggle("eat", "Consumables", true).in(C);
	public static final Setting BREAK = Module.toggle("break", "Block breaking", false).in(C);
	public static final Setting CUSTOM_SOUND = Module.choice("csound", "Cooldown sound", 0, "None", "Ding", "Click", "Orb", "Pling").in(C);

	AttackIndicatorHud() {
		super("attackindicator", "Attack indicator", "Attack cooldown and item timers under the crosshair", "crosshair", Category.PVP, false, 0.5f, 0.55f);
		INSTANCE = this;
	}

	@Override public List<Setting> settings() {
		return List.of(MODE, HORIZONTAL, ALWAYS, ICON, DYNAMIC, BG, READY, LENGTH,
			SWORDS, AXES, TRIDENTS, SPEARS, PICKAXES, SHOVELS, HOES, MACE, OTHER, SOUND,
			SLEEP, PEARL, CHORUS, WIND, BOWS, SHIELD, EAT, BREAK, CUSTOM_SOUND);
	}
	@Override protected int defaultColor() { return 0xFFFFD83D; }

	public static boolean active() { return INSTANCE != null && INSTANCE.enabled(); }

	// Under the crosshair until moved.
	@Override public float x(int sw) {
		if (state().x >= 0) return super.x(sw);
		return (sw - width(Minecraft.getInstance(), false) * state().scale) / 2f;
	}
	@Override public float y(int sh) { return state().y >= 0 ? super.y(sh) : sh / 2f + 9; }

	/** One timer: icon, progress 0..1, and whether a full bar means ready (cooldowns fill up). */
	private record Row(ItemStack icon, float p) {}

	private static String path(ItemStack s) { return BuiltInRegistries.ITEM.getKey(s.getItem()).getPath(); }

	private boolean weaponOn(ItemStack s) {
		String p = path(s);
		if (s.is(Items.TRIDENT)) return on(TRIDENTS);
		if (s.is(Items.MACE)) return on(MACE);
		if (p.endsWith("_sword")) return on(SWORDS);
		if (p.endsWith("_axe") && !p.endsWith("_pickaxe")) return on(AXES);
		if (p.endsWith("_spear")) return on(SPEARS);
		if (p.endsWith("_pickaxe")) return on(PICKAXES);
		if (p.endsWith("_shovel")) return on(SHOVELS);
		if (p.endsWith("_hoe")) return on(HOES);
		return on(OTHER);
	}

	private List<Row> rows(Minecraft mc, boolean preview, float td) {
		List<Row> out = new ArrayList<>();
		var pl = mc.player;
		if (pl == null) {
			if (preview) { out.add(new Row(new ItemStack(Items.DIAMOND_SWORD), 0.65f)); out.add(new Row(new ItemStack(Items.ENDER_PEARL), 0.3f)); }
			return out;
		}
		ItemStack main = pl.getMainHandItem();
		float atk = pl.getAttackStrengthScale(td);
		if (weaponOn(main) && (atk < 1 || on(ALWAYS))) out.add(new Row(main.isEmpty() ? new ItemStack(Items.IRON_SWORD) : main, atk));
		var cd = pl.getCooldowns();
		cooldown(out, cd, PEARL, Items.ENDER_PEARL, td);
		cooldown(out, cd, CHORUS, Items.CHORUS_FRUIT, td);
		cooldown(out, cd, WIND, Items.WIND_CHARGE, td);
		cooldown(out, cd, SHIELD, Items.SHIELD, td);
		if (pl.isUsingItem()) {
			ItemStack use = pl.getUseItem();
			int used = pl.getTicksUsingItem();
			if (on(BOWS) && use.is(Items.BOW)) out.add(new Row(use, Math.min(1, used / 20f)));
			else if (on(BOWS) && use.is(Items.CROSSBOW)) out.add(new Row(use, Math.min(1, used / (float) Math.max(1, net.minecraft.world.item.CrossbowItem.getChargeDuration(use, pl)))));
			else if (on(EAT) && use.getUseDuration(pl) > 0 && use.getUseDuration(pl) < 200) out.add(new Row(use, Math.min(1, used / (float) use.getUseDuration(pl))));
		}
		if (on(SLEEP) && pl.isSleeping()) out.add(new Row(new ItemStack(Items.RED_BED), Math.min(1, pl.getSleepTimer() / 100f)));
		if (on(BREAK) && mc.gameMode != null && mc.gameMode.isDestroying()) {
			float b = ((net.lemonclient.mod.mixin.InteractionManagerAccessor) mc.gameMode).lemon$progress();
			if (b > 0) out.add(new Row(main.isEmpty() ? new ItemStack(Items.IRON_PICKAXE) : main, b));
		}
		return out;
	}

	private void cooldown(List<Row> out, net.minecraft.world.item.ItemCooldowns cd, Setting s, net.minecraft.world.item.Item item, float td) {
		if (!on(s)) return;
		ItemStack st = new ItemStack(item);
		if (cd.isOnCooldown(st)) out.add(new Row(st, 1 - cd.getCooldownPercent(st, td)));
	}

	private int cell() {
		return switch (choice(MODE)) { case 0 -> (on(ICON) ? 18 : 0) + Math.round(value(LENGTH)); case 1 -> on(ICON) ? 20 : 14; case 2 -> (on(ICON) ? 18 : 0) + 24; default -> 18; };
	}
	private int cellH() { return choice(MODE) == 0 && !on(ICON) ? 6 : 18; }

	@Override public int width(Minecraft mc, boolean preview) {
		int n = Math.max(1, rows(mc, preview, 0).size());
		return on(HORIZONTAL) || choice(MODE) != 0 ? n * (cell() + 3) + 1 : cell() + 4;
	}
	@Override public int height(Minecraft mc, boolean preview) {
		int n = Math.max(1, rows(mc, preview, 0).size());
		return on(HORIZONTAL) || choice(MODE) != 0 ? cellH() + 2 : n * (cellH() + 2) + 2;
	}

	private boolean wasReady = true, wasCustom = true;

	/** Called each tick: the cooldown sounds when something becomes ready. */
	public void tick(Minecraft mc) {
		if (!enabled() || mc.player == null) return;
		boolean ready = mc.player.getAttackStrengthScale(0) >= 1;
		if (ready && !wasReady && weaponOn(mc.player.getMainHandItem())) sound(mc, choice(SOUND));
		wasReady = ready;
		var cd = mc.player.getCooldowns();
		boolean any = cd.isOnCooldown(new ItemStack(Items.ENDER_PEARL)) || cd.isOnCooldown(new ItemStack(Items.CHORUS_FRUIT)) || cd.isOnCooldown(new ItemStack(Items.WIND_CHARGE)) || cd.isOnCooldown(new ItemStack(Items.SHIELD));
		if (!any && !wasCustom) sound(mc, choice(CUSTOM_SOUND));
		wasCustom = !any;
	}

	private static void sound(Minecraft mc, int which) {
		SoundEvent e = switch (which) {
			case 1 -> SoundEvents.NOTE_BLOCK_BELL.value();
			case 2 -> SoundEvents.UI_BUTTON_CLICK.value();
			case 3 -> SoundEvents.EXPERIENCE_ORB_PICKUP;
			case 4 -> SoundEvents.NOTE_BLOCK_PLING.value();
			default -> null;
		};
		if (e != null) mc.getSoundManager().play(SimpleSoundInstance.forUI(e, 1.4f, 0.5f));
	}

	@Override
	public void draw(GuiGraphics ctx, Minecraft mc, boolean preview) {
		float td = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
		List<Row> rows = rows(mc, preview, td);
		if (rows.isEmpty()) return;
		Config.ModuleState s = state();
		int mode = choice(MODE), cw = cell(), ch = cellH();
		boolean horiz = on(HORIZONTAL) || mode != 0;
		int x = 1, y = 1;
		for (Row r : rows) {
			float p = Mth.clamp(r.p, 0, 1);
			int col = on(DYNAMIC) ? Ui.mix(0xFFFF5A52, 0xFF5BE37D, p) : s.color | 0xFF000000;
			boolean ready = p >= 1 && on(READY);
			if (ready) col = Ui.mix(col, 0xFFFFFFFF, 0.5f + 0.5f * (float) Math.sin(System.currentTimeMillis() / 90.0));
			if (on(BG)) Ui.round(ctx, x - 1, y - 1, x + cw + 1, y + ch + 1, 3, 0x66000000);
			int ix = x;
			if (on(ICON) && mode != 1) { ctx.renderItem(r.icon, x, y + (ch - 16) / 2); ix += 18; }
			switch (mode) {
				case 0 -> {
					int bw = cw - (ix - x), by = y + ch / 2 - 1;
					ctx.fill(ix, by, ix + bw, by + 3, 0x66000000);
					ctx.fill(ix, by, ix + Math.round(bw * p), by + 3, col);
				}
				case 1 -> {
					int cx = x + cw / 2, cy = y + ch / 2;
					ring(ctx, cx, cy, 7, 0x66000000, 1f);
					ring(ctx, cx, cy, 7, col, p);
					if (on(ICON)) {
						var m = ctx.pose(); m.pushMatrix(); m.translate(cx - 4, cy - 4); m.scale(0.5f, 0.5f);
						ctx.renderItem(r.icon, 0, 0); m.popMatrix();
					}
				}
				case 2 -> ctx.drawString(mc.font, Math.round(p * 100) + "%", ix, y + (ch - 8) / 2 + 1, col, s.shadow);
				default -> { if (!on(ICON)) ctx.renderItem(r.icon, x, y); ctx.fill(x, y + 16, x + Math.round(16 * p), y + 17, col); }
			}
			if (horiz) x += cw + 3; else y += ch + 2;
		}
	}

	/** A ring of small squares filled clockwise from the top to p. */
	private static void ring(GuiGraphics ctx, int cx, int cy, int r, int col, float p) {
		int n = 28;
		for (int i = 0; i < Math.round(n * p); i++) {
			double a = -Math.PI / 2 + i * Math.PI * 2 / n;
			int px = cx + (int) Math.round(Math.cos(a) * r), py = cy + (int) Math.round(Math.sin(a) * r);
			ctx.fill(px - 1, py - 1, px + 1, py + 1, col);
		}
	}
}
