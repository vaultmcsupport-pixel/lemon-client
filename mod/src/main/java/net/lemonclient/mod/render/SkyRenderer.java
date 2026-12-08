package net.lemonclient.mod.render;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.systems.RenderSystem;
import net.lemonclient.mod.LemonClient;
import net.lemonclient.mod.mixin.PostEffectPassAccessor;
import net.lemonclient.mod.mixin.PostEffectProcessorAccessor;
import net.lemonclient.mod.module.Visuals;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.PostEffectProcessor;
import net.minecraft.client.render.DefaultFramebufferSet;
import net.minecraft.client.util.memory.ObjectAllocator;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.World;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryStack;

import java.util.Map;
import java.util.Random;

/**
 * Lemon's animated skies. A full-screen shader is drawn where vanilla draws its sky, so the world,
 * clouds and weather still draw over it. Storm skies throw lightning, with thunder a moment later.
 */
public final class SkyRenderer {
	private static final Identifier EFFECT = LemonClient.id("sky");
	private static final String BLOCK = "LemonSky";
	private static final int SIZE = 96; // mat4 + 2 vec4

	/** Colour at the horizon for each style, so distant fog blends into the sky. */
	private static final float[][] HORIZON = {
		{ 0.24f, 0.10f, 0.36f }, { 0.32f, 0.07f, 0.05f }, { 0.27f, 0.30f, 0.35f }, { 0.82f, 0.88f, 0.93f },
		{ 0.96f, 0.58f, 0.38f }, { 0.05f, 0.08f, 0.12f }, { 0.02f, 0.02f, 0.035f }, { 0.02f, 0.025f, 0.05f },
	};
	private static final float[][] FLASH_TINT = { { 0.78f, 0.55f, 1f }, { 1f, 0.55f, 0.4f }, { 0.75f, 0.82f, 1f } };

	private static Matrix4f view, proj;
	private static PostEffectProcessor swappedFor;
	private static GpuBuffer buffer;
	private static boolean failed;

	// lightning
	private static final Random RNG = new Random();
	private static long nextStrike, strikeAt = -100_000, thunderAt;
	private static float boltAz, boltSeed, boltTop = 0.45f, thunderVol, facingAz;
	private static long menuDrawnAt;

	private SkyRenderer() {}

	public static void capture(Matrix4f positionMatrix, Matrix4f projectionMatrix) {
		view = new Matrix4f(positionMatrix);
		proj = new Matrix4f(projectionMatrix);
	}

	/** Whether the custom sky replaces the vanilla one this frame. */
	public static boolean active() {
		MinecraftClient mc = MinecraftClient.getInstance();
		return !failed && Visuals.on(Visuals.SKY) && mc.world != null && mc.world.getRegistryKey() == World.OVERWORLD && !shaderPackActive();
	}

	public static int style() { return Math.round(Visuals.SKY.value(Visuals.CustomSky.STYLE)); }
	private static boolean stormy(int s) { return s <= 2; }

	/** Called from the sky pass in place of the vanilla top sky. */
	public static void drawWorld() {
		if (view == null) return;
		look(view);
		draw(new Matrix4f(proj).mul(view), style());
	}

	/** The title screen: a camera that turns slowly and looks a little up. */
	public static boolean drawMenu() {
		if (failed || shaderPackActive()) return false;
		MinecraftClient mc = MinecraftClient.getInstance();
		var win = mc.getWindow();
		float t = (Util.getMeasuringTimeMs() % 3_600_000L) / 1000f;
		float aspect = (float) win.getFramebufferWidth() / Math.max(1, win.getFramebufferHeight());
		Matrix4f p = new Matrix4f().perspective((float) Math.toRadians(75), aspect, 0.05f, 100f);
		Matrix4f v = new Matrix4f().rotateX((float) Math.toRadians(-14)).rotateY((float) Math.toRadians(t * 1.6f));
		if (style() == 6) v = new Matrix4f().rotateX((float) Math.toRadians(-16)).rotateY((float) Math.toRadians(-10 + 6 * Math.sin(t * 0.05)));
		look(v);
		menuDrawnAt = Util.getMeasuringTimeMs();
		return draw(p.mul(v), style());
	}

	// Which way the camera faces, as a sky azimuth (the shader's atan(z, x)), so strikes can land in view.
	private static void look(Matrix4f v) {
		var f = new Matrix4f(v).invert().transformDirection(new org.joml.Vector3f(0, 0, -1));
		facingAz = (float) Math.atan2(f.z, f.x);
	}

