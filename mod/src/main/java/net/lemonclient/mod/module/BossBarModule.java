package net.lemonclient.mod.module;

import net.lemonclient.mod.Config;
import net.lemonclient.mod.ui.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.BossEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Boss bars, drawn by us: move and resize them, hide the text or the bar, or recolour them. */
public final class BossBarModule extends HudModule {
	public static BossBarModule INSTANCE;
	public static Map<UUID, LerpingBossEvent> bars;

	public static final Setting STYLE = Module.choice("style", "Style", 1, "Vanilla", "Flat", "Rounded", "Thin").in("Display");
	public static final Setting TEXT = Module.toggle("text", "Show text", true).in("Display");
	public static final Setting BAR = Module.toggle("bar", "Show health bar", true).in("Display");
	public static final Setting PERCENT = Module.toggle("percent", "Show percent", false).in("Display");
	public static final Setting LENGTH = Module.slider("length", "Bar length", 60, 300, 2, 182, "px").in("Display");
	public static final Setting MAX = Module.slider("max", "Max bars", 1, 6, 1, 3, "").in("Display");
	public static final Setting CUSTOM = Module.toggle("custom", "Custom bar colour", false).in("Colours");
	public static final Setting BAR_COLOR = Module.color("barcolor", "Bar colour", 0xFFFFD83D).in("Colours");
	public static final Setting BG_ALPHA = Module.slider("bgalpha", "Track opacity", 0, 100, 5, 45, "%").in("Colours");

	BossBarModule() {
		super("bossbar", "Boss bar", "Move, resize and restyle boss bars", "heart", Category.HUD, true, 0.5f, 0.2f);
		INSTANCE = this;
	}

	@Override public List<Setting> settings() { return List.of(STYLE, TEXT, BAR, PERCENT, LENGTH, MAX, CUSTOM, BAR_COLOR, BG_ALPHA); }

	public static boolean active() { return INSTANCE != null && INSTANCE.enabled(); }

	private record Bar(Component name, float p, BossEvent.BossBarColor color, BossEvent.BossBarOverlay style) {}

	private List<Bar> list(boolean preview) {
		List<Bar> out = new ArrayList<>();
		if (bars != null) for (LerpingBossEvent b : bars.values()) {
			out.add(new Bar(b.getName(), b.getProgress(), b.getColor(), b.getOverlay()));
			if (out.size() >= value(MAX)) break;
		}
		if (out.isEmpty() && preview) out.add(new Bar(Component.literal("Ender Dragon"), 0.72f, BossEvent.BossBarColor.PINK, BossEvent.BossBarOverlay.PROGRESS));
		return out;
	}

	private int rowH() {
		if (choice(STYLE) == 0) return (on(TEXT) ? 9 : 0) + (on(BAR) ? 5 : 0) + 5;
		return (on(TEXT) ? 10 : 0) + (on(BAR) ? (choice(STYLE) == 3 ? 3 : 6) : 0) + 4;
	}

	@Override public int width(Minecraft mc, boolean preview) {
		List<Bar> l = list(preview);
		if (l.isEmpty()) return 0;
		int w = Math.round(value(LENGTH));
		if (on(TEXT)) for (Bar b : l) w = Math.max(w, mc.font.width(label(b)));
		return w + 2;
	}
	@Override public int height(Minecraft mc, boolean preview) {
		List<Bar> l = list(preview);
		return l.isEmpty() ? 0 : l.size() * rowH();
	}

	// Top centre until moved, like vanilla.
	@Override public float x(int sw) {
		if (state().x >= 0) return super.x(sw);
		return (sw - width(Minecraft.getInstance(), false) * state().scale) / 2f;
	}
	@Override public float y(int sh) { return state().y >= 0 ? super.y(sh) : choice(STYLE) == 0 ? 3 : 2; }

	private Component label(Bar b) {
		return on(PERCENT) ? b.name.copy().append(Component.literal("  " + Math.round(b.p * 100) + "%")) : b.name;
	}

	private static int vanilla(BossEvent.BossBarColor c) {
		return switch (c) {
			case PINK -> 0xFFEC00B8; case BLUE -> 0xFF00B7EC; case RED -> 0xFFEC3500; case GREEN -> 0xFF1DEC00;
			case YELLOW -> 0xFFE9EC00; case PURPLE -> 0xFF7B00EC; default -> 0xFFECECEC;
		};
	}

	private void vanillaBar(GuiGraphics ctx, Bar b, int width, String part) {
		var pipe = net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED;
		// custom colour: the white bar tinted, otherwise the bar's own colour
		boolean tint = on(CUSTOM);
		String colour = tint ? "white" : b.color.name().toLowerCase(java.util.Locale.ROOT);
		int c = tint ? colorOf(BAR_COLOR) | 0xFF000000 : -1;
		ctx.blitSprite(pipe, net.minecraft.resources.Identifier.withDefaultNamespace("boss_bar/" + colour + "_" + part), 182, 5, 0, 0, 0, 0, width, 5, c);
		String notch = switch (b.style) { case NOTCHED_6 -> "6"; case NOTCHED_10 -> "10"; case NOTCHED_12 -> "12"; case NOTCHED_20 -> "20"; default -> null; };
		if (notch != null) ctx.blitSprite(pipe, net.minecraft.resources.Identifier.withDefaultNamespace("boss_bar/notched_" + notch + "_" + part), 182, 5, 0, 0, 0, 0, width, 5);
	}

	@Override
	public void draw(GuiGraphics ctx, Minecraft mc, boolean preview) {
		List<Bar> l = list(preview);
		if (l.isEmpty()) return;
		Config.ModuleState s = state();
		var tr = mc.font;
		int w = width(mc, preview), len = Math.round(value(LENGTH)), style = choice(STYLE);
		int y = 0;
		for (Bar b : l) {
			if (on(TEXT)) {
				Component t = label(b);
				// vanilla: white with a shadow, exactly like the game draws it
				if (style == 0) { ctx.drawString(tr, t, (w - tr.width(t)) / 2, y, -1); y += 9; }
				else { ctx.drawString(tr, t, (w - tr.width(t)) / 2, y + 1, s.color, s.shadow); y += 10; }
			}
			if (on(BAR)) {
				int bx = (w - len) / 2, bh = style == 3 ? 3 : style == 0 ? 5 : 6;
				int col = (on(CUSTOM) ? colorOf(BAR_COLOR) : vanilla(b.color)) | 0xFF000000;
				int track = Math.round(value(BG_ALPHA) / 100f * 255) << 24;
				int fillW = Math.round(len * Math.max(0, Math.min(1, b.p)));
				switch (style) {
					case 0 -> { // the game's own boss bar sprites (so resource packs apply too), stretched to the chosen length
						ctx.pose().pushMatrix();
						ctx.pose().translate(bx, y);
						ctx.pose().scale(len / 182f, 1f);
						vanillaBar(ctx, b, 182, "background");
						int vw = Math.round(182 * Math.max(0, Math.min(1, b.p)));
						if (vw > 0) vanillaBar(ctx, b, vw, "progress");
						ctx.pose().popMatrix();
					}
					case 1, 3 -> { ctx.fill(bx, y, bx + len, y + bh, track); ctx.fill(bx, y, bx + fillW, y + bh, col); }
					default -> { Ui.round(ctx, bx, y, bx + len, y + bh, 3, track); if (fillW > 0) Ui.round(ctx, bx, y, bx + Math.max(6, fillW), y + bh, 3, col); }
				}
				y += bh;
			}
			y += 4;
		}
	}
}
