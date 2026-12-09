package net.lemonclient.mod.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.lemonclient.mod.module.Visuals;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 26.2: the fire overlay is submitted, not drawn; the shift wraps the submit. */
@Mixin(ScreenEffectRenderer.class)
public abstract class LowFireMixin {
	private static final String SUBMIT = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitCustomGeometry(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;Lnet/minecraft/client/renderer/SubmitNodeCollector$CustomGeometryRenderer;)V";

	@Inject(method = "submitFire", at = @At("HEAD"), cancellable = true)
	private static void lemon$onePixel(PoseStack matrices, SubmitNodeCollector out, TextureAtlasSprite sprite, CallbackInfo ci) {
		if (Visuals.on(Visuals.LOW_FIRE) && Visuals.LOW_FIRE.on(Visuals.LowFire.ONE_PIXEL)) {
			Visuals.LowFire.burning(sprite);
			ci.cancel();
		}
	}

	@Inject(method = "submitFire", at = @At(value = "INVOKE", target = SUBMIT))
	private static void lemon$lowFire(PoseStack matrices, SubmitNodeCollector out, TextureAtlasSprite sprite, CallbackInfo ci) {
		matrices.pushPose();
		if (Visuals.on(Visuals.LOW_FIRE)) matrices.translate(0, -Visuals.LOW_FIRE.offset(), 0);
	}

	@Inject(method = "submitFire", at = @At(value = "INVOKE", target = SUBMIT, shift = At.Shift.AFTER))
	private static void lemon$lowFireEnd(PoseStack matrices, SubmitNodeCollector out, TextureAtlasSprite sprite, CallbackInfo ci) {
		matrices.popPose();
	}
}
