package net.lemonclient.mod.module;

/** Replaces the vanilla title screen with Lemon's, see ui/LemonTitleScreen. */
public final class TitleMenu extends Module {
	public static TitleMenu INSTANCE;

	TitleMenu() {
		super("titlemenu", "Title screen", "Lemon's main menu with your skin and your recent worlds and servers", "layout-grid", Category.UTILITY, true);
		INSTANCE = this;
	}

	public static boolean on() { return INSTANCE == null || INSTANCE.enabled(); }
}
