package net.lemonclient.mod.module;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/** Small feature modules: FOV, fog, time, colours, glint, hitboxes, snaplook, nick hider, TNT timer. */
public final class Tweaks {
	private Tweaks() {}

	public static Fov FOV;
	public static Fog FOG;
	public static Time TIME;
	public static ColorGrade COLOR;
	public static Glint GLINT;
	public static Hitbox HITBOX;
	public static Snaplook SNAPLOOK;
	public static NickHider NICK;
	public static TntTimer TNT;

	static void init(java.util.function.Function<Module, Module> add) {
		FOV = (Fov) add.apply(new Fov());
		FOG = (Fog) add.apply(new Fog());
		TIME = (Time) add.apply(new Time());
		COLOR = (ColorGrade) add.apply(new ColorGrade());
		GLINT = (Glint) add.apply(new Glint());
		HITBOX = (Hitbox) add.apply(new Hitbox());
		SNAPLOOK = (Snaplook) add.apply(new Snaplook());
		NICK = (NickHider) add.apply(new NickHider());
		TNT = (TntTimer) add.apply(new TntTimer());
	}

	public static boolean on(Module m) { return m != null && m.enabled(); }

	// ---------------------------------------------------------------- FOV
	public static final class Fov extends Module {
		public static final Setting STATIC = Module.toggle("static", "Static FOV", false).in("General");
		public static final Setting CUSTOM = Module.toggle("custom", "Custom default FOV", false).in("General");
		public static final Setting DEFAULT = Module.slider("default", "Default FOV", 30, 110, 1, 90, "").in("General");
		public static final Setting SMOOTH = Module.toggle("smooth", "Smooth FOV transition", true).in("General");
		public static final Setting SPRINT = Module.toggle("sprint", "Dynamic sprinting FOV", true).in("Dynamic FOV");
		public static final Setting EFFECT = Module.toggle("effect", "Dynamic effect FOV", true).in("Dynamic FOV");
		public static final Setting AIM = Module.toggle("aim", "Dynamic aiming FOV", true).in("Dynamic FOV");
		public static final Setting FLY = Module.toggle("fly", "Dynamic flying FOV", true).in("Dynamic FOV");
		public static final Setting SPRINT_AMT = Module.slider("sprintamt", "Sprinting strength", 0, 200, 5, 100, "%").in("Dynamic FOV");
		public static final Setting EFFECT_AMT = Module.slider("effectamt", "Effect strength", 0, 200, 5, 100, "%").in("Dynamic FOV");
		public static final Setting AIM_AMT = Module.slider("aimamt", "Aiming strength", 0, 200, 5, 100, "%").in("Dynamic FOV");
		public static final Setting FLY_AMT = Module.slider("flyamt", "Flying strength", 0, 200, 5, 100, "%").in("Dynamic FOV");
		Fov() { super("fov", "FOV changer", "Your field of view, and how much sprinting, effects, bows and flying change it", "eye", Category.VISUAL, false); }
		@Override public List<Setting> settings() { return List.of(STATIC, CUSTOM, DEFAULT, SMOOTH, SPRINT, EFFECT, AIM, FLY, SPRINT_AMT, EFFECT_AMT, AIM_AMT, FLY_AMT); }
		@Override public String display(Setting s, float v) { return s == DEFAULT ? Math.round(v) + "°" : super.display(s, v); }

		/** Replaces vanilla's speed and bow multiplier. */
		public float multiplier(net.minecraft.client.network.AbstractClientPlayerEntity p, boolean firstPerson, float scale) {
			if (on(STATIC)) return 1;
			float f = 1;
			if (p.getAbilities().flying && on(FLY)) f *= 1 + 0.1f * value(FLY_AMT) / 100f;
			float walk = p.getAbilities().getWalkSpeed();
			if (walk != 0) {
				float h = (float) p.getAttributeValue(net.minecraft.entity.attribute.EntityAttributes.MOVEMENT_SPEED) / walk;
				// sprinting adds 30% to speed; the rest is from effects
				float sprint = p.isSprinting() ? 1.3f : 1f, rest = h / sprint;
				float sf = on(SPRINT) ? 1 + (sprint - 1) * value(SPRINT_AMT) / 100f : 1;
				float ef = on(EFFECT) ? 1 + (rest - 1) * value(EFFECT_AMT) / 100f : 1;
				f *= (sf * ef + 1) / 2f;
			}
			if (p.isUsingItem()) {
				if (p.getActiveItem().isOf(net.minecraft.item.Items.BOW) && on(AIM)) {
					float h = Math.min(p.getItemUseTime() / 20f, 1f);
					f *= 1 - h * h * 0.15f * value(AIM_AMT) / 100f;
				} else if (firstPerson && p.isUsingSpyglass()) return 0.1f;
			}
			return net.minecraft.util.math.MathHelper.lerp(scale, 1, f);
		}
	}

