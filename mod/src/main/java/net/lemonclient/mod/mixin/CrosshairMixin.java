package net.lemonclient.mod.mixin;

import net.lemonclient.mod.module.Visuals;
import net.minecraft.client.AttackIndicatorStatus;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Custom crosshair. Third person, F3 and spectating keep vanilla's behaviour. */
@Mixin(Gui.class)
public abstract class CrosshairMixin {
	@Inject(method = "renderCrosshair", at = @At("HEAD"), cancellable = true)
	private void lemon$crosshair(GuiGraphics ctx, DeltaTracker tick, CallbackInfo ci) {
		if (!Visuals.on(Visuals.CROSSHAIR)) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.player.isSpectator() || mc.getDebugOverlay().showDebugScreen()) return;
		ci.cancel();
		if (!mc.options.getCameraType().isFirstPerson()) return;
		int cx = ctx.guiWidth() / 2, cy = ctx.guiHeight() / 2;
		Visuals.CROSSHAIR.draw(ctx, cx, cy);
		if (!net.lemonclient.mod.module.AttackIndicatorHud.active() && mc.options.attackIndicator().get() == AttackIndicatorStatus.CROSSHAIR) {
			float p = mc.player.getAttackStrengthScale(0);
			if (p < 1) {
				int y = cy + 12;
				ctx.fill(cx - 8, y, cx + 8, y + 2, 0x90000000);
				ctx.fill(cx - 8, y, cx - 8 + Math.round(16 * p), y + 2, Visuals.CROSSHAIR.color());
			}
		}
	}
}
