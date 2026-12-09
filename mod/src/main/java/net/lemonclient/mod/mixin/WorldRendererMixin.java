package net.lemonclient.mod.mixin;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import net.lemonclient.mod.render.MotionBlurRenderer;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.LevelRenderer;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public class WorldRendererMixin {
	@Inject(method = "renderLevel", at = @At("HEAD"))
	private void lemon$captureMatrices(GraphicsResourceAllocator allocator, DeltaTracker tickCounter, boolean renderBlockOutline, Camera camera,
			Matrix4f positionMatrix, Matrix4f projectionMatrix, Matrix4f cullProjection, GpuBufferSlice fog, Vector4f fogColor, boolean renderSky, CallbackInfo ci) {
		MotionBlurRenderer.capture(positionMatrix, projectionMatrix, camera.position());
		net.lemonclient.mod.render.SkyRenderer.capture(positionMatrix, projectionMatrix);
	}

	// The custom skies draw their own moving clouds; vanilla's blocky ones would sit on top of them.
	@Inject(method = "addCloudsPass", at = @At("HEAD"), cancellable = true)
	private void lemon$noClouds(com.mojang.blaze3d.framegraph.FrameGraphBuilder builder, net.minecraft.client.CloudStatus mode, net.minecraft.world.phys.Vec3 cameraPos,
			long ticks, float tickProgress, int color, float cloudHeight, CallbackInfo ci) {
		if (net.lemonclient.mod.render.SkyRenderer.active()) ci.cancel();
	}
}
