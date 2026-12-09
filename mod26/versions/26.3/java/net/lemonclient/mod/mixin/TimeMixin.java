package net.lemonclient.mod.mixin;

import net.lemonclient.mod.module.Tweaks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Time changer (26.3): each world clock is its own instance now; the server's time is untouched. */
@Mixin(targets = "net.minecraft.client.ClientClockManager$ClientClockInstance")
public abstract class TimeMixin {
	@Inject(method = "totalTicks", at = @At("HEAD"), cancellable = true)
	private void lemon$time(CallbackInfoReturnable<Long> cir) {
		if (Tweaks.TIME == null) return;
		long t = Tweaks.TIME.timeOfDay();
		if (t >= 0) cir.setReturnValue(t);
	}
}
