package net.lemonclient.mod.ui;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.text.MutableText;
import net.minecraft.text.Style;
import net.minecraft.text.StyleSpriteSource;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.HashMap;
import java.util.Map;

/**
 * Draws Lemon screens at the monitor's real resolution, with nothing scaled:
 * the matrix is 1 / guiScale so one unit is one screen pixel, text uses Inter rasterised at the
 * exact pixel size (Minecraft samples glyphs with nearest filtering, so scaled text looks jagged),
 * and rounded shapes come from anti-aliased textures generated for the exact radius.
 * Sizes are given in design pixels and multiplied by u, which follows the window size.
 */
public final class Paint {
	public static final Identifier LOGO = Identifier.of("lemonclient", "textures/logo.png");
	private static final int MIN_PX = 9, MAX_PX = 36;

	private static final Map<String, Integer> ICON = new HashMap<>();
	static {
		String[][] table = {
			{ "gauge", "57791" }, { "mouse-pointer-click", "57632" }, { "keyboard", "57988" }, { "map-pin", "57617" },
			{ "compass", "57499" }, { "wifi", "57774" }, { "wind", "57776" }, { "clock", "57479" }, { "shield", "57688" },
			{ "flask-conical", "57557" }, { "cpu", "57513" }, { "sun", "57720" }, { "trees", "58101" }, { "globe", "57576" },
			{ "ruler", "57675" }, { "swords", "58036" }, { "drumstick", "57947" }, { "lightbulb", "57794" },
			{ "crosshair", "57516" }, { "target", "57728" }, { "heart", "57586" }, { "timer", "57824" }, { "zap", "57780" },
			{ "footprints", "58297" }, { "person-standing", "57886" }, { "layout-grid", "57599" }, { "smile", "57700" },
			{ "puzzle", "58012" }, { "settings", "57684" }, { "search", "57681" }, { "move", "57633" },
			{ "chevron-left", "57454" }, { "x", "57778" }, { "palette", "57821" }, { "hand", "57815" }, { "music", "57634" },
			{ "party-popper", "58179" }, { "thumbs-up", "57738" }, { "frown", "57563" }, { "circle-help", "57474" },
			{ "pointer", "57832" }, { "hand-metal", "57900" }, { "sliders-horizontal", "58010" }, { "refresh-ccw", "57668" },
			{ "eye", "57530" }, { "layers", "58665" }, { "sparkles", "58386" }, { "activity", "57400" }, { "box", "57441" },
			{ "power", "57664" }, { "square", "57703" }, { "banknote", "57426" }, { "rotate-ccw", "57672" },
			{ "move-horizontal", "57798" }, { "flame", "57554" }, { "fan", "58233" },
		};
		for (String[] r : table) ICON.put(r[0], Integer.parseInt(r[1]));
	}

	public final DrawContext ctx;
	public final TextRenderer tr;
	public final float gs;   // Minecraft's GUI scale
	public final float u;    // design pixel to screen pixel
	public final int w, h;   // screen size in real pixels

	private Paint(DrawContext ctx) {
		MinecraftClient mc = MinecraftClient.getInstance();
		this.ctx = ctx;
		this.tr = mc.textRenderer;
		this.gs = (float) mc.getWindow().getScaleFactor();
		this.w = mc.getWindow().getFramebufferWidth();
		this.h = mc.getWindow().getFramebufferHeight();
		this.u = unit();
	}

	/** Design pixel to screen pixel for the current window, for code that has no Paint yet. */
	public static float unit() {
		var win = MinecraftClient.getInstance().getWindow();
		return Math.max(0.75f, Math.min(1.8f, Math.min(win.getFramebufferHeight() / 1000f, win.getFramebufferWidth() / 1780f)));
	}

	public static Paint begin(DrawContext ctx) {
		Paint p = new Paint(ctx);
		ctx.getMatrices().pushMatrix();
		ctx.getMatrices().scale(1f / p.gs, 1f / p.gs);
		return p;
	}

	public void end() { ctx.getMatrices().popMatrix(); }

	/** Design pixels to screen pixels. */
	public float d(float v) { return v * u; }

