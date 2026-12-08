package net.lemonclient.mod.mixin;

import net.lemonclient.mod.module.TitleMenu;
import net.lemonclient.mod.ui.LemonTitleScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(MinecraftClient.class)
public class TitleScreenSwapMixin {
	// Every way back to the title screen goes through setScreen, so swapping it here covers them all.
	@ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
	private Screen lemon$titleScreen(Screen screen) {
		if (!(screen instanceof TitleScreen)) return screen;
		if (LemonTitleScreen.showVanillaOnce) { LemonTitleScreen.showVanillaOnce = false; return screen; }
		return TitleMenu.on() ? new LemonTitleScreen() : screen;
	}
}
