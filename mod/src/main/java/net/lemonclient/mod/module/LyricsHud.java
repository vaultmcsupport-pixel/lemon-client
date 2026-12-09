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
	/** Word start times for a line when the lyrics carry them (enhanced LRC), else null and they are estimated. */
	private long[][] wordTimes = new long[0][];
	/** Playback clock: position minus wall time. Eased toward each new reading so words never jump back and forth. */
	private double base = Double.NaN;

	private String trackKey = "";
	private float scroll;
	private long lastNanos, trackAt;

	LyricsHud() { super("lyrics", "Lyrics", "Synced lyrics for the song playing in Spotify or your browser", "music", Category.HUD, false, 0.35f, 0.66f); }

	@Override protected boolean defaultBackground() { return false; }

	public static final Setting STYLE = new Setting("style", "layout-grid", "Style", 0, 1, 1, 0, "");
	/** Off: a line with no real word timing lights up whole, instead of guessing where each word falls. */
	public static final Setting GUESS = Module.toggle("guess", "Guess word timing on unsynced songs", false);
	@Override public java.util.List<Setting> settings() { return java.util.List.of(STYLE, GUESS); }
	@Override public String display(Setting st, float v) { return st == STYLE ? (v < 0.5f ? "Island" : "Scrolling") : null; }
	private boolean island() { return value(STYLE) < 0.5f; }

	// The island sits at the top centre until you move it.
	private static final float IW = 680, IH = 92;
	@Override public float x(int screenW) {
		if (!island() || !defaultPosition()) return super.x(screenW);
		return (screenW - Paint.unit() * IW / guiScale(MinecraftClient.getInstance())) / 2f;
	}
	@Override public float y(int screenH) { return island() && defaultPosition() ? 4 : super.y(screenH); }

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
			// The launcher re-reads the player every second. A small difference is eased out over the
			// next second; a big one (a seek, a new song) is taken at once.
			double nb = pos - at;
			base = Double.isNaN(base) || Math.abs(nb - base) > 600 || !playing ? nb : base + (nb - base) * 0.35;
			JsonArray ls = o.has("lines") ? o.getAsJsonArray("lines") : new JsonArray();
			long[] t = new long[ls.size()];
			String[] x = new String[ls.size()];
			long[][] w = new long[ls.size()][];
			for (int i = 0; i < ls.size(); i++) {
				JsonArray l = ls.get(i).getAsJsonArray(); t[i] = l.get(0).getAsLong(); x[i] = l.get(1).getAsString();
				if (l.size() > 2 && l.get(2).isJsonArray()) {
					JsonArray wa = l.get(2).getAsJsonArray();
					w[i] = new long[wa.size()];
					for (int j = 0; j < wa.size(); j++) w[i][j] = wa.get(j).getAsLong();
				}
			}
			// Lyrics only for English songs; any other language shows the song name instead.
			if (x.length > 0 && !english(x)) { t = new long[0]; x = new String[0]; w = new long[0][]; }
			else {
				int keep = 0;
				for (int i = 0; i < x.length; i++) if (GlowText.canShow(FONT_FILE, x[i])) { t[keep] = t[i]; x[keep] = x[i]; w[keep] = w[i]; keep++; }
				t = java.util.Arrays.copyOf(t, keep); x = java.util.Arrays.copyOf(x, keep); w = java.util.Arrays.copyOf(w, keep);
			}
			if (!GlowText.canShow(FONT_FILE, title)) title = GlowText.canShow(FONT_FILE, artist) && !artist.isBlank() ? artist : "Now playing";
			if (!GlowText.canShow(FONT_FILE, artist)) artist = "";
			times = t; texts = x; wordTimes = w;
			have = true;
		} catch (Exception e) {
			// written while we read it: the next poll gets the whole file
		}
	}

	// Common English words that are not also everyday words in Spanish, French, Portuguese, Italian or
	// German. Measured on real lyrics: English songs score 0.36 to 0.72, Spanish and Italian 0.16 or less.
	private static final java.util.Set<String> EN = java.util.Set.of(("i you the and to my it is that of your be we for what this do with all are know just love "
		+ "but like not when its was they can will up dont im oh got get one go now baby want make never feel time if say cause way need see "
		+ "from out only take how let back there here why who more would could think tell been were had has have heart night yeah ever every give "
		+ "our right where then them than too still again down over around tonight away life world nothing something gonna wanna youre ill ive "
		+ "thats theres cant wont didnt doesnt isnt aint about into through because should those these which while much many some any very "
		+ "really little good bad gotta call find keep look hold come came going said says real stay leave left hands eyes mind").split(" "));

	/** Share of common English words across all lines; letters only, accents folded. */
	static boolean english(String[] lines) {
		int n = 0, e = 0;
		for (String l : lines) {
			String f = java.text.Normalizer.normalize(l.toLowerCase(java.util.Locale.ROOT), java.text.Normalizer.Form.NFKD).replace("'", "");
			java.util.regex.Matcher m = java.util.regex.Pattern.compile("[a-z]+").matcher(f);
			// a word with letters outside a-z (Arabic, Korean...) still counts, as a non-English word
			for (String tok : f.split("\\s+")) if (tok.codePoints().anyMatch(Character::isLetter)) n++;
			while (m.find()) if (EN.contains(m.group())) e++;
		}
		return n > 0 && e >= n * 0.25f;
	}

	private long clock(long now) {
		double b = Double.isNaN(base) ? pos - at : base;
		return Math.round(playing ? b + now : pos) + (long) LEAD_MS;
	}

	/**
	 * How far each word of line i has been sung, 0..1. Uses real word times when the lyrics have them;
	 * otherwise the line's time is shared out by syllables, sung over a natural pace and not stretched
	 * across a long instrumental gap.
	 */
	private float[] wordFill(int i, long t) {
		String[] words = texts[i].trim().split("\\s+");
		float[] out = new float[words.length];
		long start = times[i], next = i + 1 < times.length ? times[i + 1] : start + 6000;
		long[] ws = i < wordTimes.length ? wordTimes[i] : null;
		boolean timed = ws != null && ws.length >= words.length;
		if (!timed && !on(GUESS)) return null; // whole line lit: honest, never visibly wrong
		long[] st = new long[words.length + 1];
		if (timed) {
			for (int j = 0; j < words.length; j++) st[j] = ws[j];
			st[words.length] = ws.length > words.length ? ws[words.length] : Math.min(next, st[words.length - 1] + 700);
		} else {
			int[] syl = new int[words.length];
			int total = 0;
			for (int j = 0; j < words.length; j++) { syl[j] = syllables(words[j]); total += syl[j]; }
			// singers hold the end of a line, so the last word gets extra time
			syl[words.length - 1] += 2; total += 2;
			// The line is sung across most of the time until the next line starts. Only when that gap is
			// far longer than anyone sings the line (an instrumental after it) is it cut short.
			long gap = next - start, slowest = total * 650L + 1500;
			long sung = gap <= slowest ? (long) (gap * 0.9) : slowest;
			long acc = 0;
			for (int j = 0; j < words.length; j++) { st[j] = start + sung * acc / Math.max(1, total); acc += syl[j]; }
			st[words.length] = start + sung;
		}
		for (int j = 0; j < words.length; j++) {
			long a = st[j], b = Math.max(a + 1, st[j + 1]);
			out[j] = Math.max(0, Math.min(1, (t - a) / (float) Math.min(b - a, 450)));
		}
		return out;
	}

	/** Rough syllable count: groups of vowels, at least one. */
	private static int syllables(String w) {
		int n = 0; boolean v = false;
		for (char ch : w.toLowerCase().toCharArray()) {
			boolean isV = "aeiouy".indexOf(ch) >= 0;
			if (isV && !v) n++;
			v = isV;
		}
		if (n > 1 && w.toLowerCase().endsWith("e") && !w.toLowerCase().endsWith("le")) n--;
		return Math.max(1, n);
	}

	private static String str(JsonObject o, String k) { JsonElement e = o.get(k); return e == null || e.isJsonNull() ? "" : e.getAsString(); }

	private boolean visible(boolean preview) {
		if (preview) return true;
		poll();
		if (!have || System.currentTimeMillis() - at > 10_000 || title.isEmpty()) return false;
		return playing || "lyrics".equals(state);
	}

	private float guiScale(MinecraftClient mc) { return (float) mc.getWindow().getScaleFactor(); }

	@Override public int width(MinecraftClient mc, boolean preview) { return visible(preview) ? Math.round(Paint.unit() * (island() ? IW : W) / guiScale(mc)) : 0; }
	@Override public int height(MinecraftClient mc, boolean preview) { return visible(preview) ? Math.round(Paint.unit() * (island() ? IH : H) / guiScale(mc)) : 0; }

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
			long t = clock(now);
			int i = -1;
			while (i + 1 < times.length && times[i + 1] <= t) i++;
			entries = new String[texts.length + 1];
			entries[0] = GAP;
			for (int j = 0; j < texts.length; j++) entries[j + 1] = texts[j].isEmpty() ? GAP : texts[j];
			target = i + 1;
			if (!playing) dim = 0.55f;
		}
		if (island()) { drawIsland(ctx, mc, preview, entries, Math.round(target), dim, now); return; }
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

	// ---------- island ----------
	private String isLine = "", isPrev = "", isSub = "";
	private long isAt;
	private float isW = -1, isV;
	private long isNanos;

	/**
	 * A black pill at the top of the screen, like a phone's island: the sung line big, the next one
	 * small under it, little bars that move while music plays. It springs to the width of the line,
	 * and lines slide up and cross-fade when they change.
	 */
	private void drawIsland(DrawContext ctx, MinecraftClient mc, boolean preview, String[] entries, int cur, float dim, long now) {
		String line, sub;
		float progress = -1;
		float[] fill = null;
		boolean lyrics = "lyrics".equals(state) && times.length > 0 && !(preview && !have);
		if (lyrics) {
			line = cur >= 0 && cur < entries.length ? entries[cur] : GAP;
			sub = cur + 1 < entries.length ? entries[cur + 1] : "";
			int i = cur - 1; // index in times
			long t = clock(now);
			if (i >= 0 && i + 1 < times.length) progress = Math.max(0, Math.min(1, (t - times[i]) / (float) Math.max(1, times[i + 1] - times[i])));
			if (i >= 0 && i < texts.length && !texts[i].isBlank()) fill = wordFill(i, t);
		} else { line = entries[0]; sub = entries.length > 1 ? entries[1] : ""; }
		if (!line.equals(isLine)) { isPrev = isLine; isLine = line; isAt = now; isScroll = 0; }
		isSub = sub;

		Config.ModuleState s = state();
		float sc = Modules.scale(this);
		Paint p = Paint.begin(ctx);
		ctx.getMatrices().scale(1f / sc, 1f / sc);
		float u = p.u * sc;
		int big = Math.max(12, Math.min(Paint.FAMILY_MAX, Math.round(25 * u))), small = Math.max(9, Math.min(36, Math.round(15 * u)));
		float boxW = IW * u, maxText = boxW - 110 * u;
		String shownSub = p.fitPx("ui", sub, maxText, small);
		float want = Math.max(Math.max(p.widthPx(FAMILY, line, big), p.widthPx("ui", shownSub, small)) + 104 * u, 200 * u);
		want = Math.min(want, boxW);

		// a spring, a touch under-damped so the pill settles with a small give
		long nanos = System.nanoTime();
		float dt = isNanos == 0 ? 0 : Math.min(0.05f, (nanos - isNanos) / 1e9f);
		isNanos = nanos;
		if (isW < 0) isW = want;
		isV += (want - isW) * 210 * dt;
		isV *= (float) Math.exp(-20 * dt);
		isW += isV * dt;

		float h = (sub.isEmpty() ? 58 : IH - 8) * u, w = isW, x = (boxW - w) / 2f, y = 2 * u, r = h / 2f;
		p.shadow(x, y, w, h, r, 18 * u, 90);
		p.panel(x, y, w, h, r, Ui.alpha(0xF5050506, dim < 1 ? 0.85f : 1f), 0x1CFFFFFF);

		// bars on the left, moving with the music
		int accent = Config.get.accent | 0xFF000000;
		float bx = x + 22 * u, bcy = y + h / 2f, bw = 3 * u;
		for (int i = 0; i < 4; i++) {
			float t = now / 1000f;
			float amp = playing ? 0.35f + 0.65f * (float) Math.abs(Math.sin(t * (5.1 + i * 1.7) + i * 1.3) * Math.sin(t * (2.3 + i * 0.9))) : 0.18f;
			float bh = (5 + 13 * amp) * u;
			p.rect(bx + i * (bw + 2.5f * u), bcy - bh / 2f, bw, bh, bw / 2f, Ui.alpha(accent, playing ? 1 : 0.5f));
		}

		// the line: the old one slides up and fades, the new one rises in
		float tx = x + 56 * u, textW = w - 80 * u;
		float k = Ui.easeOut((now - isAt) / 260f);
		float lineCy = sub.isEmpty() ? y + h / 2f : y + h * 0.40f;
		float slide = 10 * u;
		int col = s.color | 0xFF000000;
		// Long lines are never cut: they slide sideways so the word being sung stays in view.
		float fullW = p.widthPx(FAMILY, line, big);
		boolean scroll = fullW > textW;
		String cut = line;
		float space0 = p.widthPx(FAMILY, " ", big);
		if (scroll) {
			float target;
			if (fill != null) {
				String[] ws = line.trim().split("\\s+");
				float end = 0, acc = 0;
				for (int j = 0; j < ws.length; j++) {
					float ww = p.widthPx(FAMILY, ws[j], big);
					float f = j < fill.length ? fill[j] : 0;
					if (f > 0) end = acc + ww;
					acc += ww + space0;
				}
				target = end - textW + 28 * u;
			} else target = (fullW - textW) * Math.max(0, Math.min(1, (progress - 0.15f) / 0.6f));
			target = Math.max(0, Math.min(fullW - textW, target));
			isScroll += (target - isScroll) * Math.min(1, dt * 7);
		} else isScroll = 0;
		if (k < 1 && !isPrev.isEmpty()) {
			p.textMidPx(FAMILY, p.fitPx(FAMILY, isPrev, textW, big), tx, lineCy - slide * k, big, Ui.alpha(col, (1 - k) * (1 - k) * dim));
		}
		float ly = lineCy + slide * (1 - k);
		float lx = tx - isScroll;
		if (fill == null && scroll) {
			// no word timing: same sliding, words fade at the edges instead of being cut
			float wx = lx, edge = 14 * u;
			for (String wd : cut.trim().split("\\s+")) {
				float ww = p.widthPx(FAMILY, wd, big);
				float vis = Math.min(Math.min(1, (wx - tx + edge) / edge), Math.min(1, (tx + textW + edge - (wx + ww)) / edge));
				if (vis > 0.02f) p.textMidPx(FAMILY, wd, wx, ly, big, Ui.alpha(col, k * dim * vis));
				wx += ww + space0;
			}
		} else if (fill == null) {
			if (s.shadow && k > 0.3f && !scroll) GlowText.draw(p.ctx, FONT_FILE, cut, tx + p.widthPx(FAMILY, cut, big) / 2f, lineCy, big, 0.5f, accent, 0.16f * k * dim);
			p.textMidPx(FAMILY, cut, lx, ly, big, Ui.alpha(col, k * dim));
		} else {
			// word by word: sung words are lit, the word being sung fills in and glows, the rest wait dimmed
			String[] words = cut.trim().split("\\s+");
			float wx = lx, space = space0;
			for (int j = 0; j < words.length; j++) {
				if (words[j].isEmpty()) continue;
				float f = j < fill.length ? fill[j] : 0;
				float ww = p.widthPx(FAMILY, words[j], big);
				boolean singing = f > 0 && f < 1 || (f >= 1 && (j + 1 >= fill.length || fill[j + 1] <= 0));
				if (s.shadow && singing && k > 0.3f) GlowText.draw(p.ctx, FONT_FILE, words[j], wx + ww / 2f, ly, big, 0.5f, accent, 0.28f * k * dim * Math.max(0.4f, f));
				float edge = 14 * u, vis = Math.min(Math.min(1, (wx - tx + edge) / edge), Math.min(1, (tx + textW + edge - (wx + ww)) / edge));
				if (vis <= 0.02f) { wx += ww + space; continue; }
				int c = f >= 1 ? col : Ui.mix(0xFF5E5E66, col, f);
				c = Ui.alpha(c, vis);
				p.textMidPx(FAMILY, words[j], wx, ly - 1.5f * u * (singing ? (float) Math.sin(Math.PI * Math.min(1, f)) : 0), big, Ui.alpha(c, k * dim));
				wx += ww + space;
			}
		}
		if (!sub.isEmpty())
			p.textMidPx("ui", p.fitPx("ui", shownSub, textW, small), tx, y + h * 0.72f + slide * 0.5f * (1 - k), small, Ui.alpha(0xFF9A9AA2, (0.4f + 0.6f * k) * dim));

		// how far through the line we are, as a hairline along the bottom
		if (progress >= 0) {
			float px1 = x + r, pw = (w - r * 2);
			p.rect(px1, y + h - 3 * u, pw, 1.5f * u, 0, 0x14FFFFFF);
			p.rect(px1, y + h - 3 * u, pw * progress, 1.5f * u, 0, Ui.alpha(accent, 0.8f * dim));
		}
		p.end();
	}

	private float isScroll;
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
