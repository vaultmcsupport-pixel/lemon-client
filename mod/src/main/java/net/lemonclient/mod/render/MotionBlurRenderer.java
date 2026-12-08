package net.lemonclient.mod.render;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.systems.RenderSystem;
import net.lemonclient.mod.LemonClient;
import net.lemonclient.mod.mixin.PostEffectPassAccessor;
import net.lemonclient.mod.mixin.PostEffectProcessorAccessor;
import net.lemonclient.mod.module.MotionBlur;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.PostEffectProcessor;
import net.minecraft.client.render.DefaultFramebufferSet;
import net.minecraft.client.util.memory.ObjectAllocator;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryStack;

import java.util.Map;

/**
 * Motion blur the way PvP clients do it: every frame is blended with an image of the frames before
 * it, so anything that moves on screen leaves a short, smooth trail. The blend is scaled by the real
 * frame time, so the trail lasts the same at 60 or 300 fps and never stutters with frame pacing.
 * Runs after the world and before the hand, so the hand and HUD stay crisp.
 */
public final class MotionBlurRenderer {
	private static final Identifier EFFECT = LemonClient.id("motion_blur");
	private static final String BLOCK = "LemonBlur";
	private static final int SIZE = 16;

	private static PostEffectProcessor swappedFor;
	private static GpuBuffer buffer;
	private static boolean failed, fresh;
	private static long lastNs;

	private MotionBlurRenderer() {}

	/** Called at the start of WorldRenderer.render: one blend per world frame. */
	public static void capture(Matrix4f positionMatrix, Matrix4f projectionMatrix, Vec3d cameraPos) { fresh = true; }

	/** Called right after the world is drawn, before the hand. */
	public static void apply(MinecraftClient mc, ObjectAllocator pool) {
		if (!MotionBlur.on() || failed || shaderPackActive()) { lastNs = 0; return; }
		if (!fresh) return;
		fresh = false;
		long now = System.nanoTime();
		float dt = lastNs == 0 ? 1 : (now - lastNs) / 1e9f;
		lastNs = now;
		// How much of the old image is kept, per 60 fps frame; raised to the real frame time.
		float s = MotionBlur.INSTANCE.value(MotionBlur.STRENGTH) / 100f;
		float keep60 = 0.35f + 0.55f * s;
		float blend = dt > 0.25f ? 0 : (float) Math.pow(keep60, dt * 60); // a pause or hitch starts clean
		try {
			PostEffectProcessor effect = mc.getShaderLoader().loadPostEffect(EFFECT, DefaultFramebufferSet.MAIN_ONLY);
			if (effect == null) return;
			if (effect != swappedFor) takeBuffer(effect);
			try (MemoryStack stack = MemoryStack.stackPush()) {
				var data = Std140Builder.onStack(stack, SIZE).putFloat(blend).get();
				RenderSystem.getDevice().createCommandEncoder().writeToBuffer(buffer.slice(), data);
			}
			effect.render(mc.getFramebuffer(), pool);
		} catch (Throwable t) {
			failed = true; // never take the game down over an effect
			LemonClient.LOG.error("Motion blur turned off after an error", t);
		}
	}

	// Vanilla makes post-effect uniform buffers read-only; swap ours in once so it can change every frame.
	private static void takeBuffer(PostEffectProcessor effect) {
		var pass = ((PostEffectProcessorAccessor) effect).lemon$passes().get(0);
		Map<String, GpuBuffer> map = ((PostEffectPassAccessor) pass).lemon$uniformBuffers();
		GpuBuffer old = map.get(BLOCK);
		buffer = RenderSystem.getDevice().createBuffer(() -> "Lemon motion blur", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, SIZE);
		map.put(BLOCK, buffer);
		if (old != null) old.close();
		swappedFor = effect;
	}

	private static boolean shaderPackActive() {
		try {
			Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
			Object inst = api.getMethod("getInstance").invoke(null);
			return (boolean) api.getMethod("isShaderPackInUse").invoke(inst);
		} catch (Throwable t) {
			return false;
		}
	}
}
