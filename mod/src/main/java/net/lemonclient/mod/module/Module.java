package net.lemonclient.mod.module;

import net.lemonclient.mod.Config;

/** Anything with an on/off switch in the Right Shift menu. HUD modules extend HudModule. */
public abstract class Module {
	public enum Category {
		HUD("HUD"), PVP("PvP"), UTILITY("Utility"), WORLD("World");
		public final String label;
		Category(String label) { this.label = label; }
	}

	public final String id, name, description, icon;
	public final Category category;
	protected final boolean defaultOn;

	protected Module(String id, String name, String description, String icon, Category category, boolean defaultOn) {
		this.id = id; this.name = name; this.description = description; this.icon = icon;
		this.category = category; this.defaultOn = defaultOn;
	}

	public Config.ModuleState state() { return Config.module(id, defaultOn); }
	public boolean enabled() { return state().enabled; }

	public void setEnabled(boolean on) {
		if (state().enabled == on) return;
		state().enabled = on;
		onToggle(on);
		Config.save();
	}

	/** Feature modules apply their effect here. */
	protected void onToggle(boolean on) {}

	public boolean isHud() { return false; }
}
