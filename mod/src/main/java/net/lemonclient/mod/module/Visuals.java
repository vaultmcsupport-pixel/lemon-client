package net.lemonclient.mod.module;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;

/** Switches that change how the game looks. Each one is read by a small mixin. */
public final class Visuals {
	private Visuals() {}

	public static Module NO_HURT_SHAKE, NO_VIGNETTE, CLEAR_WEATHER, ALWAYS_RAIN, SHULKER_PREVIEW;
	public static Zoom ZOOM;
	public static LowFire LOW_FIRE;
	public static LowShield LOW_SHIELD;
	public static Crosshair CROSSHAIR;
	public static HitColor HIT_COLOR;
	public static Outline OUTLINE;
	public static CustomSky SKY;
	public static Trail TRAIL;
	public static Landing LANDING;
	public static Ambient AMBIENT;
	public static FollowRing RING;

	static void init(java.util.function.Function<Module, Module> add) {
		ZOOM = (Zoom) add.apply(new Zoom());
		NO_HURT_SHAKE = add.apply(new Module("nohurtshake", "No hurt shake", "The camera stays still when you take damage", "activity", Module.Category.VISUAL, false) {});
		LOW_FIRE = (LowFire) add.apply(new LowFire());
		LOW_SHIELD = (LowShield) add.apply(new LowShield());
		NO_VIGNETTE = add.apply(new Module("novignette", "No vignette", "Removes the dark edges around the screen", "eye", Module.Category.VISUAL, false) {});
		CROSSHAIR = (Crosshair) add.apply(new Crosshair());
		HIT_COLOR = (HitColor) add.apply(new HitColor());
		OUTLINE = (Outline) add.apply(new Outline());
		SKY = (CustomSky) add.apply(new CustomSky());
		TRAIL = (Trail) add.apply(new Trail());
		LANDING = (Landing) add.apply(new Landing());
		AMBIENT = (Ambient) add.apply(new Ambient());
		RING = (FollowRing) add.apply(new FollowRing());
		Tweaks.init(add);
		CLEAR_WEATHER = add.apply(new Module("clearweather", "Clear weather", "Hides rain, snow and storm darkness on your screen only", "sparkles", Module.Category.VISUAL, false) {});
		ALWAYS_RAIN = add.apply(new Module("alwaysrain", "Rain 24/7", "Rain on your screen all the time, in every biome. Snow and deserts get rain too. Clear weather wins if both are on", "wind", Module.Category.VISUAL, false) {});
		SHULKER_PREVIEW = add.apply(new Module("shulkerpreview", "Shulker preview", "Shows what is inside a shulker box when you hover it", "box", Module.Category.UTILITY, true) {});
	}

	// Another mod already does it in this instance: stand down instead of doing it twice.
	static final boolean OTHER_ZOOM = net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("zoomify");
	public static final boolean OTHER_SHULKER = net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("shulkerboxtooltip");

	public static boolean on(Module m) { return m != null && m.enabled() && !(m == SHULKER_PREVIEW && OTHER_SHULKER); }

	/** Hold the zoom key (C) to zoom; scroll while holding to zoom further. Eased in and out. */
	public static final class Zoom extends Module {
		public static final Setting LEVEL = new Setting("level", "search", "Zoom", 2, 10, 0.5f, 4, "x");
		public static final Setting SMOOTH = new Setting("smooth", "sliders-horizontal", "Ease", 0, 1, 1, 1, "");
		private float extra = 1, current = 1;
		private long last;

		Zoom() { super("zoom", "Zoom", "Hold C to zoom, scroll to zoom further", "search", Module.Category.VISUAL, true); }

		@Override public List<Setting> settings() { return List.of(LEVEL, SMOOTH); }

		public boolean active() { if (OTHER_ZOOM) return false; var k = net.lemonclient.mod.LemonClient.zoomKey; return enabled() && k != null && k.isDown() && Minecraft.getInstance().screen == null; }

