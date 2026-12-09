package net.lemonclient.mod.mixin;

import net.lemonclient.mod.module.Tweaks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Time changer: the sky and light follow the chosen time; the server's time is untouched. */
@Mixin(targets = "net.minecraft.client.multiplayer.ClientLevel$ClientLevelData")
public abstract class TimeMixin {
	@Inject(method = "getDayTime", at = @At("HEAD"), cancellable = true)
	private void lemon$time(CallbackInfoReturnable<Long> cir) {
		if (Tweaks.TIME == null) return;
		long t = Tweaks.TIME.timeOfDay();
		if (t >= 0) cir.setReturnValue(t);
	}
}
