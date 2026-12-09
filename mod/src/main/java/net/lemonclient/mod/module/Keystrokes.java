package net.lemonclient.mod.module;

import net.lemonclient.mod.Config;
import net.lemonclient.mod.hud.Cps;
import net.lemonclient.mod.ui.Ui;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;

import java.util.List;

/** Movement keys, mouse buttons with CPS, space, sneak and sprint. Pick which ones show. */
final class Keystrokes extends HudModule {
	static final String S = "Keys", L = "Look";
	static final Setting WASD = Module.toggle("wasd", "Movement keys", true).in(S);
	static final Setting MOUSE = Module.toggle("mouse", "Mouse buttons", true).in(S);
	static final Setting CPS = Module.toggle("cps", "Clicks per second", true).in(S);
	static final Setting SPACE = Module.toggle("space", "Space bar", true).in(S);
	static final Setting SNEAK = Module.toggle("sneak", "Sneak key", false).in(S);
	static final Setting SPRINT = Module.toggle("sprint", "Sprint key", false).in(S);
	static final Setting BOUND = Module.toggle("bound", "Show your bound keys", false).in(S);
	static final Setting ARROWS = Module.toggle("arrows", "Arrows instead of letters", false).in(S);
	static final Setting SIZE = Module.slider("size", "Key size", 16, 32, 1, 22, " px").in(L);
	static final Setting GAP = Module.slider("gap", "Gap", 0, 6, 1, 2, " px").in(L);
	static final Setting ROUND = Module.slider("round", "Corner rounding", 0, 8, 1, 3, " px").in(L);
	static final Setting FADE = Module.slider("fade", "Press fade", 0, 100, 5, 60, "%").in(L);
	static final Setting OWN_PRESS = Module.toggle("ownpress", "Own pressed colour", false).in(L);
	static final Setting PRESS = Module.color("press", "Pressed colour", 0xFFFFD83D).in(L);
	static final Setting BG_ALPHA = Module.slider("bgalpha", "Key background", 0, 100, 5, 55, "%").in(L);
	private final float[] glow = new float[9];

	Keystrokes() { super("keystrokes", "Keystrokes", "Movement keys and mouse buttons as you press them", "keyboard", Category.PVP, true, 0.006f, 0.70f); }

	@Override protected boolean defaultBackground() { return true; }
	@Override public List<Setting> settings() { return List.of(WASD, MOUSE, CPS, SPACE, SNEAK, SPRINT, BOUND, ARROWS, SIZE, GAP, ROUND, FADE, OWN_PRESS, PRESS, BG_ALPHA); }

	private int k() { return Math.round(value(SIZE)); }
	private int g() { return Math.round(value(GAP)); }
	private int mouseH() { return on(CPS) ? Math.max(18, k() - 2) : Math.max(14, k() - 6); }
	private int smallH() { return Math.max(10, k() / 2 + 1); }

	@Override public int width(MinecraftClient mc, boolean preview) {
		boolean any = on(WASD) || on(MOUSE) || on(SPACE) || on(SNEAK) || on(SPRINT);
		return any ? k() * 3 + g() * 2 : 0;
	}
	@Override public int height(MinecraftClient mc, boolean preview) {
		int h = 0, gp = g();
		if (on(WASD)) h += k() * 2 + gp;
		if (on(MOUSE)) h += (h > 0 ? gp : 0) + mouseH();
		if (on(SPACE)) h += (h > 0 ? gp : 0) + smallH();
		if (on(SNEAK) || on(SPRINT)) h += (h > 0 ? gp : 0) + smallH();
		return h;
	}

	private String name(KeyBinding kb, String letter, String arrow) {
		if (on(BOUND)) { String n = kb.getBoundKeyLocalizedText().getString(); return n.length() > 4 ? n.substring(0, 4) : n; }
		return on(ARROWS) ? arrow : letter;
	}

	@Override
	public void draw(DrawContext ctx, MinecraftClient mc, boolean preview) {
		var o = mc.options;
		int w = width(mc, preview), K = k(), G = g(), y = 0;
		if (w == 0) return;
		if (on(WASD)) {
			key(ctx, mc, 0, K + G, 0, K, K, name(o.forwardKey, "W", "▲"), o.forwardKey, null);
			key(ctx, mc, 1, 0, K + G, K, K, name(o.leftKey, "A", "◀"), o.leftKey, null);
			key(ctx, mc, 2, K + G, K + G, K, K, name(o.backKey, "S", "▼"), o.backKey, null);
			key(ctx, mc, 3, (K + G) * 2, K + G, K, K, name(o.rightKey, "D", "▶"), o.rightKey, null);
			y = K * 2 + G;
		}
		if (on(MOUSE)) {
			if (y > 0) y += G;
			int mw = (w - G) / 2, mh = mouseH();
			key(ctx, mc, 4, 0, y, mw, mh, "LMB", o.attackKey, on(CPS) ? Cps.left() + " CPS" : null);
			key(ctx, mc, 5, mw + G, y, w - mw - G, mh, "RMB", o.useKey, on(CPS) ? Cps.right() + " CPS" : null);
			y += mh;
		}
		if (on(SPACE)) {
			if (y > 0) y += G;
			key(ctx, mc, 6, 0, y, w, smallH(), "", o.jumpKey, null);
			y += smallH();
		}
		if (on(SNEAK) || on(SPRINT)) {
			if (y > 0) y += G;
			boolean both = on(SNEAK) && on(SPRINT);
			int hw = both ? (w - G) / 2 : w;
			if (on(SNEAK)) key(ctx, mc, 7, 0, y, hw, smallH(), "Sneak", o.sneakKey, null);
			if (on(SPRINT)) key(ctx, mc, 8, both ? hw + G : 0, y, both ? w - hw - G : w, smallH(), "Sprint", o.sprintKey, null);
		}
	}

	private void key(DrawContext ctx, MinecraftClient mc, int i, int x, int y, int w, int h, String label, KeyBinding kb, String sub) {
		Config.ModuleState s = state();
		float speed = 6 + (100 - value(FADE)) * 0.6f;
		glow[i] = Ui.approach(glow[i], kb.isPressed() ? 1 : 0, 1 / 60f, speed);
		int a = Math.round(value(BG_ALPHA) / 100f * 255);
		int base = s.background ? (a << 24) : 0;
		int press = on(OWN_PRESS) ? colorOf(PRESS) : Config.get.accent;
		Ui.round(ctx, x, y, x + w, y + h, Math.round(value(ROUND)), Ui.mix(base, press | 0xFF000000, glow[i]));
		int fg = Ui.mix(s.color, 0xFF111111, glow[i]);
		boolean shadow = s.shadow && glow[i] < 0.5f;
		var tr = mc.textRenderer;
		if (label.isEmpty()) {
			ctx.fill(x + w / 2 - 10, y + h / 2, x + w / 2 + 10, y + h / 2 + 1, fg);
		} else if (sub == null) {
			ctx.drawText(tr, label, x + (w - tr.getWidth(label)) / 2, y + (h - 8) / 2 + 1, fg, shadow);
		} else {
			ctx.drawText(tr, label, x + (w - tr.getWidth(label)) / 2, y + 2, fg, shadow);
			ctx.getMatrices().pushMatrix();
			ctx.getMatrices().translate(x + w / 2f, y + 12);
			ctx.getMatrices().scale(0.6f, 0.6f);
			ctx.drawText(tr, sub, -tr.getWidth(sub) / 2, 0, fg, false);
			ctx.getMatrices().popMatrix();
		}
	}
}
