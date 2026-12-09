package net.lemonclient.mod.mixin;

import net.lemonclient.mod.module.ArmorBar;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
public abstract class ArmorBarMixin {
	@Inject(method = "renderArmor", at = @At("HEAD"), cancellable = true)
	private static void lemon$armor(GuiGraphics ctx, Player player, int y, int i, int lines, int x, CallbackInfo ci) {
		if (ArmorBar.INSTANCE != null && ArmorBar.INSTANCE.render(ctx, player, y, i, lines, x)) ci.cancel();
	}
}