		/** How much the field of view is divided by this frame. */
		public float divisor() {
			float target = active() ? value(LEVEL) * extra : 1;
			if (!active()) extra = 1;
			long now = System.nanoTime();
			float dt = last == 0 ? 0 : Math.min(0.1f, (now - last) / 1e9f);
			last = now;
			if (value(SMOOTH) < 0.5f) current = target;
			else current += (target - current) * (1 - (float) Math.exp(-dt * 14));
			if (Math.abs(target - current) < 0.002f) current = target;
			return current;
		}

		public void scroll(double amount) { extra = Mth.clamp(extra * (amount > 0 ? 1.15f : 1 / 1.15f), 0.5f, 5f); }

		/** Mouse sensitivity follows the zoom, so aiming feels the same. */
		public double sensitivity(double base) { return current <= 1.001f ? base : base / Math.sqrt(current); }
	}

	public static final class LowFire extends Module {
		public static final Setting HEIGHT = new Setting("height", "flame", "Lower by", 0, 100, 5, 40, "%");
		LowFire() { super("lowfire", "Low fire", "Moves the burning overlay down so you can see", "flame", Module.Category.VISUAL, false); }
		public static final Setting ONE_PIXEL = Module.toggle("onepixel", "One pixel fire", false);
		@Override public List<Setting> settings() { return List.of(ONE_PIXEL, HEIGHT); }
		public float offset() { return value(HEIGHT) / 100f * 0.5f; }

		// One pixel fire: the overlay hands over its animated flame sprite each frame you burn,
		// and the HUD draws one row of it along the bottom edge, one GUI pixel tall.
		private static net.minecraft.client.renderer.texture.TextureAtlasSprite sprite;
		private static boolean burningNow;
		public static void burning(net.minecraft.client.renderer.texture.TextureAtlasSprite s) { sprite = s; burningNow = true; }
		public static void drawStrip(net.minecraft.client.gui.GuiGraphics ctx) {
			if (!burningNow || sprite == null) return;
			burningNow = false;
			int w = ctx.guiWidth(), h = ctx.guiHeight();
			final int ROW = 8; // a row through the middle of the flames, so it flickers like fire
			ctx.enableScissor(0, h - 1, w, h);
			for (int x = 0; x < w; x += 16)
				ctx.blitSprite(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, sprite, x, h - 1 - ROW, 16, 16);
			ctx.disableScissor();
		}
	}

	public static final class LowShield extends Module {
		public static final Setting HEIGHT = new Setting("height", "shield", "Lower by", 0, 100, 5, 45, "%");
		LowShield() { super("lowshield", "Low shield", "Holds your shield lower so it blocks less of the screen", "shield", Module.Category.VISUAL, false); }
		@Override public List<Setting> settings() { return List.of(HEIGHT); }
		/** Blocks to move the shield down; 100% is about half its height. */
		public float offset() { return value(HEIGHT) / 100f * 0.45f; }
	}

	/** Your own crosshair: shape, size, gap, thickness and colour, with an outline so it reads on any background. */
	public static final class Crosshair extends Module {
		public static final Setting STYLE = new Setting("style", "crosshair", "Shape", 0, 4, 1, 1, "");
		public static final Setting SIZE = new Setting("size", "sliders-horizontal", "Length", 1, 10, 1, 4, "");
		public static final Setting GAP = new Setting("gap", "move-horizontal", "Gap", 0, 6, 1, 2, "");
		public static final Setting THICK = new Setting("thick", "square", "Thickness", 1, 3, 1, 1, "");
		public static final Setting DOT = new Setting("dot", "target", "Centre dot", 0, 1, 1, 0, "");
		private static final String[] NAMES = { "Plus", "Gap plus", "Dot", "Circle", "X" };
		Crosshair() { super("crosshair", "Custom crosshair", "Pick the shape, size, gap and colour of your crosshair", "crosshair", Module.Category.VISUAL, false); }
		@Override public List<Setting> settings() { return List.of(STYLE, SIZE, GAP, THICK, DOT); }
		@Override public boolean hasColor() { return true; }
		@Override public String display(Setting s, float v) {
			if (s == STYLE) return NAMES[Math.round(v)];
			if (s == DOT) return v > 0.5f ? "On" : "Off";
			return null;
		}

