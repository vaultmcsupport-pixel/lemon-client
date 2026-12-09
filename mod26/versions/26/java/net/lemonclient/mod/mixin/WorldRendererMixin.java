package net.lemonclient.mod.mixin;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import net.lemonclient.mod.render.MotionBlurRenderer;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 26.x: renderLevel takes the camera's render state, which carries the projection. */
@Mixin(LevelRenderer.class)
public class WorldRendererMixin {
	@Inject(method = "renderLevel", at = @At("HEAD"))
	private void lemon$captureMatrices(GraphicsResourceAllocator allocator, DeltaTracker tickCounter, boolean renderBlockOutline, CameraRenderState camera,
			Matrix4fc modelView, GpuBufferSlice fog, Vector4f fogColor, boolean renderSky, ChunkSectionsToRender sections, CallbackInfo ci) {
		Matrix4f view = new Matrix4f(modelView);
		MotionBlurRenderer.capture(view, camera.projectionMatrix, camera.pos);
		net.lemonclient.mod.render.SkyRenderer.capture(view, camera.projectionMatrix);
	}

	// The custom skies draw their own moving clouds; vanilla's blocky ones would sit on top of them.
	@Inject(method = "addCloudsPass", at = @At("HEAD"), cancellable = true)
	private void lemon$noClouds(CallbackInfo ci) {
		if (net.lemonclient.mod.render.SkyRenderer.active()) ci.cancel();
	}
}
