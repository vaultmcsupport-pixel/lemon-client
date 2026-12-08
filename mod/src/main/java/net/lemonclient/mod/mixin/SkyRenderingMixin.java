package net.lemonclient.mod.mixin;

import net.lemonclient.mod.render.SkyRenderer;
import net.minecraft.client.render.SkyRendering;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.world.MoonPhase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** With a custom sky on, Lemon's shader draws the overworld sky and vanilla's layers stay off. */
@Mixin(SkyRendering.class)
public class SkyRenderingMixin {
	@Inject(method = "renderTopSky", at = @At("HEAD"), cancellable = true)
	private void lemon$sky(int skyColor, CallbackInfo ci) {
		if (!SkyRenderer.active()) return;
		SkyRenderer.drawWorld();
		ci.cancel();
	}

	@Inject(method = "renderGlowingSky", at = @At("HEAD"), cancellable = true)
	private void lemon$noGlow(MatrixStack matrices, float sunAngle, int color, CallbackInfo ci) { if (SkyRenderer.active()) ci.cancel(); }

	@Inject(method = "renderCelestialBodies", at = @At("HEAD"), cancellable = true)
	private void lemon$noSunMoon(MatrixStack matrices, float sunAngle, float moonAngle, float starAngle, MoonPhase phase, float rain, float stars, CallbackInfo ci) { if (SkyRenderer.active()) ci.cancel(); }

	@Inject(method = "renderSkyDark", at = @At("HEAD"), cancellable = true)
	private void lemon$noDark(CallbackInfo ci) { if (SkyRenderer.active()) ci.cancel(); }
}
