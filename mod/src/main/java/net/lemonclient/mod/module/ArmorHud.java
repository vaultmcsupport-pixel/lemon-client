package net.lemonclient.mod.module;

import net.lemonclient.mod.Config;
import net.lemonclient.mod.ui.Ui;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;

/**
 * Worn armour with durability left. One group you can lay out as a row, a column, a block by the
 * hotbar or vanilla slots, or every piece as its own HUD element you can move on its own.
 */
public final class ArmorHud extends HudModule {
	static final String G = "General", S = "Show", D = "Damage", A = "Break alert", C = "Colours";
	public static final Setting LAYOUT = Module.choice("arrangement", "List mode", 1, "By the hotbar", "Horizontal", "Vertical").in(G);
	public static final Setting VANILLA = Module.toggle("vanilla", "Vanilla mode", false).in(G);
	public static final Setting INDIVIDUAL = Module.toggle("individual", "Move pieces individually", false).in(G);
	public static final Setting TEXT_LEFT = Module.toggle("textleft", "Text before the item", false).in(G);
	public static final Setting HELMET = Module.toggle("helmet", "Helmet", true).in(S);
	public static final Setting CHEST = Module.toggle("chest", "Chestplate", true).in(S);
	public static final Setting LEGS = Module.toggle("legs", "Leggings", true).in(S);
	public static final Setting BOOTS = Module.toggle("boots", "Boots", true).in(S);
	public static final Setting HELD = Module.toggle("held", "Held item", false).in(S);
	public static final Setting OFFHAND = Module.toggle("offhand", "Offhand item", false).in(S);
	public static final Setting NAME = Module.toggle("name", "Item name", false).in(S);
	public static final Setting COUNT = Module.toggle("count", "Item count", true).in(S);
	public static final Setting EMPTY = Module.toggle("empty", "Keep empty slots", false).in(S);
	public static final Setting POINTS = Module.toggle("points", "Total armour points", false).in(S);
	public static final Setting SHOW = Module.choice("show", "Damage display", 0, "Value", "Percent", "Value / max", "Bar", "Hidden").in(D);
	public static final Setting DUR_BAR = Module.toggle("durbar", "Durability bar on items", true).in(D);
	public static final Setting ITEM_DAMAGE = Module.toggle("itemdamage", "Damage on held items", true).in(D);
	public static final Setting HIDE_UNBREAKABLE = Module.toggle("hideunbreak", "Hide unbreakable damage", true).in(D);
	public static final Setting ALERT_SOUND = Module.choice("alertsound", "Alert sound", 0, "None", "Anvil", "Pling", "Bass", "Break").in(A);
	public static final Setting ALERT_TEXT = Module.toggle("alerttext", "Alert message", false).in(A);
	public static final Setting ALERT_AT = Module.slider("alertat", "Alert below", 1, 50, 1, 10, "%").in(A);
	public static final Setting STATIC = Module.toggle("static", "Static damage colours", false).in(C);
	public static final Setting C_HIGH = Module.color("chigh", "High damage value", 0xFF55FF55).in(C);
	public static final Setting C_MED = Module.color("cmed", "Medium damage value", 0xFFFFFF55).in(C);
	public static final Setting C_MEDLOW = Module.color("cmedlow", "Medium low damage value", 0xFFFFAA00).in(C);
	public static final Setting C_LOW = Module.color("clow", "Low damage value", 0xFFFF5555).in(C);
	public static final Setting C_LOWEST = Module.color("clowest", "Lowest damage value", 0xFFAA0000).in(C);

	private static final Identifier HOTBAR = Identifier.ofVanilla("hud/hotbar");
	static ArmorHud INSTANCE;
	private final List<Piece> pieces = new ArrayList<>();
	private final int[] lastLeft = new int[6];

	ArmorHud() {
		super("armor", "Armor status", "Your armour and held items with durability, in any layout", "shield", Category.PVP, false, 0.90f, 0.60f);
		INSTANCE = this;
		String[] names = { "Helmet", "Chestplate", "Leggings", "Boots", "Held item", "Offhand item" };
		for (int i = 0; i < 6; i++) pieces.add(new Piece(i, names[i]));
	}

	List<Piece> pieces() { return pieces; }

