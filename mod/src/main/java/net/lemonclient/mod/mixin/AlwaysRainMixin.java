package net.lemonclient.mod.mixin;

import net.lemonclient.mod.module.Visuals;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Rain 24/7: the weather renderer draws rain in every biome, so snowy and dry biomes get rain too. Visual only. */
@Mixin(net.minecraft.client.renderer.WeatherEffectRenderer.class)
public abstract class AlwaysRainMixin {
	@Inject(method = "getPrecipitationAt", at = @At("HEAD"), cancellable = true, require = 0)
	private void lemon$rainEverywhere(Level level, BlockPos pos, CallbackInfoReturnable<Biome.Precipitation> cir) {
		if (Visuals.on(Visuals.ALWAYS_RAIN) && !Visuals.on(Visuals.CLEAR_WEATHER)) cir.setReturnValue(Biome.Precipitation.RAIN);
	}
}
