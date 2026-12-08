package net.lemonclient.mod.module;

import net.lemonclient.mod.Config;
import net.lemonclient.mod.hud.Cps;
import net.lemonclient.mod.ui.Ui;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;

/** W A S D, mouse buttons with CPS, and space. Keys fill with the accent colour while held. */
final class Keystrokes extends HudModule {
	private static final int K = 22, G = 2;
	private final float[] glow = new float[7];

	Keystrokes() { super("keystrokes", "Keystrokes", "Movement keys and mouse buttons as you press them", "keyboard", Category.PVP, true, 0.006f, 0.70f); }

	@Override protected boolean defaultBackground() { return true; }

	@Override public int width(MinecraftClient mc, boolean preview) { return K * 3 + G * 2; }
	@Override public int height(MinecraftClient mc, boolean preview) { return K * 2 + G + 20 + G + 12; }

	@Override
	public void draw(DrawContext ctx, MinecraftClient mc, boolean preview) {
		var o = mc.options;
		int w = width(mc, preview);
		key(ctx, mc, 0, K + G, 0, K, K, "W", o.forwardKey, null);
		key(ctx, mc, 1, 0, K + G, K, K, "A", o.leftKey, null);
		key(ctx, mc, 2, K + G, K + G, K, K, "S", o.backKey, null);
		key(ctx, mc, 3, (K + G) * 2, K + G, K, K, "D", o.rightKey, null);
		int mw = (w - G) / 2, my = (K + G) * 2;
		key(ctx, mc, 4, 0, my, mw, 20, "LMB", o.attackKey, Cps.left() + " CPS");
		key(ctx, mc, 5, mw + G, my, mw, 20, "RMB", o.useKey, Cps.right() + " CPS");
		key(ctx, mc, 6, 0, my + 20 + G, w, 12, "", o.jumpKey, null);
	}

	private void key(DrawContext ctx, MinecraftClient mc, int i, int x, int y, int w, int h, String label, KeyBinding kb, String sub) {
		Config.ModuleState s = state();
		glow[i] = Ui.approach(glow[i], kb.isPressed() ? 1 : 0, 1 / 60f, 22f);
		int base = s.background ? 0x88000000 : 0x00000000;
		Ui.round(ctx, x, y, x + w, y + h, 3, Ui.mix(base, Config.get.accent, glow[i]));
		int fg = Ui.mix(s.color, 0xFF111111, glow[i]);
		boolean shadow = s.shadow && glow[i] < 0.5f;
		var tr = mc.textRenderer;
		if (label.isEmpty()) {
			ctx.fill(x + w / 2 - 10, y + h / 2, x + w / 2 + 10, y + h / 2 + 1, fg);
		} else if (sub == null) {
			ctx.drawText(tr, label, x + (w - tr.getWidth(label)) / 2, y + (h - 8) / 2, fg, shadow);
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
