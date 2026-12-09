package net.lemonclient.mod.ui;

import net.lemonclient.mod.Config;
import net.lemonclient.mod.module.HudModule;
import net.lemonclient.mod.module.Modules;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/**
 * Drag enabled HUD modules around and snap them to the edges and centre lines. Drag the corner
 * handle to resize, right click for the module's settings, and the cross hides it.
 */
public class HudEditorScreen extends Screen {
	private static final int SNAP = 4, HANDLE = 5, CLOSE = 7;
	private final Screen parent;
	private HudModule dragging, resizing;
	private double offX, offY;
	private float startScale, startDist;
	private boolean snapX, snapY;
	private int guideX = -1, guideY = -1; // lines to other modules while snapping

	public HudEditorScreen(Screen parent) {
		super(Component.literal("Edit HUD"));
		this.parent = parent;
	}

	@Override public boolean isPauseScreen() { return false; }

	@Override
	public void renderBackground(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
		ctx.fill(0, 0, width, height, 0x55000000);
	}

	@Override
	public void render(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
		int accent = Config.get.accent | 0xFF000000;
		if (dragging != null) {
			if (snapX) ctx.fill(width / 2, 0, width / 2 + 1, height, Ui.alpha(accent, 0.6f));
			if (snapY) ctx.fill(0, height / 2, width, height / 2 + 1, Ui.alpha(accent, 0.6f));
			if (guideX >= 0) ctx.fill(guideX, 0, guideX + 1, height, Ui.alpha(0xFF4CC2FF, 0.8f));
			if (guideY >= 0) ctx.fill(0, guideY, width, guideY + 1, Ui.alpha(0xFF4CC2FF, 0.8f));
		}
		HudModule hovered = at(mouseX, mouseY);
		for (HudModule m : Modules.HUD) {
			if (!shown(m)) continue;
			Modules.draw(ctx, minecraft, m, width, height, true);
			int[] b = bounds(m);
			boolean active = m == dragging || m == resizing, hov = m == hovered;
			Ui.outline(ctx, b[0] - 2, b[1] - 2, b[2] + 2, b[3] + 2, 3, active ? accent : hov ? 0xCCFFFFFF : 0x55FFFFFF);
			if (hov || active) {
				// resize handle in the bottom right corner
				int hx = b[2] + 2, hy = b[3] + 2;
				ctx.fill(hx - HANDLE, hy - HANDLE, hx + 1, hy + 1, active && m == resizing ? accent : 0xEEFFFFFF);
				// cross in the top right corner hides the module
				int cx = b[2] + 2 - CLOSE, cy = b[1] - 2;
				boolean ch = Ui.inside(mouseX, mouseY, cx, cy, cx + CLOSE + 1, cy + CLOSE + 1);
				Ui.round(ctx, cx, cy, cx + CLOSE + 1, cy + CLOSE + 1, 2, ch ? 0xFFFF5A52 : 0xDD1A1A1E);
				for (int i = 1; i < CLOSE; i++) {
					ctx.fill(cx + i, cy + i, cx + i + 1, cy + i + 1, 0xFFFFFFFF);
					ctx.fill(cx + CLOSE - i, cy + i, cx + CLOSE - i + 1, cy + i + 1, 0xFFFFFFFF);
				}
				String label = m.name + "  " + Math.round(Modules.scale(m) * 100) + "%";
				int lw = font.width(label), ly = b[1] - 14 < 0 ? b[3] + 4 : b[1] - 14;
				Ui.round(ctx, b[0] - 2, ly, b[0] + lw + 4, ly + 11, 3, 0xDD141416);
				ctx.drawString(font, label, b[0] + 1, ly + 2, 0xFFEDEDED, false);
			}
		}
		if (dragging != null || resizing != null) return;
		String tip = "Drag to move. Drag the corner or scroll to resize. Right click for settings. Esc to go back";
		int tw = font.width(tip);
		Ui.round(ctx, (width - tw) / 2 - 8, height - 28, (width + tw) / 2 + 8, height - 12, 5, 0xCC141416);
		ctx.drawString(font, tip, (width - tw) / 2, height - 24, 0xFFEDEDED, false);
	}

	private boolean shown(HudModule m) { return m.enabled() && m.width(minecraft, true) > 0 && m.height(minecraft, true) > 0; }

	private int[] bounds(HudModule m) {
		float sc = Modules.scale(m);
		int w = Math.max(8, Math.round(m.width(minecraft, true) * sc)), h = Math.max(8, Math.round(m.height(minecraft, true) * sc));
		float[] p = Modules.position(minecraft, m, width, height, true);
		int x = Math.round(p[0]), y = Math.round(p[1]);
		return new int[] { x, y, x + w, y + h };
	}

