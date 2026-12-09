package net.lemonclient.mod.ui;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.lemonclient.mod.Config;
import net.minecraft.SharedConstants;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.client.gui.widget.PlayerSkinWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Util;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Lemon's title screen. Your own skin stands in the middle above three buttons: Singleplayer,
 * Multiplayer and Options. Behind it the custom sky moves (or the vanilla panorama, if picked).
 * The song playing on the computer shows bottom left when the launcher sends it.
 */
public class LemonTitleScreen extends Screen {
	private static final int TEXT = 0xFFF2F2F2, TEXT2 = 0xFFC2C2C7, MUTED = 0xFFA4A4AA, LINE = 0x1FFFFFFF,
		CARD = 0xB8141415, BUTTON = 0xA6141415, ON_ACCENT = 0xFF16150F;
	private static final Path NOW = FabricLoader.getInstance().getGameDir().resolve("lemonclient-nowplaying.json");
	/** One-shot: the next title screen is the vanilla one. */
	public static boolean showVanillaOnce;

	private record Hit(float x1, float y1, float x2, float y2, Runnable action) {}

	private final List<Hit> hits = new ArrayList<>();
	private final long openedAt = Util.getMeasuringTimeMs();
	private final float[] hoverAnim = new float[3];
	private long lastFrame;
	private Paint p;
	private double mx, my;
	private String songTitle = "", songArtist = "";
	private boolean songPlaying;
	private long songCheckedAt, songMtime;
	private PlayerSkinWidget skin;

	public LemonTitleScreen() { super(Text.literal("Lemon Client")); }

	@Override public boolean shouldCloseOnEsc() { return false; }
	@Override public boolean shouldPause() { return false; }

	// layout in design pixels, shared by init (skin) and render (buttons)
	private static final float BTN_W = 320, BTN_H = 52, BTN_GAP = 10, SKIN_W = 200, SKIN_H = 300, SKIN_GAP = 20;

	@Override
	protected void init() {
		MinecraftClient mc = MinecraftClient.getInstance();
		float gs = (float) mc.getWindow().getScaleFactor(), u = Paint.unit();
		float fh = mc.getWindow().getFramebufferHeight();
		int sw = Math.round(SKIN_W * u / gs), sh = Math.round(SKIN_H * u / gs);
		float top = blockTop(fh, u);
		skin = new PlayerSkinWidget(sw, sh, mc.getLoadedEntityModels(), mc.getSkinProvider().supplySkinTextures(mc.getGameProfile(), false));
		skin.setPosition(Math.round(width / 2f - sw / 2f), Math.round(top / gs));
		addDrawableChild(skin);
	}

	/** Top of the skin + buttons block, in screen pixels: the block sits a little above the middle. */
	private static float blockTop(float screenH, float u) {
		float total = (SKIN_H + SKIN_GAP + 3 * BTN_H + 2 * BTN_GAP) * u;
		return Math.max(84 * u, (screenH - total) / 2f - 8 * u);
	}

	@Override
	public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {
		boolean sky = net.lemonclient.mod.module.Visuals.SKY != null
			&& net.lemonclient.mod.module.Visuals.SKY.value(net.lemonclient.mod.module.Visuals.CustomSky.MENU) >= 0.5f
			&& net.lemonclient.mod.render.SkyRenderer.drawMenu();
		if (!sky) { super.renderBackground(ctx, mouseX, mouseY, delta); return; }
		// a soft shade at the bottom and top so text reads on bright skies too
		int h = height;
		ctx.fillGradient(0, 0, width, h / 4, 0x40000000, 0x00000000);
		ctx.fillGradient(0, h * 3 / 5, width, h, 0x00000000, 0x66000000);
	}

