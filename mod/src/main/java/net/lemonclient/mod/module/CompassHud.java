package net.lemonclient.mod.module;

import net.lemonclient.mod.Config;
import net.lemonclient.mod.ui.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

/** A compass strip like a heading tape: letters and ticks slide past a marker as you turn. */
final class CompassHud extends HudModule {
	private static final int W = 140, SPAN = 70; // degrees each side of the centre
	private static final String[] DIRS = { "N", "NE", "E", "SE", "S", "SW", "W", "NW" };

	CompassHud() { super("direction", "Compass", "A heading strip with N, E, S, W and your exact angle", "compass", Category.HUD, false, 0.45f, 0.06f); }

	@Override public int width(Minecraft mc, boolean preview) { return mc.player == null && !preview ? 0 : W; }
	@Override public int height(Minecraft mc, boolean preview) { return mc.player == null && !preview ? 0 : 30; }

	@Override
	public void draw(GuiGraphics ctx, Minecraft mc, boolean preview) {
		if (mc.player == null && !preview) return;
		Config.ModuleState s = state();
		var tr = mc.font;
		background(ctx, W, 30);
		float heading = mc.player == null ? 30 : (Mth.wrapDegrees(mc.player.getYRot()) + 180 + 360) % 360;
		int accent = Config.get.accent | 0xFF000000;
		float cx = W / 2f, px = (W / 2f - 6) / SPAN;
		for (int a = 0; a < 360; a += 15) {
			float delta = Mth.wrapDegrees(a - heading);
			if (Math.abs(delta) > SPAN) continue;
			int x = Math.round(cx + delta * px);
			float fade = 1 - Math.max(0, (Math.abs(delta) - SPAN * 0.6f) / (SPAN * 0.4f));
			if (a % 45 == 0) {
				String l = DIRS[a / 45];
				int col = Ui.alpha(a % 90 == 0 ? s.color : 0xFFB0B0B6, fade);
				ctx.drawString(tr, l, x - tr.width(l) / 2, 4, col, s.shadow);
				ctx.fill(x, 14, x + 1, 19, Ui.alpha(s.color, fade));
			} else {
				ctx.fill(x, 15, x + 1, 18, Ui.alpha(0xAAFFFFFF, fade));
			}
		}
		// centre marker and exact heading
		int c = Math.round(cx);
		ctx.fill(c - 2, 12, c + 3, 13, accent);
		ctx.fill(c - 1, 13, c + 2, 14, accent);
		ctx.fill(c, 14, c + 1, 20, accent);
		String deg = Math.round(heading) % 360 + "°";
		ctx.pose().pushMatrix();
		ctx.pose().translate(cx, 21.5f);
		ctx.pose().scale(0.75f, 0.75f);
		ctx.drawString(tr, deg, -tr.width(deg) / 2, 0, accent, s.shadow);
		ctx.pose().popMatrix();
	}
}
