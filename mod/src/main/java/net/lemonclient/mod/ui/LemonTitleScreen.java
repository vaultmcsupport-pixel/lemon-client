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
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.client.gui.widget.PlayerSkinWidget;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.option.ServerList;
import net.minecraft.text.Text;
import net.minecraft.util.Util;
import net.minecraft.world.level.storage.LevelSummary;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Lemon's title screen. Your own skin stands in the menu scene, and one card on the right gets
 * you into a game: your newest worlds or saved servers are one click away, the big button plays
 * the first of them. The song playing on the computer shows bottom left when the launcher sends it.
 */
public class LemonTitleScreen extends Screen {
	private static final int TEXT = 0xFFF2F2F2, TEXT2 = 0xFFC2C2C7, MUTED = 0xFFA4A4AA, LINE = 0x1FFFFFFF,
		CARD = 0xB8141415, ROW = 0x0DFFFFFF, ROW_HOVER = 0x1AFFFFFF, ON_ACCENT = 0xFF16150F;
	private static final Path NOW = FabricLoader.getInstance().getGameDir().resolve("lemonclient-nowplaying.json");
	/** One-shot: the next title screen is the vanilla one. */
	public static boolean showVanillaOnce;
	private static boolean multiplayerTab;

	private record Hit(float x1, float y1, float x2, float y2, Runnable action) {}
	private record Entry(String title, String sub, Runnable play) {}

	private final List<Hit> hits = new ArrayList<>();
	private final long openedAt = Util.getMeasuringTimeMs();
	private Paint p;
	private double mx, my;
	private List<Entry> worlds = List.of(), servers = List.of();
	private boolean worldsLoaded;
	private String songTitle = "", songArtist = "";
	private boolean songPlaying;
	private long songCheckedAt, songMtime;
	private PlayerSkinWidget skin;
	private float tabAnim = -1;

	public LemonTitleScreen() { super(Text.literal("Lemon Client")); }

	@Override public boolean shouldCloseOnEsc() { return false; }
	@Override public boolean shouldPause() { return false; }

	@Override
	protected void init() {
		MinecraftClient mc = MinecraftClient.getInstance();
		float gs = (float) mc.getWindow().getScaleFactor(), u = Paint.unit();
		int sw = Math.round(250 * u / gs), sh = Math.round(380 * u / gs);
		skin = new PlayerSkinWidget(sw, sh, mc.getLoadedEntityModels(), mc.getSkinProvider().supplySkinTextures(mc.getGameProfile(), false));
		skin.setPosition(Math.round(width * 0.38f - sw / 2f), Math.round(height * 0.54f - sh / 2f));
		addDrawableChild(skin);
		loadServers(mc);
		if (!worldsLoaded) loadWorlds(mc);
	}

	private void loadServers(MinecraftClient mc) {
		List<Entry> out = new ArrayList<>();
		try {
			ServerList list = new ServerList(mc);
			list.loadFile();
			for (int i = 0; i < Math.min(3, list.size()); i++) {
				ServerInfo info = list.get(i);
				out.add(new Entry(info.name, info.address, () -> ConnectScreen.connect(this, mc, ServerAddress.parse(info.address), info, false, null)));
			}
		} catch (Exception ignored) {}
		servers = out;
	}

	private void loadWorlds(MinecraftClient mc) {
		worldsLoaded = true;
		try {
			var storage = mc.getLevelStorage();
			storage.loadSummaries(storage.getLevelList()).thenAccept(list -> mc.execute(() -> {
				List<Entry> out = new ArrayList<>();
				list.stream().filter(LevelSummary::isSelectable)
					.sorted((a, b) -> Long.compare(b.getLastPlayed(), a.getLastPlayed())).limit(3)
					.forEach(s -> out.add(new Entry(s.getDisplayName(), "Played " + ago(s.getLastPlayed()),
						() -> mc.createIntegratedServerLoader().start(s.getName(), () -> mc.setScreen(this)))));
				worlds = out;
			}));
		} catch (Exception ignored) {}
	}

