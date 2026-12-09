package net.lemonclient.mod.module;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.lemonclient.mod.LemonClient;
import net.lemonclient.mod.ui.Ui;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The song playing on the computer: cover, title, artist and a progress bar. The launcher writes
 * lemonclient-nowplaying.json and lemonclient-cover.png into the instance folder; this only reads them.
 * Play, pause, next and previous go back through the launcher (lemonclient-media-cmd), by key or by
 * clicking the buttons while chat is open.
 */
public final class MediaHud extends HudModule {
	private static final Path DIR = FabricLoader.getInstance().getGameDir();
	private static final Path FILE = DIR.resolve("lemonclient-nowplaying.json"), COVER = DIR.resolve("lemonclient-cover.png");
	private static final Identifier TEX = LemonClient.id("media_cover");
	private static final int C = 36;
	static final String G = "Look", K = "Controls";
	static final Setting WIDTH = Module.slider("width", "Width", 130, 260, 2, 168, " px").in(G);
	static final Setting COVER_ON = Module.toggle("cover", "Cover art", true).in(G);
	static final Setting PROGRESS = Module.toggle("progress", "Progress bar", true).in(G);
	static final Setting TIMES = Module.toggle("times", "Times", true).in(G);
	static final Setting ARTIST = Module.toggle("artist", "Artist", true).in(G);
	static final Setting BUTTONS = Module.toggle("buttons", "Play, back and skip buttons", true).in(K);
	static final Setting KEY_PLAY = Module.key("keyplay", "Play or pause key", -1).in(K);
	static final Setting KEY_NEXT = Module.key("keynext", "Next song key", -1).in(K);
	static final Setting KEY_PREV = Module.key("keyprev", "Previous song key", -1).in(K);
	public static MediaHud INSTANCE;
	private final boolean[] keyDown = new boolean[3];
	private long pressedAt; private int pressed = -1;

	private long checkedAt, mtime, coverTime;
	private boolean have, playing, hasCover;
	private String title = "", artist = "";
	private long pos, at, dur;

	@Override public java.util.List<Setting> settings() { return java.util.List.of(WIDTH, COVER_ON, PROGRESS, TIMES, ARTIST, BUTTONS, KEY_PLAY, KEY_NEXT, KEY_PREV); }

	private int W() { return Math.round(value(WIDTH)); }
	private int H() { return on(BUTTONS) ? 60 : 44; }

	/** Sends play/pause ("toggle"), "next" or "prev" to the launcher, which tells Windows. */
	void send(String cmd) {
		try { Files.writeString(DIR.resolve("lemonclient-media-cmd"), cmd); } catch (Exception e) { LemonClient.LOG.warn("media command failed", e); }
		pressed = cmd.equals("prev") ? 0 : cmd.equals("toggle") ? 1 : 2; pressedAt = System.currentTimeMillis();
		if (cmd.equals("toggle") && have) { pos = pos + (playing ? System.currentTimeMillis() - at : 0); at = System.currentTimeMillis(); playing = !playing; }
		net.lemonclient.mod.ui.Sfx.play(net.lemonclient.mod.ui.Sfx.CLICK);
	}

	public void tick(MinecraftClient mc) {
		if (!enabled()) return;
		Setting[] ks = { KEY_PREV, KEY_PLAY, KEY_NEXT };
		String[] cmds = { "prev", "toggle", "next" };
		for (int i = 0; i < 3; i++) {
			int k = keyOf(ks[i]);
			boolean d = k >= 0 && mc.currentScreen == null && net.minecraft.client.util.InputUtil.isKeyPressed(mc.getWindow(), k);
			if (d && !keyDown[i]) send(cmds[i]);
			keyDown[i] = d;
		}
	}

	/** Clicks on the buttons while chat is open. x,y in GUI pixels. */
	public boolean click(MinecraftClient mc, double x, double y) {
		if (!enabled() || !on(BUTTONS) || !visible(false)) return false;
		int sw = mc.getWindow().getScaledWidth(), sh = mc.getWindow().getScaledHeight();
		float[] p = Modules.position(mc, this, sw, sh, false);
		float sc = Modules.scale(this);
		double lx = (x - p[0]) / sc, ly = (y - p[1]) / sc;
		int by = H() - 9;
		if (ly < by - 7 || ly > by + 7) return false;
		int tx = on(COVER_ON) ? 4 + C + 6 : 6, cx = tx + (W() - tx - 5) / 2;
		String[] cmds = { "prev", "toggle", "next" };
		for (int i = 0; i < 3; i++) if (Math.abs(lx - (cx + (i - 1) * 22)) <= 9) { send(cmds[i]); return true; }
		return false;
	}

	MediaHud() { super("media", "Now playing", "The song playing in Spotify or your browser, with cover and progress", "music", Category.HUD, false, 0.92f, 0.25f); }

	{ INSTANCE = this; }
	@Override protected boolean defaultBackground() { return true; }

	private void poll() {
		long now = System.currentTimeMillis();
		if (now - checkedAt < 250) return;
		checkedAt = now;
		try {
			if (!Files.exists(FILE)) { have = false; return; }
			long m = Files.getLastModifiedTime(FILE).toMillis();
			if (m != mtime) {
				JsonObject o = JsonParser.parseString(Files.readString(FILE)).getAsJsonObject();
				mtime = m;
				title = o.has("title") ? o.get("title").getAsString() : "";
				artist = o.has("artist") ? o.get("artist").getAsString() : "";
				playing = o.has("playing") && o.get("playing").getAsBoolean();
				pos = o.has("pos") ? o.get("pos").getAsLong() : 0;
				at = o.has("at") ? o.get("at").getAsLong() : now;
				dur = o.has("dur") ? o.get("dur").getAsLong() : 0;
				have = true;
			}
			long ct = Files.exists(COVER) ? Files.getLastModifiedTime(COVER).toMillis() : 0;
			if (ct != coverTime) {
				coverTime = ct;
				hasCover = false;
				if (ct != 0) try (InputStream in = Files.newInputStream(COVER)) {
					NativeImage img = NativeImage.read(in);
					MinecraftClient.getInstance().getTextureManager().registerTexture(TEX, new NativeImageBackedTexture(TEX::toString, img));
					hasCover = true;
				}
			}
		} catch (Exception e) {
			// written while we read it: the next poll gets the whole file
		}
	}

