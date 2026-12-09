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
	/** False for parts of another module, which the module list leaves out. */
	public boolean listed() { return true; }
	/** The module whose settings page this one opens. */
	public Module owner() { return this; }

	public void setEnabled(boolean on) {
		if (state().enabled == on) return;
		state().enabled = on;
		onToggle(on);
		Config.save();
	}

	/** Feature modules apply their effect here. */
	protected void onToggle(boolean on) {}

	public boolean isHud() { return false; }

	/** How a setting shows in the menu. AUTO works it out: Off/On names are a switch, other names chips, numbers a slider. */
	public enum Kind { AUTO, TOGGLE, CHOICE, KEY, COLOR, TEXT }

	/**
	 * One setting in the module's panel, stored by key in the module's config. Settings with the same
	 * section are grouped under that heading; switches sit two to a row.
	 * choices: names for CHOICE, the default text for TEXT. extra: default colour for COLOR.
	 */
	public record Setting(String key, String icon, String title, float min, float max, float step, float def, String unit,
			Kind kind, String section, String[] choices, int extra) {
		public Setting(String key, String icon, String title, float min, float max, float step, float def, String unit) {
			this(key, icon, title, min, max, step, def, unit, Kind.AUTO, null, null, 0);
		}
		public Setting in(String section) { return new Setting(key, icon, title, min, max, step, def, unit, kind, section, choices, extra); }
		public Setting icon(String icon) { return new Setting(key, icon, title, min, max, step, def, unit, kind, section, choices, extra); }
	}

	public static Setting toggle(String key, String title, boolean def) { return new Setting(key, "power", title, 0, 1, 1, def ? 1 : 0, "", Kind.TOGGLE, null, null, 0); }
	public static Setting choice(String key, String title, int def, String... names) { return new Setting(key, "layout-grid", title, 0, names.length - 1, 1, def, "", Kind.CHOICE, null, names, 0); }
	public static Setting slider(String key, String title, float min, float max, float step, float def, String unit) { return new Setting(key, "sliders-horizontal", title, min, max, step, def, unit); }
	/** A key to press; -1 is none. Stored as the GLFW key code. */
	public static Setting key(String key, String title, int defKey) { return new Setting(key, "keyboard", title, -1, 400, 1, defKey, "", Kind.KEY, null, null, 0); }
	public static Setting color(String key, String title, int defColor) { return new Setting(key, "palette", title, 0, 0, 1, 0, "", Kind.COLOR, null, null, defColor); }
	public static Setting text(String key, String title, String def) { return new Setting(key, "keyboard", title, 0, 0, 1, 0, "", Kind.TEXT, null, new String[] { def }, 0); }

	public boolean on(Setting s) { return value(s) >= 0.5f; }
	public int choice(Setting s) { return Math.round(value(s)); }
	public int keyOf(Setting s) { return Math.round(value(s)); }

	public int colorOf(Setting s) {
		var c = state().colors;
		Integer v = c == null ? null : c.get(s.key());
		return v == null ? s.extra() : v;
	}
	public void setColor(Setting s, int col) {
		var st = state();
		if (st.colors == null) st.colors = new java.util.LinkedHashMap<>();
		st.colors.put(s.key(), col);
	}
	public String textOf(Setting s) {
		var t = state().texts;
		String v = t == null ? null : t.get(s.key());
		return v == null ? (s.choices() == null || s.choices().length == 0 ? "" : s.choices()[0]) : v;
	}
	public void setText(Setting s, String v) {
		var st = state();
		if (st.texts == null) st.texts = new java.util.LinkedHashMap<>();
		st.texts.put(s.key(), v);
	}

	public java.util.List<Setting> settings() { return java.util.List.of(); }

	/** A colour picker in the settings panel (HUD modules always have one). */
	public boolean hasColor() { return false; }
	/** Colour used until the player picks one. */
	protected int defaultColor() { return 0xFFFFFFFF; }
	public int color() { var s = state(); return s.colorSet || s.color != 0xFFFFFFFF ? s.color : defaultColor(); }
	/** Text for a slider value, for sliders that pick a named option. Null shows the number. */
	public String display(Setting s, float v) {
		if (s.kind() == Kind.CHOICE && s.choices() != null) return s.choices()[Math.max(0, Math.min(s.choices().length - 1, Math.round(v)))];
		return null;
	}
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
