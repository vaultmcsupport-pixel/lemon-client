package net.lemonclient.mod.mixin;

import net.lemonclient.mod.module.Tweaks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.GameRenderer;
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

	@Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
	private void lemon$base(net.minecraft.client.Camera camera, float tickDelta, boolean changingFov, CallbackInfoReturnable<Float> cir) {
		if (!changingFov || !Tweaks.on(Tweaks.FOV) || !Tweaks.FOV.on(Tweaks.Fov.CUSTOM)) return;
		int opt = minecraft.options.fov().get();
		if (opt > 0) cir.setReturnValue(cir.getReturnValue() * Math.min(110f, Tweaks.FOV.value(Tweaks.Fov.DEFAULT)) / opt); // vanilla max, nothing a server could call unfair
	}
}