	/** Mouse position from a Screen (GUI units) to screen pixels. */
	public double mx(double guiX) { return guiX * gs; }

	// ---------- generated textures ----------

	private static final Map<String, Identifier> TEX = new HashMap<>();

	private interface Coverage { boolean in(double x, double y); }

	/** A white texture whose alpha is the anti-aliased coverage of a shape. Cached by key. */
	private static Identifier texture(String key, int tw, int th, Coverage cov) {
		Identifier id = TEX.get(key);
		if (id != null) return id;
		NativeImage img = new NativeImage(tw, th, true);
		for (int y = 0; y < th; y++) for (int x = 0; x < tw; x++) {
			boolean a = cov.in(x, y), b = cov.in(x + 1, y), c = cov.in(x, y + 1), d = cov.in(x + 1, y + 1);
			int alpha;
			if (a == b && b == c && c == d && cov.in(x + 0.5, y + 0.5) == a) alpha = a ? 255 : 0;
			else {
				int n = 0;
				for (int sy = 0; sy < 4; sy++) for (int sx = 0; sx < 4; sx++) if (cov.in(x + (sx + 0.5) / 4, y + (sy + 0.5) / 4)) n++;
				alpha = Math.round(n / 16f * 255f);
			}
			img.setColorArgb(x, y, (alpha << 24) | 0xFFFFFF);
		}
		id = Identifier.of("lemonclient", "gen/" + key.replaceAll("[^a-z0-9_]", "_"));
		Identifier fid = id;
		MinecraftClient.getInstance().getTextureManager().registerTexture(id, new NativeImageBackedTexture(fid::toString, img));
		TEX.put(key, id);
		return id;
	}

	private static Identifier disc(int r) {
		return texture("disc" + r, r * 2, r * 2, (x, y) -> Math.hypot(x - r, y - r) <= r);
	}

	private static Identifier ringTex(int r) {
		return texture("ring" + r, r * 2, r * 2, (x, y) -> { double dd = Math.hypot(x - r, y - r); return dd <= r && dd >= r - 1; });
	}

	private void quad(Identifier tex, int x, int y, int u0, int v0, int qw, int qh, int tw, int th, int color) {
		if (qw <= 0 || qh <= 0) return;
		ctx.drawTexture(RenderPipelines.GUI_TEXTURED, tex, x, y, u0, v0, qw, qh, tw, th, color);
	}

	// ---------- shapes ----------

	/** Anti-aliased rounded rectangle. Arguments in screen pixels. */
	public void rect(float x, float y, float rw, float rh, float r, int color) {
		if ((color >>> 24) == 0 || rw <= 0 || rh <= 0) return;
		int x1 = Math.round(x), y1 = Math.round(y), x2 = Math.round(x + rw), y2 = Math.round(y + rh);
		int ri = Math.round(Math.max(0, Math.min(r, Math.min((x2 - x1) / 2f, (y2 - y1) / 2f))));
		if (ri < 1) { ctx.fill(x1, y1, x2, y2, color); return; }
		Identifier t = disc(ri);
		int s = ri * 2;
		quad(t, x1, y1, 0, 0, ri, ri, s, s, color);
		quad(t, x2 - ri, y1, ri, 0, ri, ri, s, s, color);
		quad(t, x1, y2 - ri, 0, ri, ri, ri, s, s, color);
		quad(t, x2 - ri, y2 - ri, ri, ri, ri, ri, s, s, color);
		ctx.fill(x1 + ri, y1, x2 - ri, y1 + ri, color);
		ctx.fill(x1, y1 + ri, x2, y2 - ri, color);
		ctx.fill(x1 + ri, y2 - ri, x2 - ri, y2, color);
	}

