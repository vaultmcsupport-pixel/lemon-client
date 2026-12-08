package net.lemonclient.mod.ui;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.entrypoint.EntrypointContainer;
import net.lemonclient.mod.Config;
import net.lemonclient.mod.LemonClient;
import net.lemonclient.mod.emote.Emote;
import net.lemonclient.mod.emote.Emotes;
import net.lemonclient.mod.module.HudModule;
import net.lemonclient.mod.module.Module;
import net.lemonclient.mod.module.Modules;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import net.minecraft.util.Util;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

/**
 * The Right Shift menu, laid out like the Lemon Client app: a floating panel with a sidebar
 * (wordmark, search, grouped navigation), a page title with filters, and cards with an icon
 * tile, a switch and a settings button. Drawn at real screen resolution through Paint.
 */
public class LemonMenuScreen extends Screen {
	private enum Page { MODULES, EMOTES, MODS, SETTINGS }

	// Graphite palette from the app
	private static final int BG = 0xF0141415, SIDE = 0x50000000, CARD = 0x0DFFFFFF, CARD_HOVER = 0x17FFFFFF,
		LINE = 0x14FFFFFF, LINE2 = 0x24FFFFFF, TEXT = 0xFFF2F2F2, TEXT2 = 0xFFC2C2C7, MUTED = 0xFFA4A4AA, ON_ACCENT = 0xFF16150F;
	private static final int[] SWATCHES = { 0xFFFFFFFF, 0xFFFFD83D, 0xFFFF9A3C, 0xFFFF5A52, 0xFFC4A1FF, 0xFF4CC2FF, 0xFF4FD1B8, 0xFF9EE34A };
	private static final int[] ACCENTS = { 0xFFFFD83D, 0xFFFF9A3C, 0xFFFF3B30, 0xFFC4A1FF, 0xFF4CC2FF, 0xFF4FD1B8, 0xFF9EE34A, 0xFFF2F2F2 };

	private static Page lastPage = Page.MODULES;
	private static Module.Category lastFilter = null;
	private Page page = lastPage;
	private Module.Category filter = lastFilter;
	private Module editing;
	private String search = "";
	private boolean searchFocus;
	private float scroll, scrollTarget;
	private final long openedAt = Util.getMeasuringTimeMs();
	private final Screen parent;
	private Paint p;
	private float fade = 1;
	private double mx, my;

	private record Hit(float x1, float y1, float x2, float y2, float clipTop, float clipBottom, Runnable action) {}
	private float clipTop = -1e9f, clipBottom = 1e9f;
	private final List<Hit> hits = new ArrayList<>();
	private final Map<String, Float> anim = new HashMap<>();
	private Consumer<Double> dragAction;
	private float dragX1, dragX2;
	private List<ModEntry> mods;

	private record ModEntry(String id, String name, ConfigScreenFactory<?> factory) {}

	public LemonMenuScreen(Screen parent) {
		super(Text.literal("Lemon Client"));
		this.parent = parent;
	}

	@Override public boolean shouldPause() { return false; }

	private int accent() { return Config.get.accent | 0xFF000000; }
	private int c(int color) { return Ui.alpha(color, fade); }

	// ---------- frame ----------
	@Override
	public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
		hits.clear();
		p = Paint.begin(ctx);
		mx = p.mx(mouseX); my = p.mx(mouseY);
		float t = Ui.easeOut((Util.getMeasuringTimeMs() - openedAt) / 220f);
		fade = t;
		scroll = Ui.approach(scroll, scrollTarget, 1 / 60f, 14f);

		float W = Math.min(p.w - p.d(64), p.d(1120)), H = Math.min(p.h - p.d(64), p.d(700));
		float x = (p.w - W) / 2f, y = (p.h - H) / 2f + (1 - t) * p.d(14);
		float R = p.d(16);

		p.shadow(x, y, W, H, R, p.d(40), (int) (150 * t));
		p.panel(x, y, W, H, R, c(BG), c(LINE2));
		// top highlight, like the app's glass edge
		p.rect(x + R, y + 1, W - R * 2, 1, 0, c(0x1FFFFFFF));

		float sideW = p.d(232);
		p.rect(x + 1, y + 1, sideW, H - 2, R - 1, c(SIDE));
		p.rect(x + sideW, y + 1, 1, H - 2, 0, c(LINE));
		drawSidebar(x, y, sideW, H);

