package net.lemonclient.mod.mixin;

import net.lemonclient.mod.module.Tweaks;
import net.minecraft.client.renderer.debug.EntityHitboxDebugRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The Hitbox module draws its own boxes, so vanilla's F3+B ones would double up. */
@Mixin(EntityHitboxDebugRenderer.class)
public abstract class HitboxMixin {
	@Inject(method = "emitGizmos", at = @At("HEAD"), cancellable = true)
	private void lemon$hitbox(CallbackInfo ci) { if (Tweaks.on(Tweaks.HITBOX)) ci.cancel(); }
}