	/** One pixel anti-aliased rounded outline that leaves the inside untouched. */
	public void ring(float x, float y, float rw, float rh, float r, int color) {
		if ((color >>> 24) == 0 || rw <= 2 || rh <= 2) return;
		int x1 = Math.round(x), y1 = Math.round(y), x2 = Math.round(x + rw), y2 = Math.round(y + rh);
		int ri = Math.round(Math.max(0, Math.min(r, Math.min((x2 - x1) / 2f, (y2 - y1) / 2f))));
		if (ri < 1) {
			ctx.fill(x1, y1, x2, y1 + 1, color); ctx.fill(x1, y2 - 1, x2, y2, color);
			ctx.fill(x1, y1 + 1, x1 + 1, y2 - 1, color); ctx.fill(x2 - 1, y1 + 1, x2, y2 - 1, color);
			return;
		}
		Identifier t = ringTex(ri);
		int s = ri * 2;
		quad(t, x1, y1, 0, 0, ri, ri, s, s, color);
		quad(t, x2 - ri, y1, ri, 0, ri, ri, s, s, color);
		quad(t, x1, y2 - ri, 0, ri, ri, ri, s, s, color);
		quad(t, x2 - ri, y2 - ri, ri, ri, ri, ri, s, s, color);
		ctx.fill(x1 + ri, y1, x2 - ri, y1 + 1, color);
		ctx.fill(x1 + ri, y2 - 1, x2 - ri, y2, color);
		ctx.fill(x1, y1 + ri, x1 + 1, y2 - ri, color);
		ctx.fill(x2 - 1, y1 + ri, x2, y2 - ri, color);
	}

	/** Soft drop shadow under a rounded rectangle. */
	public void shadow(float x, float y, float rw, float rh, float r, float spread, int alpha) {
		int steps = 10;
		for (int i = steps; i >= 1; i--) {
			float g = spread * i / steps;
			int a = Math.round(alpha * (1 - i / (float) (steps + 1)) / steps * 1.8f);
			rect(x - g, y - g + spread * 0.3f, rw + g * 2, rh + g * 2, r + g, Math.min(255, a) << 24);
		}
	}

	/** Rounded rectangle with a one pixel border. */
	public void panel(float x, float y, float rw, float rh, float r, int fill, int border) {
		rect(x + 1, y + 1, rw - 2, rh - 2, Math.max(0, r - 1), fill);
		ring(x, y, rw, rh, r, border);
	}

	public void circle(float cx, float cy, float r, int color) { rect(cx - r, cy - r, r * 2, r * 2, r, color); }

	public void circleRing(float cx, float cy, float r, int color) { ring(cx - r, cy - r, r * 2, r * 2, r, color); }

	/**
	 * One segment of a ring split into n, centred on (cx, cy), with a straight gap of gap pixels
	 * between neighbours. Segment 0 is at the top, then clockwise.
	 */
	public void segment(float cx, float cy, float outer, float inner, int n, int i, float gap, int color) {
		int R = Math.round(outer), r0 = Math.round(inner), g = Math.round(gap);
		int size = R * 2;
		double step = Math.PI * 2 / n, mid = -Math.PI / 2 + i * step;
		double a1 = mid - step / 2, a2 = mid + step / 2;
		double s1x = Math.sin(a1), s1y = -Math.cos(a1), s2x = Math.sin(a2), s2y = -Math.cos(a2);
		double cm = Math.cos(mid), sm = Math.sin(mid), half = g / 2.0;
		Identifier t = texture("seg_" + R + "_" + r0 + "_" + n + "_" + i + "_" + g, size, size, (x, y) -> {
			double dx = x - R, dy = y - R, dd = Math.hypot(dx, dy);
			if (dd > R || dd < r0) return false;
			if (dx * cm + dy * sm <= 0) return false;
			return dx * s1x + dy * s1y <= -half && -(dx * s2x + dy * s2y) <= -half;
		});
		quad(t, Math.round(cx) - R, Math.round(cy) - R, 0, 0, size, size, size, size, color);
	}

	// ---------- text ----------

	// Small text gets a little extra: Inter without hinting reads thin below about 15 px.
	private int px(float size) { return Math.max(MIN_PX, Math.min(MAX_PX, Math.round(size * u * (size < 15 ? 1.12f : 1f)))); }

	// ---------- text in another family at an exact pixel size (lyrics) ----------

	public static final int FAMILY_MAX = 48;

