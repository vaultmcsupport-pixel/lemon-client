package net.lemonclient.mod.module;

import net.minecraft.world.effect.MobEffectInstance;

/** Time left drawn on vanilla's effect icons in the top right corner (see InGameHudMixin). */
public final class PotionTimer extends Module {
	public static PotionTimer INSTANCE;

	PotionTimer() { super("potiontimer", "Potion timer", "Time left and level on the effect icons in the top right", "timer", Category.HUD, true); INSTANCE = this; }

	public static String time(MobEffectInstance e) {
		if (e.isInfiniteDuration()) return "∞";
		int s = e.getDuration() / 20;
		return s >= 3600 ? String.format("%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60) : String.format("%d:%02d", s / 60, s % 60);
	}

	public static String roman(int n) {
		String[] r = { "", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X" };
		return n < r.length ? r[n] : String.valueOf(n);
	}
}
