package net.lemonclient.mod.module;

import net.lemonclient.mod.Config;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

/** Used and total RAM with a thin bar that turns amber then red as it fills. */
final class MemoryHud extends HudModule {
	MemoryHud() { super("memory", "Memory", "How much RAM the game is using", "cpu", Category.HUD, false, 0.92f, 0.09f); }

	private String txt() {
		Runtime r = Runtime.getRuntime();
		return ((r.totalMemory() - r.freeMemory()) >> 20) + " / " + (r.maxMemory() >> 20) + " MB";
	}

	@Override public int width(MinecraftClient mc, boolean preview) { return pad() * 2 + Math.max(60, mc.textRenderer.getWidth(txt())); }
	@Override public int height(MinecraftClient mc, boolean preview) { return 20; }

	@Override
	public void draw(DrawContext ctx, MinecraftClient mc, boolean preview) {
		Config.ModuleState s = state();
		int w = width(mc, preview);
		background(ctx, w, 20);
		Runtime r = Runtime.getRuntime();
		float f = (r.totalMemory() - r.freeMemory()) / (float) r.maxMemory();
		ctx.drawText(mc.textRenderer, txt(), pad(), 4, s.color, s.shadow);
		int bw = w - pad() * 2, x = pad(), y = 14;
		ctx.fill(x, y, x + bw, y + 2, 0x55FFFFFF);
		int col = f < 0.6f ? (Config.get.accent | 0xFF000000) : f < 0.85f ? 0xFFFFC14D : 0xFFFF5A52;
		ctx.fill(x, y, x + Math.round(bw * Math.min(1, f)), y + 2, col);
	}
}
