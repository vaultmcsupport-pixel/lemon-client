package net.lemonclient.mod.ui;

import net.lemonclient.mod.Config;
import net.lemonclient.mod.LemonClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Util;

/** Short menu sounds made for Lemon (assets/lemonclient/sounds/ui). Volume is in Settings. */
public final class Sfx {
	private Sfx() {}

	public static final SoundEvent CLICK = of("click"), HOVER = of("hover"), ON = of("on"), OFF = of("off"),
		SELECT = of("select"), BACK = of("back"), OPEN = of("open"), CLOSE = of("close");
	private static long lastHover;

	private static SoundEvent of(String n) { return SoundEvent.createVariableRangeEvent(LemonClient.id("ui." + n)); }

	public static void play(SoundEvent e) { play(e, 1f); }

	public static void play(SoundEvent e, float pitch) {
		float vol = Config.get.uiSound / 100f;
		if (vol <= 0) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.getSoundManager() == null) return;
		mc.getSoundManager().play(SimpleSoundInstance.forUI(e, pitch, vol));
	}

	/** Hover ticks are rate limited so sweeping the mouse over a grid is not a rattle. */
	public static void hover() {
		long now = Util.getMillis();
		if (now - lastHover < 45) return;
		lastHover = now;
		play(HOVER, 0.95f + (float) Math.random() * 0.1f);
	}
}
