package net.lemonclient.mod.mixin;

import net.lemonclient.mod.module.AttackIndicatorHud;
import net.lemonclient.mod.module.ScoreboardHud;
import net.minecraft.client.AttackIndicatorStatus;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.scores.Objective;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hands the sidebar to the Scoreboard module, and hides vanilla's attack indicator while ours is on. */
@Mixin(Gui.class)
public abstract class HudControlMixin {
	@Inject(method = "displayScoreboardSidebar(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/world/scores/Objective;)V", at = @At("HEAD"), cancellable = true)
	private void lemon$sidebar(GuiGraphics ctx, Objective objective, CallbackInfo ci) {
		if (ScoreboardHud.take(objective)) ci.cancel();
	}

	@Redirect(method = { "renderCrosshair", "renderItemHotbar" }, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/OptionInstance;get()Ljava/lang/Object;"))
	private Object lemon$indicator(OptionInstance<?> option) {
		return AttackIndicatorHud.active() ? AttackIndicatorStatus.OFF : option.get();
	}
}
