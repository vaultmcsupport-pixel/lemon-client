package net.lemonclient.mod.mixin;

import net.lemonclient.mod.render.MotionBlurRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 26.3: renderLevel no longer gets a model-view matrix; the camera state's view rotation is it. */
@Mixin(LevelRenderer.class)
public class WorldRendererMixin {
	@Inject(method = "render", at = @At("HEAD"))
	private void lemon$captureMatrices(com.mojang.blaze3d.resource.GraphicsResourceAllocator allocator, boolean renderBlockOutline, CameraRenderState camera,
			com.mojang.renderpearl.api.buffers.GpuBufferSlice fog, org.joml.Vector4f fogColor, boolean a, boolean b, CallbackInfo ci) {
		MotionBlurRenderer.capture(camera.viewRotationMatrix, camera.projectionMatrix, camera.pos);
		net.lemonclient.mod.render.SkyRenderer.capture(camera.viewRotationMatrix, camera.projectionMatrix);
	}
}
