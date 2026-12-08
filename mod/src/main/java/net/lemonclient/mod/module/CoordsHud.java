package net.lemonclient.mod.module;

import net.lemonclient.mod.Config;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.math.MathHelper;

/** X, Y and Z on their own lines with the facing direction and axis beside them. */
final class CoordsHud extends HudModule {
	CoordsHud() { super("coords", "Coordinates", "Your position with the way you are facing", "map-pin", Category.HUD, false, 0.006f, 0.09f); }

	private int[] pos(MinecraftClient mc, boolean preview) {
		if (mc.player != null) return new int[] { mc.player.getBlockX(), mc.player.getBlockY(), mc.player.getBlockZ() };
		return preview ? new int[] { 120, 64, -38 } : null;
	}

	@Override public int width(MinecraftClient mc, boolean preview) {
		int[] p = pos(mc, preview);
		if (p == null) return 0;
		var tr = mc.textRenderer;
		int w = 0;
		for (int v : p) w = Math.max(w, tr.getWidth(String.valueOf(v)));
		return pad() * 2 + 10 + w + 12 + tr.getWidth("NW") + 4;
	}
	@Override public int height(MinecraftClient mc, boolean preview) { return pos(mc, preview) == null ? 0 : pad() * 2 + 30; }

	@Override
	public void draw(DrawContext ctx, MinecraftClient mc, boolean preview) {
		int[] p = pos(mc, preview);
		if (p == null) return;
		Config.ModuleState s = state();
		var tr = mc.textRenderer;
		int w = width(mc, preview), h = height(mc, preview);
		background(ctx, w, h);
		int accent = Config.get.accent | 0xFF000000;
		String[] names = { "X", "Y", "Z" };
		for (int i = 0; i < 3; i++) {
			int y = pad() + 1 + i * 10;
			ctx.drawText(tr, names[i], pad(), y, accent, s.shadow);
			ctx.drawText(tr, String.valueOf(p[i]), pad() + 10, y, s.color, s.shadow);
		}
		float heading = mc.player == null ? 45 : (MathHelper.wrapDegrees(mc.player.getYaw()) + 180 + 360) % 360;
		String[] dirs = { "N", "NE", "E", "SE", "S", "SW", "W", "NW" };
		String[] axis = { "-Z", "", "+X", "", "+Z", "", "-X", "" };
		int d = Math.round(heading / 45f) % 8;
		int rx = w - pad() - tr.getWidth("NW");
		ctx.drawText(tr, dirs[d], rx + (tr.getWidth("NW") - tr.getWidth(dirs[d])) / 2, pad() + 1, s.color, s.shadow);
		String ax = axis[d].isEmpty() ? (d == 1 ? "-Z+X" : d == 3 ? "+X+Z" : d == 5 ? "+Z-X" : "-X-Z") : axis[d];
		ctx.getMatrices().pushMatrix();
		ctx.getMatrices().translate(rx + tr.getWidth("NW") / 2f, pad() + 13);
		ctx.getMatrices().scale(0.75f, 0.75f);
		ctx.drawText(tr, ax, -tr.getWidth(ax) / 2, 0, 0xFF9A9AA0, s.shadow);
		ctx.getMatrices().popMatrix();
	}
}
