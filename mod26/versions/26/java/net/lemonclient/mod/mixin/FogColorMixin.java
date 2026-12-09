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
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 26.x: computeFogColor writes into a vector instead of returning one. */
@Mixin(FogRenderer.class)
public class FogColorMixin {
	@Inject(method = "computeFogColor", at = @At("RETURN"))
	private void lemon$skyFog(Camera camera, float tickProgress, ClientLevel world, int viewDistance, float skyDarkness, Vector4f dest, CallbackInfo ci) {
		if (!SkyRenderer.active() || camera.getFluidInCamera() != FogType.NONE) return;
		dest.set(SkyRenderer.fog(new Vector4f(dest)));
	}
}