	// ---------------------------------------------------------------- fog
	public static final class Fog extends Module {
		public static final Setting NONE = Module.toggle("none", "Remove all fog", false).in("Fog density");
		public static final Setting WATER = Module.slider("water", "Water fog density", 0, 200, 5, 100, "%").in("Fog density");
		public static final Setting LAVA = Module.slider("lava", "Lava fog density", 0, 200, 5, 100, "%").in("Fog density");
		public static final Setting ATMOS = Module.slider("atmos", "Atmospheric fog", 0, 200, 5, 100, "%").in("Fog density");
		public static final Setting DIM = Module.slider("dim", "Dimension fog", 0, 200, 5, 100, "%").in("Fog density");
		public static final Setting BORDER = Module.slider("border", "Render distance fog", 0, 200, 5, 100, "%").in("Fog density");
		public static final Setting ATMOS_ON = Module.toggle("atmoscol", "Atmospheric fog colour", false).in("Fog colour");
		public static final Setting ATMOS_COLOR = Module.color("atmoscolor", "Atmospheric colour", 0xFF9EC9FF).in("Fog colour");
		public static final Setting DIM_ON = Module.toggle("dimcol", "Dimension fog colour", false).in("Fog colour");
		public static final Setting DIM_COLOR = Module.color("dimcolor", "Dimension colour", 0xFFC4A1FF).in("Fog colour");
		public static final Setting WATER_ON = Module.toggle("watercol", "Water fog colour", false).in("Fog colour");
		public static final Setting WATER_COLOR = Module.color("watercolor", "Water colour", 0xFF4CC2FF).in("Fog colour");
		Fog() { super("fog", "Fog customizer", "How thick fog is in water, lava, the air and other dimensions, and its colour", "wind", Category.VISUAL, false); }
		@Override public List<Setting> settings() { return List.of(NONE, WATER, LAVA, ATMOS, DIM, BORDER, ATMOS_ON, ATMOS_COLOR, DIM_ON, DIM_COLOR, WATER_ON, WATER_COLOR); }

		/** Distance multiplier for a density: 0% pushes fog out of sight, 200% halves the distance. */
		public float stretch(Setting density) {
			if (on(NONE)) return 1e4f;
			float d = value(density) / 100f;
			return d <= 0.01f ? 1e4f : 1 / d;
		}
	}

	// ---------------------------------------------------------------- time
	public static final class Time extends Module {
		public static final Setting TIME = Module.slider("time", "Time of day", 0, 24000, 250, 6000, "");
		public static final Setting MOVING = Module.toggle("moving", "Let time move", false);
		public static final Setting SPEED = Module.slider("speed", "Time speed", 0, 50, 1, 1, "x");
		Time() { super("timechanger", "Time changer", "Change the time of day on your screen only", "sun", Category.WORLD, false); }
		@Override public List<Setting> settings() { return List.of(TIME, MOVING, SPEED); }
		@Override public String display(Setting s, float v) {
			if (s == TIME) {
				int t = Math.round(v), h = (t / 1000 + 6) % 24, m = t % 1000 * 60 / 1000;
				String name = t < 500 || t >= 23500 ? "Sunrise" : t < 11500 ? "Day" : t < 13500 ? "Sunset" : "Night";
				return String.format("%02d:%02d %s", h, m, name);
			}
			return super.display(s, v);
		}
		private long base = -1, startedAt;
		/** The time of day shown, or -1 to leave the world's own. */
		public long timeOfDay() {
			if (!enabled()) { base = -1; return -1; }
			long t = Math.round(value(TIME));
			if (!on(MOVING)) { base = -1; return t; }
			long now = System.currentTimeMillis();
			if (base != t) { base = t; startedAt = now; }
			return t + (long) ((now - startedAt) / 50.0 * value(SPEED));
		}
	}

