package net.lemonclient.mod.module;

import net.lemonclient.mod.Config;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.entity.effect.StatusEffect;

import java.util.ArrayList;
import java.util.List;

/** Active effects listed the way the inventory shows them: icon, name with level, time left. */
final class PotionHud extends HudModule {
	PotionHud() { super("potions", "Potion list", "Active effects with icon, level and time left, like the inventory", "flask-conical", Category.HUD, false, 0.006f, 0.40f); }

	private record Row(RegistryEntry<StatusEffect> type, String name, String time, boolean ending) {}

	private List<Row> rows(MinecraftClient mc, boolean preview) {
		List<Row> out = new ArrayList<>();
		if (mc.player != null) for (StatusEffectInstance e : mc.player.getStatusEffects()) {
			String name = e.getEffectType().value().getName().getString();
			if (e.getAmplifier() > 0) name += " " + PotionTimer.roman(e.getAmplifier() + 1);
			out.add(new Row(e.getEffectType(), name, PotionTimer.time(e), !e.isInfinite() && e.getDuration() < 200));
		}
		if (out.isEmpty() && preview) {
			out.add(new Row(StatusEffects.SPEED, "Speed II", "1:30", false));
			out.add(new Row(StatusEffects.STRENGTH, "Strength", "0:08", true));
		}
		return out;
	}

	@Override public int width(MinecraftClient mc, boolean preview) {
		int w = 0;
		for (Row r : rows(mc, preview)) w = Math.max(w, mc.textRenderer.getWidth(r.name));
		return w == 0 ? 0 : pad() * 2 + 22 + w;
	}
	@Override public int height(MinecraftClient mc, boolean preview) { int n = rows(mc, preview).size(); return n == 0 ? 0 : pad() * 2 + n * 22 - 2; }

	@Override
	public void draw(DrawContext ctx, MinecraftClient mc, boolean preview) {
		List<Row> rs = rows(mc, preview);
		if (rs.isEmpty()) return;
		Config.ModuleState s = state();
		background(ctx, width(mc, preview), height(mc, preview));
		var tr = mc.textRenderer;
		int y = pad();
		for (Row r : rs) {
			ctx.drawGuiTexture(RenderPipelines.GUI_TEXTURED, InGameHud.getEffectTexture(r.type), pad(), y, 18, 18);
			ctx.drawText(tr, r.name, pad() + 22, y, s.color, s.shadow);
			ctx.drawText(tr, r.time, pad() + 22, y + 10, r.ending ? 0xFFFF6B5E : 0xFF9A9AA0, s.shadow);
			y += 22;
		}
	}
}
