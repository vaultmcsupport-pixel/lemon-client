package net.lemonclient.mod.module;

import net.lemonclient.mod.Config;
import net.lemonclient.mod.ui.Ui;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

/** A movable piece of the Lemon HUD. Simple ones only implement text(). */
public abstract class HudModule extends Module {
	private final float defX, defY;

	protected HudModule(String id, String name, String description, String icon, Category category, boolean defaultOn, float defX, float defY) {
		super(id, name, description, icon, category, defaultOn);
		this.defX = defX; this.defY = defY;
	}

	@Override public boolean isHud() { return true; }

	/** Text shown by simple modules; null hides the module for now. */
	protected String text(MinecraftClient mc) { return null; }

	/** Shown in the editor and menu preview when text() has nothing to say. */
	protected String sample() { return name; }

	public int width(MinecraftClient mc, boolean preview) {
		String t = text(mc);
		if (t == null) t = preview ? sample() : null;
		return t == null ? 0 : mc.textRenderer.getWidth(t) + 10;
	}
	public int height(MinecraftClient mc, boolean preview) { return 16; }

	/** Draws at 0,0 in module space (already translated and scaled). */
	public void draw(DrawContext ctx, MinecraftClient mc, boolean preview) {
		String t = text(mc);
		if (t == null) { if (!preview) return; t = sample(); }
		Config.ModuleState s = state();
		int w = mc.textRenderer.getWidth(t) + 10, h = 16;
		if (s.background) Ui.round(ctx, 0, 0, w, h, 4, 0x88000000);
		ctx.drawText(mc.textRenderer, t, 5, 4, s.color, s.shadow);
	}

	public float x(int screenW) { float f = state().x < 0 ? defX : state().x; return f * screenW; }
	public float y(int screenH) { float f = state().y < 0 ? defY : state().y; return f * screenH; }
}
