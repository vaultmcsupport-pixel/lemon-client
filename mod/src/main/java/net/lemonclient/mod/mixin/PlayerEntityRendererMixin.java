package net.lemonclient.mod.mixin;

import net.lemonclient.mod.emote.Emotes;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.PlayerLikeEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Whole-body emote moves (flips, spins, bounces) and the sneak toggle, for your own player only. */
@Mixin(PlayerEntityRenderer.class)
public abstract class PlayerEntityRendererMixin {
	private static boolean lemonclient$mine(int id) {
		if (Emotes.current() == null) return false;
		MinecraftClient mc = MinecraftClient.getInstance();
		return mc.player != null && id == mc.player.getId();
	}

	@Inject(method = "setupTransforms(Lnet/minecraft/client/render/entity/state/PlayerEntityRenderState;Lnet/minecraft/client/util/math/MatrixStack;FF)V", at = @At("TAIL"))
	private void lemonclient$root(PlayerEntityRenderState state, MatrixStack matrices, float bodyYaw, float baseHeight, CallbackInfo ci) {
		if (lemonclient$mine(state.id)) Emotes.applyRoot(matrices);
	}

	@Inject(method = "updateRenderState(Lnet/minecraft/entity/PlayerLikeEntity;Lnet/minecraft/client/render/entity/state/PlayerEntityRenderState;F)V", at = @At("TAIL"))
	private void lemonclient$sneak(PlayerLikeEntity entity, PlayerEntityRenderState state, float tickProgress, CallbackInfo ci) {
		if (!lemonclient$mine(state.id)) return;
		if (Emotes.sneaking()) state.isInSneakingPose = true;
		if (entity instanceof net.minecraft.entity.LivingEntity l) net.lemonclient.mod.emote.Props.hand(l, state);
	}
}
