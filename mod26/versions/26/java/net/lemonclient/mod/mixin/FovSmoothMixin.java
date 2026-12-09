package net.lemonclient.mod.mixin;

import net.lemonclient.mod.module.Tweaks;
import net.lemonclient.mod.module.Visuals;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 26.x: FOV moved from GameRenderer into Camera. Instant FOV changes, custom base FOV and zoom. */
@Mixin(Camera.class)
public abstract class FovSmoothMixin {
	@Shadow private float fovModifier;
	@Shadow private float oldFovModifier;
	@Shadow @Final private Minecraft minecraft;

	@Inject(method = "tickFov", at = @At("TAIL"))
	private void lemon$instant(CallbackInfo ci) {
		if (!Tweaks.on(Tweaks.FOV) || Tweaks.FOV.on(Tweaks.Fov.SMOOTH)) return;
		if (minecraft.getCameraEntity() instanceof AbstractClientPlayer p) {
			float g = p.getFieldOfViewModifier(minecraft.options.getCameraType().isFirstPerson(), minecraft.options.fovEffectScale().get().floatValue());
			fovModifier = oldFovModifier = Math.max(0.1f, Math.min(1.5f, g));
		}
	}

	// the world's FOV (the hand has its own, calculateHudFov, and is left alone like before)
	@Inject(method = "calculateFov", at = @At("RETURN"), cancellable = true)
	private void lemon$fov(float partialTicks, CallbackInfoReturnable<Float> cir) {
		float fov = cir.getReturnValue();
		if (Tweaks.on(Tweaks.FOV) && Tweaks.FOV.on(Tweaks.Fov.CUSTOM)) {
			int opt = minecraft.options.fov().get();
			if (opt > 0) fov = fov * Math.min(110f, Tweaks.FOV.value(Tweaks.Fov.DEFAULT)) / opt; // vanilla max, nothing a server could call unfair
		}
		if (Visuals.ZOOM != null) { float d = Visuals.ZOOM.divisor(); if (d != 1) fov /= d; }
		cir.setReturnValue(fov);
	}
}