		float cx = x + sideW + p.d(32), cw = W - sideW - p.d(64), cy = y + p.d(32);
		drawHeader(cx, cy, cw);

		float top = cy + p.d(68), bottom = y + H - p.d(16);
		ctx.enableScissor(Math.round(cx - p.d(8)), Math.round(top), Math.round(cx + cw + p.d(8)), Math.round(bottom));
		clipTop = top; clipBottom = bottom;
		float start = top + p.d(2) - scroll;
		float end;
		if (editing != null) end = drawModuleSettings(cx, start, cw, top, bottom);
		else end = switch (page) {
			case MODULES -> drawModules(cx, start, cw, top, bottom);
			case EMOTES -> drawEmotes(cx, start, cw, top, bottom);
			case MODS -> drawMods(cx, start, cw, top, bottom);
			case SETTINGS -> drawSettings(cx, start, cw, top, bottom);
		};
		ctx.disableScissor();
		clipTop = -1e9f; clipBottom = 1e9f;
		float content = end - start, view = bottom - top;
		float max = Math.max(0, content - view + p.d(8));
		scrollTarget = Math.max(0, Math.min(scrollTarget, max));
		if (max > 0) {
			float bar = Math.max(p.d(40), view * view / (content + p.d(8)));
			float by = top + (view - bar) * (scroll / max);
			p.rect(x + W - p.d(12), by, p.d(4), bar, p.d(2), c(0x33FFFFFF));
		}
		p.end();
	}

	private boolean hover(float x1, float y1, float x2, float y2) { return mx >= x1 && mx < x2 && my >= y1 && my < y2; }
	private void hit(float x1, float y1, float x2, float y2, Runnable r) { hits.add(new Hit(x1, y1, x2, y2, clipTop, clipBottom, r)); }
	private float anim(String key, float target) {
		float v = anim.getOrDefault(key, target);
		v = Ui.approach(v, target, 1 / 60f, 16f);
		anim.put(key, v);
		return v;
	}

	// ---------- sidebar ----------
	private void drawSidebar(float x, float y, float sw, float H) {
		float pad = p.d(16);
		p.logo(x + pad + p.d(4), y + p.d(24), p.d(24));
		float tx = x + pad + p.d(36);
		float lw = p.textMid("LEMON", tx, y + p.d(36), 17, c(accent()), true);
		p.textMid("CLIENT", tx + lw + p.d(5), y + p.d(36), 17, c(TEXT2), false);

		// search
		float sy = y + p.d(72), sh = p.d(36), sx = x + pad, swd = sw - pad * 2;
		p.panel(sx, sy, swd, sh, p.d(8), c(0x40000000), c(searchFocus ? accent() : LINE2));
		p.icon("search", sx + p.d(18), sy + sh / 2, 14, c(MUTED));
		boolean caret = searchFocus && (Util.getMeasuringTimeMs() / 500) % 2 == 0;
		String shown = search.isEmpty() && !searchFocus ? "Search" : p.fit(search, swd - p.d(70), 14, false) + (caret ? "|" : "");
		p.textMid(shown, sx + p.d(34), sy + sh / 2, 13, c(search.isEmpty() && !searchFocus ? MUTED : TEXT), false);
		hit(sx, sy, sx + swd, sy + sh, () -> { searchFocus = true; if (editing != null) editing = null; if (page != Page.MODULES && page != Page.EMOTES && page != Page.MODS) go(Page.MODULES); });

		float ny = sy + sh + p.d(24);
		ny = navLabel("Client", x + pad, ny);
		ny = navItem("Modules", "layout-grid", page == Page.MODULES || editing != null, x + pad, ny, swd, () -> go(Page.MODULES));
		ny = navItem("Emotes", "smile", page == Page.EMOTES && editing == null, x + pad, ny, swd, () -> go(Page.EMOTES));
		ny = navItem("Mod settings", "puzzle", page == Page.MODS && editing == null, x + pad, ny, swd, () -> go(Page.MODS));
		ny += p.d(18);
		ny = navLabel("Customize", x + pad, ny);
		ny = navItem("Edit HUD", "move", false, x + pad, ny, swd, () -> client.setScreen(new HudEditorScreen(this)));
		navItem("Settings", "settings", page == Page.SETTINGS && editing == null, x + pad, ny, swd, () -> go(Page.SETTINGS));

		String hint = LemonClient.menuKey.getBoundKeyLocalizedText().getString() + " to close";
		p.text(hint, x + pad + p.d(10), y + H - p.d(28), 11, c(MUTED), false);
	}

	private float navLabel(String s, float x, float y) {
		p.text(s, x + p.d(10), y, 11, c(MUTED), false);
		return y + p.d(16);
	}

	private float navItem(String label, String icon, boolean active, float x, float y, float w, Runnable action) {
		float h = p.d(36);
		boolean hov = hover(x, y, x + w, y + h);
		float a = anim("nav:" + label, active ? 1 : 0), hv = anim("navh:" + label, hov ? 1 : 0);
		if (hv > 0.01f && a < 0.99f) p.rect(x, y, w, h, p.d(8), c(Ui.alpha(0x14FFFFFF, hv)));
		if (a > 0.01f) p.rect(x, y, w, h, p.d(8), c(Ui.alpha(accent(), a)));
		int fg = Ui.mix(Ui.mix(TEXT2, TEXT, hv), ON_ACCENT, a);
		p.icon(icon, x + p.d(20), y + h / 2, 16, c(fg));
		p.textMid(label, x + p.d(40), y + h / 2, 13.5f, c(fg), active);
		hit(x, y, x + w, y + h, action);
		return y + h + p.d(2);
	}

	// ---------- header ----------
	private void drawHeader(float cx, float cy, float cw) {
		float tx = cx;
		if (editing != null) {
			float b = p.d(30);
			boolean hov = hover(cx, cy, cx + b, cy + b);
			p.panel(cx, cy - p.d(4), b, b, p.d(8), c(hov ? 0x24FFFFFF : 0x12FFFFFF), c(LINE));
			p.icon("chevron-left", cx + b / 2, cy - p.d(4) + b / 2, 16, c(TEXT));
			hit(cx, cy - p.d(4), cx + b, cy - p.d(4) + b, () -> { editing = null; scroll = scrollTarget = 0; });
			tx += b + p.d(12);
		}
		String title = editing != null ? editing.name : switch (page) {
			case MODULES -> "Modules"; case EMOTES -> "Emotes"; case MODS -> "Mod settings"; case SETTINGS -> "Settings";
		};
		p.text(title, tx, cy, 22, c(TEXT), true);

		if (editing == null && page == Page.MODULES) {
			// category filter, styled like the app's segmented control
			List<Module.Category> cats = new ArrayList<>();
			cats.add(null);
			for (Module.Category k : Module.Category.values()) cats.add(k);
			float segH = p.d(32), pad = p.d(3), x = cx + cw, sy0 = cy - p.d(4);
			float[] widths = new float[cats.size()];
			float total = pad;
			for (int i = 0; i < cats.size(); i++) { widths[i] = p.width(label(cats.get(i)), 12.5f, true) + p.d(24); total += widths[i] + pad; }
			x -= total;
			p.panel(x, sy0, total, segH, p.d(8), c(0x40000000), c(LINE));
			float bx = x + pad;
			for (int i = 0; i < cats.size(); i++) {
				Module.Category k = cats.get(i);
				boolean on = k == filter;
				boolean hov = hover(bx, sy0 + pad, bx + widths[i], sy0 + segH - pad);
				float a = anim("seg:" + i, on ? 1 : 0);
				if (a > 0.01f) p.rect(bx, sy0 + pad, widths[i], segH - pad * 2, p.d(6), c(Ui.alpha(accent(), a)));
				int fg = Ui.mix(hov ? TEXT : TEXT2, ON_ACCENT, a);
				p.textCenteredMid(label(k), bx + widths[i] / 2, sy0 + segH / 2, 12.5f, c(fg), on);
				hit(bx, sy0, bx + widths[i], sy0 + segH, () -> { filter = lastFilter = k; scroll = scrollTarget = 0; });
				bx += widths[i] + pad;
			}
		}
		String sub = editing != null ? editing.description : switch (page) {
			case MODULES -> count() + " modules. Click a card to switch it on or off";
			case EMOTES -> "Hold " + LemonClient.emoteKey.getBoundKeyLocalizedText().getString() + " in game for the wheel. Only you see your emotes";
			case MODS -> "Settings screens of the mods in this instance";
			case SETTINGS -> "Lemon Client in-game settings";
		};
		p.text(sub, tx, cy + p.d(30), 12.5f, c(MUTED), false);
	}

	private static String label(Module.Category k) { return k == null ? "All" : k.label; }

	private int count() {
		int n = 0;
		for (Module m : Modules.ALL) if (visible(m)) n++;
		return n;
	}

	private boolean visible(Module m) {
		if (filter != null && m.category != filter) return false;
		return matches(m.name, m.description);
	}

	private boolean matches(String... fields) {
		if (search.isBlank()) return true;
		String q = search.toLowerCase(Locale.ROOT).trim();
		for (String f : fields) if (f != null && f.toLowerCase(Locale.ROOT).contains(q)) return true;
		return false;
	}

	// ---------- modules ----------
	private float drawModules(float cx, float y, float cw, float top, float bottom) {
		float gap = p.d(12), minW = p.d(240);
		int cols = Math.max(1, (int) ((cw + gap) / (minW + gap)));
		float cardW = (cw - gap * (cols - 1)) / cols, cardH = p.d(136);
		int i = 0;
		for (Module m : Modules.ALL) {
			if (!visible(m)) continue;
			float x = cx + (i % cols) * (cardW + gap), yy = y + (i / cols) * (cardH + gap);
			if (yy + cardH >= top && yy <= bottom) moduleCard(m, x, yy, cardW, cardH, top, bottom);
			i++;
		}
		if (i == 0) p.text("No modules match \"" + search + "\"", cx, y + p.d(8), 14, c(MUTED), false);
		return y + ((i + cols - 1) / cols) * (cardH + gap);
	}

	private void moduleCard(Module m, float x, float y, float w, float h, float top, float bottom) {
		boolean on = m.enabled();
		boolean inView = my >= top && my < bottom;
		boolean hov = inView && hover(x, y, x + w, y + h);
		float hv = anim("card:" + m.id, hov ? 1 : 0), ov = anim("on:" + m.id, on ? 1 : 0);
		p.panel(x, y, w, h, p.d(12), c(Ui.mix(CARD, CARD_HOVER, hv)), c(Ui.mix(LINE, Ui.alpha(accent(), 0.55f), ov * 0.6f)));
		float pad = p.d(16), tile = p.d(40);
		p.rect(x + pad, y + pad, tile, tile, p.d(8), c(Ui.mix(0x14FFFFFF, Ui.alpha(accent(), 0.18f), ov)));
		p.icon(m.icon, x + pad + tile / 2, y + pad + tile / 2, 19, c(Ui.mix(TEXT2, accent(), ov)));
		switchAt(x + w - pad - p.d(38), y + pad + p.d(9), ov);
		p.text(p.fit(m.name, w - pad * 2, 14.5f, true), x + pad, y + p.d(74), 14.5f, c(TEXT), true);
		wrap(m.description, x + pad, y + p.d(96), w - pad * 2 - p.d(36), 12, MUTED, 2);
		// settings button
		float gb = p.d(28), gx = x + w - p.d(10) - gb, gy = y + h - p.d(10) - gb;
		boolean gh = inView && hover(gx, gy, gx + gb, gy + gb);
		if (gh) p.rect(gx, gy, gb, gb, p.d(7), c(0x1FFFFFFF));
		p.icon("sliders-horizontal", gx + gb / 2, gy + gb / 2, 14, c(gh ? TEXT : MUTED));
		hit(x, y, x + w, y + h, () -> m.setEnabled(!on));
		hit(gx, gy, gx + gb, gy + gb, () -> { editing = m; scroll = scrollTarget = 0; });
	}

	private void switchAt(float x, float y, float t) {
		float sw = p.d(38), sh = p.d(22);
		p.rect(x, y, sw, sh, sh / 2, c(Ui.mix(0x33FFFFFF, accent(), t)));
		float k = sh - p.d(6), kx = x + p.d(3) + (sw - k - p.d(6)) * t;
		p.rect(kx, y + p.d(3), k, k, k / 2, c(Ui.mix(TEXT2, ON_ACCENT, t)));
	}

	private void wrap(String s, float x, float y, float maxW, float size, int color, int maxLines) {
		String[] words = s.split(" ");
		StringBuilder line = new StringBuilder();
		int lines = 0;
		float lh = p.d(size * 1.5f);
		for (int i = 0; i < words.length; i++) {
			String trial = line.isEmpty() ? words[i] : line + " " + words[i];
			if (p.width(trial, size, false) > maxW && !line.isEmpty()) {
				if (lines == maxLines - 1) { p.text(p.fit(line + " " + String.join(" ", java.util.Arrays.copyOfRange(words, i, words.length)), maxW, size, false), x, y + lines * lh, size, c(color), false); return; }
				p.text(line.toString(), x, y + lines * lh, size, c(color), false);
				lines++;
				line = new StringBuilder(words[i]);
			} else line = new StringBuilder(trial);
		}
		if (!line.isEmpty()) p.text(line.toString(), x, y + lines * lh, size, c(color), false);
	}

	// ---------- module settings ----------
	private float drawModuleSettings(float cx, float y, float cw, float top, float bottom) {
		Module m = editing;
		Config.ModuleState s = m.state();
		List<Runnable> rows = new ArrayList<>();
		float[] yy = { y };
		Rows r = new Rows(cx, cw, top, bottom);
		y = r.start(y);
		y = r.toggle(y, "power", "Enabled", m.isHud() ? "Show it on screen" : "Turn this feature on", s.enabled, v -> m.setEnabled(v));
		for (Module.Setting st : m.settings()) {
			float v = m.value(st);
			String named = m.display(st, v);
			String shown = named != null ? named : st.unit().equals("%") ? Math.round(v) + "%" : Math.round(v) + (st.unit().isEmpty() ? "" : " " + st.unit());
			y = r.slider(y, st.icon(), st.title(), shown, (v - st.min()) / (st.max() - st.min()),
				d -> m.setValue(st, st.min() + (st.max() - st.min()) * d.floatValue()));
		}
		if (!m.isHud() && m.hasColor()) {
			y = r.swatches(y, "palette", "Colour", SWATCHES, m.color(), col -> { s.color = col; s.colorSet = true; Config.save(); });
		}
		if (m.isHud()) {
			y = r.toggle(y, "layers", "Background", "Dark box behind the module", s.background, v -> s.background = v);
			y = r.toggle(y, "sparkles", "Text shadow", "Shadow under the text", s.shadow, v -> s.shadow = v);
			y = r.slider(y, "sliders-horizontal", "Size", String.format("%.0f%%", s.scale * 100), (s.scale - 0.5f) / 1.5f,
				v -> s.scale = Math.round((0.5f + 1.5f * v.floatValue()) * 20) / 20f);
			y = r.swatches(y, "palette", "Text colour", SWATCHES, s.color, col -> s.color = col);
			y = r.button(y, "move", "Position", "Drag it anywhere in the HUD editor", "Edit HUD", () -> client.setScreen(new HudEditorScreen(this)));
			y = r.button(y, "refresh-ccw", "Reset", "Default position, size and colours", "Reset", () -> {
				s.x = s.y = -1; s.scale = 1; s.background = true; s.shadow = true; s.color = 0xFFFFFFFF; Config.save();
			});
		}
		y = r.end(y);
		if (m instanceof HudModule hm) {
			y += p.d(22);
			p.text("Preview", cx, y, 13, c(MUTED), false);
			y += p.d(24);
			float pw = p.d(320), ph = p.d(130);
			p.panel(cx, y, pw, ph, p.d(12), c(0x30000000), c(LINE));
			// the real HUD draws in GUI units; go back to them for the preview
			p.end();
			var ctx = p.ctx;
			float g = p.gs;
			int mw = hm.width(client, true), mh = hm.height(client, true);
			float sc = Modules.scale(hm);
			ctx.getMatrices().pushMatrix();
			ctx.getMatrices().translate((cx + pw / 2) / g - mw * sc / 2, (y + ph / 2) / g - mh * sc / 2);
			ctx.getMatrices().scale(sc, sc);
			hm.draw(ctx, client, true);
			ctx.getMatrices().popMatrix();
			ctx.getMatrices().pushMatrix();
			ctx.getMatrices().scale(1f / g, 1f / g);
			y += ph;
		}
		return y + p.d(10);
	}

	/** Settings rows in one rounded card, like the app's settings groups. Drawing is deferred so the card goes under the rows. */
	private final class Rows {
		final float x, w, top, bottom;
		final float rowH;
		float groupStart;
		final List<Runnable> ops = new ArrayList<>();
		Rows(float x, float w, float top, float bottom) { this.x = x; this.w = w; this.top = top; this.bottom = bottom; this.rowH = p.d(64); }

		float start(float y) { groupStart = y; ops.clear(); return y; }
		float end(float y) {
			if (y > groupStart) {
				p.panel(x, groupStart, w, y - groupStart, p.d(12), c(CARD), c(LINE));
				for (Runnable r : ops) r.run();
			}
			return y;
		}

		private boolean inView() { return my >= top && my < bottom; }

		private float base(float y, String icon, String title, String sub) {
			boolean first = y <= groupStart;
			ops.add(() -> {
				if (!first) p.rect(x + p.d(16), y, w - p.d(32), 1, 0, c(LINE));
				if (inView() && hover(x, y, x + w, y + rowH)) p.rect(x + p.d(4), y + p.d(4), w - p.d(8), rowH - p.d(8), p.d(8), c(0x0AFFFFFF));
				p.icon(icon, x + p.d(28), y + rowH / 2, 17, c(TEXT2));
				if (sub == null) p.textMid(title, x + p.d(56), y + rowH / 2, 13.5f, c(TEXT), true);
				else {
					float blockTop = y + (rowH - (p.cap(13.5f) + p.d(8) + p.cap(12))) / 2f;
					p.text(title, x + p.d(56), blockTop, 13.5f, c(TEXT), true);
					p.text(p.fit(sub, w - p.d(340), 12, false), x + p.d(56), blockTop + p.cap(13.5f) + p.d(8), 12, c(MUTED), false);
				}
			});
			return y + rowH;
		}

		float toggle(float y, String icon, String title, String sub, boolean value, Consumer<Boolean> set) {
			float next = base(y, icon, title, sub);
			float t = anim("t:" + title, value ? 1 : 0);
			ops.add(() -> switchAt(x + w - p.d(62), y + rowH / 2 - p.d(11), t));
			hit(x, y, x + w, y + rowH, () -> { set.accept(!value); Config.save(); });
			return next;
		}

		float slider(float y, String icon, String title, String valueText, float frac, Consumer<Double> set) {
			float next = base(y, icon, title, null);
			float x2 = x + w - p.d(96), x1 = x2 - p.d(200), sy = y + rowH / 2;
			ops.add(() -> {
				p.rect(x1, sy - p.d(2), x2 - x1, p.d(4), p.d(2), c(0x33FFFFFF));
				float f = Math.max(0, Math.min(1, frac));
				p.rect(x1, sy - p.d(2), (x2 - x1) * f, p.d(4), p.d(2), c(accent()));
				float k = p.d(16);
				p.circle(x1 + (x2 - x1) * f, sy, k / 2, c(TEXT));
				float bw = p.d(56);
				p.panel(x2 + p.d(16), sy - p.d(14), bw, p.d(28), p.d(7), c(0x20000000), c(LINE));
				p.textCenteredMid(valueText, x2 + p.d(16) + bw / 2, sy, 12, c(TEXT2), false);
			});
			hit(x1 - p.d(8), y, x2 + p.d(8), y + rowH, () -> { dragAction = set; dragX1 = x1; dragX2 = x2; });
			return next;
		}

		float swatches(float y, String icon, String title, int[] colors, int current, Consumer<Integer> set) {
			float next = base(y, icon, title, null);
			float d = p.d(20), g = p.d(10), sy = y + rowH / 2;
			float sx0 = x + w - p.d(24) - colors.length * (d + g) + g;
			float sx = sx0;
			for (int col : colors) {
				int pick = col;
				float fx = sx;
				boolean on = (col | 0xFF000000) == (current | 0xFF000000);
				ops.add(() -> {
					if (on) p.circleRing(fx + d / 2, sy, d / 2 + p.d(4), c(TEXT));
					p.circle(fx + d / 2, sy, d / 2, c(pick | 0xFF000000));
				});
				hit(sx - p.d(4), sy - d / 2 - p.d(4), sx + d + p.d(4), sy + d / 2 + p.d(4), () -> { set.accept(pick); Config.save(); });
				sx += d + g;
			}
			return next;
		}

		float button(float y, String icon, String title, String sub, String label, Runnable action) {
			float next = base(y, icon, title, sub);
			float bw = p.width(label, 12.5f, true) + p.d(32), bh = p.d(32), bx = x + w - p.d(24) - bw, by = y + rowH / 2 - bh / 2;
			ops.add(() -> {
				boolean hov = inView() && hover(bx, by, bx + bw, by + bh);
				p.panel(bx, by, bw, bh, p.d(8), c(hov ? 0x24FFFFFF : 0x12FFFFFF), c(LINE2));
				p.textCenteredMid(label, bx + bw / 2, by + bh / 2, 12.5f, c(TEXT), true);
			});
			hit(bx, by, bx + bw, by + bh, action);
			return next;
		}
	}

	// ---------- emotes ----------
	private float drawEmotes(float cx, float y, float cw, float top, float bottom) {
		Emote[] all = Emote.values();
		float gap = p.d(12);
		int cols = 4;
		float cardW = (cw - gap * (cols - 1)) / cols, cardH = p.d(124);
		int i = 0;
		boolean inView = my >= top && my < bottom;
		for (int e = 0; e < all.length; e++) {
			Emote em = all[e];
			if (!matches(em.label)) continue;
			float x = cx + (i % cols) * (cardW + gap), yy = y + (i / cols) * (cardH + gap);
			boolean hov = inView && hover(x, yy, x + cardW, yy + cardH);
			float hv = anim("emote:" + em.name(), hov ? 1 : 0);
			p.panel(x, yy, cardW, cardH, p.d(12), c(Ui.mix(CARD, CARD_HOVER, hv)), c(Ui.mix(LINE, Ui.alpha(accent(), 0.6f), hv)));
			float tile = p.d(44);
			p.rect(x + cardW / 2 - tile / 2, yy + p.d(18), tile, tile, p.d(10), c(Ui.mix(0x14FFFFFF, Ui.alpha(accent(), 0.2f), hv)));
			p.icon(all[e].icon, x + cardW / 2, yy + p.d(18) + tile / 2, 22, c(Ui.mix(TEXT2, accent(), hv)));
			p.textCentered(em.label, x + cardW / 2, yy + p.d(78), 13.5f, c(TEXT), true);
			p.textCentered(hov ? "Play" : (em.duration == 0 ? "Loops" : (em.duration / 1000f) + "s"), x + cardW / 2, yy + p.d(78) + p.cap(13.5f) + p.d(8), 12, c(hov ? accent() : MUTED), false);
			hit(x, yy, x + cardW, yy + cardH, () -> { close(); Emotes.play(em); });
			i++;
		}
		y += ((i + cols - 1) / cols) * (cardH + gap) + p.d(12);
		Rows r = new Rows(cx, cw, top, bottom);
		y = r.start(y);
		y = r.toggle(y, "eye", "Third person while emoting", "The camera turns to face you, then switches back", Config.get.emoteThirdPerson, v -> Config.get.emoteThirdPerson = v);
		y = r.toggle(y, "footprints", "Stop when moving", "Walking, jumping or attacking ends the emote", Config.get.emoteStopOnMove, v -> Config.get.emoteStopOnMove = v);
		y = r.button(y, "keyboard", "Emote wheel key", "Change it in Options, Controls, Key Binds", LemonClient.emoteKey.getBoundKeyLocalizedText().getString(), () -> {});
		return r.end(y);
	}

	// ---------- mods ----------
	private float drawMods(float cx, float y, float cw, float top, float bottom) {
		if (mods == null) mods = loadMods();
		Rows r = new Rows(cx, cw, top, bottom);
		y = r.start(y);
		int n = 0;
		for (ModEntry e : mods) {
			if (!matches(e.name, e.id)) continue;
			y = r.button(y, "puzzle", e.name, e.id, "Open", () -> {
				try { client.setScreen(e.factory.create(this)); }
				catch (Throwable t) { LemonClient.LOG.warn("Could not open settings for {}", e.id, t); }
			});
			n++;
		}
		y = r.end(y);
		if (n == 0) p.text(mods.isEmpty() ? "None of the mods here have a settings screen" : "No mods match", cx, y + p.d(8), 14, c(MUTED), false);
		return y + p.d(30);
	}

	// ---------- settings ----------
	private float drawSettings(float cx, float y, float cw, float top, float bottom) {
		Rows r = new Rows(cx, cw, top, bottom);
		y = r.start(y);
		y = r.swatches(y, "palette", "Accent colour", ACCENTS, Config.get.accent, col -> Config.get.accent = col);
		y = r.button(y, "keyboard", "Menu key", "Change it in Options, Controls, Key Binds", LemonClient.menuKey.getBoundKeyLocalizedText().getString(), () -> {});
		y = r.button(y, "move", "HUD layout", "Drag modules where you want them", "Edit HUD", () -> client.setScreen(new HudEditorScreen(this)));
		y = r.button(y, "refresh-ccw", "Reset HUD positions", "Every module goes back where it started", "Reset", () -> {
			for (HudModule m : Modules.HUD) { var s = m.state(); s.x = s.y = -1; }
			Config.save();
		});
		y = r.end(y);
		String ver = FabricLoader.getInstance().getModContainer("lemonclient").map(cnt -> cnt.getMetadata().getVersion().getFriendlyString()).orElse("");
		p.text("Lemon Client mod " + ver, cx, y + p.d(16), 12, c(MUTED), false);
		return y + p.d(40);
	}

	// ---------- plumbing ----------
	private void go(Page target) {
		page = lastPage = target; editing = null; scroll = scrollTarget = 0;
		if (target == Page.SETTINGS) { search = ""; searchFocus = false; }
	}

	private List<ModEntry> loadMods() {
		List<ModEntry> out = new ArrayList<>();
		if (!FabricLoader.getInstance().isModLoaded("modmenu")) return out;
		Map<String, ConfigScreenFactory<?>> found = new HashMap<>();
		try {
			for (EntrypointContainer<ModMenuApi> cont : FabricLoader.getInstance().getEntrypointContainers("modmenu", ModMenuApi.class)) {
				try {
					ModMenuApi api = cont.getEntrypoint();
					ConfigScreenFactory<?> f = api.getModConfigScreenFactory();
					if (f != null) found.putIfAbsent(cont.getProvider().getMetadata().getId(), f);
					api.getProvidedConfigScreenFactories().forEach(found::putIfAbsent);
				} catch (Throwable t) { /* one broken mod should not hide the rest */ }
			}
		} catch (Throwable t) { return out; }
		found.forEach((id, f) -> {
			if (id.equals("lemonclient") || id.equals("modmenu") || id.equals("minecraft") || id.equals("java") || id.equals("fabricloader")) return;
			String name = FabricLoader.getInstance().getModContainer(id).map(ModContainer::getMetadata).map(md -> md.getName()).orElse(id);
			out.add(new ModEntry(id, name, f));
		});
		out.sort((a, b) -> a.name.compareToIgnoreCase(b.name));
		return out;
	}

	private double lastMouseX, lastMouseY;

	@Override
	public void mouseMoved(double x, double y) { lastMouseX = x; lastMouseY = y; }

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		lastMouseX = click.x(); lastMouseY = click.y();
		if (click.button() == 0 && p != null) {
			double px = p.mx(click.x()), py = p.mx(click.y());
			boolean wasSearch = searchFocus;
			searchFocus = false;
			for (int i = hits.size() - 1; i >= 0; i--) {
				Hit h = hits.get(i);
				if (px >= h.x1 && px < h.x2 && py >= h.y1 && py < h.y2 && py >= h.clipTop && py < h.clipBottom) {
					h.action.run();
					if (dragAction != null) updateDrag(px);
					return true;
				}
			}
			if (wasSearch) return true;
		}
		return super.mouseClicked(click, doubled);
	}

	@Override
	public boolean mouseDragged(Click click, double dx, double dy) {
		lastMouseX = click.x(); lastMouseY = click.y();
		if (dragAction != null && p != null) { updateDrag(p.mx(click.x())); return true; }
		return super.mouseDragged(click, dx, dy);
	}

	private void updateDrag(double px) {
		double f = (px - dragX1) / (double) (dragX2 - dragX1);
		dragAction.accept(Math.max(0, Math.min(1, f)));
	}

	@Override
	public boolean mouseReleased(Click click) {
		if (dragAction != null) { dragAction = null; Config.save(); return true; }
		return super.mouseReleased(click);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double h, double v) {
		scrollTarget -= (float) v * (p == null ? 40 : p.d(60));
		return true;
	}

	@Override
	public boolean keyPressed(KeyInput input) {
		int k = input.key();
		if (searchFocus) {
			if (k == GLFW.GLFW_KEY_BACKSPACE) { if (!search.isEmpty()) search = search.substring(0, search.length() - 1); return true; }
			if (k == GLFW.GLFW_KEY_ESCAPE || k == GLFW.GLFW_KEY_ENTER) { searchFocus = false; return true; }
			return true;
		}
		if (k == GLFW.GLFW_KEY_ESCAPE && editing != null) { editing = null; return true; }
		if (LemonClient.menuKey.matchesKey(input)) { close(); return true; }
		if (k == GLFW.GLFW_KEY_F && (input.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0) { searchFocus = true; return true; }
		return super.keyPressed(input);
	}

	@Override
	public boolean charTyped(CharInput input) {
		if (searchFocus && input.isValidChar() && search.length() < 32) { search += input.asString(); scroll = scrollTarget = 0; return true; }
		return super.charTyped(input);
	}

	@Override
	public void close() {
		Config.save();
		client.setScreen(parent);
	}
}