	private void pollSong() {
		long now = System.currentTimeMillis();
		if (now - songCheckedAt < 1000) return;
		songCheckedAt = now;
		try {
			if (!Files.exists(NOW)) { songTitle = ""; return; }
			long m = Files.getLastModifiedTime(NOW).toMillis();
			if (m == songMtime) return;
			songMtime = m;
			JsonObject o = JsonParser.parseString(Files.readString(NOW)).getAsJsonObject();
			songTitle = o.has("title") && !o.get("title").isJsonNull() ? o.get("title").getAsString() : "";
			songArtist = o.has("artist") && !o.get("artist").isJsonNull() ? o.get("artist").getAsString() : "";
			songPlaying = o.has("playing") && o.get("playing").getAsBoolean();
			if (o.has("at") && now - o.get("at").getAsLong() > 10_000) songTitle = "";
		} catch (Exception ignored) {}
	}

	private int accent() { return Config.get.accent | 0xFF000000; }
	private boolean hover(float x1, float y1, float x2, float y2) { return mx >= x1 && mx < x2 && my >= y1 && my < y2; }
	private void hit(float x1, float y1, float x2, float y2, Runnable r) { hits.add(new Hit(x1, y1, x2, y2, r)); }

	@Override
	public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
		hits.clear();
		super.render(ctx, mouseX, mouseY, delta); // background and the skin
		MinecraftClient mc = MinecraftClient.getInstance();
		p = Paint.begin(ctx);
		mx = p.mx(mouseX); my = p.mx(mouseY);
		long now = Util.getMeasuringTimeMs();
		float dt = lastFrame == 0 ? 0 : Math.min(0.1f, (now - lastFrame) / 1000f);
		lastFrame = now;
		float t = Ui.easeOut((now - openedAt) / 260f);
		float m = p.d(32);

		// wordmark, as in the launcher: the lemon, LEMON in heavy yellow, CLIENT in light grey
		float ls = p.d(30);
		p.logo(m, m - p.d(2), ls);
		int big = Math.min(36, Math.round(p.d(22))); // the ui family stops at 36 px
		float cy = m - p.d(2) + ls / 2f;
		float wx = m + ls + p.d(10);
		p.textMidPx("lyric", "LEMON", wx, cy, big, Ui.alpha(accent(), t));
		wx += p.widthPx("lyric", "LEMON", big) + p.d(5);
		p.textMidPx("ui", "CLIENT", wx, cy, big, Ui.alpha(TEXT2, t));

		// top right: Lemon menu and quit
		float b = p.d(36), bx = p.w - m - b;
		iconButton("power", bx, m - p.d(5), b, t, () -> mc.scheduleStop(), "Quit");
		bx -= b + p.d(8);
		iconButton("sliders-horizontal", bx, m - p.d(5), b, t, () -> mc.setScreen(new LemonMenuScreen(this)), "Lemon menu");

		drawButtons(mc, now, dt);
		drawSong(t, (1 - t) * p.d(10));

