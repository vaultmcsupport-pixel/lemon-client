package net.lemonclient.mod.mixin;

import net.lemonclient.mod.module.Visuals;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.option.AttackIndicator;
import net.minecraft.client.render.RenderTickCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Custom crosshair. Third person, F3 and spectating keep vanilla's behaviour. */
@Mixin(InGameHud.class)
public abstract class CrosshairMixin {
	@Inject(method = "renderCrosshair", at = @At("HEAD"), cancellable = true)
	private void lemon$crosshair(DrawContext ctx, RenderTickCounter tick, CallbackInfo ci) {
		if (!Visuals.on(Visuals.CROSSHAIR)) return;
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player == null || mc.player.isSpectator() || mc.getDebugHud().shouldShowDebugHud()) return;
		ci.cancel();
		if (!mc.options.getPerspective().isFirstPerson()) return;
		int cx = ctx.getScaledWindowWidth() / 2, cy = ctx.getScaledWindowHeight() / 2;
		Visuals.CROSSHAIR.draw(ctx, cx, cy);
		if (!net.lemonclient.mod.module.AttackIndicatorHud.active() && mc.options.getAttackIndicator().getValue() == AttackIndicator.CROSSHAIR) {
			float p = mc.player.getAttackCooldownProgress(0);
			if (p < 1) {
				int y = cy + 12;
				ctx.fill(cx - 8, y, cx + 8, y + 2, 0x90000000);
				ctx.fill(cx - 8, y, cx - 8 + Math.round(16 * p), y + 2, Visuals.CROSSHAIR.color());
			}
		}
	}
}
