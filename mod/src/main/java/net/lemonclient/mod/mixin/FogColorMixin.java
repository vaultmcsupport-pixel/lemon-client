package net.lemonclient.mod.mixin;

import net.lemonclient.mod.render.SkyRenderer;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.world.level.material.FogType;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Distant fog takes the custom sky's horizon colour, so the world fades into the sky instead of a blue haze. */
@Mixin(FogRenderer.class)
public class FogColorMixin {
	@Inject(method = "computeFogColor", at = @At("RETURN"), cancellable = true)
	private void lemon$skyFog(Camera camera, float tickProgress, ClientLevel world, int viewDistance, float skyDarkness, CallbackInfoReturnable<Vector4f> cir) {
		if (!SkyRenderer.active() || camera.getFluidInCamera() != FogType.NONE) return;
		cir.setReturnValue(SkyRenderer.fog(cir.getReturnValue()));
	}
}