		public void draw(net.minecraft.client.gui.GuiGraphics ctx, int cx, int cy) {
			int style = Math.round(value(STYLE)), len = Math.round(value(SIZE)), gap = Math.round(value(GAP)), t = Math.round(value(THICK));
			if (style == 0) gap = 0;
			int col = color(), out = 0xB0000000;
			int h0 = t / 2, h1 = t - h0; // thickness split around the centre pixel
			java.util.List<int[]> r = new java.util.ArrayList<>();
			switch (style) {
				case 0, 1 -> {
					r.add(new int[] { cx - gap - len, cy - h0, cx - gap, cy + h1 });
					r.add(new int[] { cx + gap + 1, cy - h0, cx + gap + 1 + len, cy + h1 });
					r.add(new int[] { cx - h0, cy - gap - len, cx + h1, cy - gap });
					r.add(new int[] { cx - h0, cy + gap + 1, cx + h1, cy + gap + 1 + len });
				}
				case 2 -> r.add(new int[] { cx - h0 - 1, cy - h0 - 1, cx + h1 + 1, cy + h1 + 1 });
				case 3 -> {
					int rad = gap + len / 2 + 2;
					for (int a = 0; a < 360; a += 6) {
						int x = cx + Math.round(rad * net.minecraft.util.Mth.cos(a * net.minecraft.util.Mth.DEG_TO_RAD));
						int y = cy + Math.round(rad * net.minecraft.util.Mth.sin(a * net.minecraft.util.Mth.DEG_TO_RAD));
						r.add(new int[] { x - h0, y - h0, x + h1, y + h1 });
					}
				}
				default -> {
					for (int i = gap + 1; i <= gap + len; i++) {
						r.add(new int[] { cx - i - h0, cy - i - h0, cx - i + h1, cy - i + h1 });
						r.add(new int[] { cx + i - h0, cy - i - h0, cx + i + h1, cy - i + h1 });
						r.add(new int[] { cx - i - h0, cy + i - h0, cx - i + h1, cy + i + h1 });
						r.add(new int[] { cx + i - h0, cy + i - h0, cx + i + h1, cy + i + h1 });
					}
				}
			}
			if (value(DOT) > 0.5f && style != 2) r.add(new int[] { cx - h0, cy - h0, cx + h1, cy + h1 });
			for (int[] q : r) ctx.fill(q[0] - 1, q[1] - 1, q[2] + 1, q[3] + 1, out);
			for (int[] q : r) ctx.fill(q[0], q[1], q[2], q[3], col);
		}
	}

	/** The colour mobs and players flash when they get hit. */
	public static final class HitColor extends Module {
		public static final Setting FLASH = Module.toggle("flash", "Flash when hit", true);
		public static final Setting STRENGTH = new Setting("strength", "sliders-horizontal", "Strength", 10, 90, 5, 45, "%");
		HitColor() { super("hitcolor", "Hit colour", "Change the colour entities flash when hit, or turn the flash off", "palette", Module.Category.VISUAL, false); }
		@Override public List<Setting> settings() { return List.of(FLASH, STRENGTH); }
		@Override public boolean hasColor() { return true; }
		@Override protected int defaultColor() { return 0xFFFF5A52; }
		/** The packed ARGB the overlay should use, or vanilla's when off. */
		public int argb() {
			if (!enabled()) return 0xB3FF0000;
			if (!on(FLASH)) return 0xFFFFFFFF; // full alpha keeps the entity's own colour: no flash at all
			// The overlay's alpha is how much of the entity's own colour stays, so strength is its inverse.
			int a = Math.round((1 - value(STRENGTH) / 100f) * 255);
			return (a << 24) | (color() & 0xFFFFFF);
		}
	}

	/** The box around the block you look at: colour and line thickness. */
	public static final class Outline extends Module {
		public static final Setting WIDTH = new Setting("width", "square", "Thickness", 1, 6, 0.5f, 2.5f, "");
		public static final Setting OPACITY = new Setting("opacity", "eye", "Opacity", 10, 100, 5, 80, "%");
		Outline() { super("blockoutline", "Block outline", "Colour and thickness of the box around the block you look at", "square", Module.Category.VISUAL, false); }
		@Override public List<Setting> settings() { return List.of(WIDTH, OPACITY); }
		@Override public boolean hasColor() { return true; }
		@Override protected int defaultColor() { return 0xFFFFD83D; }
		public int argb() { return (Math.round(value(OPACITY) / 100f * 255) << 24) | (color() & 0xFFFFFF); }
	}

