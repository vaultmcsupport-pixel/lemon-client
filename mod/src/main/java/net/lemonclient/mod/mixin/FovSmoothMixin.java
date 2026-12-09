package net.lemonclient.mod.mixin;

import net.lemonclient.mod.module.Tweaks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.GameRenderer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** FOV changer: a custom base FOV, and instant changes when smoothing is off. */
@Mixin(GameRenderer.class)
public abstract class FovSmoothMixin {
	@Shadow private float fovMultiplier;
	@Shadow private float lastFovMultiplier;
	@Shadow @Final private MinecraftClient client;

	@Inject(method = "updateFovMultiplier", at = @At("TAIL"))
	private void lemon$instant(CallbackInfo ci) {
		if (!Tweaks.on(Tweaks.FOV) || Tweaks.FOV.on(Tweaks.Fov.SMOOTH)) return;
		if (client.getCameraEntity() instanceof AbstractClientPlayerEntity p) {
			float g = p.getFovMultiplier(client.options.getPerspective().isFirstPerson(), client.options.getFovEffectScale().getValue().floatValue());
			fovMultiplier = lastFovMultiplier = Math.max(0.1f, Math.min(1.5f, g));
		}
	}

	@Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
	private void lemon$base(net.minecraft.client.render.Camera camera, float tickDelta, boolean changingFov, CallbackInfoReturnable<Float> cir) {
		if (!changingFov || !Tweaks.on(Tweaks.FOV) || !Tweaks.FOV.on(Tweaks.Fov.CUSTOM)) return;
		int opt = client.options.getFov().getValue();
		if (opt > 0) cir.setReturnValue(cir.getReturnValue() * Math.min(110f, Tweaks.FOV.value(Tweaks.Fov.DEFAULT)) / opt); // vanilla max, nothing a server could call unfair
	}
}
