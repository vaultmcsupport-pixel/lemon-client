package net.lemonclient.mod.mixin;

import net.lemonclient.mod.module.Tweaks;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** FOV changer: its own take on how speed, bows and flying widen or narrow the view. */
@Mixin(AbstractClientPlayerEntity.class)
public abstract class FovMixin {
	@Inject(method = "getFovMultiplier", at = @At("HEAD"), cancellable = true)
	private void lemon$fov(boolean firstPerson, float scale, CallbackInfoReturnable<Float> cir) {
		if (Tweaks.on(Tweaks.FOV)) cir.setReturnValue(Tweaks.FOV.multiplier((AbstractClientPlayerEntity) (Object) this, firstPerson, scale));
	}
}
