package net.lemonclient.mod.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.lemonclient.mod.render.SkyRenderer;
import net.minecraft.world.level.MoonPhase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** With a custom sky on, Lemon's shader draws the overworld sky and vanilla's layers stay off. */
@Mixin(net.minecraft.client.renderer.SkyRenderer.class)
public class SkyRenderingMixin {
	@Inject(method = "renderSkyDisc", at = @At("HEAD"), cancellable = true)
	private void lemon$sky(int skyColor, CallbackInfo ci) {
		if (!SkyRenderer.active()) return;
		SkyRenderer.drawWorld();
		ci.cancel();
	}

	@Inject(method = "renderSunriseAndSunset", at = @At("HEAD"), cancellable = true)
	private void lemon$noGlow(PoseStack matrices, float sunAngle, int color, CallbackInfo ci) { if (SkyRenderer.active()) ci.cancel(); }

	@Inject(method = "renderSunMoonAndStars", at = @At("HEAD"), cancellable = true)
	private void lemon$noSunMoon(PoseStack matrices, float sunAngle, float moonAngle, float starAngle, MoonPhase phase, float rain, float stars, CallbackInfo ci) { if (SkyRenderer.active()) ci.cancel(); }

	@Inject(method = "renderDarkDisc", at = @At("HEAD"), cancellable = true)
	private void lemon$noDark(CallbackInfo ci) { if (SkyRenderer.active()) ci.cancel(); }
}
