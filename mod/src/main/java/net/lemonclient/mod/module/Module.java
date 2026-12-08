package net.lemonclient.mod.module;

import net.lemonclient.mod.Config;

/** Anything with an on/off switch in the Right Shift menu. HUD modules extend HudModule. */
public abstract class Module {
	public enum Category {
		HUD("HUD"), PVP("PvP"), VISUAL("Visual"), UTILITY("Utility"), WORLD("World");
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

	/** A slider in the module's settings panel, stored by key in the module's config. */
	public record Setting(String key, String icon, String title, float min, float max, float step, float def, String unit) {}

	public java.util.List<Setting> settings() { return java.util.List.of(); }

	/** A colour picker in the settings panel (HUD modules always have one). */
	public boolean hasColor() { return false; }
	/** Colour used until the player picks one. */
	protected int defaultColor() { return 0xFFFFFFFF; }
	public int color() { var s = state(); return s.colorSet || s.color != 0xFFFFFFFF ? s.color : defaultColor(); }
	/** Text for a slider value, for sliders that pick a named option. Null shows the number. */
	public String display(Setting s, float v) { return null; }
	/** A colour dot shown on a named option's chip, 0 for none. */
	public int optionColor(Setting s, int option) { return 0; }

	public float value(Setting s) {
		var v = state().values;
		Float f = v == null ? null : v.get(s.key());
		return f == null ? s.def() : Math.max(s.min(), Math.min(s.max(), f));
	}

	public void setValue(Setting s, float v) {
		var st = state();
		if (st.values == null) st.values = new java.util.LinkedHashMap<>();
		st.values.put(s.key(), Math.max(s.min(), Math.min(s.max(), Math.round(v / s.step()) * s.step())));
	}
}
