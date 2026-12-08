package net.lemonclient.mod.module;

import net.lemonclient.mod.Config;
import net.lemonclient.mod.ui.Ui;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.effect.StatusEffectInstance;

import java.util.ArrayList;
import java.util.List;

/** Active effects with level and time left. */
final class PotionHud extends HudModule {
	PotionHud() { super("potions", "Potion effects", "Active effects with their time left", "flask-conical", Category.HUD, false, 0.90f, 0.30f); }

	private List<String> lines(MinecraftClient mc, boolean preview) {
		List<String> out = new ArrayList<>();
		if (mc.player != null) {
			for (StatusEffectInstance e : mc.player.getStatusEffects()) {
				String name = e.getEffectType().value().getName().getString();
				if (e.getAmplifier() > 0) name += " " + roman(e.getAmplifier() + 1);
				String time;
				if (e.isInfinite()) time = "**:**";
				else { int s = e.getDuration() / 20; time = String.format("%d:%02d", s / 60, s % 60); }
				out.add(name + "  " + time);
			}
		}
		if (out.isEmpty() && preview) { out.add("Speed II  1:30"); out.add("Strength  3:00"); }
		return out;
	}

	private static String roman(int n) {
		String[] r = { "", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X" };
		return n < r.length ? r[n] : String.valueOf(n);
	}

	@Override public int width(MinecraftClient mc, boolean preview) {
		int w = 0;
		for (String l : lines(mc, preview)) w = Math.max(w, mc.textRenderer.getWidth(l));
		return w == 0 ? 0 : w + 10;
	}
	@Override public int height(MinecraftClient mc, boolean preview) { return Math.max(0, lines(mc, preview).size() * 11 + 5); }

	@Override
	public void draw(DrawContext ctx, MinecraftClient mc, boolean preview) {
		List<String> ls = lines(mc, preview);
		if (ls.isEmpty()) return;
		Config.ModuleState s = state();
		if (s.background) Ui.round(ctx, 0, 0, width(mc, preview), height(mc, preview), 4, 0x88000000);
		int y = 4;
		for (String l : ls) { ctx.drawText(mc.textRenderer, l, 5, y, s.color, s.shadow); y += 11; }
	}
}
