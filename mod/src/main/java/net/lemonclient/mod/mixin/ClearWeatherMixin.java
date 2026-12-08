package net.lemonclient.mod.mixin;

import net.lemonclient.mod.module.Visuals;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Clear weather: the client's copy of the world reports no rain or thunder. The server is untouched. */
@Mixin(World.class)
public abstract class ClearWeatherMixin {
	@Inject(method = "getRainGradient", at = @At("HEAD"), cancellable = true)
	private void lemon$rain(float delta, CallbackInfoReturnable<Float> cir) {
		if (((World) (Object) this).isClient() && Visuals.on(Visuals.CLEAR_WEATHER)) cir.setReturnValue(0f);
	}

	@Inject(method = "getThunderGradient", at = @At("HEAD"), cancellable = true)
	private void lemon$thunder(float delta, CallbackInfoReturnable<Float> cir) {
		if (((World) (Object) this).isClient() && Visuals.on(Visuals.CLEAR_WEATHER)) cir.setReturnValue(0f);
	}
}
