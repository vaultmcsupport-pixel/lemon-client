package net.lemonclient.mod.mixin;

import net.lemonclient.mod.hud.Cps;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Counts every mouse press for the CPS and keystrokes modules. */
@Mixin(MouseHandler.class)
public abstract class MouseMixin {
	@Inject(method = "onButton", at = @At("HEAD"))
	private void lemonclient$cps(long window, MouseButtonInfo input, int action, CallbackInfo ci) {
		if (action == GLFW.GLFW_PRESS) Cps.click(input.button());
	}
}