	// ---------------------------------------------------------------- colour
	public static final class ColorGrade extends Module {
		public static final Setting SATURATION = Module.slider("saturation", "Saturation", 0, 200, 5, 130, "%");
		public static final Setting CONTRAST = Module.slider("contrast", "Contrast", 50, 150, 5, 100, "%");
		public static final Setting BRIGHTNESS = Module.slider("brightness", "Brightness", 50, 150, 5, 100, "%");
		public static final Setting VIBRANCE = Module.toggle("vibrance", "Vibrance (protect skin tones)", false);
		ColorGrade() { super("colorgrade", "Colour saturation", "Make the world more or less colourful, with contrast and brightness", "palette", Category.VISUAL, false); }
		@Override public List<Setting> settings() { return List.of(SATURATION, CONTRAST, BRIGHTNESS, VIBRANCE); }
	}

	// ---------------------------------------------------------------- glint
	public static final class Glint extends Module {
		public static final Setting COLOR = Module.color("color", "Glint colour", 0xFFC4A1FF).in("Glint");
		public static final Setting RAINBOW = Module.toggle("rainbow", "Rainbow", false).in("Glint");
		public static final Setting STRENGTH = Module.slider("strength", "Strength", 0, 200, 5, 100, "%").in("Glint");
		public static final Setting SPEED = Module.slider("speed", "Speed", 0, 100, 5, 50, "%").in("Glint");
		public static final Setting ITEMS = Module.toggle("items", "Item glint", true).in("Where");
		public static final Setting ARMOR = Module.toggle("armor", "Armour glint", true).in("Where");
		public static final Setting ARMOR_STRENGTH = Module.slider("armorstrength", "Armour strength", 0, 400, 10, 250, "%").in("Armour");
		public static final Setting ARMOR_OWN = Module.toggle("armorown", "Own armour colour", false).in("Armour");
		public static final Setting ARMOR_COLOR = Module.color("armorcolor", "Armour glint colour", 0xFFC4A1FF).in("Armour");
		Glint() { super("glint", "Glint customizer", "Colour, strength and speed of the enchantment shine", "sparkles", Category.VISUAL, false); }
		@Override public List<Setting> settings() { return List.of(COLOR, RAINBOW, STRENGTH, SPEED, ITEMS, ARMOR, ARMOR_STRENGTH, ARMOR_OWN, ARMOR_COLOR); }
	}

	// ---------------------------------------------------------------- hitbox
	public static final class Hitbox extends Module {
		static final String E = "Entities", L = "Look";
		public static final Setting ALWAYS = Module.toggle("always", "Show without F3+B", true).in(L);
		public static final Setting EYE = Module.toggle("eye", "Eye height line", true).in(L);
		public static final Setting LOOK = Module.toggle("look", "Look direction", false).in(L);
		public static final Setting TARGET_ON = Module.toggle("targeton", "Colour what you aim at", true).in(L);
		public static final Setting COLOR = Module.color("color", "Box colour", 0xFFFFFFFF).in(L);
		public static final Setting TARGET = Module.color("target", "Aimed-at colour", 0xFFFF5A52).in(L);
		public static final Setting EYE_COLOR = Module.color("eyecolor", "Eye line colour", 0xFFFF5A52).in(L);
		public static final Setting WIDTH = Module.slider("width", "Line width", 1, 5, 0.5f, 1.5f, "").in(L);
		public static final Setting FILL = Module.slider("fill", "Fill opacity", 0, 60, 5, 0, "%").in(L);
		public static final Setting MAX_ON = Module.toggle("maxon", "Max showable distance", false).in(L);
		public static final Setting MAX = Module.slider("max", "Max distance", 4, 128, 4, 32, " blocks").in(L);
		public static final Setting PLAYERS = Module.toggle("players", "Players", true).in(E);
		public static final Setting SELF = Module.toggle("self", "Yourself (third person)", false).in(E);
		public static final Setting MONSTERS = Module.toggle("monsters", "Monsters", true).in(E);
		public static final Setting PASSIVE = Module.toggle("passive", "Passive", true).in(E);
		public static final Setting ITEMS = Module.toggle("items", "Items", true).in(E);
		public static final Setting XP = Module.toggle("xp", "Exp orbs", true).in(E);
		public static final Setting PROJECTILES = Module.toggle("projectiles", "Projectiles", true).in(E);
		public static final Setting FRAMES = Module.toggle("frames", "Item frames", true).in(E);
		public static final Setting OTHER = Module.toggle("other", "Other entities", true).in(E);
		Hitbox() { super("hitbox", "Hitbox", "Show and colour entity hitboxes, with filters for each kind", "box", Category.PVP, false); }
		@Override public List<Setting> settings() {
			return List.of(ALWAYS, EYE, LOOK, TARGET_ON, COLOR, TARGET, EYE_COLOR, WIDTH, FILL, MAX_ON, MAX, PLAYERS, SELF, MONSTERS, PASSIVE, ITEMS, XP, PROJECTILES, FRAMES, OTHER);
		}
		public boolean shows(net.minecraft.entity.Entity e) {
			if (e instanceof net.minecraft.entity.player.PlayerEntity) return on(PLAYERS);
			if (e instanceof net.minecraft.entity.mob.Monster) return on(MONSTERS);
			if (e instanceof net.minecraft.entity.ItemEntity) return on(ITEMS);
			if (e instanceof net.minecraft.entity.ExperienceOrbEntity) return on(XP);
			if (e instanceof net.minecraft.entity.projectile.ProjectileEntity) return on(PROJECTILES);
			if (e instanceof net.minecraft.entity.decoration.ItemFrameEntity) return on(FRAMES);
			if (e instanceof net.minecraft.entity.LivingEntity) return on(PASSIVE);
			return on(OTHER);
		}
	}

