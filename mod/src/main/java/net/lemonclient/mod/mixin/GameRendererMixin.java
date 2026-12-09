package net.lemonclient.mod.mixin;

import com.mojang.blaze3d.resource.CrossFrameResourcePool;
import net.lemonclient.mod.render.MotionBlurRenderer;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public class GameRendererMixin {
	@Shadow @Final private Minecraft minecraft;
	@Shadow @Final private CrossFrameResourcePool resourcePool;

	// After the world, before vanilla clears depth and draws the hand.
	@Inject(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;renderLevel(Lcom/mojang/blaze3d/resource/GraphicsResourceAllocator;Lnet/minecraft/client/DeltaTracker;ZLnet/minecraft/client/Camera;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;Lcom/mojang/blaze3d/buffers/GpuBufferSlice;Lorg/joml/Vector4f;Z)V", shift = At.Shift.AFTER))
	private void lemon$motionBlur(DeltaTracker tickCounter, CallbackInfo ci) {
		net.lemonclient.mod.render.ColorGradeRenderer.apply(minecraft, resourcePool);
		MotionBlurRenderer.apply(minecraft, resourcePool);
	}
}
