package net.lemonclient.mod.mixin;

import net.lemonclient.mod.emote.Emotes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Poses your own player for the current emote, after vanilla has set its angles. */
@Mixin(PlayerModel.class)
public abstract class PlayerEntityModelMixin {
	@Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)V", at = @At("TAIL"))
	private void lemonclient$emote(AvatarRenderState state, CallbackInfo ci) {
		if (Emotes.current() == null) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || state.id != mc.player.getId()) return;
		Emotes.apply((HumanoidModel<?>) (Object) this);
	}
}