	// ---------------------------------------------------------------- snaplook
	public static final class Snaplook extends Module {
		public static final Setting BACK = Module.key("back", "Third person key", GLFW.GLFW_KEY_LEFT_ALT);
		public static final Setting FRONT = Module.key("front", "Front view key", -1);
		public static final Setting SMOOTH = Module.toggle("smooth", "Smooth camera movement", true);
		public static final Setting TOGGLE = Module.toggle("toggle", "Toggle press mode", false);
		Snaplook() { super("snaplook", "Snaplook", "Look at yourself while a key is held, then snap back", "eye", Category.UTILITY, false); }
		@Override public List<Setting> settings() { return List.of(BACK, FRONT, SMOOTH, TOGGLE); }

		private Perspective saved;
		private Perspective active;
		private boolean backDown, frontDown;
		private long switchedAt;
		private Perspective lastSeen;

		public void tick(MinecraftClient mc) {
			if (!enabled() || mc.player == null || mc.currentScreen != null) { if (!enabled()) restore(mc); return; }
			long win = mc.getWindow().getHandle();
			boolean b = down(win, keyOf(BACK)), f = down(win, keyOf(FRONT));
			if (on(TOGGLE)) {
				if (b && !backDown) flip(mc, Perspective.THIRD_PERSON_BACK);
				if (f && !frontDown) flip(mc, Perspective.THIRD_PERSON_FRONT);
			} else {
				Perspective want = f ? Perspective.THIRD_PERSON_FRONT : b ? Perspective.THIRD_PERSON_BACK : null;
				if (want != null && active != want) { if (active == null) saved = mc.options.getPerspective(); active = want; mc.options.setPerspective(want); }
				else if (want == null && active != null) restore(mc);
			}
			backDown = b; frontDown = f;
		}

		private void flip(MinecraftClient mc, Perspective p) {
			if (active == p) { restore(mc); return; }
			if (active == null) saved = mc.options.getPerspective();
			active = p; mc.options.setPerspective(p);
		}

		private void restore(MinecraftClient mc) {
			if (active != null && saved != null) mc.options.setPerspective(saved);
			active = null; saved = null;
		}

		private static boolean down(long win, int key) { return key >= 0 && InputUtil.isKeyPressed(MinecraftClient.getInstance().getWindow(), key); }

		/** 0..1 how far the third person camera has pulled back since switching, for a smooth move. */
		public float pull() {
			MinecraftClient mc = MinecraftClient.getInstance();
			Perspective p = mc.options.getPerspective();
			long now = System.currentTimeMillis();
			if (p != lastSeen) { lastSeen = p; switchedAt = now; }
			if (!enabled() || !on(SMOOTH)) return 1;
			float t = Math.min(1, (now - switchedAt) / 220f);
			return 1 - (1 - t) * (1 - t) * (1 - t);
		}
	}

