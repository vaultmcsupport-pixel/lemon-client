package net.lemonclient.mod.render;

import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import net.lemonclient.mod.mixin.RenderLayerInvoker;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

/** 26.2: additive glow that does not write depth. Pipelines declare bind groups instead of uniforms now. */
public final class FxLayers {
	private FxLayers() {}

	public static final RenderPipeline GLOW_PIPELINE = RenderPipeline.builder()
		.withBindGroupLayout(BindGroupLayouts.GLOBALS)
		.withBindGroupLayout(BindGroupLayouts.MATRICES_PROJECTION)
		.withBindGroupLayout(BindGroupLayouts.FOG)
		.withLocation(Identifier.fromNamespaceAndPath("lemonclient", "pipeline/fx_glow"))
		.withVertexShader("core/rendertype_lightning")
		.withFragmentShader("core/rendertype_lightning")
		.withColorTargetState(new ColorTargetState(BlendFunction.LIGHTNING))
		.withDepthStencilState(new DepthStencilState(CompareOp.LESS_THAN_OR_EQUAL, false))
		.withCull(false)
		.withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
		.withPrimitiveTopology(PrimitiveTopology.QUADS)
		.build();

	public static final RenderType GLOW = RenderLayerInvoker.lemon$of("lemon_fx_glow", RenderSetup.builder(GLOW_PIPELINE).sortOnUpload().createRenderSetup());
}
