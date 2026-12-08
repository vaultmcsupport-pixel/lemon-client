package net.lemonclient.mod.module;

import net.lemonclient.mod.Config;
import net.lemonclient.mod.hud.Cps;
import net.lemonclient.mod.module.Module.Category;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.util.Util;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.LightType;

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
			@Override protected String text(MinecraftClient mc) { return mc.getCurrentFps() + " FPS"; }
		});
		add(new Text("cps", "CPS", "Clicks per second for both mouse buttons", "mouse-pointer-click", Category.PVP, true, 0.006f, 0.05f) {
			@Override protected String text(MinecraftClient mc) { return Cps.left() + " | " + Cps.right() + " CPS"; }
		});
		add(new Keystrokes());
		add(new Text("coords", "Coordinates", "Your block position", "map-pin", Category.HUD, false, 0.006f, 0.09f) {
			@Override protected String text(MinecraftClient mc) {
				return mc.player == null ? null : String.format("XYZ %d, %d, %d", mc.player.getBlockX(), mc.player.getBlockY(), mc.player.getBlockZ());
			}
			@Override protected String sample() { return "XYZ 120, 64, -38"; }
		});
		add(new Text("direction", "Direction", "Compass heading and angle", "compass", Category.HUD, false, 0.006f, 0.13f) {
			@Override protected String text(MinecraftClient mc) {
				if (mc.player == null) return null;
				float yaw = MathHelper.wrapDegrees(mc.player.getYaw());
				float heading = (yaw + 180 + 360) % 360; // 0 = north
				String[] dirs = { "N", "NE", "E", "SE", "S", "SW", "W", "NW" };
				return dirs[Math.round(heading / 45f) % 8] + "  " + Math.round(heading) + "°";
			}
			@Override protected String sample() { return "NE  42°"; }
		});
		add(new Text("ping", "Ping", "Latency to the server", "wifi", Category.HUD, false, 0.006f, 0.17f) {
			@Override protected String text(MinecraftClient mc) {
				if (mc.player == null || mc.getNetworkHandler() == null || mc.isInSingleplayer()) return null;
				PlayerListEntry e = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
				return e == null ? null : e.getLatency() + " ms";
			}
			@Override protected String sample() { return "42 ms"; }
		});
		add(new Text("speed", "Speed", "How fast you move, in blocks per second", "wind", Category.HUD, false, 0.006f, 0.21f) {
			@Override protected String text(MinecraftClient mc) {
				if (mc.player == null) return null;
				Vec3d v = mc.player.getVelocity();
				return String.format("%.1f b/s", Math.sqrt(v.x * v.x + v.z * v.z) * 20);
			}
		});
		add(new Text("clock", "Clock", "Real-world time", "clock", Category.HUD, false, 0.92f, 0.01f) {
			private final DateTimeFormatter f = DateTimeFormatter.ofPattern("HH:mm");
			@Override protected String text(MinecraftClient mc) { return LocalTime.now().format(f); }
		});
		add(new Text("playtime", "Session time", "How long you have been in this world or server", "timer", Category.HUD, false, 0.92f, 0.05f) {
			@Override protected String text(MinecraftClient mc) {
				if (mc.world == null) { joinedAt = 0; return null; }
				if (joinedAt == 0) joinedAt = Util.getMeasuringTimeMs();
				long s = (Util.getMeasuringTimeMs() - joinedAt) / 1000;
				return s >= 3600 ? String.format("%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60) : String.format("%d:%02d", s / 60, s % 60);
			}
			@Override protected String sample() { return "12:34"; }
		});
		add(new ArmorHud());
		add(new PotionHud());
		add(new Text("memory", "Memory", "How much RAM the game is using", "cpu", Category.HUD, false, 0.92f, 0.09f) {
			@Override protected String text(MinecraftClient mc) {
				Runtime r = Runtime.getRuntime();
				long used = (r.totalMemory() - r.freeMemory()) >> 20, max = r.maxMemory() >> 20;
				return String.format("%d%%  %d/%d MB", used * 100 / Math.max(1, max), used, max);
			}
		});
		add(new Text("server", "Server address", "The server you are playing on", "globe", Category.HUD, false, 0.42f, 0.01f) {
			@Override protected String text(MinecraftClient mc) {
				if (mc.world == null) return null;
				if (mc.isInSingleplayer()) return "Singleplayer";
				ServerInfo s = mc.getCurrentServerEntry();
				return s == null ? null : s.address;
			}
			@Override protected String sample() { return "play.example.net"; }
		});

		// ---------- World ----------
		add(new Text("day", "Day counter", "Which in-game day it is", "sun", Category.WORLD, false, 0.92f, 0.13f) {
			@Override protected String text(MinecraftClient mc) { return mc.world == null ? null : "Day " + (mc.world.getTimeOfDay() / 24000L + 1); }
			@Override protected String sample() { return "Day 12"; }
		});
		add(new Text("biome", "Biome", "The biome you are standing in", "trees", Category.WORLD, false, 0.92f, 0.17f) {
			@Override protected String text(MinecraftClient mc) {
				if (mc.world == null || mc.player == null) return null;
				return mc.world.getBiome(mc.player.getBlockPos()).getKey().map(k -> pretty(k.getValue().getPath())).orElse(null);
			}
			@Override protected String sample() { return "Cherry Grove"; }
		});
		add(new Text("light", "Light level", "Block light where you stand, for mob spawning", "lightbulb", Category.WORLD, false, 0.92f, 0.21f) {
			@Override protected String text(MinecraftClient mc) {
				if (mc.world == null || mc.player == null) return null;
				BlockPos p = mc.player.getBlockPos();
				return "Light " + mc.world.getLightLevel(LightType.BLOCK, p);
			}
			@Override protected String sample() { return "Light 7"; }
		});

		// ---------- PvP ----------
		add(new Text("reach", "Reach", "Distance of your last hit", "ruler", Category.PVP, false, 0.45f, 0.62f) {
			@Override protected String text(MinecraftClient mc) {
				if (Combat.lastReach < 0 || Util.getMeasuringTimeMs() - Combat.lastHitAt > 3000) return null;
				return String.format("%.2f blocks", Combat.lastReach);
			}
			@Override protected String sample() { return "2.84 blocks"; }
		});
		add(new Text("combo", "Combo", "Hits in a row without being hit back", "swords", Category.PVP, false, 0.45f, 0.66f) {
			@Override protected String text(MinecraftClient mc) {
				return Combat.combo() < 2 ? null : Combat.combo() + " combo";
			}
			@Override protected String sample() { return "4 combo"; }
		});
		add(new TargetHud());
		add(new Text("totems", "Totem counter", "Totems of Undying in your inventory", "heart", Category.PVP, false, 0.006f, 0.25f) {
			@Override protected String text(MinecraftClient mc) { int n = count(mc, Items.TOTEM_OF_UNDYING); return n == 0 ? null : n + " totems"; }
			@Override protected String sample() { return "3 totems"; }
		});
		add(new Text("arrows", "Arrow counter", "Arrows in your inventory", "target", Category.PVP, false, 0.006f, 0.29f) {
			@Override protected String text(MinecraftClient mc) {
				int n = count(mc, Items.ARROW) + count(mc, Items.SPECTRAL_ARROW) + count(mc, Items.TIPPED_ARROW);
				return n == 0 ? null : n + " arrows";
			}
			@Override protected String sample() { return "64 arrows"; }
		});
		add(new Text("saturation", "Saturation", "Hidden food saturation", "drumstick", Category.UTILITY, false, 0.006f, 0.33f) {
			@Override protected String text(MinecraftClient mc) {
				return mc.player == null ? null : String.format("Saturation %.1f", mc.player.getHungerManager().getSaturationLevel());
			}
			@Override protected String sample() { return "Saturation 5.2"; }
		});

		// ---------- Features ----------
		FULLBRIGHT = add(new Module("fullbright", "Fullbright", "See in the dark without night vision", "zap", Category.UTILITY, false) {});
		add(new Module("togglesprint", "Toggle sprint", "Tap sprint once instead of holding it", "footprints", Category.UTILITY, false) {
			@Override protected void onToggle(boolean on) { MinecraftClient.getInstance().options.getSprintToggled().setValue(on); }
		});
		add(new Module("togglesneak", "Toggle sneak", "Tap sneak once instead of holding it", "person-standing", Category.UTILITY, false) {
			@Override protected void onToggle(boolean on) { MinecraftClient.getInstance().options.getSneakToggled().setValue(on); }
		});
	}

	static int count(MinecraftClient mc, Item item) {
		if (mc.player == null) return 0;
		PlayerInventory inv = mc.player.getInventory();
		int n = 0;
		for (int i = 0; i < inv.size(); i++) if (inv.getStack(i).isOf(item)) n += inv.getStack(i).getCount();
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

	public static void render(DrawContext ctx, RenderTickCounter tick) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.options.hudHidden || mc.getDebugHud().shouldShowDebugHud()) return;
		if (mc.currentScreen instanceof net.lemonclient.mod.ui.HudEditorScreen) return;
		int sw = ctx.getScaledWindowWidth(), sh = ctx.getScaledWindowHeight();
		for (HudModule m : HUD) if (m.enabled()) draw(ctx, mc, m, sw, sh, false);
	}

	public static float scale(HudModule m) { return MathHelper.clamp(m.state().scale, 0.5f, 3f); }

	public static void draw(DrawContext ctx, MinecraftClient mc, HudModule m, int sw, int sh, boolean preview) {
		float sc = scale(m);
		float x = MathHelper.clamp(m.x(sw), 0, Math.max(0, sw - m.width(mc, preview) * sc));
		float y = MathHelper.clamp(m.y(sh), 0, Math.max(0, sh - m.height(mc, preview) * sc));
		ctx.getMatrices().pushMatrix();
		ctx.getMatrices().translate(x, y);
		ctx.getMatrices().scale(sc, sc);
		m.draw(ctx, mc, preview);
		ctx.getMatrices().popMatrix();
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
