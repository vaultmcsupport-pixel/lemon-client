package net.lemonclient.mod.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.lemonclient.mod.emote.Emotes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Whole-body emote moves (flips, spins, bounces) and the sneak toggle, for your own player only. */
@Mixin(AvatarRenderer.class)
public abstract class PlayerEntityRendererMixin {
	private static boolean lemonclient$mine(int id) {
		if (Emotes.current() == null) return false;
		Minecraft mc = Minecraft.getInstance();
		return mc.player != null && id == mc.player.getId();
	}

	@Inject(method = "setupRotations(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;FF)V", at = @At("TAIL"))
	private void lemonclient$root(AvatarRenderState state, PoseStack matrices, float bodyYaw, float baseHeight, CallbackInfo ci) {
		if (lemonclient$mine(state.id)) Emotes.applyRoot(matrices);
	}

	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V", at = @At("TAIL"))
	private void lemonclient$sneak(Avatar entity, AvatarRenderState state, float tickProgress, CallbackInfo ci) {
		if (!lemonclient$mine(state.id)) return;
		if (Emotes.sneaking()) state.isCrouching = true;
		if (entity instanceof net.minecraft.world.entity.LivingEntity l) net.lemonclient.mod.emote.Props.hand(l, state);
	}
}
