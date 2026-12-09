package net.lemonclient.mod.mixin;

import com.google.common.collect.Ordering;
import net.lemonclient.mod.module.PotionTimer;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.effect.MobEffectInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Collection;

/** Potion timer: writes the time left (and level) onto vanilla's effect icons, using vanilla's own layout. */
@Mixin(Gui.class)
public abstract class InGameHudMixin {
	@Inject(method = "renderEffects", at = @At("TAIL"))
	private void lemonclient$potionTimer(GuiGraphics ctx, DeltaTracker tick, CallbackInfo ci) {
		if (PotionTimer.INSTANCE == null || !PotionTimer.INSTANCE.enabled()) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		Collection<MobEffectInstance> effects = mc.player.getActiveEffects();
		if (effects.isEmpty() || (mc.screen != null && mc.screen.showsActiveEffects())) return;
		Font tr = mc.font;
		int good = 0, bad = 0;
		for (MobEffectInstance e : Ordering.natural().reverse().sortedCopy(effects)) {
			if (!e.showIcon()) continue;
			int x = ctx.guiWidth(), y = 1 + (mc.isDemo() ? 15 : 0);
			if (e.getEffect().value().isBeneficial()) { good++; x -= 25 * good; }
			else { bad++; x -= 25 * bad; y += 26; }
			String t = PotionTimer.time(e);
			boolean ending = !e.isInfiniteDuration() && e.getDuration() < 200;
			ctx.pose().pushMatrix();
			ctx.pose().translate(x + 12, y + 16.5f);
			ctx.pose().scale(0.62f, 0.62f);
			ctx.drawString(tr, t, -tr.width(t) / 2, 0, ending ? 0xFFFF6B5E : 0xFFFFFFFF, true);
			ctx.pose().popMatrix();
			if (e.getAmplifier() > 0) {
				String a = PotionTimer.roman(e.getAmplifier() + 1);
				ctx.pose().pushMatrix();
				ctx.pose().translate(x + 21.5f, y + 2.5f);
				ctx.pose().scale(0.62f, 0.62f);
				ctx.drawString(tr, a, -tr.width(a), 0, 0xFFFFFFFF, true);
				ctx.pose().popMatrix();
			}
		}
	}
}
