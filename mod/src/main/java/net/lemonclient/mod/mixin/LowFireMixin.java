package net.lemonclient.mod.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.lemonclient.mod.module.Visuals;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ScreenEffectRenderer.class)
public abstract class LowFireMixin {
	// One pixel fire: the big overlay is skipped and the HUD draws a single row of the flame instead.
	@Inject(method = "renderFire", at = @At("HEAD"), cancellable = true)
	private static void lemon$onePixel(PoseStack matrices, MultiBufferSource vcp, TextureAtlasSprite sprite, CallbackInfo ci) {
		if (Visuals.on(Visuals.LOW_FIRE) && Visuals.LOW_FIRE.on(Visuals.LowFire.ONE_PIXEL)) {
			Visuals.LowFire.burning(sprite);
			ci.cancel();
		}
	}

	// right after vanilla pushes its own matrix, so the move is popped with it
	@Inject(method = "renderFire", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", shift = At.Shift.AFTER))
	private static void lemon$lowFire(PoseStack matrices, MultiBufferSource vcp, TextureAtlasSprite sprite, CallbackInfo ci) {
		if (Visuals.on(Visuals.LOW_FIRE)) matrices.translate(0, -Visuals.LOW_FIRE.offset(), 0);
	}
}