	@Override public List<Setting> settings() {
		return List.of(LAYOUT, VANILLA, INDIVIDUAL, TEXT_LEFT, HELMET, CHEST, LEGS, BOOTS, HELD, OFFHAND, NAME, COUNT, EMPTY, POINTS,
			SHOW, DUR_BAR, ITEM_DAMAGE, HIDE_UNBREAKABLE, ALERT_SOUND, ALERT_TEXT, ALERT_AT, STATIC, C_HIGH, C_MED, C_MEDLOW, C_LOW, C_LOWEST);
	}

	private static final EquipmentSlot[] SLOTS = { EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND };
	private Setting toggleFor(int slot) { return new Setting[] { HELMET, CHEST, LEGS, BOOTS, HELD, OFFHAND }[slot]; }
	boolean shows(int slot) { return on(toggleFor(slot)); }

	private ItemStack stack(MinecraftClient mc, int slot, boolean preview) {
		ItemStack st = mc.player == null ? ItemStack.EMPTY : mc.player.getEquippedStack(SLOTS[slot]);
		if (st.isEmpty() && preview && (mc.player == null || noArmor(mc))) {
			st = new ItemStack(new net.minecraft.item.Item[] { Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS, Items.DIAMOND_SWORD, Items.TOTEM_OF_UNDYING }[slot]);
			if (st.isDamageable()) st.setDamage(st.getMaxDamage() * (slot + 1) / 8);
		}
		return st;
	}
	private boolean noArmor(MinecraftClient mc) {
		for (int i = 0; i < 4; i++) if (!mc.player.getEquippedStack(SLOTS[i]).isEmpty()) return false;
		return true;
	}

	private record Cell(int slot, ItemStack stack) {}

	private List<Cell> cells(MinecraftClient mc, boolean preview) {
		List<Cell> out = new ArrayList<>();
		for (int i = 0; i < 6; i++) {
			if (!shows(i)) continue;
			ItemStack st = stack(mc, i, preview);
			if (!st.isEmpty() || on(EMPTY)) out.add(new Cell(i, st));
		}
		return out;
	}

	// ------------------------------------------------------------ text and colour
	String label(ItemStack st, int slot) {
		if (st.isEmpty()) return null;
		int mode = choice(SHOW);
		String v = null;
		boolean dmg = st.isDamageable() && (slot < 4 || on(ITEM_DAMAGE));
		if (dmg && mode < 3) {
			int left = st.getMaxDamage() - st.getDamage();
			v = switch (mode) { case 0 -> String.valueOf(left); case 1 -> Math.round(100f * left / st.getMaxDamage()) + "%"; default -> left + "/" + st.getMaxDamage(); };
		} else if (!st.isDamageable() && on(COUNT) && st.getCount() > 1) v = String.valueOf(st.getCount());
		else if (!st.isDamageable() && !on(HIDE_UNBREAKABLE) && mode < 3 && slot < 4) v = "∞";
		if (on(NAME) && !on(VANILLA)) v = st.getName().getString() + (v == null ? "" : " " + v);
		return v;
	}

	int color(ItemStack st) {
		if (on(STATIC) || !st.isDamageable()) return state().color;
		float f = (st.getMaxDamage() - st.getDamage()) / (float) st.getMaxDamage();
		return colorOf(f > 0.8f ? C_HIGH : f > 0.6f ? C_MED : f > 0.4f ? C_MEDLOW : f > 0.2f ? C_LOW : C_LOWEST);
	}

	private boolean bar() { return choice(SHOW) == 3; }

	/** One item with its text, as wide as the widest text so a row lines up. */
	int cellW(MinecraftClient mc, int textW) { return on(VANILLA) ? 22 : 16 + (textW > 0 ? textW + 3 : 0) + 3; }
	int textW(MinecraftClient mc, List<Cell> cs) {
		if (bar()) return 22;
		int tw = 0;
		for (Cell c : cs) { String l = label(c.stack, c.slot); if (l != null) tw = Math.max(tw, mc.textRenderer.getWidth(l)); }
		return tw;
	}

	private int cols(int n) { return on(VANILLA) ? n : switch (choice(LAYOUT)) { case 0 -> 2; case 1 -> Math.max(1, n); default -> 1; }; }
	private int rowH() { return on(VANILLA) ? 33 : 18; }

	private String pointsText(MinecraftClient mc) { return mc.player == null ? "20" : String.valueOf(mc.player.getArmor()); }

