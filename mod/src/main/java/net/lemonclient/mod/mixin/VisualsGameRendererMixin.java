package net.lemonclient.mod.mixin;

import net.lemonclient.mod.module.Visuals;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
public abstract class VisualsGameRendererMixin {
	@Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
	private void lemon$zoom(Camera camera, float tickDelta, boolean changingFov, CallbackInfoReturnable<Float> cir) {
		if (Visuals.ZOOM == null) return;
		float d = Visuals.ZOOM.divisor();
		if (d != 1) cir.setReturnValue(cir.getReturnValue() / d);
	}

	@Inject(method = "tiltViewWhenHurt", at = @At("HEAD"), cancellable = true)
	private void lemon$noHurtShake(MatrixStack matrices, float tickDelta, CallbackInfo ci) {
		if (Visuals.on(Visuals.NO_HURT_SHAKE)) ci.cancel();
	}
}