	public float widthPx(String family, String s, int px) { return tr.getWidth(styled(s, family, px)); }

	/** Text in a family at px pixels, capitals vertically centred on cy. */
	public void textMidPx(String family, String s, float x, float cy, int px, int color) {
		ctx.drawText(tr, styled(s, family, px), Math.round(x), Math.round(cy - 0.7275f * px / 2f - 7 + 0.7275f * px), color, false);
	}

	/** Cuts text to fit maxW at px pixels, with an ellipsis. */
	public String fitPx(String family, String s, float maxW, int px) {
		if (widthPx(family, s, px) <= maxW) return s;
		int lo = 0, hi = s.length();
		while (lo < hi) {
			int mid = (lo + hi + 1) / 2;
			if (widthPx(family, s.substring(0, mid) + "...", px) <= maxW) lo = mid; else hi = mid - 1;
		}
		return s.substring(0, lo).stripTrailing() + "...";
	}

	/** The pixel size text of this design size is drawn at. */
	public int pxOf(float size) { return px(size); }

	private static MutableText styled(String s, String family, int px) {
		return Text.literal(s).setStyle(Style.EMPTY.withFont(new StyleSpriteSource.Font(Identifier.of("lemonclient", family + "_" + px))));
	}

	private MutableText t(String s, float size, boolean bold) { return styled(s, bold ? "ui_bold" : "ui", px(size)); }

	public float width(String s, float size, boolean bold) { return tr.getWidth(t(s, size, bold)); }

	/** Cap height in pixels for a design size. */
	public float cap(float size) { return 0.7275f * px(size); }

	/**
	 * Draws text with the top of its capital letters at y. Minecraft puts the baseline 7 units below
	 * the draw point and Inter's capitals are 0.7275 em tall.
	 */
	public float text(String s, float x, float y, float size, int color, boolean bold) {
		MutableText m = t(s, size, bold);
		ctx.drawText(tr, m, Math.round(x), Math.round(y - 7 + cap(size)), color, false);
		return tr.getWidth(m);
	}

	/** Text whose capital letters are vertically centred on cy. */
	public float textMid(String s, float x, float cy, float size, int color, boolean bold) {
		return text(s, x, cy - cap(size) / 2f, size, color, bold);
	}

	public void textCentered(String s, float cx, float y, float size, int color, boolean bold) {
		text(s, cx - width(s, size, bold) / 2f, y, size, color, bold);
	}

	public void textCenteredMid(String s, float cx, float cy, float size, int color, boolean bold) {
		textMid(s, cx - width(s, size, bold) / 2f, cy, size, color, bold);
	}

	/** Cuts text to fit, with an ellipsis. */
	public String fit(String s, float maxW, float size, boolean bold) {
		if (width(s, size, bold) <= maxW) return s;
		String e = "...";
		int lo = 0, hi = s.length();
		while (lo < hi) {
			int mid = (lo + hi + 1) / 2;
			if (width(s.substring(0, mid) + e, size, bold) <= maxW) lo = mid; else hi = mid - 1;
		}
		return s.substring(0, lo).stripTrailing() + e;
	}

	/** Lucide icon centred on cx, cy. Lucide glyphs fill the em box from the baseline up. */
	public void icon(String name, float cx, float cy, float size, int color) {
		Integer cp = ICON.get(name);
		if (cp == null) return;
		int p = px(size);
		MutableText m = styled(new String(Character.toChars(cp)), "icons", p);
		int iw = tr.getWidth(m);
		// the chevron's ink sits left of its advance box, so it looked off centre in round buttons
		float nudge = name.equals("chevron-left") ? size * 0.19f : name.equals("chevron-right") ? -size * 0.19f : 0;
		ctx.drawText(tr, m, Math.round(cx - iw / 2f + nudge), Math.round(cy - 7 + p / 2f + (nudge != 0 ? size * 0.06f : 0)), color, false);
	}

