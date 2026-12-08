package net.lemonclient.mod.ui;

import net.lemonclient.mod.Config;
import net.lemonclient.mod.module.HudModule;
import net.lemonclient.mod.module.Modules;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;

/** Drag enabled HUD modules around. Snaps to the screen edges and centre lines. */
public class HudEditorScreen extends Screen {
	private static final int SNAP = 4;
	private final Screen parent;
	private HudModule dragging;
	private double offX, offY;
	private boolean snapX, snapY;

	public HudEditorScreen(Screen parent) {
		super(Text.literal("Edit HUD"));
		this.parent = parent;
	}

	@Override public boolean shouldPause() { return false; }

	@Override
	public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {
		ctx.fill(0, 0, width, height, 0x55000000);
	}

	@Override
	public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
		int accent = Config.get.accent;
		if (dragging != null) {
			if (snapX) ctx.fill(width / 2, 0, width / 2 + 1, height, Ui.alpha(accent, 0.6f));
			if (snapY) ctx.fill(0, height / 2, width, height / 2 + 1, Ui.alpha(accent, 0.6f));
		}
		for (HudModule m : Modules.HUD) {
			if (!m.enabled()) continue;
			Modules.draw(ctx, client, m, width, height, true);
			int[] b = bounds(m);
			boolean hov = Ui.inside(mouseX, mouseY, b[0], b[1], b[2], b[3]);
			Ui.outline(ctx, b[0] - 2, b[1] - 2, b[2] + 2, b[3] + 2, 3, m == dragging ? accent : hov ? 0xCCFFFFFF : 0x55FFFFFF);
		}
		String tip = "Drag modules to move them. Scroll over one to resize. Esc to go back";
		int tw = textRenderer.getWidth(tip);
		Ui.round(ctx, (width - tw) / 2 - 8, height - 28, (width + tw) / 2 + 8, height - 12, 5, 0xCC141416);
		ctx.drawText(textRenderer, tip, (width - tw) / 2, height - 24, 0xFFEDEDED, false);
	}

	private int[] bounds(HudModule m) {
		Config.ModuleState s = m.state();
		float sc = MathHelper.clamp(s.scale, 0.5f, 3f);
		int w = Math.round(m.width(client, true) * sc), h = Math.round(m.height(client, true) * sc);
		int x = Math.round(MathHelper.clamp(m.x(width), 0, Math.max(0, width - w)));
		int y = Math.round(MathHelper.clamp(m.y(height), 0, Math.max(0, height - h)));
		return new int[] { x, y, x + w, y + h };
	}

	private HudModule at(double mx, double my) {
		for (int i = Modules.HUD.size() - 1; i >= 0; i--) {
			HudModule m = Modules.HUD.get(i);
			if (!m.enabled()) continue;
			int[] b = bounds(m);
			if (Ui.inside(mx, my, b[0] - 2, b[1] - 2, b[2] + 2, b[3] + 2)) return m;
		}
		return null;
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		HudModule m = at(click.x(), click.y());
		if (m != null && click.button() == 0) {
			int[] b = bounds(m);
			dragging = m; offX = click.x() - b[0]; offY = click.y() - b[1];
			return true;
		}
		return super.mouseClicked(click, doubled);
	}

	@Override
	public boolean mouseDragged(Click click, double dx, double dy) {
		if (dragging == null) return super.mouseDragged(click, dx, dy);
		int[] b = bounds(dragging);
		int w = b[2] - b[0], h = b[3] - b[1];
		double x = MathHelper.clamp(click.x() - offX, 0, width - w);
		double y = MathHelper.clamp(click.y() - offY, 0, height - h);
		snapX = Math.abs(x + w / 2.0 - width / 2.0) < SNAP; if (snapX) x = width / 2.0 - w / 2.0;
		snapY = Math.abs(y + h / 2.0 - height / 2.0) < SNAP; if (snapY) y = height / 2.0 - h / 2.0;
		if (x < SNAP) x = 0; if (x > width - w - SNAP) x = width - w;
		if (y < SNAP) y = 0; if (y > height - h - SNAP) y = height - h;
		dragging.state().x = (float) (x / width);
		dragging.state().y = (float) (y / height);
		return true;
	}

	@Override
	public boolean mouseReleased(Click click) {
		if (dragging != null) { dragging = null; snapX = snapY = false; Config.save(); return true; }
		return super.mouseReleased(click);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double h, double v) {
		HudModule m = at(mx, my);
		if (m == null) return false;
		var s = m.state();
		s.scale = MathHelper.clamp(Math.round((s.scale + (float) v * 0.1f) * 10) / 10f, 0.5f, 3f);
		Config.save();
		return true;
	}

	@Override
	public void close() { Config.save(); client.setScreen(parent); }
}
