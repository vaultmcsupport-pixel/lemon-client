package net.lemonclient.mod.module;

import net.lemonclient.mod.Config;
import net.lemonclient.mod.ui.Ui;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;

/**
 * A movable piece of the Lemon HUD. Simple ones give a value, an optional label in the accent
 * colour, and an optional item icon; custom ones override width, height and draw.
 * There is no box behind a module unless Background is switched on.
 */
public abstract class HudModule extends Module {
	public static final int PAD = 4, H = 16;
	public enum Anchor { LEFT, RIGHT, TOP, FREE }
	private final float defX, defY;
	public final Anchor anchor;

	protected HudModule(String id, String name, String description, String icon, Category category, boolean defaultOn, float defX, float defY) {
		super(id, name, description, icon, category, defaultOn);
		this.defX = defX; this.defY = defY;
		this.anchor = defX < 0.3f && defY < 0.6f ? Anchor.LEFT : defX > 0.7f && defY < 0.5f ? Anchor.RIGHT : defY < 0.2f ? Anchor.TOP : Anchor.FREE;
	}

	/** Inner padding: roomy with a box, tight without one. */
	protected int pad() { return state().background ? PAD : 1; }
	protected int lineH() { return state().background ? H : 11; }

	@Override public boolean isHud() { return true; }

	/** Whether a fresh install shows the box behind this module. */
	protected boolean defaultBackground() { return false; }

	@Override public Config.ModuleState state() { return Config.module(id, defaultOn, defaultBackground()); }

	/** The value shown; null hides the module for now. */
	protected String text(MinecraftClient mc) { return null; }
	/** Shown in the editor and menu preview when text() has nothing to say. */
	protected String sample() { return name; }
	/** Short word in the accent colour, such as FPS. */
	protected String label() { return null; }
	/** Label before the value ("Reach 2.84") instead of after ("583 FPS"). */
	protected boolean labelFirst() { return false; }
	/** Vanilla item drawn before the text. */
	protected ItemStack item(MinecraftClient mc) { return null; }
	/** Colour of the value; the module's text colour unless a module means something by it. */
	protected int valueColor(MinecraftClient mc, String value) { return state().color; }

	private String value(MinecraftClient mc, boolean preview) {
		String t = text(mc);
		return t == null && preview ? sample() : t;
	}

	public int width(MinecraftClient mc, boolean preview) {
		String v = value(mc, preview);
		if (v == null) return 0;
		var tr = mc.textRenderer;
		int w = pad() * 2 + tr.getWidth(v);
		if (label() != null) w += 4 + tr.getWidth(label());
		if (item(mc) != null) w += 18;
		return w;
	}

	public int height(MinecraftClient mc, boolean preview) { return item(mc) != null ? Math.max(lineH(), 17) : lineH(); }

	/** Draws at 0,0 in module space (already translated and scaled). */
	public void draw(DrawContext ctx, MinecraftClient mc, boolean preview) {
		String v = value(mc, preview);
		if (v == null) return;
		Config.ModuleState s = state();
		var tr = mc.textRenderer;
		int w = width(mc, preview), h = height(mc, preview);
		background(ctx, w, h);
		int x = pad(), ty = (h - 8) / 2 + 1;
		ItemStack it = item(mc);
		if (it != null) { ctx.drawItem(it, x - 1, (h - 16) / 2); x += 18; }
		String l = label();
		int accent = Config.get.accent | 0xFF000000;
		if (l != null && labelFirst()) { ctx.drawText(tr, l, x, ty, accent, s.shadow); x += tr.getWidth(l) + 4; }
		ctx.drawText(tr, v, x, ty, valueColor(mc, v), s.shadow);
		x += tr.getWidth(v) + 4;
		if (l != null && !labelFirst()) ctx.drawText(tr, l, x, ty, accent, s.shadow);
	}

	protected void background(DrawContext ctx, int w, int h) {
		if (state().background) Ui.round(ctx, 0, 0, w, h, 3, 0x70000000);
	}

	public boolean defaultPosition() { return state().x < 0 || state().y < 0; }
	public float x(int screenW) { float f = state().x < 0 ? defX : state().x; return f * screenW; }
	public float y(int screenH) { float f = state().y < 0 ? defY : state().y; return f * screenH; }
}
