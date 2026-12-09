package net.lemonclient.mod.mixin;

import net.lemonclient.mod.module.AttackIndicatorHud;
import net.lemonclient.mod.module.ScoreboardHud;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.option.AttackIndicator;
import net.minecraft.client.option.SimpleOption;
import net.minecraft.scoreboard.ScoreboardObjective;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hands the sidebar to the Scoreboard module, and hides vanilla's attack indicator while ours is on. */
@Mixin(InGameHud.class)
public abstract class HudControlMixin {
	@Inject(method = "renderScoreboardSidebar(Lnet/minecraft/client/gui/DrawContext;Lnet/minecraft/scoreboard/ScoreboardObjective;)V", at = @At("HEAD"), cancellable = true)
	private void lemon$sidebar(DrawContext ctx, ScoreboardObjective objective, CallbackInfo ci) {
		if (ScoreboardHud.take(objective)) ci.cancel();
	}

	@Redirect(method = { "renderCrosshair", "renderHotbar" }, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/option/SimpleOption;getValue()Ljava/lang/Object;"))
	private Object lemon$indicator(SimpleOption<?> option) {
		return AttackIndicatorHud.active() ? AttackIndicator.OFF : option.getValue();
	}
}