	/** Animated skies drawn by a shader in place of the vanilla sky. See render/SkyRenderer. */
	public static final class CustomSky extends Module {
		public static final Setting STYLE = new Setting("style", "sun", "Sky", 0, 7, 1, 0, "");
		public static final Setting SPEED = new Setting("speed", "wind", "Wind", 0, 300, 10, 100, "%");
		public static final Setting LIGHTNING = new Setting("lightning", "zap", "Lightning", 0, 100, 5, 60, "%");
		public static final Setting THUNDER = new Setting("thunder", "music", "Thunder sound", 0, 1, 1, 1, "");
		public static final Setting MENU = new Setting("menu", "layout-grid", "Title screen", 0, 1, 1, 1, "");
		static final String[] NAMES = { "Purple storm", "Crimson storm", "Thunderstorm", "Windy clouds", "Sunset", "Aurora", "Black hole", "Galaxy" };

		CustomSky() { super("customsky", "Custom sky", "Animated skies: storms with lightning, aurora, a black hole", "sun", Module.Category.VISUAL, false); }

		@Override public List<Setting> settings() { return List.of(STYLE, SPEED, LIGHTNING, THUNDER, MENU); }

		@Override public String display(Setting s, float v) {
			if (s == STYLE) return NAMES[Math.max(0, Math.min(NAMES.length - 1, Math.round(v)))];
			if (s == THUNDER) return v >= 0.5f ? "On" : "Off";
			if (s == MENU) return v >= 0.5f ? "Sky" : "Panorama";
			return null;
		}

		private static final int[] DOTS = { 0xFF7A3FD1, 0xFFC0281E, 0xFF5B6A80, 0xFFE8EEF4, 0xFFFF9A5C, 0xFF3CE0A0, 0xFF1A1020, 0xFF4A3A9A };
		@Override public int optionColor(Setting s, int i) { return s == STYLE && i < DOTS.length ? DOTS[i] : 0; }
	}

	/** Effects with a colour theme: two-colour gradients, rainbow, or the colour picker. */
	public abstract static class FxModule extends Module {
		public static final String[] THEMES = { "Lemon", "Violet", "Ice", "Rose", "Mint", "Sunset", "Rainbow", "Custom" };
		private static final int[][] GRAD = {
			{ 0xFFFFD21F, 0xFFFFF29A }, { 0xFF9B5CFF, 0xFFD6B8FF }, { 0xFF38B8FF, 0xFFB5E6FF }, { 0xFFFF3D8F, 0xFFFFADD0 },
			{ 0xFF22E58C, 0xFFAEFFD9 }, { 0xFFFF5A1F, 0xFFFFC23D },
		};
		public final Setting theme;
		FxModule(String id, String name, String desc, String icon, int defTheme) {
			super(id, name, desc, icon, Module.Category.VISUAL, false);
			theme = new Setting("theme", "palette", "Colour", 0, THEMES.length - 1, 1, defTheme, "");
		}
		@Override public boolean hasColor() { return Math.round(value(theme)) == THEMES.length - 1; }
		@Override protected int defaultColor() { return 0xFFFFE14D; }
		/** Colour at a point 0..1 along the effect. */
		public int colorAt(float t) {
			int th = Math.round(value(theme));
			if (th == 6) {
				float h = (t * 0.6f + (net.minecraft.util.Util.getMillis() % 6000) / 6000f) % 1f;
				return 0xFF000000 | java.awt.Color.HSBtoRGB(h, 0.8f, 1f) & 0xFFFFFF;
			}
			if (th >= GRAD.length) return net.lemonclient.mod.ui.Ui.mix(color(), 0xFFFFFFFF, t * 0.5f);
			return net.lemonclient.mod.ui.Ui.mix(GRAD[th][0], GRAD[th][1], t);
		}
		@Override public int optionColor(Setting s, int i) {
			if (s != theme) return 0;
			if (i < GRAD.length) return GRAD[i][0];
			return i == 6 ? 0xFFFF5AC8 : color();
		}
		String themeName(float v) { return THEMES[Math.max(0, Math.min(THEMES.length - 1, Math.round(v)))]; }
	}

