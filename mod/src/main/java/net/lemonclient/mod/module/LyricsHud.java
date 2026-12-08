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
 * Lines are drawn in Plus Jakarta Sans Bold at the exact pixel size with a tight shadow, wrap instead of shrinking, and scroll smoothly.
 */
final class LyricsHud extends HudModule {
	private static final float W = 640, H = 150, LEAD_MS = 150;
	private static final String GAP = "•  •  •";
	private static final Path FILE = FabricLoader.getInstance().getGameDir().resolve("lemonclient-nowplaying.json");

	private long checkedAt, mtime;
	private boolean have, playing;
	private String title = "", artist = "", state = "none";
	private long pos, at;
	private long[] times = new long[0];
	private String[] texts = new String[0];

	private String trackKey = "";
	private float scroll;
	private long lastNanos, trackAt;

	LyricsHud() { super("lyrics", "Lyrics", "Synced lyrics for the song playing in Spotify or your browser", "music", Category.HUD, false, 0.35f, 0.66f); }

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
		// Entries shown as a list that scrolls; target is the entry that is being sung.
		String[] entries;
		float target;
		float dim = 1;
		if (!have && preview) {
			entries = new String[] { "Lyrics show here, line by line", "Play a song in Spotify or your browser" };
			target = 0;
		} else if (!"lyrics".equals(state) || times.length == 0) {
			entries = new String[] { title, artist };
			target = 0;
		} else {
			long t = pos + (playing ? now - at : 0) + (long) LEAD_MS;
			int i = -1;
			while (i + 1 < times.length && times[i + 1] <= t) i++;
			entries = new String[texts.length + 1];
			entries[0] = GAP;
			for (int j = 0; j < texts.length; j++) entries[j + 1] = texts[j].isEmpty() ? GAP : texts[j];
			target = i + 1;
			if (!playing) dim = 0.55f;
		}
		String key = title + "\u0000" + artist + "\u0000" + entries.length;
		long nanos = System.nanoTime();
		if (!key.equals(trackKey)) { trackKey = key; scroll = target; trackAt = now; }
		float dt = lastNanos == 0 ? 0 : Math.min(0.1f, (nanos - lastNanos) / 1e9f);
		lastNanos = nanos;
		// critically damped approach: quick start, soft landing, never overshoots
		scroll += (target - scroll) * (1 - (float) Math.exp(-dt * 9.0));
		if (Math.abs(target - scroll) < 0.001f) scroll = target;
		float fadeIn = Ui.easeOut((now - trackAt) / 400f);

		background(ctx, width(mc, preview), height(mc, preview));
		Config.ModuleState s = state();
		float sc = Modules.scale(this);
		Paint p = Paint.begin(ctx);
		ctx.getMatrices().scale(1f / sc, 1f / sc);
		float u = p.u * sc, cx = W * u / 2f, mid = H * u / 2f, maxW = (W - 24) * u;
		int px = Math.max(12, Math.min(Paint.FAMILY_MAX, Math.round(PX * u)));
		float lh = px * 1.22f, gap = px * 0.62f;

		// Long lines wrap to two rows instead of shrinking: the sung line is the one being read.
		int first = Math.max(0, (int) Math.floor(scroll) - 2), last = Math.min(entries.length - 1, (int) Math.ceil(scroll) + 2);
		String[][] rows = new String[entries.length][];
		float[] centre = new float[entries.length];
		float y = 0;
		for (int i = first; i <= last; i++) {
			rows[i] = wrap(p, entries[i], maxW, px);
			float h = rows[i].length * lh;
			centre[i] = y + h / 2f;
			y += h + gap;
		}
		int lo = Math.max(first, Math.min(last, (int) Math.floor(scroll))), hi = Math.min(last, lo + 1);
		float f = scroll - lo;
		float at = centre[lo] + (centre[hi] - centre[lo]) * f;
		float half = H * u / 2f;
		for (int i = first; i <= last; i++) {
			float d = Math.abs(i - scroll);
			float focus = Math.max(0, 1 - d);   // 1 on the sung line
			float cy = mid + centre[i] - at;
			float h = rows[i].length * lh;
			float edge = Math.max(0, Math.min(1, (half - Math.abs(cy - mid) - h / 2f + lh * 0.6f) / (lh * 0.9f)));
			float a = (0.55f + 0.45f * focus) * edge * dim * fadeIn;
			for (int r = 0; r < rows[i].length; r++)
				line(p, rows[i][r], cx, cy - h / 2f + lh * (r + 0.5f), px, s.color, a, focus * edge * dim * fadeIn, s.shadow);
		}
		p.end();
	}

	private static final float PX = 30;
	private static final String FAMILY = "lyric", FONT_FILE = "plusjakarta-bold.ttf";

	/** Greedy word wrap to at most two rows; the second row ends in an ellipsis if it still does not fit. */
	private static String[] wrap(Paint p, String s, float maxW, int px) {
		if (s == null || s.isEmpty()) return new String[] { "" };
		if (p.widthPx(FAMILY, s, px) <= maxW) return new String[] { s };
		String[] words = s.split(" ");
		StringBuilder a = new StringBuilder();
		int i = 0;
		for (; i < words.length; i++) {
			String next = a.length() == 0 ? words[i] : a + " " + words[i];
			if (a.length() > 0 && p.widthPx(FAMILY, next, px) > maxW) break;
			a.setLength(0); a.append(next);
		}
		if (i >= words.length) return new String[] { p.fitPx(FAMILY, a.toString(), maxW, px) };
		String rest = String.join(" ", java.util.Arrays.copyOfRange(words, i, words.length));
		if (p.widthPx(FAMILY, rest, px) > maxW) {
			// cut at a word, never inside one
			String[] rw = rest.split(" ");
			int n = rw.length;
			while (n > 1 && p.widthPx(FAMILY, String.join(" ", java.util.Arrays.copyOf(rw, n)) + "\u2026", px) > maxW) n--;
			rest = p.fitPx(FAMILY, String.join(" ", java.util.Arrays.copyOf(rw, n)).replaceAll("[,.;:]$", "") + "\u2026", maxW, px);
		}
		return new String[] { p.fitPx(FAMILY, a.toString(), maxW, px), rest };
	}

	/**
	 * One row, centred. A tight dark shadow keeps the edges readable on bright sky and snow; the sung
	 * line also gets a soft white bloom, kept faint so it never eats into the letters.
	 */
	private static void line(Paint p, String s, float cx, float cy, int px, int color, float a, float bloom, boolean glow) {
		if (s == null || s.isEmpty() || a < 0.02f) return;
		float w = p.widthPx(FAMILY, s, px);
		if (glow) {
			GlowText.draw(p.ctx, FONT_FILE, s, cx, cy, px, 0.24f, 0xFF000000, 0.32f * a * (0.4f + 0.6f * bloom));
			if (bloom > 0.05f) GlowText.draw(p.ctx, FONT_FILE, s, cx, cy, px, 0.55f, color, 0.30f * bloom);
		}
		p.textMidPx(FAMILY, s, cx - w / 2f, cy, px, Ui.alpha(color, a));
	}
}