	private boolean visible(boolean preview) {
		if (preview) return true;
		poll();
		return have && !title.isEmpty() && System.currentTimeMillis() - at < 10_000;
	}

	@Override public int width(MinecraftClient mc, boolean preview) { return visible(preview) ? W() : 0; }
	@Override public int height(MinecraftClient mc, boolean preview) { return visible(preview) ? H() : 0; }

	private void buttons(DrawContext ctx, int cx, int cy, int col) {
		boolean flash = System.currentTimeMillis() - pressedAt < 180;
		for (int i = 0; i < 3; i++) {
			int bx = cx + (i - 1) * 22;
			if (flash && pressed == i) Ui.round(ctx, bx - 9, cy - 7, bx + 9, cy + 7, 4, 0x40FFFFFF);
			int c = i == 1 ? col | 0xFF000000 : Ui.alpha(col, 0.75f);
			if (i == 1) {
				if (playing) { ctx.fill(bx - 3, cy - 4, bx - 1, cy + 4, c); ctx.fill(bx + 1, cy - 4, bx + 3, cy + 4, c); }
				else for (int k = 0; k < 7; k++) ctx.fill(bx - 2 + k, cy - 4 + k / 2 + (k > 0 ? 0 : 0), bx - 1 + k, cy + 4 - k / 2, c);
			} else {
				int dir = i == 0 ? -1 : 1;
				// two small triangles and a bar: previous or next track
				for (int k = 0; k < 4; k++) {
					ctx.fill(bx + dir * (k - 2) - (dir < 0 ? 1 : 0), cy - 3 + k, bx + dir * (k - 2) + (dir < 0 ? 0 : 1), cy + 4 - k, c);
					ctx.fill(bx + dir * (k + 1) - (dir < 0 ? 1 : 0), cy - 3 + k, bx + dir * (k + 1) + (dir < 0 ? 0 : 1), cy + 4 - k, c);
				}
				int barX = bx + dir * 5;
				ctx.fill(Math.min(barX, barX + dir), cy - 3, Math.max(barX, barX + dir), cy + 4, c);
			}
		}
	}

	private static String time(long ms) { long s = Math.max(0, ms) / 1000; return s / 60 + ":" + String.format("%02d", s % 60); }

	@Override
	public void draw(DrawContext ctx, MinecraftClient mc, boolean preview) {
		if (!visible(preview)) return;
		boolean sample = !have || title.isEmpty();
		String t = sample ? "Song title" : title, a = sample ? "Artist" : artist;
		long d = sample ? 200_000 : dur;
		long p = sample ? 74_000 : pos + (playing ? System.currentTimeMillis() - at : 0);
		if (d > 0) p = Math.min(p, d);
		var s = state();
		var tr = mc.textRenderer;
		int W = W(), H = H();
		if (s.background) Ui.round(ctx, 0, 0, W, H, 5, 0x88000000);
		boolean cov = on(COVER_ON);
		int x = cov ? 4 + C + 6 : 6;
		if (cov) {
			if (hasCover && !sample) ctx.drawTexture(RenderPipelines.GUI_TEXTURED, TEX, 4, 4, 0, 0, C, C, C, C, C, C);
			else Ui.round(ctx, 4, 4, 4 + C, 4 + C, 3, 0x33FFFFFF);
		}
		int room = W - x - 5;
		ctx.drawText(tr, tr.trimToWidth(t, room), x, 7, s.color, s.shadow);
		if (on(ARTIST)) ctx.drawText(tr, tr.trimToWidth(a, room), x, 18, Ui.alpha(s.color, 0.6f), s.shadow);
		int by = on(BUTTONS) ? 30 : 33, bw = room;
		if (on(PROGRESS)) {
			ctx.fill(x, by, x + bw, by + 2, 0x40FFFFFF);
			if (d > 0) ctx.fill(x, by, x + Math.round(bw * (p / (float) d)), by + 2, Modules.accent() | 0xFF000000);
		}
		if (on(BUTTONS)) buttons(ctx, x + room / 2, H - 9, s.color);
		if (cov && !playing && !sample && !on(BUTTONS)) {
			// paused: two small bars over the cover
			ctx.fill(4 + C / 2 - 5, 4 + C / 2 - 6, 4 + C / 2 - 2, 4 + C / 2 + 6, 0xDDFFFFFF);
			ctx.fill(4 + C / 2 + 2, 4 + C / 2 - 6, 4 + C / 2 + 5, 4 + C / 2 + 6, 0xDDFFFFFF);
		}
		if (d > 0 && on(TIMES)) {
			ctx.getMatrices().pushMatrix();
			ctx.getMatrices().translate(x, by + 4);
			ctx.getMatrices().scale(0.6f, 0.6f);
			ctx.drawText(tr, time(p), 0, 0, Ui.alpha(s.color, 0.6f), false);
			String e = time(d);
			ctx.drawText(tr, e, Math.round(bw / 0.6f) - tr.getWidth(e), 0, Ui.alpha(s.color, 0.6f), false);
			ctx.getMatrices().popMatrix();
		}
	}
}
