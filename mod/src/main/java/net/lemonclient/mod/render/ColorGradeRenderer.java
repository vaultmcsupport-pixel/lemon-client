package net.lemonclient.mod.render;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.blaze3d.systems.RenderSystem;
import net.lemonclient.mod.LemonClient;
import net.lemonclient.mod.mixin.PostEffectPassAccessor;
import net.lemonclient.mod.mixin.PostEffectProcessorAccessor;
import net.lemonclient.mod.module.Tweaks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.Identifier;
import org.lwjgl.system.MemoryStack;

import java.util.Map;

/** Colour saturation, contrast and brightness over the world, after it is drawn and before the hand. */
public final class ColorGradeRenderer {
	private static final Identifier EFFECT = LemonClient.id("color_grade");
	private static final String BLOCK = "LemonGrade";
	private static final int SIZE = 16;
	private static PostChain swappedFor;
	private static GpuBuffer buffer;
	private static boolean failed;

	private ColorGradeRenderer() {}

	public static void apply(Minecraft mc, GraphicsResourceAllocator pool) {
		var g = Tweaks.COLOR;
		if (!Tweaks.on(g) || failed) return;
		float sat = g.value(Tweaks.ColorGrade.SATURATION) / 100f, con = g.value(Tweaks.ColorGrade.CONTRAST) / 100f, bri = g.value(Tweaks.ColorGrade.BRIGHTNESS) / 100f;
		if (sat == 1 && con == 1 && bri == 1) return;
		try {
			PostChain effect = mc.getShaderManager().getPostChain(EFFECT, LevelTargetBundle.MAIN_TARGETS);
			if (effect == null) return;
			if (effect != swappedFor) {
				var pass = ((PostEffectProcessorAccessor) effect).lemon$passes().get(0);
				Map<String, GpuBuffer> map = ((PostEffectPassAccessor) pass).lemon$uniformBuffers();
				GpuBuffer old = map.get(BLOCK);
				buffer = RenderSystem.getDevice().createBuffer(() -> "Lemon colour grade", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, SIZE);
				map.put(BLOCK, buffer);
				if (old != null) old.close();
				swappedFor = effect;
			}
			try (MemoryStack stack = MemoryStack.stackPush()) {
				var data = Std140Builder.onStack(stack, SIZE).putFloat(sat).putFloat(con).putFloat(bri).putFloat(g.on(Tweaks.ColorGrade.VIBRANCE) ? 1 : 0).get();
				RenderSystem.getDevice().createCommandEncoder().writeToBuffer(buffer.slice(), data);
			}
			effect.process(mc.getMainRenderTarget(), pool);
		} catch (Throwable t) {
			failed = true;
			LemonClient.LOG.error("Colour saturation turned off after an error", t);
		}
	}
}
