package net.lemonclient.mod.mixin;

import net.lemonclient.mod.module.Visuals;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Block outline: colour and line thickness of the box around the targeted block. */
@Mixin(LevelRenderer.class)
public abstract class BlockOutlineMixin {
	@ModifyVariable(method = "renderHitOutline", at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private int lemon$color(int color) { return Visuals.on(Visuals.OUTLINE) ? Visuals.OUTLINE.argb() : color; }

	@ModifyVariable(method = "renderHitOutline", at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private float lemon$width(float width) { return Visuals.on(Visuals.OUTLINE) ? Visuals.OUTLINE.value(Visuals.Outline.WIDTH) : width; }
}
