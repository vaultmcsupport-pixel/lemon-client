package net.lemonclient.mod.mixin;

import com.google.common.collect.Ordering;
import net.lemonclient.mod.module.PotionTimer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.entity.effect.StatusEffectInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Collection;

/** Potion timer: writes the time left (and level) onto vanilla's effect icons, using vanilla's own layout. */
@Mixin(InGameHud.class)
public abstract class InGameHudMixin {
	@Inject(method = "renderStatusEffectOverlay", at = @At("TAIL"))
	private void lemonclient$potionTimer(DrawContext ctx, RenderTickCounter tick, CallbackInfo ci) {
		if (PotionTimer.INSTANCE == null || !PotionTimer.INSTANCE.enabled()) return;
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player == null) return;
		Collection<StatusEffectInstance> effects = mc.player.getStatusEffects();
		if (effects.isEmpty() || (mc.currentScreen != null && mc.currentScreen.showsStatusEffects())) return;
		TextRenderer tr = mc.textRenderer;
		int good = 0, bad = 0;
		for (StatusEffectInstance e : Ordering.natural().reverse().sortedCopy(effects)) {
			if (!e.shouldShowIcon()) continue;
			int x = ctx.getScaledWindowWidth(), y = 1 + (mc.isDemo() ? 15 : 0);
			if (e.getEffectType().value().isBeneficial()) { good++; x -= 25 * good; }
			else { bad++; x -= 25 * bad; y += 26; }
			String t = PotionTimer.time(e);
			boolean ending = !e.isInfinite() && e.getDuration() < 200;
			ctx.getMatrices().pushMatrix();
			ctx.getMatrices().translate(x + 12, y + 16.5f);
			ctx.getMatrices().scale(0.62f, 0.62f);
			ctx.drawText(tr, t, -tr.getWidth(t) / 2, 0, ending ? 0xFFFF6B5E : 0xFFFFFFFF, true);
			ctx.getMatrices().popMatrix();
			if (e.getAmplifier() > 0) {
				String a = PotionTimer.roman(e.getAmplifier() + 1);
				ctx.getMatrices().pushMatrix();
				ctx.getMatrices().translate(x + 21.5f, y + 2.5f);
				ctx.getMatrices().scale(0.62f, 0.62f);
				ctx.drawText(tr, a, -tr.getWidth(a), 0, 0xFFFFFFFF, true);
				ctx.getMatrices().popMatrix();
			}
		}
	}
}
