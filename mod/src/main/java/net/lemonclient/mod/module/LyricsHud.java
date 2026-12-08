package net.lemonclient.mod.module;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.lemonclient.mod.Config;
import net.lemonclient.mod.ui.GlowText;
import net.lemonclient.mod.ui.Paint;
import net.lemonclient.mod.ui.Ui;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Time-synced lyrics of the song playing on the computer. The launcher reads the song from
 * Windows, gets the lyrics from LRCLIB and writes them with the playback position to
 * lemonclient-nowplaying.json in the instance folder; this module only reads that file.
 * Lines are drawn in Inter at the exact pixel size with a soft glow and cross-fade into each other.
 */
final class LyricsHud extends HudModule {
	private static final float W = 440, H = 64, LEAD_MS = 150, FADE_MS = 320;
	private static final String GAP = "•  •  •";
	private static final Path FILE = FabricLoader.getInstance().getGameDir().resolve("lemonclient-nowplaying.json");

	private long checkedAt, mtime;
	private boolean have, playing;
	private String title = "", artist = "", state = "none";
	private long pos, at;
	private long[] times = new long[0];
	private String[] texts = new String[0];

	private String shown = null, previous = "";
	private long changedAt;

	LyricsHud() { super("lyrics", "Lyrics", "Synced lyrics for the song playing in Spotify or your browser", "music", Category.HUD, false, 0.38f, 0.70f); }

	@Override protected boolean defaultBackground() { return false; }

	private void poll() {
		long now = System.currentTimeMillis();
		if (now - checkedAt < 250) return;
		checkedAt = now;
		try {
			if (!Files.exists(FILE)) { have = false; return; }
			long m = Files.getLastModifiedTime(FILE).toMillis();
			if (m == mtime) return;
			JsonObject o = JsonParser.parseString(Files.readString(FILE)).getAsJsonObject();
			mtime = m;
			title = str(o, "title"); artist = str(o, "artist"); state = str(o, "state");
			playing = o.has("playing") && o.get("playing").getAsBoolean();
			pos = o.has("pos") ? o.get("pos").getAsLong() : 0;
			at = o.has("at") ? o.get("at").getAsLong() : now;
			JsonArray ls = o.has("lines") ? o.getAsJsonArray("lines") : new JsonArray();
			long[] t = new long[ls.size()];
			String[] x = new String[ls.size()];
			for (int i = 0; i < ls.size(); i++) { JsonArray l = ls.get(i).getAsJsonArray(); t[i] = l.get(0).getAsLong(); x[i] = l.get(1).getAsString(); }
			times = t; texts = x;
			have = true;
		} catch (Exception e) {
			// written while we read it: the next poll gets the whole file
		}
	}

	private static String str(JsonObject o, String k) { JsonElement e = o.get(k); return e == null || e.isJsonNull() ? "" : e.getAsString(); }

	private boolean visible(boolean preview) {
		if (preview) return true;
		poll();
		if (!have || System.currentTimeMillis() - at > 10_000 || title.isEmpty()) return false;
		return playing || "lyrics".equals(state);
	}

	private float guiScale(MinecraftClient mc) { return (float) mc.getWindow().getScaleFactor(); }

	@Override public int width(MinecraftClient mc, boolean preview) { return visible(preview) ? Math.round(Paint.unit() * W / guiScale(mc)) : 0; }
	@Override public int height(MinecraftClient mc, boolean preview) { return visible(preview) ? Math.round(Paint.unit() * H / guiScale(mc)) : 0; }

	@Override
	public void draw(DrawContext ctx, MinecraftClient mc, boolean preview) {
		if (!visible(preview)) return;
		long now = System.currentTimeMillis();
		String cur, next;
		float dim = 1;
		if (!have && preview) {
			cur = "Lyrics show here, line by line"; next = "Play a song in Spotify or your browser";
		} else if (!"lyrics".equals(state) || times.length == 0) {
			cur = title; next = artist;
		} else {
			long t = pos + (playing ? now - at : 0) + (long) LEAD_MS;
			int i = -1;
			while (i + 1 < times.length && times[i + 1] <= t) i++;
			cur = i < 0 || texts[i].isEmpty() ? GAP : texts[i];
			next = "";
			for (int j = i + 1; j < texts.length; j++) if (!texts[j].isEmpty()) { next = texts[j]; break; }
			if (!playing) dim = 0.5f;
		}
		if (!cur.equals(shown)) { previous = shown == null ? "" : shown; shown = cur; changedAt = now; }
		float k = Ui.easeOut((now - changedAt) / FADE_MS);

		background(ctx, width(mc, preview), height(mc, preview));
		Config.ModuleState s = state();
		float sc = Modules.scale(this);
		Paint p = Paint.begin(ctx);
		ctx.getMatrices().scale(1f / sc, 1f / sc);
		float u = p.u * sc, cx = W * u / 2f, lineY = 26 * u, nextY = 50 * u, maxW = (W - 24) * u, slide = 8 * u;
		boolean glow = s.shadow;
		line(p, previous, cx, lineY - k * slide, maxW, sc, s.color, (1 - k) * dim, glow);
		line(p, cur, cx, lineY + (1 - k) * slide, maxW, sc, s.color, k * dim, glow);
		float ns = 14 * sc;
		String n = p.fit(next, maxW, ns, false);
		if (!n.isEmpty()) {
			int col = Ui.alpha(s.color, 0.42f * k * dim);
			if (0.42f * k * dim > 0.02f) p.textCenteredMid(n, cx, nextY, ns, col, false);
		}
		p.end();
	}

	/** One lyric line, centred, shrunk a little if long, over a soft glow in the same colour. */
	private static void line(Paint p, String s, float cx, float cy, float maxW, float sc, int color, float a, boolean glow) {
		if (s == null || s.isEmpty() || a < 0.02f) return;
		float size = 22;
		while (size > 15 && p.width(s, size * sc, true) > maxW) size -= 1;
		s = p.fit(s, maxW, size * sc, true);
		float sz = size * sc;
		float x = cx - p.width(s, sz, true) / 2f;
		if (glow) GlowText.draw(p.ctx, s, x + p.width(s, sz, true) / 2f, cy, p.pxOf(sz), color, a * 0.7f);
		p.textMid(s, x, cy, sz, Ui.alpha(color, a), true);
	}
}
