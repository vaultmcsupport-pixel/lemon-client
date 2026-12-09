package net.lemonclient.mod.ui;

import net.minecraft.client.gui.GuiGraphics;

/** Drawing helpers: rounded rectangles from fills, colour maths and easing. */
public final class Ui {
	/** Filled rectangle with rounded corners, x2/y2 exclusive. */
	public static void round(GuiGraphics c, int x1, int y1, int x2, int y2, int r, int color) {
		if ((color >>> 24) == 0) return;
		r = Math.max(0, Math.min(r, Math.min((x2 - x1) / 2, (y2 - y1) / 2)));
		if (r == 0) { c.fill(x1, y1, x2, y2, color); return; }
		c.fill(x1, y1 + r, x2, y2 - r, color);
		for (int i = 0; i < r; i++) {
			double dy = r - i - 0.5;
			int inset = (int) Math.round(r - Math.sqrt(r * r - dy * dy));
			c.fill(x1 + inset, y1 + i, x2 - inset, y1 + i + 1, color);
			c.fill(x1 + inset, y2 - i - 1, x2 - inset, y2 - i, color);
		}
	}

	/** One pixel outline with rounded corners. */
	public static void outline(GuiGraphics c, int x1, int y1, int x2, int y2, int r, int color) {
		r = Math.max(0, Math.min(r, Math.min((x2 - x1) / 2, (y2 - y1) / 2)));
		c.fill(x1 + r, y1, x2 - r, y1 + 1, color);
		c.fill(x1 + r, y2 - 1, x2 - r, y2, color);
		c.fill(x1, y1 + r, x1 + 1, y2 - r, color);
		c.fill(x2 - 1, y1 + r, x2, y2 - r, color);
		for (int i = 0; i < r; i++) {
			double dy = r - i - 0.5;
			int inset = (int) Math.round(r - Math.sqrt(r * r - dy * dy));
			int next = i + 1 < r ? (int) Math.round(r - Math.sqrt(r * r - (r - i - 1.5) * (r - i - 1.5))) : 0;
			int len = Math.max(1, inset - next);
			c.fill(x1 + next, y1 + i, x1 + next + len, y1 + i + 1, color);
			c.fill(x2 - next - len, y1 + i, x2 - next, y1 + i + 1, color);
			c.fill(x1 + next, y2 - i - 1, x1 + next + len, y2 - i, color);
			c.fill(x2 - next - len, y2 - i - 1, x2 - next, y2 - i, color);
		}
	}

	public static int alpha(int color, float a) {
		int base = color >>> 24;
		return ((int) (base * Math.max(0, Math.min(1, a))) << 24) | (color & 0xFFFFFF);
	}

	public static int mix(int a, int b, float t) {
		t = Math.max(0, Math.min(1, t));
		int r = 0;
		for (int s = 0; s <= 24; s += 8) {
			int ca = (a >>> s) & 0xFF, cb = (b >>> s) & 0xFF;
			r |= ((int) (ca + (cb - ca) * t) & 0xFF) << s;
		}
		return r;
	}

	/** Moves value toward target at a frame-rate independent speed. */
	public static float approach(float value, float target, float delta, float speed) {
		float k = 1f - (float) Math.exp(-speed * delta);
		return value + (target - value) * k;
	}

	public static float easeOut(float t) { t = Math.max(0, Math.min(1, t)); return 1 - (1 - t) * (1 - t) * (1 - t); }

	public static boolean inside(double mx, double my, int x1, int y1, int x2, int y2) {
		return mx >= x1 && mx < x2 && my >= y1 && my < y2;
	}
}