	/** A mod's own icon from its jar, box-filtered to the exact size once. Returns false if it has none. */
	public boolean modIcon(String modId, float x, float y, float size) {
		int s = Math.max(1, Math.round(size));
		String key = "mod:" + modId + ":" + s;
		Identifier id = TEX.get(key);
		if (id == null && !TEX.containsKey(key)) {
			try {
				var cont = net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer(modId).orElseThrow();
				String path = cont.getMetadata().getIconPath(64).orElseThrow();
				try (var in = java.nio.file.Files.newInputStream(cont.findPath(path).orElseThrow()); NativeImage src = NativeImage.read(in)) {
					NativeImage img = new NativeImage(s, s, true);
					int sw = src.getWidth(), sh = src.getHeight();
					for (int ty = 0; ty < s; ty++) for (int tx = 0; tx < s; tx++) {
						int x0 = tx * sw / s, x1 = Math.max(x0 + 1, (tx + 1) * sw / s), y0 = ty * sh / s, y1 = Math.max(y0 + 1, (ty + 1) * sh / s);
						long a = 0, r = 0, g = 0, b = 0; int n = 0;
						for (int yy = y0; yy < y1; yy++) for (int xx = x0; xx < x1; xx++) {
							int c = src.getColorArgb(xx, yy), ca = c >>> 24;
							a += ca; r += ((c >> 16) & 255) * ca; g += ((c >> 8) & 255) * ca; b += (c & 255) * ca; n++;
						}
						int oa = (int) (a / n);
						img.setColorArgb(tx, ty, a == 0 ? 0 : (oa << 24) | ((int) (r / a) << 16) | ((int) (g / a) << 8) | (int) (b / a));
					}
					id = Identifier.of("lemonclient", "gen/mod_" + Integer.toHexString(modId.hashCode()) + "_" + s);
					Identifier fid = id;
					MinecraftClient.getInstance().getTextureManager().registerTexture(id, new NativeImageBackedTexture(fid::toString, img));
				}
			} catch (Throwable e) { id = null; }
			TEX.put(key, id);
		}
		if (id == null) return false;
		ctx.drawTexture(RenderPipelines.GUI_TEXTURED, id, Math.round(x), Math.round(y), 0, 0, s, s, s, s);
		return true;
	}

	/** The logo, box-filtered down to the exact size once (nearest sampling of the 512px file looks jagged). */
	public void logo(float x, float y, float size) {
		int s = Math.max(1, Math.round(size));
		String key = "logo" + s;
		Identifier id = TEX.get(key);
		if (id == null) {
			try (var in = MinecraftClient.getInstance().getResourceManager().open(LOGO); NativeImage src = NativeImage.read(in)) {
				NativeImage img = new NativeImage(s, s, true);
				int sw = src.getWidth(), sh = src.getHeight();
				for (int ty = 0; ty < s; ty++) for (int tx = 0; tx < s; tx++) {
					int x0 = tx * sw / s, x1 = Math.max(x0 + 1, (tx + 1) * sw / s), y0 = ty * sh / s, y1 = Math.max(y0 + 1, (ty + 1) * sh / s);
					long a = 0, r = 0, g = 0, b = 0; int n = 0;
					for (int yy = y0; yy < y1; yy++) for (int xx = x0; xx < x1; xx++) {
						int c = src.getColorArgb(xx, yy), ca = c >>> 24;
						a += ca; r += ((c >> 16) & 255) * ca; g += ((c >> 8) & 255) * ca; b += (c & 255) * ca; n++;
					}
					int oa = (int) (a / n);
					int col = a == 0 ? 0 : (oa << 24) | ((int) (r / a) << 16) | ((int) (g / a) << 8) | (int) (b / a);
					img.setColorArgb(tx, ty, col);
				}
				id = Identifier.of("lemonclient", "gen/logo_" + s);
				Identifier fid = id;
				MinecraftClient.getInstance().getTextureManager().registerTexture(id, new NativeImageBackedTexture(fid::toString, img));
			} catch (Exception e) {
				id = LOGO;
			}
			TEX.put(key, id);
		}
		ctx.drawTexture(RenderPipelines.GUI_TEXTURED, id, Math.round(x), Math.round(y), 0, 0, s, s, s, s);
	}
}
