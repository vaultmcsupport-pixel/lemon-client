package net.lemonclient.mod.mixin;

import net.lemonclient.mod.module.Modules;
import net.minecraft.client.render.LightmapTextureManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Fullbright: the lightmap's night vision term is the fourth float written; pin it to full. */
@Mixin(LightmapTextureManager.class)
public abstract class LightmapMixin {
	@ModifyArg(method = "update", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/buffers/Std140Builder;putFloat(F)Lcom/mojang/blaze3d/buffers/Std140Builder;", ordinal = 3))
	private float lemonclient$fullbright(float nightVision) {
		return Modules.FULLBRIGHT != null && Modules.FULLBRIGHT.enabled() ? 1.0F : nightVision;
	}
}
