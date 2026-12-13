package net.lemonclient.mod.module;

import net.lemonclient.mod.Config;
import net.lemonclient.mod.hud.Cps;
import net.lemonclient.mod.module.Module.Category;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class Modules {
	public static final List<Module> ALL = new ArrayList<>();
	public static final List<HudModule> HUD = new ArrayList<>();
	public static Module FULLBRIGHT;

	private static long joinedAt = 0;
	// built on first draw: on 26.x items can't be created while the game is still starting
	private static final class Ic { static final ItemStack FEATHER = new ItemStack(Items.FEATHER), CLOCK = new ItemStack(Items.CLOCK), GRASS = new ItemStack(Items.GRASS_BLOCK),
		SAPLING = new ItemStack(Items.OAK_SAPLING), TORCH = new ItemStack(Items.TORCH), TOTEM = new ItemStack(Items.TOTEM_OF_UNDYING),
		ARROW = new ItemStack(Items.ARROW), CARROT = new ItemStack(Items.GOLDEN_CARROT); }

	private static <T extends Module> T add(T m) {
		ALL.add(m);
		if (m instanceof HudModule h) HUD.add(h);
		return m;
	}

	private abstract static class Text extends HudModule {
		Text(String id, String name, String desc, String icon, Category c, boolean on, float x, float y) { super(id, name, desc, icon, c, on, x, y); }
	}

	public static void init() {
		// ---------- HUD ----------
		add(new Text("fps", "FPS", "Frames per second", "gauge", Category.HUD, true, 0.006f, 0.01f) {
			@Override protected String text(Minecraft mc) { return String.valueOf(mc.getFps()); }
			@Override protected String label() { return "FPS"; }
		});
		add(new Text("cps", "CPS", "Clicks per second for both mouse buttons", "mouse-pointer-click", Category.PVP, true, 0.006f, 0.05f) {
			@Override protected String text(Minecraft mc) { return Cps.left() + " | " + Cps.right(); }
			@Override protected String label() { return "CPS"; }
		});
		add(new Keystrokes());
		add(new CoordsHud());
		add(new CompassHud());
		add(new PingHud());
		add(new Text("speed", "Momentum", "How fast you are moving, like 9.2 m/s", "wind", Category.HUD, false, 0.006f, 0.21f) {
			private final Setting UNIT = Module.choice("unit", "Unit", 0, "m/s", "b/s", "km/h", "mph");
			private final Setting VERTICAL = Module.toggle("vertical", "Count up and down movement", false);
			private final Setting DECIMALS = Module.slider("decimals", "Decimals", 0, 2, 1, 1, "");
			private final Setting SMOOTH = Module.slider("smooth", "Smoothing", 1, 20, 1, 5, " ticks");
			private final Setting UNIT_ON = Module.toggle("showunit", "Show unit", true);
			private final Setting ICON = Module.toggle("icon", "Feather icon", true);
			private final double[] hist = new double[20];
			private int n, lastAge = -1;
			private Vec3 last;
			@Override public List<Setting> settings() { return List.of(UNIT, VERTICAL, DECIMALS, SMOOTH, UNIT_ON, ICON); }
			@Override protected String text(Minecraft mc) {
				if (mc.player == null) { last = null; return null; }
				int age = mc.player.tickCount;
				if (age != lastAge) {
					Vec3 p = mc.player.position();
					if (last != null && age == lastAge + 1) {
						double dx = p.x - last.x, dy = on(VERTICAL) ? p.y - last.y : 0, dz = p.z - last.z;
						double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
						hist[n++ % hist.length] = d > 10 ? 0 : d; // teleports do not count
					}
					last = p; lastAge = age;
				}
				int k = Math.max(1, Math.min(hist.length, Math.round(value(SMOOTH)))), c = Math.min(k, n);
				double sum = 0; for (int i = 1; i <= c; i++) sum += hist[((n - i) % hist.length + hist.length) % hist.length];
				double bps = c == 0 ? 0 : sum / c * 20;
				double v = switch (choice(UNIT)) { case 2 -> bps * 3.6; case 3 -> bps * 2.236936; default -> bps; };
				return String.format(Locale.ENGLISH, "%." + Math.round(value(DECIMALS)) + "f", v);
			}
			@Override protected String sample() { return "9.2"; }
			@Override protected String label() { return on(UNIT_ON) ? new String[] { "m/s", "b/s", "km/h", "mph" }[Math.max(0, Math.min(3, choice(UNIT)))] : null; }
			@Override protected ItemStack item(Minecraft mc) { return on(ICON) ? Ic.FEATHER : null; }
		});
		add(new Text("clock", "Clock", "Real-world time", "clock", Category.HUD, false, 0.92f, 0.01f) {
			private final Setting H24 = Module.toggle("h24", "24-hour time", true), SECONDS = Module.toggle("seconds", "Show seconds", false),
				ICON = Module.toggle("icon", "Clock icon", true), AMPM = Module.toggle("ampm", "Show AM/PM", true);
			@Override public List<Setting> settings() { return List.of(H24, SECONDS, ICON, AMPM); }
			@Override protected String text(Minecraft mc) {
				String pat = on(H24) ? "HH:mm" : "h:mm";
				if (on(SECONDS)) pat += ":ss";
				if (!on(H24) && on(AMPM)) pat += " a";
				return LocalTime.now().format(DateTimeFormatter.ofPattern(pat, Locale.ENGLISH));
			}
			@Override protected ItemStack item(Minecraft mc) { return on(ICON) ? Ic.CLOCK : null; }
		});
		add(new Text("playtime", "Session time", "How long you have been in this world or server", "timer", Category.HUD, false, 0.92f, 0.05f) {
			@Override protected String text(Minecraft mc) {
				if (mc.level == null) { joinedAt = 0; return null; }
				if (joinedAt == 0) joinedAt = Util.getMillis();
				long s = (Util.getMillis() - joinedAt) / 1000;
				return s >= 3600 ? String.format("%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60) : String.format("%d:%02d", s / 60, s % 60);
			}
			@Override protected String sample() { return "12:34"; }
			@Override protected String label() { return "Session"; }
			@Override protected boolean labelFirst() { return true; }
		});
		ArmorHud armor = new ArmorHud();
		add(armor);
		for (var piece : armor.pieces()) add(piece);
		add(new ArmorBar());
		add(new Particles());
		add(new PotionTimer());
		add(new PotionHud());
		add(new MemoryHud());
		add(new LyricsHud());
		add(new MediaHud());
		add(new InventoryHud());
		add(new Text("sprint", "Sprint status", "Shows when you are sprinting, sneaking or flying, and if it is toggled", "footprints", Category.HUD, false, 0.006f, 0.37f) {
			@Override protected String text(Minecraft mc) {
				if (mc.player == null) return null;
				var o = mc.options;
				if (mc.player.getAbilities().flying) return "Flying";
				if (o.toggleCrouch().get() && o.keyShift.isDown()) return "Sneaking (toggled)";
				if (mc.player.isShiftKeyDown()) return "Sneaking";
				if (o.toggleSprint().get() && o.keySprint.isDown()) return "Sprinting (toggled)";
				if (mc.player.isSprinting()) return "Sprinting";
				return null;
			}
			@Override protected String sample() { return "Sprinting (toggled)"; }
		});
		add(new AttackIndicatorHud());
		add(new PackDisplay());
		add(new ScoreboardHud());
		add(new BossBarModule());
		add(new MotionBlur());
		add(new CustomTotem());
		add(new TitleMenu());
		Visuals.init(Modules::add);
		add(new Text("server", "Server address", "The server you are playing on", "globe", Category.HUD, false, 0.42f, 0.01f) {
			@Override protected String text(Minecraft mc) {
				if (mc.level == null) return null;
				if (mc.isLocalServer()) return "Singleplayer";
				ServerData s = mc.getCurrentServer();
				return s == null ? null : s.ip;
			}
			@Override protected String sample() { return "play.example.net"; }
			@Override protected ItemStack item(Minecraft mc) { return Ic.GRASS; }
		});

		// ---------- World ----------
		add(new Text("day", "Day counter", "Which in-game day it is", "sun", Category.WORLD, false, 0.92f, 0.13f) {
			@Override protected String text(Minecraft mc) { return mc.level == null ? null : String.valueOf(mc.level.getDayTime() / 24000L + 1); }
			@Override protected String sample() { return "12"; }
			@Override protected String label() { return "Day"; }
			@Override protected boolean labelFirst() { return true; }
		});
		add(new Text("biome", "Biome", "The biome you are standing in", "trees", Category.WORLD, false, 0.92f, 0.17f) {
			@Override protected String text(Minecraft mc) {
				if (mc.level == null || mc.player == null) return null;
				return mc.level.getBiome(mc.player.blockPosition()).unwrapKey().map(k -> pretty(k.identifier().getPath())).orElse(null);
			}
			@Override protected String sample() { return "Cherry Grove"; }
			@Override protected ItemStack item(Minecraft mc) { return Ic.SAPLING; }
		});
		add(new Text("light", "Light level", "Block light where you stand. Red means mobs can spawn", "lightbulb", Category.WORLD, false, 0.92f, 0.21f) {
			@Override protected String text(Minecraft mc) {
				if (mc.level == null || mc.player == null) return null;
				BlockPos p = mc.player.blockPosition();
				return String.valueOf(mc.level.getBrightness(LightLayer.BLOCK, p));
			}
			@Override protected String sample() { return "7"; }
			@Override protected ItemStack item(Minecraft mc) { return Ic.TORCH; }
			@Override protected int valueColor(Minecraft mc, String v) { return "0".equals(v) ? 0xFFFF6B5E : state().color; }
		});

		// ---------- PvP ----------
		add(new Text("reach", "Reach", "Distance of your last hit", "ruler", Category.PVP, false, 0.45f, 0.62f) {
			@Override protected String text(Minecraft mc) {
				if (Combat.lastReach < 0 || Util.getMillis() - Combat.lastHitAt > 3000) return null;
				return String.format("%.2f", Combat.lastReach);
			}
			@Override protected String sample() { return "2.84"; }
			@Override protected String label() { return "Reach"; }
			@Override protected boolean labelFirst() { return true; }
		});
		add(new Text("combo", "Combo", "Hits in a row without being hit back", "swords", Category.PVP, false, 0.45f, 0.66f) {
			@Override protected String text(Minecraft mc) { return Combat.combo() < 2 ? null : String.valueOf(Combat.combo()); }
			@Override protected String sample() { return "4"; }
			@Override protected String label() { return "Combo"; }
		});
		add(new Text("totems", "Totem counter", "Totems of Undying in your inventory", "heart", Category.PVP, false, 0.006f, 0.25f) {
			@Override protected String text(Minecraft mc) { int n = count(mc, Items.TOTEM_OF_UNDYING); return n == 0 ? null : String.valueOf(n); }
			@Override protected String sample() { return "3"; }
			@Override protected ItemStack item(Minecraft mc) { return Ic.TOTEM; }
		});
		add(new Text("arrows", "Arrow counter", "Arrows in your inventory", "target", Category.PVP, false, 0.006f, 0.29f) {
			@Override protected String text(Minecraft mc) {
				int n = count(mc, Items.ARROW) + count(mc, Items.SPECTRAL_ARROW) + count(mc, Items.TIPPED_ARROW);
				return n == 0 ? null : String.valueOf(n);
			}
			@Override protected String sample() { return "64"; }
			@Override protected ItemStack item(Minecraft mc) { return Ic.ARROW; }
		});
		add(new Text("saturation", "Saturation", "Hidden food saturation", "drumstick", Category.UTILITY, false, 0.006f, 0.33f) {
			@Override protected String text(Minecraft mc) {
				return mc.player == null ? null : String.format("%.1f", mc.player.getFoodData().getSaturationLevel());
			}
			@Override protected String sample() { return "5.2"; }
			@Override protected ItemStack item(Minecraft mc) { return Ic.CARROT; }
		});

		// ---------- Features ----------
		FULLBRIGHT = add(new Module("fullbright", "Fullbright", "See in the dark without night vision", "zap", Category.VISUAL, false) {});
		add(new Module("togglesprint", "Toggle sprint", "Tap sprint once instead of holding it", "footprints", Category.UTILITY, false) {
			@Override protected void onToggle(boolean on) { Minecraft.getInstance().options.toggleSprint().set(on); }
		});
		add(new Module("togglesneak", "Toggle sneak", "Tap sneak once instead of holding it", "person-standing", Category.UTILITY, false) {
			@Override protected void onToggle(boolean on) { Minecraft.getInstance().options.toggleCrouch().set(on); }
		});
	}

	static int count(Minecraft mc, Item item) {
		if (mc.player == null) return 0;
		Inventory inv = mc.player.getInventory();
		int n = 0;
		for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).is(item)) n += inv.getItem(i).getCount();
		return n;
	}

	static String pretty(String path) {
		StringBuilder b = new StringBuilder();
		for (String w : path.split("_")) {
			if (w.isEmpty()) continue;
			if (!b.isEmpty()) b.append(' ');
			b.append(w.substring(0, 1).toUpperCase(Locale.ROOT)).append(w.substring(1));
		}
		return b.toString();
	}

	public static void render(GuiGraphics ctx, DeltaTracker tick) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.options.hideGui || mc.getDebugOverlay().showDebugScreen()) return;
		if (mc.screen instanceof net.lemonclient.mod.ui.HudEditorScreen) return;
		int sw = ctx.guiWidth(), sh = ctx.guiHeight();
		for (HudModule m : HUD) if (m.enabled()) draw(ctx, mc, m, sw, sh, false);
	}

	public static float scale(HudModule m) { return Mth.clamp(m.state().scale, 0.5f, 3f); }

	/**
	 * Where a module goes. Modules still on their default spot stack in a left or right column
	 * (the right one starts below vanilla's effect icons); moved ones use their saved position.
	 */
	public static float[] position(Minecraft mc, HudModule m, int sw, int sh, boolean preview) {
		float sc = scale(m);
		float w = m.width(mc, preview) * sc, h = m.height(mc, preview) * sc;
		if (m.anchor != HudModule.Anchor.FREE && m.defaultPosition()) {
			float y = m.anchor == HudModule.Anchor.RIGHT ? rightTop(mc) : 2;
			for (HudModule o : HUD) {
				if (o == m) break;
				if (o.anchor != m.anchor || !o.enabled() || !o.defaultPosition()) continue;
				float oh = o.height(mc, preview) * scale(o);
				if (oh > 0) y += oh + 1;
			}
			float x = m.anchor == HudModule.Anchor.LEFT ? 2 : m.anchor == HudModule.Anchor.TOP ? (sw - w) / 2f : sw - w - 2;
			return new float[] { x, Math.min(y, Math.max(0, sh - h)) };
		}
		float x = Mth.clamp(m.x(sw), 0, Math.max(0, sw - w));
		float y = Mth.clamp(m.y(sh), 0, Math.max(0, sh - h));
		return new float[] { x, y };
	}

	private static float rightTop(Minecraft mc) {
		if (mc.player == null) return 2;
		boolean good = false, bad = false;
		for (var e : mc.player.getActiveEffects()) {
			if (!e.showIcon()) continue;
			if (e.getEffect().value().isBeneficial()) good = true; else bad = true;
		}
		return bad ? 54 : good ? 28 : 2;
	}

	public static void draw(GuiGraphics ctx, Minecraft mc, HudModule m, int sw, int sh, boolean preview) {
		float sc = scale(m);
		float[] p = position(mc, m, sw, sh, preview);
		ctx.pose().pushMatrix();
		ctx.pose().translate(Math.round(p[0]), Math.round(p[1]));
		ctx.pose().scale(sc, sc);
		m.draw(ctx, mc, preview);
		ctx.pose().popMatrix();
	}

	public static Module byId(String id) {
		for (Module m : ALL) if (m.id.equals(id)) return m;
		return null;
	}

	/** Re-applies feature modules that change vanilla options, after the game has loaded them. */
	public static void applyFeatures() {
		for (Module m : ALL) if (!m.isHud() && m.enabled()) m.onToggle(true);
	}

	static int accent() { return Config.get.accent; }
}
