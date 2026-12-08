package net.lemonclient.mod.module;

import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.MathHelper;

import java.util.List;

/** Switches that change how the game looks. Each one is read by a small mixin. */
public final class Visuals {
	private Visuals() {}

	public static Module NO_HURT_SHAKE, NO_VIGNETTE, CLEAR_WEATHER, SHULKER_PREVIEW;
	public static Zoom ZOOM;
	public static LowFire LOW_FIRE;

	static void init(java.util.function.Function<Module, Module> add) {
		ZOOM = (Zoom) add.apply(new Zoom());
		NO_HURT_SHAKE = add.apply(new Module("nohurtshake", "No hurt shake", "The camera stays still when you take damage", "activity", Module.Category.VISUAL, false) {});
		LOW_FIRE = (LowFire) add.apply(new LowFire());
		NO_VIGNETTE = add.apply(new Module("novignette", "No vignette", "Removes the dark edges around the screen", "eye", Module.Category.VISUAL, false) {});
		CLEAR_WEATHER = add.apply(new Module("clearweather", "Clear weather", "Hides rain, snow and storm darkness on your screen only", "sparkles", Module.Category.VISUAL, false) {});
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

		public boolean active() { if (OTHER_ZOOM) return false; var k = net.lemonclient.mod.LemonClient.zoomKey; return enabled() && k != null && k.isPressed() && MinecraftClient.getInstance().currentScreen == null; }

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

		public void scroll(double amount) { extra = MathHelper.clamp(extra * (amount > 0 ? 1.15f : 1 / 1.15f), 0.5f, 5f); }

		/** Mouse sensitivity follows the zoom, so aiming feels the same. */
		public double sensitivity(double base) { return current <= 1.001f ? base : base / Math.sqrt(current); }
	}

	public static final class LowFire extends Module {
		public static final Setting HEIGHT = new Setting("height", "flame", "Lower by", 0, 100, 5, 40, "%");
		LowFire() { super("lowfire", "Low fire", "Moves the burning overlay down so you can see", "flame", Module.Category.VISUAL, false); }
		@Override public List<Setting> settings() { return List.of(HEIGHT); }
		public float offset() { return value(HEIGHT) / 100f * 0.5f; }
	}
}
