package net.lemonclient.mod.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.lemonclient.mod.emote.Emotes;
import net.lemonclient.mod.emote.Props;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws emote props that stand in the world (the car) next to your own player. */
@Mixin(LivingEntityRenderer.class)
public abstract class EmotePropMixin {
	@Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/CameraRenderState;)V", at = @At("TAIL"))
	private void lemon$prop(LivingEntityRenderState state, PoseStack matrices, SubmitNodeCollector queue, CameraRenderState camera, CallbackInfo ci) {
		if (Emotes.current() == null || !(state instanceof AvatarRenderState p)) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || p.id != mc.player.getId()) return;
		Props.world(p, matrices, queue);
	}
}
