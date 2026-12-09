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
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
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

	// Where you were last time, so closing the menu to look at a change and opening it again lands you back there.
	private static Page lastPage = Page.MODULES;
	private static Module.Category lastFilter = null;
	private static Module lastEditing;
	private static float lastScroll;
	/** Scroll of the list you opened a module from, so Back lands on the same spot. */
	private static float listScroll;
	private static String lastSearch = "";
	private Page page = lastPage;
	private Module.Category filter = lastFilter;
	private Module editing = lastEditing;
	private String search = lastSearch;
	/** Held Tab (or the Peek button): the menu fades away so you can see the game, and comes back on release. */
	private boolean peekKey, peekMouse;
	private float peekT;
	private boolean played, opened;
	private String hoverKey = "";
	private boolean searchFocus;
	private float scroll, scrollTarget;
	private final long openedAt = Util.getMillis();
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
		super(Component.literal("Lemon Client"));
		this.parent = parent;
		scroll = scrollTarget = lastScroll;
	}

	/** Opens straight on one module's settings; closing goes back to parent. */
	public static LemonMenuScreen forModule(Screen parent, Module m) {
		LemonMenuScreen s = new LemonMenuScreen(parent);
		s.editing = lastEditing = m;
		s.scroll = s.scrollTarget = 0;
		return s;
	}

	@Override
	protected void init() {
		if (!opened) { opened = true; Sfx.play(Sfx.OPEN); }
	}

	private void snd(net.minecraft.sounds.SoundEvent e) { snd(e, 1f); }
	private void snd(net.minecraft.sounds.SoundEvent e, float pitch) { played = true; Sfx.play(e, pitch); }
	private void setEditing(Module m) {
		if (m != null && editing == null) listScroll = scrollTarget;
		float to = m == null && editing != null ? listScroll : 0;
		editing = lastEditing = m; scroll = scrollTarget = to;
	}

	@Override public boolean isPauseScreen() { return false; }

	private int accent() { return Config.get.accent | 0xFF000000; }
	private int c(int color) { return Ui.alpha(color, fade); }

	// ---------- frame ----------
	@Override
	public void render(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
		hits.clear();
		p = Paint.begin(ctx);
		mx = p.mx(mouseX); my = p.mx(mouseY);
		float t = Ui.easeOut((Util.getMillis() - openedAt) / 220f);
		peekT = Ui.approach(peekT, peeking() ? 1 : 0, 1 / 60f, 18f);
		fade = t * (1 - peekT);
		lastScroll = scrollTarget;
		if (fade < 0.02f) { drawPeekHint(); p.end(); return; }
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
		if (peekT > 0.02f) drawPeekHint();
		// a soft tick when the pointer moves onto something you can click
		String hk = "";
		for (int i = hits.size() - 1; i >= 0; i--) {
			Hit h = hits.get(i);
			if (mx >= h.x1 && mx < h.x2 && my >= h.y1 && my < h.y2 && my >= h.clipTop && my < h.clipBottom) { hk = Math.round(h.x1) + ":" + Math.round(h.y1 + scroll); break; }
		}
		if (!hk.isEmpty() && !hk.equals(hoverKey) && dragAction == null && peekT < 0.5f) Sfx.hover();
		hoverKey = hk;
		p.end();
	}

	private boolean peeking() { return peekKey || peekMouse; }

	// While peeking, no blur or dim behind the menu: you are there to look at the game.
	@Override
	public void renderBackground(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
		if (peekT > 0.3f) return;
		super.renderBackground(ctx, mouseX, mouseY, delta);
	}

	private void drawPeekHint() {
		float a = peekT;
		String msg = peekMouse ? "Release to go back" : "Release Tab to go back";
		float w = p.width(msg, 12.5f, true) + p.d(48), h = p.d(34);
		float x = (p.w - w) / 2f, y = p.h - p.d(64);
		p.panel(x, y, w, h, h / 2, Ui.alpha(0xE0141415, a), Ui.alpha(LINE2, a));
		p.icon("eye", x + p.d(20), y + h / 2, 14, Ui.alpha(accent(), a));
		p.textMid(msg, x + p.d(34), y + h / 2, 12.5f, Ui.alpha(TEXT, a), true);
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
		boolean caret = searchFocus && (Util.getMillis() / 500) % 2 == 0;
		String shown = search.isEmpty() && !searchFocus ? "Search" : p.fit(search, swd - p.d(70), 14, false) + (caret ? "|" : "");
		p.textMid(shown, sx + p.d(34), sy + sh / 2, 13, c(search.isEmpty() && !searchFocus ? MUTED : TEXT), false);
		hit(sx, sy, sx + swd, sy + sh, () -> { searchFocus = true; played = true; if (editing != null) setEditing(null); if (page != Page.MODULES && page != Page.EMOTES && page != Page.MODS) go(Page.MODULES); });

		float ny = sy + sh + p.d(24);
		ny = navLabel("Client", x + pad, ny);
		ny = navItem("Modules", "layout-grid", page == Page.MODULES || editing != null, x + pad, ny, swd, () -> go(Page.MODULES));
		ny = navItem("Emotes", "smile", page == Page.EMOTES && editing == null, x + pad, ny, swd, () -> go(Page.EMOTES));
		ny = navItem("Mod settings", "puzzle", page == Page.MODS && editing == null, x + pad, ny, swd, () -> go(Page.MODS));
		ny += p.d(18);
		ny = navLabel("Customize", x + pad, ny);
		ny = navItem("Edit HUD", "move", false, x + pad, ny, swd, () -> minecraft.setScreen(new HudEditorScreen(this)));
		navItem("Settings", "settings", page == Page.SETTINGS && editing == null, x + pad, ny, swd, () -> go(Page.SETTINGS));

		String hint = LemonClient.menuKey.getTranslatedKeyMessage().getString() + " to close";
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
			hit(cx, cy - p.d(4), cx + b, cy - p.d(4) + b, () -> { snd(Sfx.BACK); setEditing(null); });
			tx += b + p.d(12);
			// Peek: hold to see the game behind the menu, e.g. to judge a sky or a trail
			String pk = "Hold to peek";
			float pw = p.width(pk, 12.5f, true) + p.d(46), ph = p.d(32), px = cx + cw - pw, py = cy - p.d(4);
			boolean ph2 = hover(px, py, px + pw, py + ph);
			p.panel(px, py, pw, ph, p.d(8), c(ph2 ? 0x24FFFFFF : 0x12FFFFFF), c(LINE2));
			p.icon("eye", px + p.d(18), py + ph / 2, 14, c(ph2 ? accent() : TEXT2));
			p.textMid(pk, px + p.d(32), py + ph / 2, 12.5f, c(TEXT), true);
			p.text("or hold Tab", px + pw - p.width("or hold Tab", 11, false), py + ph + p.d(8), 11, c(MUTED), false);
			hit(px, py, px + pw, py + ph, () -> { peekMouse = true; played = true; });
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
			case EMOTES -> "Hold " + LemonClient.emoteKey.getTranslatedKeyMessage().getString() + " in game for the wheel. Only you see your emotes";
			case MODS -> "Settings screens of the mods in this instance";
			case SETTINGS -> "Lemon Client in-game settings";
		};
		p.text(sub, tx, cy + p.d(30), 12.5f, c(MUTED), false);
	}

	private static String fmtValue(Module.Setting st, float v) {
		String num = st.step() < 1 ? (Math.abs(v - Math.round(v)) < 0.01f ? String.valueOf(Math.round(v)) : String.format("%.1f", v)) : String.valueOf(Math.round(v));
		if (st.unit().equals("%")) return num + "%";
		return num + (st.unit().isEmpty() ? "" : st.unit().startsWith(" ") ? st.unit() : " " + st.unit());
	}

	private static String label(Module.Category k) { return k == null ? "All" : k.label; }

	private int count() {
		int n = 0;
		for (Module m : Modules.ALL) if (visible(m)) n++;
		return n;
	}

	private boolean visible(Module m) {
		if (!m.listed()) return false;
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
		hit(x, y, x + w, y + h, () -> { m.setEnabled(!on); snd(on ? Sfx.OFF : Sfx.ON); });
		hit(gx, gy, gx + gb, gy + gb, () -> { setEditing(m); snd(Sfx.SELECT); });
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
	private static boolean isSwitch(Module m, Module.Setting st) {
		if (st.kind() == Module.Kind.TOGGLE) return true;
		if (st.kind() != Module.Kind.AUTO || st.max() - st.min() != 1 || st.step() != 1) return false;
		return "Off".equals(m.display(st, st.min())) && "On".equals(m.display(st, st.max()));
	}

	/** The setting waiting for a key press, and the text box being typed in. */
	private Module.Setting listening, typing;
	private Module listeningModule, typingModule;

	private static String keyName(int key) {
		if (key < 0) return "None";
		String n = com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM.getOrCreate(key).getDisplayName().getString();
		return n.length() > 14 ? n.substring(0, 14) : n.toUpperCase(java.util.Locale.ROOT);
	}
	private float drawModuleSettings(float cx, float y, float cw, float top, float bottom) {
		Module m = editing;
		Config.ModuleState s = m.state();
		List<Runnable> rows = new ArrayList<>();
		float[] yy = { y };
		Rows r = new Rows(cx, cw, top, bottom);
		y = r.start(y);
		y = r.toggle(y, "power", "Enabled", m.isHud() ? "Show it on screen" : "Turn this feature on", s.enabled, v -> m.setEnabled(v));
		List<Module.Setting> all = m.settings();
		String section = null;
		for (int si = 0; si < all.size(); si++) {
			Module.Setting st = all.get(si);
			if (st.section() != null && !st.section().equals(section)) {
				// a heading, then a new card for the group
				section = st.section();
				y = r.end(y);
				float hy = y + p.d(20);
				String head = section;
				p.text(head, cx + p.d(4), hy, 12.5f, c(MUTED), true);
				y = r.start(hy + p.d(22));
			}
			if (isSwitch(m, st)) {
				// switches pair up, two to a row, while the next setting is also a switch in the same group
				Module.Setting st2 = null;
				if (si + 1 < all.size()) {
					Module.Setting n = all.get(si + 1);
					if (isSwitch(m, n) && java.util.Objects.equals(n.section(), st.section())) { st2 = n; si++; }
				}
				y = r.toggle2(y, m, st, st2);
				continue;
			}
			float v = m.value(st);
			switch (st.kind()) {
				case KEY -> { y = r.keyRow(y, m, st); continue; }
				case COLOR -> { Module.Setting cs = st; y = r.swatches(y, st.icon(), st.title(), SWATCHES, m.colorOf(st), col -> m.setColor(cs, col)); continue; }
				case TEXT -> { y = r.textRow(y, m, st); continue; }
				default -> {}
			}
			String named = m.display(st, v);
			int options = Math.round((st.max() - st.min()) / st.step()) + 1;
			if (named != null && st.step() >= 1 && options <= 12) {
				String[] names = new String[options];
				int[] dots = new int[options];
				int len = 0;
				for (int i = 0; i < options; i++) { names[i] = m.display(st, st.min() + i * st.step()); dots[i] = m.optionColor(st, i); len += names[i].length(); }
				int cur = Math.round((v - st.min()) / st.step());
				if (options <= 6 && len <= 48) y = r.chips(y, st.icon(), st.title(), names, dots, cur, i -> { m.setValue(st, st.min() + i * st.step()); Config.save(); });
				else y = r.cycle(y, st.icon(), st.title(), names, cur, i -> { m.setValue(st, st.min() + i * st.step()); Config.save(); });
				continue;
			}
			String shown = named != null ? named : fmtValue(st, v);
			y = r.slider(y, st.icon(), st.title(), shown, (v - st.min()) / (st.max() - st.min()),
				d -> m.setValue(st, st.min() + (st.max() - st.min()) * d.floatValue()),
				dir -> { m.setValue(st, m.value(st) + dir * st.step()); Config.save(); });
		}
		if (!m.isHud() && m.hasColor()) {
			y = r.swatches(y, "palette", "Colour", SWATCHES, m.color(), col -> { s.color = col; s.colorSet = true; Config.save(); });
		}
		if (m.isHud()) {
			y = r.toggle(y, "layers", "Background", "Dark box behind the module", s.background, v -> s.background = v);
			y = r.toggle(y, "sparkles", "Text shadow", "Shadow under the text", s.shadow, v -> s.shadow = v);
			y = r.slider(y, "sliders-horizontal", "Size", String.format("%.0f%%", s.scale * 100), (s.scale - 0.5f) / 1.5f,
				v -> s.scale = Math.round((0.5f + 1.5f * v.floatValue()) * 20) / 20f,
				dir -> { s.scale = Math.max(0.5f, Math.min(2f, Math.round((s.scale + dir * 0.05f) * 20) / 20f)); Config.save(); });
			y = r.swatches(y, "palette", "Text colour", SWATCHES, s.color, col -> s.color = col);
			y = r.button(y, "move", "Position", "Drag it anywhere in the HUD editor", "Edit HUD", () -> minecraft.setScreen(new HudEditorScreen(this)));
		}
		y = r.button(y, "refresh-ccw", "Reset module", m.isHud() ? "Every setting, the position, size and colours" : "Every setting back to its default", "Reset", () -> { resetModule(m); snd(Sfx.BACK); });
		y = r.end(y);
		if (m instanceof HudModule hm) {
			y += p.d(22);
			p.text("Preview", cx, y, 13, c(MUTED), false);
			y += p.d(24);
			float pw = Math.min(cw, p.d(420)), ph = p.d(150);
			p.panel(cx, y, pw, ph, p.d(12), c(0x30000000), c(LINE));
			// the real HUD draws in GUI units; go back to them for the preview
			p.end();
			var ctx = p.ctx;
			float g = p.gs;
			int mw = hm.width(minecraft, true), mh = hm.height(minecraft, true);
			// shrink to fit the box, so tall or wide modules never spill out of the preview
			float sc = Modules.scale(hm);
			if (mw > 0 && mh > 0) sc = Math.min(sc, Math.min((pw - p.d(24)) / g / mw, (ph - p.d(24)) / g / mh));
			ctx.pose().pushMatrix();
			ctx.pose().translate((cx + pw / 2) / g - mw * sc / 2, (y + ph / 2) / g - mh * sc / 2);
			ctx.pose().scale(sc, sc);
			hm.draw(ctx, minecraft, true);
			ctx.pose().popMatrix();
			ctx.pose().pushMatrix();
			ctx.pose().scale(1f / g, 1f / g);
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
				float isz = p.d(24);
				if (!(icon.startsWith("mod:") && p.modIcon(icon.substring(4), x + p.d(28) - isz / 2, y + rowH / 2 - isz / 2, isz)))
					p.icon(icon.startsWith("mod:") ? "puzzle" : icon, x + p.d(28), y + rowH / 2, 17, c(TEXT2));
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
			hit(x, y, x + w, y + rowH, () -> { set.accept(!value); Config.save(); snd(value ? Sfx.OFF : Sfx.ON); });
			return next;
		}

		/** A slider with minus and plus buttons on either side of the value, for exact steps. */
		float slider(float y, String icon, String title, String valueText, float frac, Consumer<Double> set, Consumer<Integer> step) {
			float next = base(y, icon, title, null);
			float bs = p.d(28), bw = p.d(64), sy = y + rowH / 2;
			float plusX = x + w - p.d(20) - bs, boxX = plusX - p.d(4) - bw, minusX = boxX - p.d(4) - bs;
			float x2 = minusX - p.d(20), x1 = x2 - p.d(180);
			ops.add(() -> {
				p.rect(x1, sy - p.d(2), x2 - x1, p.d(4), p.d(2), c(0x33FFFFFF));
				float f = Math.max(0, Math.min(1, frac));
				p.rect(x1, sy - p.d(2), (x2 - x1) * f, p.d(4), p.d(2), c(accent()));
				float k = p.d(16);
				boolean kh = inView() && hover(x1 - p.d(8), y, x2 + p.d(8), y + rowH);
				p.circle(x1 + (x2 - x1) * f, sy, k / 2 + (kh ? p.d(1.5f) : 0), c(TEXT));
				p.panel(boxX, sy - bs / 2, bw, bs, p.d(7), c(0x20000000), c(LINE));
				p.textCenteredMid(valueText, boxX + bw / 2, sy, 12, c(TEXT), true);
				stepBtn(minusX, sy - bs / 2, bs, false);
				stepBtn(plusX, sy - bs / 2, bs, true);
			});
			hit(x1 - p.d(8), y, x2 + p.d(8), y + rowH, () -> { dragAction = set; dragX1 = x1; dragX2 = x2; played = true; });
			hit(minusX, sy - bs / 2, minusX + bs, sy + bs / 2, () -> { step.accept(-1); snd(Sfx.CLICK, 0.9f); });
			hit(plusX, sy - bs / 2, plusX + bs, sy + bs / 2, () -> { step.accept(1); snd(Sfx.CLICK, 1.1f); });
			return next;
		}

		private void stepBtn(float bx, float by, float bs, boolean plus) {
			boolean hov = inView() && hover(bx, by, bx + bs, by + bs);
			p.panel(bx, by, bs, bs, p.d(7), c(hov ? 0x26FFFFFF : 0x12FFFFFF), c(LINE2));
			float cxm = bx + bs / 2, cym = by + bs / 2, l = p.d(5), th = p.d(1.5f);
			p.rect(cxm - l, cym - th / 2, l * 2, th, 0, c(hov ? TEXT : TEXT2));
			if (plus) p.rect(cxm - th / 2, cym - l, th, l * 2, 0, c(hov ? TEXT : TEXT2));
		}

		/** Named choices as clickable chips that wrap onto more lines. The title sits above them. */
		float chips(float y, String icon, String title, String[] names, int[] dots, int current, java.util.function.IntConsumer pick) {
			boolean first = y <= groupStart;
			float padX = p.d(56), chipH = p.d(34), gap = p.d(8), maxW = w - padX - p.d(24);
			float[][] pos = new float[names.length][];
			float lx = 0, ly = 0;
			for (int i = 0; i < names.length; i++) {
				float cw2 = p.width(names[i], 12.5f, true) + p.d(28) + (dots[i] != 0 ? p.d(16) : 0);
				if (lx > 0 && lx + cw2 > maxW) { lx = 0; ly += chipH + gap; }
				pos[i] = new float[] { lx, ly, cw2 };
				lx += cw2 + gap;
			}
			float titleH = p.d(44), rowHeight = titleH + ly + chipH + p.d(18);
			ops.add(() -> {
				if (!first) p.rect(x + p.d(16), y, w - p.d(32), 1, 0, c(LINE));
				p.icon(icon, x + p.d(28), y + titleH / 2 + p.d(2), 17, c(TEXT2));
				p.textMid(title, x + padX, y + titleH / 2 + p.d(2), 13.5f, c(TEXT), true);
			});
			for (int i = 0; i < names.length; i++) {
				final int idx = i;
				float bx = x + padX + pos[i][0], by = y + titleH + pos[i][1], bw = pos[i][2];
				ops.add(() -> {
					boolean on = idx == current;
					boolean hov = inView() && hover(bx, by, bx + bw, by + chipH);
					float a = anim("chip:" + title + idx, on ? 1 : 0);
					int bg = Ui.mix(hov ? 0x22FFFFFF : 0x10FFFFFF, Ui.alpha(accent(), 0.95f), a);
					p.panel(bx, by, bw, chipH, p.d(8), c(bg), c(Ui.mix(hov ? LINE2 : LINE, accent(), a)));
					float tx = bx + p.d(14);
					if (dots[idx] != 0) {
						p.circle(tx + p.d(5), by + chipH / 2, p.d(5), c(dots[idx] | 0xFF000000));
						tx += p.d(16);
					}
					p.textMid(names[idx], tx, by + chipH / 2, 12.5f, c(Ui.mix(hov ? TEXT : TEXT2, ON_ACCENT, a)), true);
				});
				hit(bx, by, bx + bw, by + chipH, () -> { pick.accept(idx); snd(Sfx.SELECT, 0.9f + idx * 0.04f); });
			}
			return y + rowHeight;
		}

		/** Two compact switches side by side, like a checklist. The right one may be null. */
		float toggle2(float y, Module m, Module.Setting a, Module.Setting b) {
			boolean first = y <= groupStart;
			float h = p.d(46);
			ops.add(() -> { if (!first) p.rect(x + p.d(16), y, w - p.d(32), 1, 0, c(LINE)); });
			half(y, h, x, w / 2f, m, a);
			if (b != null) half(y, h, x + w / 2f, w / 2f, m, b);
			return y + h;
		}

		private void half(float y, float h, float hx, float hw, Module m, Module.Setting st) {
			boolean value = m.on(st);
			float t = anim("t2:" + m.id + st.key(), value ? 1 : 0);
			ops.add(() -> {
				if (inView() && hover(hx + p.d(4), y + p.d(4), hx + hw - p.d(4), y + h - p.d(4))) p.rect(hx + p.d(4), y + p.d(4), hw - p.d(8), h - p.d(8), p.d(8), c(0x0AFFFFFF));
				switchAt(hx + p.d(20), y + h / 2 - p.d(11), t);
				p.textMid(p.fit(st.title(), hw - p.d(96), 13, true), hx + p.d(80), y + h / 2, 13, c(value ? TEXT : TEXT2), true);
			});
			hit(hx, y, hx + hw, y + h, () -> { m.setValue(st, value ? st.min() : st.max()); Config.save(); snd(value ? Sfx.OFF : Sfx.ON); });
		}

		/** One choice at a time with arrows either side, for longer lists. */
		float cycle(float y, String icon, String title, String[] names, int current, java.util.function.IntConsumer pick) {
			float next = base(y, icon, title, null);
			float bs = p.d(28), lw = p.d(170), sy = y + rowH / 2;
			float rx = x + w - p.d(20) - bs, lx = rx - lw - bs;
			ops.add(() -> {
				arrow(lx, sy - bs / 2, bs, false);
				p.textCenteredMid(p.fit(names[current], lw - p.d(8), 12.5f, true), lx + bs + lw / 2, sy, 12.5f, c(TEXT), true);
				arrow(rx, sy - bs / 2, bs, true);
			});
			hit(lx, sy - bs / 2, lx + bs, sy + bs / 2, () -> { pick.accept((current - 1 + names.length) % names.length); snd(Sfx.SELECT, 0.95f); });
			hit(rx, sy - bs / 2, rx + bs, sy + bs / 2, () -> { pick.accept((current + 1) % names.length); snd(Sfx.SELECT, 1.05f); });
			hit(lx + bs, sy - bs / 2, rx, sy + bs / 2, () -> { pick.accept((current + 1) % names.length); snd(Sfx.SELECT, 1.05f); });
			return next;
		}

		private void arrow(float bx, float by, float bs, boolean right) {
			boolean hov = inView() && hover(bx, by, bx + bs, by + bs);
			p.panel(bx, by, bs, bs, p.d(7), c(hov ? 0x26FFFFFF : 0x12FFFFFF), c(LINE2));
			float cxm = bx + bs / 2, cym = by + bs / 2;
			var ms = p.ctx.pose();
			ms.pushMatrix();
			if (right) { ms.translate(cxm, cym); ms.scale(-1, 1); ms.translate(-cxm, -cym); }
			p.icon("chevron-left", cxm, cym, 14, c(hov ? TEXT : TEXT2));
			ms.popMatrix();
		}

		/** A key to press: click, then press any key. Escape clears it. */
		float keyRow(float y, Module m, Module.Setting st) {
			float next = base(y, st.icon(), st.title(), null);
			boolean on = listening == st && listeningModule == m;
			String label = on ? "Press a key" : keyName(m.keyOf(st));
			float bw = Math.max(p.d(96), p.width(label, 12.5f, true) + p.d(32)), bh = p.d(32), bx = x + w - p.d(24) - bw, by = y + rowH / 2 - bh / 2;
			ops.add(() -> {
				boolean hov = inView() && hover(bx, by, bx + bw, by + bh);
				p.panel(bx, by, bw, bh, p.d(8), c(on ? Ui.alpha(accent(), 0.25f) : hov ? 0x24FFFFFF : 0x12FFFFFF), c(on ? accent() : LINE2));
				p.textCenteredMid(label, bx + bw / 2, by + bh / 2, 12.5f, c(TEXT), true);
			});
			hit(bx, by, bx + bw, by + bh, () -> { listening = st; listeningModule = m; typing = null; snd(Sfx.SELECT); });
			return next;
		}

		/** A short line of text, typed in place. */
		float textRow(float y, Module m, Module.Setting st) {
			float next = base(y, st.icon(), st.title(), null);
			boolean on = typing == st && typingModule == m;
			String v = m.textOf(st);
			boolean caret = on && (Util.getMillis() / 500) % 2 == 0;
			float bw = p.d(220), bh = p.d(32), bx = x + w - p.d(24) - bw, by = y + rowH / 2 - bh / 2;
			ops.add(() -> {
				p.panel(bx, by, bw, bh, p.d(8), c(0x30000000), c(on ? accent() : LINE2));
				p.textMid(p.fit(v, bw - p.d(28), 12.5f, false) + (caret ? "|" : ""), bx + p.d(12), by + bh / 2, 12.5f, c(TEXT), false);
			});
			hit(bx, by, bx + bw, by + bh, () -> { typing = st; typingModule = m; listening = null; searchFocus = false; snd(Sfx.CLICK); });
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
				hit(sx - p.d(4), sy - d / 2 - p.d(4), sx + d + p.d(4), sy + d / 2 + p.d(4), () -> { set.accept(pick); Config.save(); snd(Sfx.SELECT); });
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
			hit(x, yy, x + cardW, yy + cardH, () -> { played = true; onClose(); Emotes.play(em); });
			i++;
		}
		y += ((i + cols - 1) / cols) * (cardH + gap) + p.d(12);
		Rows r = new Rows(cx, cw, top, bottom);
		y = r.start(y);
		y = r.toggle(y, "eye", "Third person while emoting", "The camera turns to face you, then switches back", Config.get.emoteThirdPerson, v -> Config.get.emoteThirdPerson = v);
		y = r.toggle(y, "footprints", "Stop when moving", "Walking, jumping or attacking ends the emote", Config.get.emoteStopOnMove, v -> Config.get.emoteStopOnMove = v);
		y = r.button(y, "keyboard", "Emote wheel key", "Change it in Options, Controls, Key Binds", LemonClient.emoteKey.getTranslatedKeyMessage().getString(), () -> {});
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
			y = r.button(y, "mod:" + e.id, e.name, null, "Open", () -> {
				try { minecraft.setScreen(e.factory.create(this)); }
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
		y = r.slider(y, "music", "Menu sounds", Config.get.uiSound == 0 ? "Off" : Config.get.uiSound + "%", Config.get.uiSound / 100f,
			d -> Config.get.uiSound = (int) Math.round(d * 20) * 5,
			dir -> { Config.get.uiSound = Math.max(0, Math.min(100, Config.get.uiSound + dir * 10)); Config.save(); });
		y = r.button(y, "keyboard", "Menu key", "Change it in Options, Controls, Key Binds", LemonClient.menuKey.getTranslatedKeyMessage().getString(), () -> {});
		y = r.button(y, "move", "HUD layout", "Drag modules where you want them", "Edit HUD", () -> minecraft.setScreen(new HudEditorScreen(this)));
		y = r.button(y, "refresh-ccw", "Reset HUD positions", "Every module goes back where it started", "Reset", () -> {
			for (HudModule m : Modules.HUD) { var s = m.state(); s.x = s.y = -1; }
			Config.save();
		});
		y = r.button(y, "rotate-ccw", "Reset all modules", "Every module's settings, positions and colours back to default (on or off stays)", resetArmed ? "Click again" : "Reset all", () -> {
			if (!resetArmed) { resetArmed = true; return; }
			resetArmed = false;
			for (Module m : Modules.ALL) resetModule(m);
			snd(Sfx.BACK);
		});
		y = r.end(y);
		String ver = FabricLoader.getInstance().getModContainer("lemonclient").map(cnt -> cnt.getMetadata().getVersion().getFriendlyString()).orElse("");
		p.text("Lemon Client mod " + ver, cx, y + p.d(16), 12, c(MUTED), false);
		return y + p.d(40);
	}

	private boolean resetArmed;

	static void resetModule(Module m) {
		Config.ModuleState s = m.state();
		s.x = s.y = -1; s.scale = 1; s.background = true; s.shadow = true; s.color = 0xFFFFFFFF; s.colorSet = false;
		if (s.values != null) s.values.clear();
		if (s.colors != null) s.colors.clear();
		if (s.texts != null) s.texts.clear();
		Config.save();
	}

	// ---------- plumbing ----------
	private void go(Page target) {
		page = lastPage = target; setEditing(null); scroll = scrollTarget = 0;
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
	public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
		lastMouseX = click.x(); lastMouseY = click.y();
		if (click.button() == 0 && p != null) {
			double px = p.mx(click.x()), py = p.mx(click.y());
			boolean wasSearch = searchFocus;
			searchFocus = false;
			if (typing != null) Config.save();
			typing = null; listening = null;
			for (int i = hits.size() - 1; i >= 0; i--) {
				Hit h = hits.get(i);
				if (px >= h.x1 && px < h.x2 && py >= h.y1 && py < h.y2 && py >= h.clipTop && py < h.clipBottom) {
					played = false;
					h.action.run();
					if (!played) Sfx.play(Sfx.CLICK);
					if (dragAction != null) updateDrag(px);
					return true;
				}
			}
			if (wasSearch) return true;
		}
		return super.mouseClicked(click, doubled);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent click, double dx, double dy) {
		lastMouseX = click.x(); lastMouseY = click.y();
		if (dragAction != null && p != null) { updateDrag(p.mx(click.x())); return true; }
		return super.mouseDragged(click, dx, dy);
	}

	private void updateDrag(double px) {
		double f = (px - dragX1) / (double) (dragX2 - dragX1);
		dragAction.accept(Math.max(0, Math.min(1, f)));
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent click) {
		peekMouse = false;
		if (dragAction != null) { dragAction = null; Config.save(); Sfx.play(Sfx.CLICK, 1.2f); return true; }
		return super.mouseReleased(click);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double h, double v) {
		scrollTarget -= (float) v * (p == null ? 40 : p.d(60));
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent input) {
		int k = input.key();
		if (listening != null) {
			listeningModule.setValue(listening, k == GLFW.GLFW_KEY_ESCAPE ? -1 : k);
			Config.save(); listening = null; Sfx.play(Sfx.SELECT); return true;
		}
		if (typing != null) {
			String v = typingModule.textOf(typing);
			if (k == GLFW.GLFW_KEY_BACKSPACE) { if (!v.isEmpty()) typingModule.setText(typing, v.substring(0, v.length() - 1)); return true; }
			if (k == GLFW.GLFW_KEY_ESCAPE || k == GLFW.GLFW_KEY_ENTER) { typing = null; Config.save(); return true; }
			return true;
		}
		if (searchFocus) {
			if (k == GLFW.GLFW_KEY_BACKSPACE) { if (!search.isEmpty()) search = lastSearch = search.substring(0, search.length() - 1); return true; }
			if (k == GLFW.GLFW_KEY_ESCAPE || k == GLFW.GLFW_KEY_ENTER) { searchFocus = false; return true; }
			return true;
		}
		if (k == GLFW.GLFW_KEY_TAB) { peekKey = true; return true; }
		if (LemonClient.menuKey.matches(input)) { onClose(); return true; }
		if (k == GLFW.GLFW_KEY_F && (input.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0) { searchFocus = true; return true; }
		return super.keyPressed(input);
	}

	@Override
	public boolean keyReleased(KeyEvent input) {
		if (input.key() == GLFW.GLFW_KEY_TAB) { peekKey = false; return true; }
		return super.keyReleased(input);
	}

	@Override
	public boolean charTyped(CharacterEvent input) {
		if (typing != null && input.isAllowedChatCharacter()) { String v = typingModule.textOf(typing); if (v.length() < 32) typingModule.setText(typing, v + input.codepointAsString()); return true; }
		if (searchFocus && input.isAllowedChatCharacter() && search.length() < 32) { search += input.codepointAsString(); lastSearch = search; scroll = scrollTarget = 0; return true; }
		return super.charTyped(input);
	}

	@Override
	public void onClose() {
		Config.save();
		Sfx.play(Sfx.CLOSE);
		minecraft.setScreen(parent);
	}
}
