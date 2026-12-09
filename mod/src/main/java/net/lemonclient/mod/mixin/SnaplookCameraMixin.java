package net.lemonclient.mod.mixin;

import net.lemonclient.mod.module.Tweaks;
import net.minecraft.client.render.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Snaplook's smooth camera: the third person camera eases out instead of jumping. */
@Mixin(Camera.class)
public abstract class SnaplookCameraMixin {
	@ModifyArg(method = "update", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/Camera;clipToSpace(F)F"))
	private float lemon$pull(float distance) {
		return Tweaks.SNAPLOOK == null ? distance : Math.max(0.05f, distance * Tweaks.SNAPLOOK.pull());
	}
}
