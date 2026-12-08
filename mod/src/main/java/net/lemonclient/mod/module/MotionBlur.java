package net.lemonclient.mod.module;

import java.util.List;

/** Motion blur as PvP clients do it: each frame is blended with the last ones, see render/MotionBlurRenderer. */
public final class MotionBlur extends Module {
	public static MotionBlur INSTANCE;
	public static final Setting STRENGTH = new Setting("strength", "sliders-horizontal", "Strength", 10, 100, 5, 50, "%");

	MotionBlur() {
		super("motionblur", "Motion blur", "Smooth trails when you turn and move, frame by frame", "eye", Category.VISUAL, false);
		INSTANCE = this;
	}

	@Override public List<Setting> settings() { return List.of(STRENGTH); }

	public static boolean on() { return INSTANCE != null && INSTANCE.enabled(); }
}
