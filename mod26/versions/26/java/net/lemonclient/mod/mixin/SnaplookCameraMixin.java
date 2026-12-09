package net.lemonclient.mod.mixin;

import net.lemonclient.mod.module.Tweaks;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** 26.x: third-person distance; Camera.setup became alignWithEntity. */
@Mixin(Camera.class)
public abstract class SnaplookCameraMixin {
	@ModifyArg(method = "alignWithEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;getMaxZoom(F)F"))
	private float lemon$pull(float distance) {
		return Tweaks.SNAPLOOK == null ? distance : Math.max(0.05f, distance * Tweaks.SNAPLOOK.pull());
	}
}
