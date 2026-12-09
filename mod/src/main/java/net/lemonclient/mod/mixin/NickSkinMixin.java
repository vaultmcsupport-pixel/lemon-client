package net.lemonclient.mod.mixin;

import net.lemonclient.mod.module.Tweaks;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.util.DefaultSkinHelper;
import net.minecraft.entity.player.SkinTextures;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Nick hider: hidden skins fall back to the default Steve or Alex style. */
@Mixin(PlayerListEntry.class)
public abstract class NickSkinMixin {
	@Inject(method = "getSkinTextures", at = @At("RETURN"), cancellable = true)
	private void lemon$skin(CallbackInfoReturnable<SkinTextures> cir) {
		if (Tweaks.NICK == null) return;
		var id = ((PlayerListEntry) (Object) this).getProfile().id();
		if (Tweaks.NICK.hideSkin(id)) cir.setReturnValue(DefaultSkinHelper.getSkinTextures(id));
	}
}
