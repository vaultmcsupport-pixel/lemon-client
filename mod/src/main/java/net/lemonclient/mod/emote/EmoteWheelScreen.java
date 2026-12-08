package net.lemonclient.mod.emote;

import net.lemonclient.mod.Config;
import net.lemonclient.mod.LemonClient;
import net.lemonclient.mod.ui.Paint;
import net.lemonclient.mod.ui.Ui;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import net.minecraft.util.Util;
import net.minecraft.util.math.MathHelper;

/**
 * A round wheel split into eight segments. Hold the emote key, point, let go; or tap the key and click.
 * The centre stops the current emote.
 */
public class EmoteWheelScreen extends Screen {
	private static final String[] ICONS = { "hand", "hand-metal", "party-popper", "music", "thumbs-up", "frown", "circle-help", "pointer" };
	private static final int SEG = 0xE01A1A1C, SEG_HOVER = 0xF0262628, TEXT = 0xFFEDEDED, TEXT2 = 0xFFA1A1A6, MUTED = 0xFF85858B, ON_ACCENT = 0xFF16150F;
	private static final float OUTER = 210, INNER = 84, GAP = 6;
	private final long openedAt = Util.getMeasuringTimeMs();
	private int selected = -1;
	private final float[] glow = new float[Emote.values().length];
	private float centreGlow;

	public EmoteWheelScreen() { super(Text.literal("Emotes")); }

	@Override public boolean shouldPause() { return false; }

	@Override
	public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {
		float open = Ui.easeOut((Util.getMeasuringTimeMs() - openedAt) / 160f);
		ctx.fill(0, 0, width, height, Ui.alpha(0x66000000, open));
	}

	@Override
	public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
		float open = Ui.easeOut((Util.getMeasuringTimeMs() - openedAt) / 180f);
		Paint p = Paint.begin(ctx);
		float cx = Math.round(p.w / 2f), cy = Math.round(p.h / 2f);
		float outer = p.d(OUTER), inner = p.d(INNER);
		Emote[] all = Emote.values();
		selected = pick(p.mx(mouseX) - cx, p.mx(mouseY) - cy, inner, all.length);
		int accent = Config.get.accent | 0xFF000000;

		p.shadow(cx - outer, cy - outer, outer * 2, outer * 2, outer, p.d(36), (int) (110 * open));
		for (int i = 0; i < all.length; i++) {
			glow[i] = Ui.approach(glow[i], i == selected ? 1 : 0, 1 / 60f, 18f);
			float g = glow[i];
			boolean playing = Emotes.current() == all[i];
			int fill = Ui.mix(SEG, accent, g);
			p.segment(cx, cy, outer, inner, all.length, i, p.d(GAP), Ui.alpha(fill, open));
			double a = -Math.PI / 2 + i * (Math.PI * 2 / all.length);
			float mid = (outer + inner) / 2f;
			float ix = cx + (float) Math.cos(a) * mid, iy = cy + (float) Math.sin(a) * mid;
			int fg = Ui.mix(playing ? accent : TEXT2, ON_ACCENT, g);
			p.icon(ICONS[i], ix, iy - p.d(11), 26, Ui.alpha(fg, open));
			p.textCenteredMid(all[i].label, ix, iy + p.d(19), 14, Ui.alpha(Ui.mix(playing ? accent : TEXT, ON_ACCENT, g), open), true);
		}

		centreGlow = Ui.approach(centreGlow, selected == -1 ? 1 : 0, 1 / 60f, 18f);
		float cr = inner - p.d(GAP);
		p.circle(cx, cy, cr, Ui.alpha(Ui.mix(SEG, SEG_HOVER, centreGlow), open));
		p.circleRing(cx, cy, cr, Ui.alpha(0x1FFFFFFF, open));
		boolean stopping = Emotes.current() != null;
		p.icon(stopping ? "square" : "x", cx, cy - p.d(9), 20, Ui.alpha(Ui.mix(TEXT2, TEXT, centreGlow), open));
		p.textCenteredMid(stopping ? "Stop" : "Close", cx, cy + p.d(15), 12, Ui.alpha(MUTED, open), false);

		String hint = "Release " + LemonClient.emoteKey.getBoundKeyLocalizedText().getString() + " or click to play. Only you see your emotes";
		p.textCenteredMid(hint, cx, cy + outer + p.d(32), 13, Ui.alpha(TEXT2, open), false);
		p.end();
	}

	private static int pick(double dx, double dy, double inner, int n) {
		if (Math.hypot(dx, dy) < inner) return -1;
		double a = Math.atan2(dy, dx) + Math.PI / 2; // 0 at the top, clockwise
		double step = Math.PI * 2 / n;
		int i = (int) Math.floor(MathHelper.floorMod(a + step / 2, Math.PI * 2) / step);
		return Math.min(i, n - 1);
	}

	private void choose() {
		Emote[] all = Emote.values();
		int pick = selected;
		client.setScreen(null);
		if (pick >= 0) Emotes.play(all[pick]);
		else if (Emotes.current() != null) Emotes.stop();
	}

	@Override
	public boolean keyReleased(KeyInput input) {
		if (LemonClient.emoteKey.matchesKey(input)) {
			if (Util.getMeasuringTimeMs() - openedAt > 250) choose();
			return true;
		}
		return super.keyReleased(input);
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		if (click.button() == 0) {
			// use the click position itself, in case no frame has rendered since the mouse moved
			var win = client.getWindow();
			float gs = (float) win.getScaleFactor();
			float u = Math.max(0.75f, Math.min(1.8f, Math.min(win.getFramebufferHeight() / 1000f, win.getFramebufferWidth() / 1780f)));
			selected = pick(click.x() * gs - Math.round(win.getFramebufferWidth() / 2f), click.y() * gs - Math.round(win.getFramebufferHeight() / 2f), INNER * u, Emote.values().length);
			choose();
			return true;
		}
		if (click.button() == 1) { close(); return true; }
		return super.mouseClicked(click, doubled);
	}
}
