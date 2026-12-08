package net.lemonclient.mod.mixin;

import net.lemonclient.mod.render.SkyRenderer;
import net.minecraft.block.enums.CameraSubmersionType;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.fog.FogRenderer;
import net.minecraft.client.world.ClientWorld;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Distant fog takes the custom sky's horizon colour, so the world fades into the sky instead of a blue haze. */
@Mixin(FogRenderer.class)
public class FogColorMixin {
	@Inject(method = "getFogColor", at = @At("RETURN"), cancellable = true)
	private void lemon$skyFog(Camera camera, float tickProgress, ClientWorld world, int viewDistance, float skyDarkness, CallbackInfoReturnable<Vector4f> cir) {
		if (!SkyRenderer.active() || camera.getSubmersionType() != CameraSubmersionType.NONE) return;
		cir.setReturnValue(SkyRenderer.fog(cir.getReturnValue()));
	}
}
