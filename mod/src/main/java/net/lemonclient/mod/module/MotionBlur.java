package net.lemonclient.mod.module;

import java.util.List;

/** Camera motion blur, see render/MotionBlurRenderer. */
public final class MotionBlur extends Module {
	public static MotionBlur INSTANCE;
	public static final Setting STRENGTH = new Setting("strength", "sliders-horizontal", "Strength", 10, 100, 5, 50, "%");
	public static final Setting QUALITY = new Setting("samples", "layers", "Quality", 8, 32, 4, 16, "samples");

	MotionBlur() {
		super("motionblur", "Motion blur", "Natural blur when you turn and move, like a camera shutter", "eye", Category.UTILITY, false);
		INSTANCE = this;
	}

	@Override public List<Setting> settings() { return List.of(STRENGTH, QUALITY); }

	public static boolean on() { return INSTANCE != null && INSTANCE.enabled(); }
}
