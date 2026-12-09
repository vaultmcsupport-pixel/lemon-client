package net.lemonclient.mod.ui;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A real soft glow behind a line of text. Minecraft samples glyphs with nearest filtering, so
 * stacking copies of the text only makes an outline. Instead the line is drawn once with Java's
 * own renderer from the same Inter file, blurred, and kept as a texture until it is pushed out.
 */
public final class GlowText {
	private record Glow(Identifier id, int w, int h, int ox, int oy) {}

	private static final int MAX = 96;
	private static final Map<String, Glow> CACHE = new LinkedHashMap<>(64, 0.75f, true);
	private static final Map<String, Font> FONTS = new java.util.HashMap<>();
	private static int serial;

	private GlowText() {}

	private static Font font(String file) throws Exception {
		Font f = FONTS.get(file);
		if (f == null) {
			try (InputStream in = GlowText.class.getResourceAsStream("/assets/lemonclient/font/" + file)) {
				f = Font.createFont(Font.TRUETYPE_FONT, in);
			}
			FONTS.put(file, f);
		}
		return f;
	}

	/** True when every visible character of s has a glyph in the font, so it will not show as boxes. */
	public static boolean canShow(String file, String s) {
		try {
			Font f = font(file);
			for (int i = 0; i < s.length(); ) {
				int cp = s.codePointAt(i);
				i += Character.charCount(cp);
				if (Character.isWhitespace(cp) || Character.getType(cp) == Character.FORMAT) continue;
				if (!f.canDisplay(cp)) return false;
			}
			return true;
		} catch (Exception e) { return true; }
	}

	/**
	 * Draws the glow for text whose capitals are vertically centred on cy, horizontally centred on
	 * cx, at px pixels. Coordinates are screen pixels (inside Paint.begin).
	 */
	public static void draw(DrawContext ctx, String file, String text, float cx, float cy, int px, float spread, int color, float alpha) {
		if (alpha < 0.02f || text.isBlank()) return;
		Glow g = get(file, text, px, spread);
		if (g == null) return;
		ctx.drawTexture(RenderPipelines.GUI_TEXTURED, g.id, Math.round(cx) - g.ox, Math.round(cy) - g.oy, 0, 0, g.w, g.h, g.w, g.h, Ui.alpha(color, alpha));
	}

	private static Glow get(String file, String text, int px, float spread) {
		String key = file + "|" + px + "|" + spread + "|" + text;
		Glow g = CACHE.get(key);
		if (g != null) return g;
		try {
			g = make(file, text, px, spread);
		} catch (Throwable t) {
			g = null;
		}
		if (g != null) {
			CACHE.put(key, g);
			if (CACHE.size() > MAX) {
				var it = CACHE.entrySet().iterator();
				Glow old = it.next().getValue();
				it.remove();
				MinecraftClient.getInstance().getTextureManager().destroyTexture(old.id);
			}
		}
		return g;
	}

	private static Glow make(String file, String text, int px, float spread) throws Exception {
		Font f = font(file).deriveFont((float) px);
		int blur = Math.max(3, Math.round(px * spread));
		int margin = blur * 3;
		BufferedImage probe = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
		Graphics2D pg = probe.createGraphics();
		pg.setFont(f);
		int tw = (int) Math.ceil(pg.getFontMetrics().getStringBounds(text, pg).getWidth());
		pg.dispose();
		int w = tw + margin * 2, h = Math.round(px * 1.4f) + margin * 2;
		int baseline = margin + Math.round(px * 1.0f);
		BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
		g.setFont(f);
		g.setColor(java.awt.Color.WHITE);
		g.drawString(text, margin, baseline);
		g.dispose();

		// three box blurs approximate a Gaussian
		int[] a = new int[w * h];
		for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) a[y * w + x] = img.getRGB(x, y) >>> 24;
		int r = Math.max(1, blur / 2);
		for (int pass = 0; pass < 3; pass++) { a = boxH(a, w, h, r); a = boxV(a, w, h, r); }

		NativeImage out = new NativeImage(w, h, true);
		for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
			int v = Math.min(255, Math.round(a[y * w + x] * 1.8f));
			out.setColorArgb(x, y, (v << 24) | 0xFFFFFF);
		}
		Identifier id = Identifier.of("lemonclient", "gen/glow_" + (serial++));
		MinecraftClient.getInstance().getTextureManager().registerTexture(id, new NativeImageBackedTexture(id::toString, out));
		// anchor: horizontal centre of the text, vertical centre of the capitals
		int ox = margin + tw / 2;
		int oy = baseline - Math.round(0.7275f * px / 2f);
		return new Glow(id, w, h, ox, oy);
	}

	private static int[] boxH(int[] src, int w, int h, int r) {
		int[] dst = new int[src.length];
		int n = r * 2 + 1;
		for (int y = 0; y < h; y++) {
			int sum = 0, row = y * w;
			for (int x = -r; x <= r; x++) sum += src[row + Math.min(w - 1, Math.max(0, x))];
			for (int x = 0; x < w; x++) {
				dst[row + x] = sum / n;
				sum += src[row + Math.min(w - 1, x + r + 1)] - src[row + Math.max(0, x - r)];
			}
		}
		return dst;
	}

	private static int[] boxV(int[] src, int w, int h, int r) {
		int[] dst = new int[src.length];
		int n = r * 2 + 1;
		for (int x = 0; x < w; x++) {
			int sum = 0;
			for (int y = -r; y <= r; y++) sum += src[Math.min(h - 1, Math.max(0, y)) * w + x];
			for (int y = 0; y < h; y++) {
				dst[y * w + x] = sum / n;
				sum += src[Math.min(h - 1, y + r + 1) * w + x] - src[Math.max(0, y - r) * w + x];
			}
		}
		return dst;
	}
}
