package net.lemonclient.mod.mixin;

import net.lemonclient.mod.module.Visuals;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Clear weather / Rain 24/7: the client's copy of the world reports no rain, or full rain. The server is untouched. */
@Mixin(Level.class)
public abstract class ClearWeatherMixin {
	@Inject(method = "getRainLevel", at = @At("HEAD"), cancellable = true)
	private void lemon$rain(float delta, CallbackInfoReturnable<Float> cir) {
		if (!((Level) (Object) this).isClientSide()) return;
		if (Visuals.on(Visuals.CLEAR_WEATHER)) cir.setReturnValue(0f);
		else if (Visuals.on(Visuals.ALWAYS_RAIN)) cir.setReturnValue(1f);
	}

	@Inject(method = "getThunderLevel", at = @At("HEAD"), cancellable = true)
	private void lemon$thunder(float delta, CallbackInfoReturnable<Float> cir) {
		if (((Level) (Object) this).isClientSide() && Visuals.on(Visuals.CLEAR_WEATHER)) cir.setReturnValue(0f);
	}
}