	/** A glowing trail that follows you. Drawn by render/WorldFx. */
	public static final class Trail extends FxModule {
		public static final Setting STYLE = new Setting("style", "sparkles", "Style", 0, 3, 1, 2, "");
		public static final Setting LENGTH = new Setting("length", "ruler", "Length", 2, 30, 1, 13, "");
		public static final Setting WIDTH = new Setting("width", "move-horizontal", "Width", 5, 60, 1, 28, "");
		static final String[] NAMES = { "Wisp", "Streak", "Helix", "Sparkles" };
		Trail() { super("trail", "Trail", "A glowing trail behind you: wisp, streak, helix or sparkles", "sparkles", 0); }
		@Override public List<Setting> settings() { return List.of(STYLE, theme, LENGTH, WIDTH); }
		@Override public String display(Setting s, float v) {
			if (s == STYLE) return NAMES[Math.max(0, Math.min(NAMES.length - 1, Math.round(v)))];
			if (s == theme) return themeName(v);
			if (s == LENGTH) return String.format("%.1fs", v / 10f);
			return null;
		}
	}

	/** A mark on the ground where you land. */
	public static final class Landing extends FxModule {
		public static final Setting STYLE = new Setting("style", "footprints", "Style", 0, 3, 1, 0, "");
		public static final Setting SIZE = new Setting("size", "move", "Size", 40, 200, 10, 100, "%");
		public static final Setting MIN_FALL = new Setting("minfall", "activity", "Smallest fall", 0, 10, 0.5f, 1, " blocks");
		static final String[] NAMES = { "Squares", "Ring", "Cracks", "Shockwave" };
		Landing() { super("landing", "Landing effect", "A glowing mark where you land: squares, ring, cracks or shockwave", "footprints", 0); }
		@Override public List<Setting> settings() { return List.of(STYLE, theme, SIZE, MIN_FALL); }
		@Override public String display(Setting s, float v) {
			if (s == STYLE) return NAMES[Math.max(0, Math.min(NAMES.length - 1, Math.round(v)))];
			if (s == theme) return themeName(v);
			return null;
		}
	}

	/** A ring on the ground around you that follows every step, like a reach circle. */
	public static final class FollowRing extends FxModule {
		public static final Setting STYLE = new Setting("style", "target", "Style", 0, 2, 1, 0, "");
		public static final Setting RADIUS = new Setting("radius", "move", "Radius", 5, 60, 1, 30, "");
		public static final Setting OPACITY = new Setting("opacity", "eye", "Opacity", 10, 100, 5, 80, "%");
		static final String[] NAMES = { "Solid", "Dashed", "Pulse" };
		FollowRing() { super("ring", "Ring", "A glowing circle on the ground that follows you, like a reach zone", "target", 0); }
		@Override public List<Setting> settings() { return List.of(STYLE, theme, RADIUS, OPACITY); }
		@Override public String display(Setting s, float v) {
			if (s == STYLE) return NAMES[Math.max(0, Math.min(NAMES.length - 1, Math.round(v)))];
			if (s == theme) return themeName(v);
			if (s == RADIUS) return String.format("%.1f blocks", v / 10f);
			return null;
		}
	}

	/** Particles drifting in the air around you. */
	public static final class Ambient extends Module {
		public static final Setting STYLE = new Setting("style", "sparkles", "Style", 0, 3, 1, 0, "");
		public static final Setting DENSITY = new Setting("density", "layers", "Amount", 10, 100, 5, 50, "%");
		static final String[] NAMES = { "Stars", "Snow", "Fireflies", "Embers" };
		Ambient() { super("ambient", "Ambient particles", "Stars, snow, fireflies or embers floating around you", "sparkles", Module.Category.VISUAL, false); }
		@Override public List<Setting> settings() { return List.of(STYLE, DENSITY); }
		@Override public String display(Setting s, float v) {
			if (s == STYLE) return NAMES[Math.max(0, Math.min(NAMES.length - 1, Math.round(v)))];
			return null;
		}
	}
}
