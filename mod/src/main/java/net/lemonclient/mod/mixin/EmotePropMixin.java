package net.lemonclient.mod.mixin;

import net.lemonclient.mod.emote.Emotes;
import net.lemonclient.mod.emote.Props;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws emote props that stand in the world (the car) next to your own player. */
@Mixin(LivingEntityRenderer.class)
public abstract class EmotePropMixin {
	@Inject(method = "render(Lnet/minecraft/client/render/entity/state/LivingEntityRenderState;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;Lnet/minecraft/client/render/state/CameraRenderState;)V", at = @At("TAIL"))
	private void lemon$prop(LivingEntityRenderState state, MatrixStack matrices, OrderedRenderCommandQueue queue, CameraRenderState camera, CallbackInfo ci) {
		if (Emotes.current() == null || !(state instanceof PlayerEntityRenderState p)) return;
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player == null || p.id != mc.player.getId()) return;
		Props.world(p, matrices, queue);
	}
}
