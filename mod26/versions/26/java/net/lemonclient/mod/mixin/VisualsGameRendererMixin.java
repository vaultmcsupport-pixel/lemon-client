package net.lemonclient.mod.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.lemonclient.mod.module.Visuals;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 26.x: no hurt camera shake. Zoom moved to FovSmoothMixin, since FOV now lives in Camera. */
@Mixin(GameRenderer.class)
public abstract class VisualsGameRendererMixin {
	@Inject(method = "bobHurt", at = @At("HEAD"), cancellable = true)
	private void lemon$noHurtShake(CameraRenderState camera, PoseStack matrices, CallbackInfo ci) {
		if (Visuals.on(Visuals.NO_HURT_SHAKE)) ci.cancel();
	}
}