		// footer
		String ver = "Minecraft " + SharedConstants.getGameVersion().name() + "  ·  Fabric";
		p.text(ver, m, p.h - m - p.d(10), 12, Ui.alpha(MUTED, t), false);
		String van = "Vanilla menu";
		float vw = p.width(van, 12, false), vx = p.w - m - vw, vy = p.h - m - p.d(10);
		boolean vh = hover(vx - p.d(6), vy - p.d(6), vx + vw + p.d(6), vy + p.d(18));
		p.text(van, vx, vy, 12, Ui.alpha(vh ? TEXT : MUTED, t), false);
		hit(vx - p.d(6), vy - p.d(6), vx + vw + p.d(6), vy + p.d(18), () -> { net.lemonclient.mod.module.TitleMenu.INSTANCE.setEnabled(false); mc.setScreen(new TitleScreen()); });
		p.end();
	}

	private void drawButtons(MinecraftClient mc, long now, float dt) {
		String[] labels = { "Singleplayer", "Multiplayer", "Options" };
		String[] icons = { "box", "globe", "settings" };
		Runnable[] actions = {
			() -> mc.setScreen(new SelectWorldScreen(this)),
			() -> mc.setScreen(new MultiplayerScreen(this)),
			() -> mc.setScreen(new OptionsScreen(this, mc.options)),
		};
		float w = p.d(BTN_W), h = p.d(BTN_H), gap = p.d(BTN_GAP);
		float x = p.w / 2f - w / 2f;
		float y = blockTop(p.h, p.u) + p.d(SKIN_H + SKIN_GAP);
		for (int i = 0; i < 3; i++) {
			// each button rises in a little after the one above it
			float in = Ui.easeOut((now - openedAt - 60 - i * 45) / 240f);
			float by = y + i * (h + gap) + (1 - in) * p.d(12);
			boolean hv = in > 0.9f && hover(x, by, x + w, by + h);
			hoverAnim[i] = Ui.approach(hoverAnim[i], hv ? 1 : 0, dt, 16f);
			float a = hoverAnim[i];
			p.shadow(x, by, w, h, p.d(12), p.d(18), (int) (70 * in));
			int fill = Ui.mix(BUTTON, accent(), a);
			p.panel(x, by, w, h, p.d(12), Ui.alpha(fill, in), Ui.alpha(Ui.mix(LINE, accent(), a), in));
			int ink = Ui.mix(TEXT, ON_ACCENT, a);
			p.icon(icons[i], x + p.d(26), by + h / 2f, 17, Ui.alpha(Ui.mix(TEXT2, ON_ACCENT, a), in));
			p.textCenteredMid(labels[i], x + w / 2f, by + h / 2f, 16, Ui.alpha(ink, in), true);
			hit(x, by, x + w, by + h, actions[i]);
		}
	}

	private void iconButton(String icon, float x, float y, float s, float t, Runnable action, String label) {
		boolean h = hover(x, y, x + s, y + s);
		p.panel(x, y, s, s, p.d(10), Ui.alpha(h ? 0xCC232325 : CARD, t), Ui.alpha(LINE, t));
		p.icon(icon, x + s / 2f, y + s / 2f, 16, Ui.alpha(h ? TEXT : TEXT2, t));
		hit(x, y, x + s, y + s, action);
		if (h) {
			float tw = p.width(label, 12, false);
			p.panel(x + s / 2f - tw / 2f - p.d(8), y + s + p.d(6), tw + p.d(16), p.d(24), p.d(6), 0xE6141415, LINE);
			p.textCenteredMid(label, x + s / 2f, y + s + p.d(18), 12, TEXT, false);
		}
	}

	private void drawSong(float t, float rise) {
		pollSong();
		if (songTitle.isEmpty()) return;
		float m = p.d(32), w = p.d(300), h = p.d(64), x = m, y = p.h - m - p.d(28) - h + rise;
		p.panel(x, y, w, h, p.d(14), Ui.alpha(CARD, t), Ui.alpha(LINE, t));
		float ic = p.d(40), ix = x + p.d(12), iy = y + (h - ic) / 2f;
		p.rect(ix, iy, ic, ic, p.d(10), Ui.alpha(Ui.alpha(accent(), 0.16f), t));
		p.icon("music", ix + ic / 2f, iy + ic / 2f, 18, Ui.alpha(accent(), t));
		float tx = ix + ic + p.d(12), maxW = w - ic - p.d(40);
		p.textMid(p.fit(songTitle, maxW, 14, true), tx, y + h / 2f - p.d(9), 14, Ui.alpha(TEXT, t), true);
		String sub = (songPlaying ? "" : "Paused  ·  ") + songArtist;
		p.textMid(p.fit(sub, maxW, 12, false), tx, y + h / 2f + p.d(10), 12, Ui.alpha(MUTED, t), false);
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		if (click.button() == 0 && p != null) {
			double px = p.mx(click.x()), py = p.mx(click.y());
			for (int i = hits.size() - 1; i >= 0; i--) {
				Hit h = hits.get(i);
				if (px >= h.x1 && px < h.x2 && py >= h.y1 && py < h.y2) { h.action.run(); return true; }
			}
		}
		return super.mouseClicked(click, doubled);
	}

	@Override
	public void mouseMoved(double x, double y) { if (p != null) { mx = p.mx(x); my = p.mx(y); } }
}
