package net.lemonclient.mod.mixin;

import net.lemonclient.mod.module.Modules;
import net.minecraft.client.renderer.Lightmap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Fullbright (26.x): night vision is the third float the lightmap writes (sky, block, night vision). */
@Mixin(Lightmap.class)
public abstract class LightmapMixin {
	@ModifyArg(method = "render", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/buffers/Std140Builder;putFloat(F)Lcom/mojang/blaze3d/buffers/Std140Builder;", ordinal = 2))
	private float lemonclient$fullbright(float nightVision) {
		return Modules.FULLBRIGHT != null && Modules.FULLBRIGHT.enabled() ? 1.0F : nightVision;
	}
}
