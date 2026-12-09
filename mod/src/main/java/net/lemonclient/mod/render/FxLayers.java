package net.lemonclient.mod.render;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.lemonclient.mod.mixin.RenderLayerInvoker;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

/** Additive glow that does not write depth, so it never hides the block outline or other lines behind it. */
public final class FxLayers {
	private FxLayers() {}

	public static final RenderPipeline GLOW_PIPELINE = RenderPipeline.builder()
		.withUniform("DynamicTransforms", UniformType.UNIFORM_BUFFER)
		.withUniform("Projection", UniformType.UNIFORM_BUFFER)
		.withUniform("Fog", UniformType.UNIFORM_BUFFER)
		.withLocation(Identifier.fromNamespaceAndPath("lemonclient", "pipeline/fx_glow"))
		.withVertexShader("core/rendertype_lightning")
		.withFragmentShader("core/rendertype_lightning")
		.withBlend(BlendFunction.LIGHTNING)
		.withDepthWrite(false)
		.withCull(false)
		.withVertexFormat(DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS)
		.build();

	public static final RenderType GLOW = RenderLayerInvoker.lemon$of("lemon_fx_glow", RenderSetup.builder(GLOW_PIPELINE).sortOnUpload().createRenderSetup());
}
