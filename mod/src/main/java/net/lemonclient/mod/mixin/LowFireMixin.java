package net.lemonclient.mod.mixin;

import net.lemonclient.mod.module.Visuals;
import net.minecraft.client.gui.hud.InGameOverlayRenderer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(InGameOverlayRenderer.class)
public abstract class LowFireMixin {
	// One pixel fire: the big overlay is skipped and the HUD draws a single row of the flame instead.
	@Inject(method = "renderFireOverlay", at = @At("HEAD"), cancellable = true)
	private static void lemon$onePixel(MatrixStack matrices, VertexConsumerProvider vcp, Sprite sprite, CallbackInfo ci) {
		if (Visuals.on(Visuals.LOW_FIRE) && Visuals.LOW_FIRE.on(Visuals.LowFire.ONE_PIXEL)) {
			Visuals.LowFire.burning(sprite);
			ci.cancel();
		}
	}

	// right after vanilla pushes its own matrix, so the move is popped with it
	@Inject(method = "renderFireOverlay", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/util/math/MatrixStack;push()V", shift = At.Shift.AFTER))
	private static void lemon$lowFire(MatrixStack matrices, VertexConsumerProvider vcp, Sprite sprite, CallbackInfo ci) {
		if (Visuals.on(Visuals.LOW_FIRE)) matrices.translate(0, -Visuals.LOW_FIRE.offset(), 0);
	}
}