	@Override public int width(MinecraftClient mc, boolean preview) {
		if (on(INDIVIDUAL)) return 0;
		List<Cell> cs = cells(mc, preview);
		if (cs.isEmpty()) return 0;
		int w = cols(cs.size()) * cellW(mc, textW(mc, cs)) + 2;
		if (on(POINTS)) w = Math.max(w, mc.textRenderer.getWidth("Armour " + pointsText(mc)) + 4);
		return w;
	}
	@Override public int height(MinecraftClient mc, boolean preview) {
		if (on(INDIVIDUAL)) return 0;
		List<Cell> cs = cells(mc, preview);
		if (cs.isEmpty()) return 0;
		int c = cols(cs.size());
		return (cs.size() + c - 1) / c * rowH() + 1 + (on(POINTS) ? 11 : 0);
	}

	// Until the player drags it, the block hugs the hotbar on the left.
	@Override public float x(int screenW) {
		if (state().x >= 0 || choice(LAYOUT) == 2) return super.x(screenW);
		MinecraftClient mc = MinecraftClient.getInstance();
		return Math.max(0, screenW / 2f - 91 - 30 - width(mc, false) * state().scale);
	}
	@Override public float y(int screenH) {
		if (state().y >= 0 || choice(LAYOUT) == 2) return super.y(screenH);
		MinecraftClient mc = MinecraftClient.getInstance();
		return screenH - 1 - height(mc, false) * state().scale;
	}

	@Override
	public void draw(DrawContext ctx, MinecraftClient mc, boolean preview) {
		if (!preview) alerts(mc);
		if (on(INDIVIDUAL)) return;
		List<Cell> cs = cells(mc, preview);
		if (cs.isEmpty()) return;
		Config.ModuleState s = state();
		int w = width(mc, preview), h = height(mc, preview);
		if (s.background) Ui.round(ctx, 0, 0, w, h, 4, 0x88000000);
		int tw = textW(mc, cs), cw = cellW(mc, tw), cols = cols(cs.size());
		int oy = 0;
		if (on(POINTS)) { ctx.drawText(mc.textRenderer, "Armour " + pointsText(mc), 2, 2, s.color, s.shadow); oy = 11; }
		for (int i = 0; i < cs.size(); i++) {
			Cell c = cs.get(i);
			drawCell(ctx, mc, c.stack, c.slot, 1 + (i % cols) * cw, oy + 1 + (i / cols) * rowH(), tw);
		}
	}

	/** One piece at x,y: vanilla slot with the number above, or the item with its text beside it. */
	void drawCell(DrawContext ctx, MinecraftClient mc, ItemStack stack, int slot, int x, int y, int tw) {
		Config.ModuleState s = state();
		var tr = mc.textRenderer;
		String t = label(stack, slot);
		int col = stack.isEmpty() ? s.color : color(stack);
		if (on(VANILLA)) {
			if (t != null && !bar()) ctx.drawText(tr, t, x + 11 - tr.getWidth(t) / 2, y, col, s.shadow);
			int sy = y + 10;
			ctx.drawGuiTexture(RenderPipelines.GUI_TEXTURED, HOTBAR, 182, 22, 0, 0, x, sy, 21, 22);
			ctx.drawGuiTexture(RenderPipelines.GUI_TEXTURED, HOTBAR, 182, 22, 181, 0, x + 21, sy, 1, 22);
			if (!stack.isEmpty()) {
				ctx.drawItem(stack, x + 3, sy + 3);
				if (on(DUR_BAR)) ctx.drawStackOverlay(tr, stack, x + 3, sy + 3, "");
				if (bar() && stack.isDamageable()) durBar(ctx, stack, x + 1, y + 3, 20, col);
			}
			return;
		}
		if (stack.isEmpty()) { Ui.round(ctx, x, y, x + 16, y + 16, 3, 0x33FFFFFF); return; }
		boolean left = on(TEXT_LEFT) && tw > 0;
		int ix = left ? x + tw + 3 : x, txx = left ? x + tw - (t == null ? 0 : tr.getWidth(t)) : x + 19;
		ctx.drawItem(stack, ix, y);
		if (on(DUR_BAR)) ctx.drawStackOverlay(tr, stack, ix, y, "");
		if (bar()) { if (stack.isDamageable()) durBar(ctx, stack, left ? x : x + 19, y + 7, 22, col); return; }
		if (t != null) ctx.drawText(tr, t, txx, y + 4, col, s.shadow);
	}

	private static void durBar(DrawContext ctx, ItemStack st, int x, int y, int w, int col) {
		float f = (st.getMaxDamage() - st.getDamage()) / (float) st.getMaxDamage();
		ctx.fill(x, y, x + w, y + 3, 0x66000000);
		ctx.fill(x, y, x + Math.round(w * f), y + 3, col | 0xFF000000);
	}

