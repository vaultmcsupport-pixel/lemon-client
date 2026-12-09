package net.lemonclient.mod.render;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.gl.UniformType;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.lemonclient.mod.mixin.RenderLayerInvoker;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderSetup;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;

/** Additive glow that does not write depth, so it never hides the block outline or other lines behind it. */
public final class FxLayers {
	private FxLayers() {}

	public static final RenderPipeline GLOW_PIPELINE = RenderPipeline.builder()
		.withUniform("DynamicTransforms", UniformType.UNIFORM_BUFFER)
		.withUniform("Projection", UniformType.UNIFORM_BUFFER)
		.withUniform("Fog", UniformType.UNIFORM_BUFFER)
		.withLocation(Identifier.of("lemonclient", "pipeline/fx_glow"))
		.withVertexShader("core/rendertype_lightning")
		.withFragmentShader("core/rendertype_lightning")
		.withBlend(BlendFunction.LIGHTNING)
		.withDepthWrite(false)
		.withCull(false)
		.withVertexFormat(VertexFormats.POSITION_COLOR, VertexFormat.DrawMode.QUADS)
		.build();

	public static final RenderLayer GLOW = RenderLayerInvoker.lemon$of("lemon_fx_glow", RenderSetup.builder(GLOW_PIPELINE).translucent().build());
}