	private HudModule at(double mx, double my) {
		for (int i = Modules.HUD.size() - 1; i >= 0; i--) {
			HudModule m = Modules.HUD.get(i);
			if (!shown(m)) continue;
			int[] b = bounds(m);
			if (Ui.inside(mx, my, b[0] - 2, b[1] - 2, b[2] + 3, b[3] + 3)) return m;
		}
		return null;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
		HudModule m = at(click.x(), click.y());
		if (m == null) return super.mouseClicked(click, doubled);
		int[] b = bounds(m);
		if (click.button() == 1) {
			Sfx.play(Sfx.OPEN);
			minecraft.setScreen(LemonMenuScreen.forModule(this, m.owner()));
			return true;
		}
		if (click.button() != 0) return true;
		int cx = b[2] + 2 - CLOSE, cy = b[1] - 2;
		if (Ui.inside(click.x(), click.y(), cx, cy, cx + CLOSE + 1, cy + CLOSE + 1)) {
			m.setEnabled(false);
			Sfx.play(Sfx.OFF);
			return true;
		}
		if (click.x() >= b[2] + 2 - HANDLE - 1 && click.y() >= b[3] + 2 - HANDLE - 1) {
			// resize from the top left corner, so the module grows toward the mouse
			resizing = m; startScale = Modules.scale(m);
			startDist = (float) Math.max(4, Math.hypot(click.x() - b[0], click.y() - b[1]));
			if (m.defaultPosition()) pin(m, b);
			return true;
		}
		dragging = m; offX = click.x() - b[0]; offY = click.y() - b[1];
		return true;
	}

	/** A module still on its automatic spot gets a fixed one, so resizing it does not move it. */
	private void pin(HudModule m, int[] b) {
		m.state().x = (float) b[0] / width;
		m.state().y = (float) b[1] / height;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent click, double dx, double dy) {
		if (resizing != null) {
			int[] b = bounds(resizing);
			float d = (float) Math.hypot(click.x() - b[0], click.y() - b[1]);
			resizing.state().scale = Mth.clamp(Math.round(startScale * d / startDist * 20) / 20f, 0.5f, 3f);
			return true;
		}
		if (dragging == null) return super.mouseDragged(click, dx, dy);
		int[] b = bounds(dragging);
		int w = b[2] - b[0], h = b[3] - b[1];
		double x = Mth.clamp(click.x() - offX, 0, width - w);
		double y = Mth.clamp(click.y() - offY, 0, height - h);
		snapX = Math.abs(x + w / 2.0 - width / 2.0) < SNAP; if (snapX) x = width / 2.0 - w / 2.0;
		snapY = Math.abs(y + h / 2.0 - height / 2.0) < SNAP; if (snapY) y = height / 2.0 - h / 2.0;
		if (x < SNAP) x = 0; if (x > width - w - SNAP) x = width - w;
		if (y < SNAP) y = 0; if (y > height - h - SNAP) y = height - h;
		// snap to the edges and centres of the other modules, and sit flush next to them
		guideX = guideY = -1;
		double bestX = SNAP + 1, bestY = SNAP + 1, sx = x, sy = y;
		for (HudModule o : Modules.HUD) {
			if (o == dragging || !shown(o)) continue;
			int[] ob = bounds(o);
			double[][] cx = { { ob[0], ob[0] }, { ob[2] - w, ob[2] }, { ob[2] + 3, ob[2] + 1 }, { ob[0] - w - 3, ob[0] - 1 }, { (ob[0] + ob[2]) / 2.0 - w / 2.0, (ob[0] + ob[2]) / 2 } };
			for (double[] c : cx) { double d = Math.abs(x - c[0]); if (d < bestX) { bestX = d; sx = c[0]; guideX = (int) c[1]; } }
			double[][] cy = { { ob[1], ob[1] }, { ob[3] - h, ob[3] }, { ob[3] + 3, ob[3] + 1 }, { ob[1] - h - 3, ob[1] - 1 }, { (ob[1] + ob[3]) / 2.0 - h / 2.0, (ob[1] + ob[3]) / 2 } };
			for (double[] c : cy) { double d = Math.abs(y - c[0]); if (d < bestY) { bestY = d; sy = c[0]; guideY = (int) c[1]; } }
		}
		if (guideX >= 0 && !snapX) x = Mth.clamp(sx, 0, width - w); else guideX = -1;
		if (guideY >= 0 && !snapY) y = Mth.clamp(sy, 0, height - h); else guideY = -1;
		dragging.state().x = (float) (x / width);
		dragging.state().y = (float) (y / height);
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent click) {
		if (dragging != null || resizing != null) { dragging = resizing = null; snapX = snapY = false; guideX = guideY = -1; Config.save(); return true; }
		return super.mouseReleased(click);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double h, double v) {
		HudModule m = at(mx, my);
		if (m == null) return false;
		var s = m.state();
		s.scale = Mth.clamp(Math.round((s.scale + (float) v * 0.1f) * 10) / 10f, 0.5f, 3f);
		Config.save();
		return true;
	}

	@Override
	public void onClose() { Config.save(); minecraft.setScreen(parent); }
}
