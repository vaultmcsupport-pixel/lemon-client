package net.lemonclient.mod.mixin;

import net.lemonclient.mod.module.Visuals;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
public abstract class VignetteMixin {
	@Inject(method = "renderVignette", at = @At("HEAD"), cancellable = true)
	private void lemon$noVignette(GuiGraphics ctx, Entity entity, CallbackInfo ci) {
		if (Visuals.on(Visuals.NO_VIGNETTE)) ci.cancel();
	}
}
