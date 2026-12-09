package net.lemonclient.mod.module;

import net.lemonclient.mod.Config;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import java.util.ArrayList;
import java.util.List;

/** Active effects listed the way the inventory shows them: icon, name with level, time left. */
final class PotionHud extends HudModule {
	PotionHud() { super("potions", "Potion list", "Active effects with icon, level and time left, like the inventory", "flask-conical", Category.HUD, false, 0.006f, 0.40f); }

	private record Row(Holder<MobEffect> type, String name, String time, boolean ending) {}

	private List<Row> rows(Minecraft mc, boolean preview) {
		List<Row> out = new ArrayList<>();
		if (mc.player != null) for (MobEffectInstance e : mc.player.getActiveEffects()) {
			String name = e.getEffect().value().getDisplayName().getString();
			if (e.getAmplifier() > 0) name += " " + PotionTimer.roman(e.getAmplifier() + 1);
			out.add(new Row(e.getEffect(), name, PotionTimer.time(e), !e.isInfiniteDuration() && e.getDuration() < 200));
		}
		if (out.isEmpty() && preview) {
			out.add(new Row(MobEffects.SPEED, "Speed II", "1:30", false));
			out.add(new Row(MobEffects.STRENGTH, "Strength", "0:08", true));
		}
		return out;
	}

	@Override public int width(Minecraft mc, boolean preview) {
		int w = 0;
		for (Row r : rows(mc, preview)) w = Math.max(w, mc.font.width(r.name));
		return w == 0 ? 0 : pad() * 2 + 22 + w;
	}
	@Override public int height(Minecraft mc, boolean preview) { int n = rows(mc, preview).size(); return n == 0 ? 0 : pad() * 2 + n * 22 - 2; }

	@Override
	public void draw(GuiGraphics ctx, Minecraft mc, boolean preview) {
		List<Row> rs = rows(mc, preview);
		if (rs.isEmpty()) return;
		Config.ModuleState s = state();
		background(ctx, width(mc, preview), height(mc, preview));
		var tr = mc.font;
		int y = pad();
		for (Row r : rs) {
			ctx.blitSprite(RenderPipelines.GUI_TEXTURED, Gui.getMobEffectSprite(r.type), pad(), y, 18, 18);
			ctx.drawString(tr, r.name, pad() + 22, y, s.color, s.shadow);
			ctx.drawString(tr, r.time, pad() + 22, y + 10, r.ending ? 0xFFFF6B5E : 0xFF9A9AA0, s.shadow);
			y += 22;
		}
	}
}