	// ---------------------------------------------------------------- nick hider
	public static final class NickHider extends Module {
		static final String N = "Name", S = "Skin";
		public static final Setting HIDE_OWN = Module.toggle("own", "Hide your nick", true).in(N);
		public static final Setting OWN_NAME = Module.text("ownname", "Your shown name", "You").in(N);
		public static final Setting HIDE_OTHERS = Module.toggle("others", "Hide others' names", false).in(N);
		public static final Setting PREFIX = Module.text("prefix", "Hidden player prefix", "Player").in(N);
		public static final Setting HIDE_SKIN = Module.toggle("skin", "Hide your skin", false).in(S);
		public static final Setting HIDE_OTHER_SKINS = Module.toggle("otherskins", "Hide others' skins", false).in(S);
		NickHider() { super("nickhider", "Nick hider", "Hide skins and usernames for yourself or others, for recording", "person-standing", Category.UTILITY, false); }
		@Override public List<Setting> settings() { return List.of(HIDE_OWN, OWN_NAME, HIDE_OTHERS, PREFIX, HIDE_SKIN, HIDE_OTHER_SKINS); }

		private String[] names = new String[0], repl = new String[0];
		private long builtAt;

		/** Swaps names in a piece of text about to be drawn. */
		public String apply(String s) {
			if (s == null || s.isEmpty() || !enabled()) return s;
			rebuild();
			for (int i = 0; i < names.length; i++) if (s.contains(names[i])) s = s.replace(names[i], repl[i]);
			return s;
		}

		private void rebuild() {
			long now = System.currentTimeMillis();
			if (now - builtAt < 1000) return;
			builtAt = now;
			MinecraftClient mc = MinecraftClient.getInstance();
			java.util.List<String> n = new java.util.ArrayList<>(), r = new java.util.ArrayList<>();
			String own = mc.getSession() == null ? null : mc.getSession().getUsername();
			if (on(HIDE_OWN) && own != null && own.length() > 1) { n.add(own); r.add(textOf(OWN_NAME)); }
			if (on(HIDE_OTHERS) && mc.getNetworkHandler() != null) {
				int i = 1;
				for (var e : mc.getNetworkHandler().getPlayerList()) {
					String name = e.getProfile().name();
					if (name == null || name.length() < 2 || name.equals(own)) continue;
					n.add(name); r.add(textOf(PREFIX) + i++);
				}
			}
			// longest first, so a name inside another name is not half replaced
			Integer[] idx = new Integer[n.size()];
			for (int i = 0; i < idx.length; i++) idx[i] = i;
			java.util.Arrays.sort(idx, (a, b) -> n.get(b).length() - n.get(a).length());
			names = new String[idx.length]; repl = new String[idx.length];
			for (int i = 0; i < idx.length; i++) { names[i] = n.get(idx[i]); repl[i] = r.get(idx[i]); }
		}

		public boolean hideSkin(java.util.UUID id) {
			if (!enabled()) return false;
			MinecraftClient mc = MinecraftClient.getInstance();
			boolean self = mc.player != null && mc.player.getUuid().equals(id);
			return self ? on(HIDE_SKIN) : on(HIDE_OTHER_SKINS);
		}
	}

	// ---------------------------------------------------------------- TNT
	public static final class TntTimer extends Module {
		public static final Setting FORMAT = Module.choice("format", "Format", 0, "Seconds", "Ticks");
		public static final Setting DECIMALS = Module.toggle("decimals", "Decimals", true);
		public static final Setting COLORS = Module.toggle("colors", "Colour by time left", true);
		public static final Setting THROUGH = Module.toggle("through", "Show through walls", true);
		public static final Setting BG = Module.toggle("bg", "Background", true);
		public static final Setting SIZE = Module.slider("size", "Size", 50, 300, 10, 100, "%");
		TntTimer() { super("tnttimer", "TNT countdown", "Time left on lit TNT, above each block", "timer", Category.WORLD, false); }
		@Override public List<Setting> settings() { return List.of(FORMAT, DECIMALS, COLORS, THROUGH, BG, SIZE); }
		public String text(int fuse, float td) {
			float t = Math.max(0, fuse - td);
			if (choice(FORMAT) == 1) return String.valueOf(Math.round(t));
			return on(DECIMALS) ? String.format("%.1f", t / 20f) : String.valueOf((int) Math.ceil(t / 20f));
		}
		public int color(int fuse) {
			if (!on(COLORS)) return 0xFFFFFFFF;
			float f = Math.min(1, fuse / 80f);
			return net.lemonclient.mod.ui.Ui.mix(0xFFFF4A3D, 0xFF5BE37D, f);
		}
	}
}