	private static boolean draw(Matrix4f viewProj, int style) {
		MinecraftClient mc = MinecraftClient.getInstance();
		try {
			PostEffectProcessor effect = mc.getShaderLoader().loadPostEffect(EFFECT, DefaultFramebufferSet.MAIN_ONLY);
			if (effect == null) return false;
			if (effect != swappedFor) takeBuffer(effect);
			long now = Util.getMeasuringTimeMs();
			float time = (now % 3_600_000L) / 1000f;
			float life = stormy(style) ? Math.max(0, 1 - (now - strikeAt) / 650f) : 0;
			float flash = life <= 0 ? 0 : life * (0.55f + 0.45f * (float) Math.abs(Math.sin((now - strikeAt) / 38.0)));
			float wind = Visuals.SKY.value(Visuals.CustomSky.SPEED) / 100f;
			try (MemoryStack stack = MemoryStack.stackPush()) {
				var data = Std140Builder.onStack(stack, SIZE)
					.putMat4f(new Matrix4f(viewProj).invert())
					.putVec4(time, style, flash, wind)
					.putVec4(boltAz, boltSeed, life, boltTop)
					.get();
				RenderSystem.getDevice().createCommandEncoder().writeToBuffer(buffer.slice(), data);
			}
			effect.render(mc.getFramebuffer(), ObjectAllocator.TRIVIAL); // one pass, no extra targets
			return true;
		} catch (Throwable t) {
			failed = true; // never take the game down over the sky
			LemonClient.LOG.error("Custom sky turned off after an error", t);
			return false;
		}
	}

	/** Each client tick: schedule lightning and its thunder on storm skies. */
	public static void tick(MinecraftClient mc) {
		boolean menu = Util.getMeasuringTimeMs() - menuDrawnAt < 500; // the title screen sky storms too
		if (!(active() || menu) || !stormy(style())) return;
		long now = Util.getMeasuringTimeMs();
		float freq = Visuals.SKY.value(Visuals.CustomSky.LIGHTNING) / 100f;
		if (freq <= 0) return;
		if (nextStrike == 0) nextStrike = now + 2000;
		if (now >= nextStrike) {
			strikeAt = now;
			// half the strikes land where you are looking, so you actually see them
			float facing = facingAz;
			boltAz = menu ? facing + (RNG.nextBoolean() ? 1 : -1) * (0.35f + RNG.nextFloat() * 0.45f) // beside the menu, not behind it
				: RNG.nextBoolean() ? facing + (RNG.nextFloat() - 0.5f) * 1.6f : (RNG.nextFloat() * 2 - 1) * (float) Math.PI;
			boltSeed = RNG.nextFloat() * 100;
			boltTop = 0.32f + RNG.nextFloat() * 0.25f;
			float distance = RNG.nextFloat();
			thunderAt = now + 250 + Math.round(distance * 2600);
			thunderVol = 1.6f - distance * 0.9f;
			float gap = 14_000 - 11_000 * freq; // 3 to 14 seconds apart
			nextStrike = now + Math.round(gap * (0.5f + RNG.nextFloat()));
		}
		if (thunderAt != 0 && now >= thunderAt) {
			thunderAt = 0;
			if (Visuals.SKY.value(Visuals.CustomSky.THUNDER) < 0.5f) return;
			if (mc.world == null) {
				mc.getSoundManager().play(net.minecraft.client.sound.PositionedSoundInstance.ui(SoundEvents.ENTITY_LIGHTNING_BOLT_THUNDER, 0.8f + RNG.nextFloat() * 0.2f, 0.25f * thunderVol));
			} else if (mc.player != null) {
				var c = mc.gameRenderer.getCamera().getCameraPos();
				double dx = Math.cos(boltAz) * 24, dz = Math.sin(boltAz) * 24;
				mc.world.playSoundClient(c.x + dx, c.y + 8, c.z + dz, SoundEvents.ENTITY_LIGHTNING_BOLT_THUNDER, SoundCategory.WEATHER, thunderVol, 0.75f + RNG.nextFloat() * 0.25f, false);
			}
		}
	}

	/** Fog takes the sky's horizon colour so the edge of the world melts into it. */
	public static Vector4f fog(Vector4f vanilla) {
		int s = style();
		if (s < 0 || s >= HORIZON.length) return vanilla;
		float[] h = HORIZON[s];
		float r = h[0], g = h[1], b = h[2];
		if (stormy(s)) {
			long now = Util.getMeasuringTimeMs();
			float life = Math.max(0, 1 - (now - strikeAt) / 650f) * 0.25f;
			r += FLASH_TINT[s][0] * life; g += FLASH_TINT[s][1] * life; b += FLASH_TINT[s][2] * life;
		}
		return new Vector4f(r, g, b, vanilla.w);
	}

	// Vanilla makes post-effect uniform buffers read-only; swap ours in once so it can change every frame.
	private static void takeBuffer(PostEffectProcessor effect) {
		var pass = ((PostEffectProcessorAccessor) effect).lemon$passes().get(0);
		Map<String, GpuBuffer> map = ((PostEffectPassAccessor) pass).lemon$uniformBuffers();
		GpuBuffer old = map.get(BLOCK);
		buffer = RenderSystem.getDevice().createBuffer(() -> "Lemon sky", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, SIZE);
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
