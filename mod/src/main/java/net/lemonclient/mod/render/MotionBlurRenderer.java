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
 * Per-pixel camera motion blur. Each pixel's position is rebuilt from the depth buffer, projected
 * with last frame's camera, and the image is sampled along the line between the two. That is how
 * a real shutter smears what moves across the frame, so turning and strafing blur naturally while a
 * still camera stays sharp. Runs after the world and before the hand, so the hand and HUD stay crisp.
 */
public final class MotionBlurRenderer {
	private static final Identifier EFFECT = LemonClient.id("motion_blur");
	private static final String BLOCK = "LemonBlur";
	private static final int SIZE = 160; // two mat4, vec3 + float, int; rounded to 16

	private static Matrix4f view, proj;
	private static Vec3d cam;
	private static PostEffectProcessor swappedFor;
	private static GpuBuffer buffer;
	private static boolean failed, fresh;

	// The camera of recent frames. Motion is measured over a fixed shutter time, not "since the last
	// frame": frames that saw no mouse input would otherwise come out sharp and the blur would flicker.
	private static final long SHUTTER_NS = 16_666_667L; // a 60 fps frame
	private static final int HISTORY = 128;
	private static final long[] times = new long[HISTORY];
	private static final Matrix4f[] mats = new Matrix4f[HISTORY];
	private static final Vec3d[] cams = new Vec3d[HISTORY];
	private static int head, count;

	private MotionBlurRenderer() {}

	/** Called at the start of WorldRenderer.render with the matrices this frame is drawn with. */
	public static void capture(Matrix4f positionMatrix, Matrix4f projectionMatrix, Vec3d cameraPos) {
		view = new Matrix4f(positionMatrix);
		proj = new Matrix4f(projectionMatrix);
		cam = cameraPos;
		fresh = true;
	}

	/** Called right after the world is drawn, before the hand. */
	public static void apply(MinecraftClient mc, ObjectAllocator pool) {
		if (!MotionBlur.on() || failed || view == null || shaderPackActive()) { count = 0; return; }
		if (!fresh) return; // once per world render
		fresh = false;
		long now = System.nanoTime();
		Matrix4f viewProj = new Matrix4f(proj).mul(view);

		// the newest frame at least one shutter old, or the oldest we have
		int found = -1;
		for (int k = 0; k < count; k++) {
			int i = Math.floorMod(head - 1 - k, HISTORY);
			found = i;
			if (now - times[i] >= SHUTTER_NS) break;
		}
		head = (head + 1) % HISTORY;
		int slot = Math.floorMod(head - 1, HISTORY);
		times[slot] = now; mats[slot] = viewProj; cams[slot] = cam;
		count = Math.min(HISTORY, count + 1);
		if (found < 0) return;
		long span = now - times[found];
		if (span <= 0 || span > 250_000_000L) return; // a pause or a hitch: nothing to smear
		Matrix4f prev = mats[found];
		Vec3d d = cam.subtract(cams[found]);
		if (d.lengthSquared() > 64) return; // teleport or respawn
		float scale = (float) SHUTTER_NS / span; // a 60 fps shutter even when the history is older

		try {
			PostEffectProcessor effect = mc.getShaderLoader().loadPostEffect(EFFECT, DefaultFramebufferSet.MAIN_ONLY);
			if (effect == null) return;
			if (effect != swappedFor) takeBuffer(effect);
			var mb = MotionBlur.INSTANCE;
			try (MemoryStack stack = MemoryStack.stackPush()) {
				var data = Std140Builder.onStack(stack, SIZE)
					.putMat4f(new Matrix4f(viewProj).invert())
					.putMat4f(prev)
					.putVec3((float) d.x, (float) d.y, (float) d.z)
					.putFloat(mb.value(MotionBlur.STRENGTH) / 100f * scale)
					.putInt(Math.round(mb.value(MotionBlur.QUALITY)))
					.get();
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

	// A shader pack draws the world into its own buffers; blurring vanilla's would do nothing useful.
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