	/** Sound and message once a worn piece drops under the alert line. */
	private void alerts(MinecraftClient mc) {
		if (mc.player == null) return;
		int sound = choice(ALERT_SOUND);
		boolean text = on(ALERT_TEXT);
		float at = value(ALERT_AT) / 100f;
		for (int i = 0; i < 6; i++) {
			ItemStack st = mc.player.getEquippedStack(SLOTS[i]);
			int left = st.isDamageable() ? st.getMaxDamage() - st.getDamage() : -1;
			int line = st.isDamageable() ? (int) Math.ceil(st.getMaxDamage() * at) : -1;
			if (left >= 0 && lastLeft[i] > line && left <= line && (sound > 0 || text)) {
				if (sound > 0) {
					SoundEvent ev = switch (sound) { case 1 -> SoundEvents.BLOCK_ANVIL_LAND; case 2 -> SoundEvents.BLOCK_NOTE_BLOCK_PLING.value(); case 3 -> SoundEvents.BLOCK_NOTE_BLOCK_BASS.value(); default -> SoundEvents.ENTITY_ITEM_BREAK.value(); };
					mc.getSoundManager().play(PositionedSoundInstance.ui(ev, 1f, 0.6f));
				}
				if (text) mc.inGameHud.setOverlayMessage(Text.literal(st.getName().getString() + " is almost broken (" + left + " left)").withColor(0xFF5555), false);
			}
			lastLeft[i] = left;
		}
	}

	/** One armour piece as its own HUD element, used when "Move pieces individually" is on. */
	public static final class Piece extends HudModule {
		final int slot;
		Piece(int slot, String name) {
			super("armor_" + slot, name, "Part of Armor status", "shield", Category.PVP, false, 0.4f, 0.8f);
			this.slot = slot;
		}
		@Override public boolean listed() { return false; }
		@Override public Module owner() { return INSTANCE; }
		@Override public boolean enabled() { return INSTANCE.enabled() && INSTANCE.on(INDIVIDUAL) && INSTANCE.shows(slot); }
		@Override public void setEnabled(boolean on) { INSTANCE.setValue(INSTANCE.toggleFor(slot), on ? 1 : 0); }
		@Override public List<Setting> settings() { return List.of(); }
		private ItemStack st(MinecraftClient mc, boolean preview) { return INSTANCE.stack(mc, slot, preview); }
		private int tw(MinecraftClient mc, boolean preview) {
			ItemStack s = st(mc, preview);
			if (INSTANCE.bar()) return 22;
			String l = INSTANCE.label(s, slot);
			return l == null ? 0 : mc.textRenderer.getWidth(l);
		}
		@Override public int width(MinecraftClient mc, boolean preview) {
			ItemStack s = st(mc, preview);
			if (s.isEmpty() && !INSTANCE.on(EMPTY)) return 0;
			return INSTANCE.cellW(mc, tw(mc, preview)) + 2;
		}
		@Override public int height(MinecraftClient mc, boolean preview) {
			ItemStack s = st(mc, preview);
			if (s.isEmpty() && !INSTANCE.on(EMPTY)) return 0;
			return INSTANCE.rowH() + 1;
		}
		// default spot: the pieces in a row left of the hotbar
		@Override public float x(int screenW) {
			if (state().x >= 0) return super.x(screenW);
			MinecraftClient mc = MinecraftClient.getInstance();
			float x = screenW / 2f - 91 - 30;
			for (int i = 5; i >= slot; i--) if (INSTANCE.pieces.get(i).enabled()) x -= INSTANCE.pieces.get(i).width(mc, false) * Modules.scale(INSTANCE.pieces.get(i));
			return Math.max(0, x);
		}
		@Override public float y(int screenH) {
			if (state().y >= 0) return super.y(screenH);
			return screenH - 1 - height(MinecraftClient.getInstance(), false) * state().scale;
		}
		@Override public void draw(DrawContext ctx, MinecraftClient mc, boolean preview) {
			ItemStack s = st(mc, preview);
			if (s.isEmpty() && !INSTANCE.on(EMPTY)) return;
			if (state().background) Ui.round(ctx, 0, 0, width(mc, preview), height(mc, preview), 4, 0x88000000);
			INSTANCE.drawCell(ctx, mc, s, slot, 1, 1, tw(mc, preview));
		}
	}
}
