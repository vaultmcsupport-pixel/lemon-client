package net.lemonclient.mod.mixin;

import net.lemonclient.mod.module.Tweaks;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.world.entity.player.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Nick hider: hidden skins fall back to the default Steve or Alex style. */
@Mixin(PlayerInfo.class)
public abstract class NickSkinMixin {
	@Inject(method = "getSkin", at = @At("RETURN"), cancellable = true)
	private void lemon$skin(CallbackInfoReturnable<PlayerSkin> cir) {
		if (Tweaks.NICK == null) return;
		var id = ((PlayerInfo) (Object) this).getProfile().id();
		if (Tweaks.NICK.hideSkin(id)) cir.setReturnValue(DefaultPlayerSkin.get(id));
	}
}
