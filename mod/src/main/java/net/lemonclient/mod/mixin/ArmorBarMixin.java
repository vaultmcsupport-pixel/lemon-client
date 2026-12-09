package net.lemonclient.mod.mixin;

import net.lemonclient.mod.module.ArmorBar;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(InGameHud.class)
public abstract class ArmorBarMixin {
	@Inject(method = "renderArmor", at = @At("HEAD"), cancellable = true)
	private static void lemon$armor(DrawContext ctx, PlayerEntity player, int y, int i, int lines, int x, CallbackInfo ci) {
		if (ArmorBar.INSTANCE != null && ArmorBar.INSTANCE.render(ctx, player, y, i, lines, x)) ci.cancel();
	}
}
