package net.lemonclient.mod.module;

import net.lemonclient.mod.Config;
import net.lemonclient.mod.ui.Ui;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;

/** Name and health of whatever you are looking at. */
final class TargetHud extends HudModule {
	private static final int W = 120, H = 28;
	private float shownHealth = -1;

	TargetHud() { super("target", "Target info", "Name and health of the player or mob you look at", "crosshair", Category.PVP, false, 0.55f, 0.55f); }

	@Override protected boolean defaultBackground() { return true; }

	@Override public int width(MinecraftClient mc, boolean preview) { return W; }
	@Override public int height(MinecraftClient mc, boolean preview) { return H; }

	@Override
	public void draw(DrawContext ctx, MinecraftClient mc, boolean preview) {
		Entity e = mc.targetedEntity;
		String name; float hp, max;
		if (e instanceof LivingEntity le) { name = le.getName().getString(); hp = le.getHealth(); max = le.getMaxHealth(); }
		else if (preview) { name = "Steve"; hp = 14; max = 20; }
		else { shownHealth = -1; return; }
		shownHealth = shownHealth < 0 ? hp : Ui.approach(shownHealth, hp, 1 / 60f, 10f);
		Config.ModuleState s = state();
		if (s.background) Ui.round(ctx, 0, 0, W, H, 4, 0x99000000);
		var tr = mc.textRenderer;
		ctx.drawText(tr, tr.trimToWidth(name, W - 50), 5, 4, s.color, s.shadow);
		String hpText = String.format("%.1f", hp / 2f) + " ❤";
		ctx.drawText(tr, hpText, W - 5 - tr.getWidth(hpText), 4, 0xFFFF5A52, s.shadow);
		float f = max <= 0 ? 0 : Math.max(0, Math.min(1, shownHealth / max));
		Ui.round(ctx, 5, H - 9, W - 5, H - 5, 2, 0x55FFFFFF);
		int col = f > 0.5f ? 0xFF4CC38A : f > 0.25f ? 0xFFFFC14D : 0xFFFF5A52;
		Ui.round(ctx, 5, H - 9, 5 + Math.round((W - 10) * f), H - 5, 2, col);
	}
}