	private static String ago(long t) {
		long s = (System.currentTimeMillis() - t) / 1000;
		if (s < 90) return "just now";
		if (s < 3600) return (s / 60) + " min ago";
		if (s < 86400) return (s / 3600) + " h ago";
		if (s < 172800) return "yesterday";
		return (s / 86400) + " days ago";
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
		super.render(ctx, mouseX, mouseY, delta); // panorama, blur and the skin
		MinecraftClient mc = MinecraftClient.getInstance();
		p = Paint.begin(ctx);
		mx = p.mx(mouseX); my = p.mx(mouseY);
		float t = Ui.easeOut((Util.getMeasuringTimeMs() - openedAt) / 260f);
		float rise = (1 - t) * p.d(10);
		float m = p.d(32);

		// a soft shade on the right so the card reads on any panorama
		for (int i = 0; i < 24; i++) {
			float f = i / 24f;
			p.rect(p.w * (0.5f + 0.5f * f), 0, p.w * 0.5f / 24f + 1, p.h, 0, Ui.alpha(0xFF000000, 0.32f * f * t));
		}

		// wordmark
		float ls = p.d(26);
		p.logo(m, m, ls);
		float wx = m + ls + p.d(10);
		float lw = p.textMid("LEMON", wx, m + ls / 2f, 17, Ui.alpha(accent(), t), true);
		p.textMid(" CLIENT", wx + lw, m + ls / 2f, 17, Ui.alpha(TEXT, t), false);

		// top right: Lemon menu, options, quit
		float b = p.d(36), bx = p.w - m - b;
		iconButton("power", bx, m - p.d(5), b, t, () -> mc.scheduleStop(), "Quit");
		bx -= b + p.d(8);
		iconButton("settings", bx, m - p.d(5), b, t, () -> mc.setScreen(new OptionsScreen(this, mc.options)), "Options");
		bx -= b + p.d(8);
		iconButton("sliders-horizontal", bx, m - p.d(5), b, t, () -> mc.setScreen(new LemonMenuScreen(this)), "Lemon menu");

		drawPlayCard(mc, t, rise);
		drawSong(t, rise);

		// footer
		String ver = "Minecraft " + SharedConstants.getGameVersion().name() + "  ·  Fabric";
		p.text(ver, m, p.h - m - p.d(10), 12, Ui.alpha(MUTED, t), false);
		String van = "Vanilla menu";
		float vw = p.width(van, 12, false), vx = p.w - m - vw, vy = p.h - m - p.d(10);
		boolean vh = hover(vx - p.d(6), vy - p.d(6), vx + vw + p.d(6), vy + p.d(18));
		p.text(van, vx, vy, 12, Ui.alpha(vh ? TEXT : MUTED, t), false);
		hit(vx - p.d(6), vy - p.d(6), vx + vw + p.d(6), vy + p.d(18), () -> { showVanillaOnce = true; mc.setScreen(new TitleScreen()); });
		p.end();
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

	private void drawPlayCard(MinecraftClient mc, float t, float rise) {
		float cw = p.d(340), pad = p.d(16), rowH = p.d(52), m = p.d(32);
		List<Entry> list = multiplayerTab ? servers : worlds;
		int rows = Math.max(1, list.size());
		float ch = pad + p.d(36) + p.d(12) + rows * (rowH + p.d(6)) + p.d(6) + p.d(48) + pad;
		float x = p.w - m - cw, y = p.h - m - p.d(28) - ch + rise;
		p.shadow(x, y, cw, ch, p.d(16), p.d(28), (int) (120 * t));
		p.panel(x, y, cw, ch, p.d(16), Ui.alpha(CARD, t), Ui.alpha(LINE, t));

		// tabs
		float tx = x + pad, ty = y + pad, tw = cw - pad * 2, th = p.d(36);
		p.panel(tx, ty, tw, th, p.d(10), Ui.alpha(0x40000000, t), Ui.alpha(LINE, t));
		float target = multiplayerTab ? 1 : 0;
		tabAnim = tabAnim < 0 ? target : Ui.approach(tabAnim, target, 1 / 60f, 18f);
		float half = (tw - p.d(8)) / 2f;
		p.rect(tx + p.d(4) + half * tabAnim, ty + p.d(4), half, th - p.d(8), p.d(7), Ui.alpha(accent(), t));
		String[] names = { "Singleplayer", "Multiplayer" };
		for (int i = 0; i < 2; i++) {
			float sx = tx + p.d(4) + half * i;
			float on = 1 - Math.abs(tabAnim - i);
			boolean h = hover(sx, ty, sx + half, ty + th);
			p.textCenteredMid(names[i], sx + half / 2f, ty + th / 2f, 13, Ui.alpha(Ui.mix(h ? TEXT : TEXT2, ON_ACCENT, on), t), true);
			final boolean mp = i == 1;
			hit(sx, ty, sx + half, ty + th, () -> multiplayerTab = mp);
		}

		// rows
		float ry = ty + th + p.d(12);
		if (list.isEmpty()) {
			String msg = multiplayerTab ? (mc.isMultiplayerEnabled() ? "No saved servers yet" : "Multiplayer is off for this account") : (worlds.isEmpty() && worldsLoaded ? "No worlds yet" : "Loading worlds");
			p.textCenteredMid(msg, x + cw / 2f, ry + rowH / 2f, 13, Ui.alpha(MUTED, t), false);
			ry += rowH + p.d(6);
		}
		for (Entry e : list) {
			boolean h = hover(x + pad, ry, x + cw - pad, ry + rowH);
			p.panel(x + pad, ry, cw - pad * 2, rowH, p.d(10), Ui.alpha(h ? ROW_HOVER : ROW, t), Ui.alpha(LINE, t * 0.6f));
			float ic = p.d(32), ix = x + pad + p.d(10), iy = ry + (rowH - ic) / 2f;
			p.rect(ix, iy, ic, ic, p.d(8), Ui.alpha(0x26FFFFFF, t));
			p.icon(multiplayerTab ? "globe" : "box", ix + ic / 2f, iy + ic / 2f, 16, Ui.alpha(TEXT2, t));
			float textX = ix + ic + p.d(12), maxW = cw - pad * 2 - ic - p.d(56);
			p.textMid(p.fit(e.title(), maxW, 14, true), textX, ry + rowH / 2f - p.d(8), 14, Ui.alpha(TEXT, t), true);
			p.textMid(p.fit(e.sub(), maxW, 12, false), textX, ry + rowH / 2f + p.d(10), 12, Ui.alpha(MUTED, t), false);
			hit(x + pad, ry, x + cw - pad, ry + rowH, e.play());
			ry += rowH + p.d(6);
		}

		// play + all
		float by = ry + p.d(6), bh = p.d(48), allW = p.d(96);
		float pw = cw - pad * 2 - allW - p.d(8);
		boolean canPlay = !list.isEmpty();
		boolean ph = canPlay && hover(x + pad, by, x + pad + pw, by + bh);
		int fill = canPlay ? (ph ? Ui.mix(accent(), 0xFFFFFFFF, 0.12f) : accent()) : 0x33FFFFFF;
		p.rect(x + pad, by, pw, bh, p.d(10), Ui.alpha(fill, t));
		p.textCenteredMid("Play", x + pad + pw / 2f, by + bh / 2f, 16, Ui.alpha(canPlay ? ON_ACCENT : MUTED, t), true);
		if (canPlay) hit(x + pad, by, x + pad + pw, by + bh, list.get(0).play());
		float ax = x + cw - pad - allW;
		boolean ah = hover(ax, by, ax + allW, by + bh);
		p.panel(ax, by, allW, bh, p.d(10), Ui.alpha(ah ? ROW_HOVER : ROW, t), Ui.alpha(LINE, t));
		p.textCenteredMid("All", ax + allW / 2f, by + bh / 2f, 14, Ui.alpha(ah ? TEXT : TEXT2, t), true);
		hit(ax, by, ax + allW, by + bh, () -> mc.setScreen(multiplayerTab ? new MultiplayerScreen(this) : new SelectWorldScreen(this)));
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
