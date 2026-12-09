package net.lemonclient.mod.module;

/** Replaces the vanilla title screen with Lemon's, see ui/LemonTitleScreen. */
public final class TitleMenu extends Module {
	public static TitleMenu INSTANCE;

	TitleMenu() {
		super("titlemenu", "Lemon home screen", "Lemon's main menu with your skin and recent worlds. Off shows the vanilla menu, and stays that way", "layout-grid", Category.UTILITY, true);
		INSTANCE = this;
	}

	public static boolean on() { return INSTANCE == null || INSTANCE.enabled(); }
}
