package net.lemonclient.mod.mixin;

import net.lemonclient.mod.module.Tweaks;
import net.minecraft.client.ClientClockManager;
import net.minecraft.core.Holder;
import net.minecraft.world.clock.WorldClock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Time changer (26.x): time of day lives in the client's world clocks; the server's time is untouched. */
@Mixin(ClientClockManager.class)
public abstract class TimeMixin {
	@Inject(method = "getTotalTicks", at = @At("HEAD"), cancellable = true)
	private void lemon$time(Holder<WorldClock> clock, CallbackInfoReturnable<Long> cir) {
		if (Tweaks.TIME == null) return;
		long t = Tweaks.TIME.timeOfDay();
		if (t >= 0) cir.setReturnValue(t);
	}
}
