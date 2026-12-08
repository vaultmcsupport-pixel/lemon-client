package net.lemonclient.mod.mixin;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import net.lemonclient.mod.render.MotionBlurRenderer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.memory.ObjectAllocator;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WorldRenderer.class)
public class WorldRendererMixin {
	@Inject(method = "render", at = @At("HEAD"))
	private void lemon$captureMatrices(ObjectAllocator allocator, RenderTickCounter tickCounter, boolean renderBlockOutline, Camera camera,
			Matrix4f positionMatrix, Matrix4f projectionMatrix, Matrix4f cullProjection, GpuBufferSlice fog, Vector4f fogColor, boolean renderSky, CallbackInfo ci) {
		MotionBlurRenderer.capture(positionMatrix, projectionMatrix, camera.getCameraPos());
		net.lemonclient.mod.render.SkyRenderer.capture(positionMatrix, projectionMatrix);
	}

	// The custom skies draw their own moving clouds; vanilla's blocky ones would sit on top of them.
	@Inject(method = "renderClouds", at = @At("HEAD"), cancellable = true)
	private void lemon$noClouds(net.minecraft.client.render.FrameGraphBuilder builder, net.minecraft.client.option.CloudRenderMode mode, net.minecraft.util.math.Vec3d cameraPos,
			long ticks, float tickProgress, int color, float cloudHeight, CallbackInfo ci) {
		if (net.lemonclient.mod.render.SkyRenderer.active()) ci.cancel();
	}
}
