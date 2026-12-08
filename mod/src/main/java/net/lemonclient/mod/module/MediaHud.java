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
 * Your keyboard's media keys already control playback, so there are no buttons here.
 */
final class MediaHud extends HudModule {
	private static final Path DIR = FabricLoader.getInstance().getGameDir();
	private static final Path FILE = DIR.resolve("lemonclient-nowplaying.json"), COVER = DIR.resolve("lemonclient-cover.png");
	private static final Identifier TEX = LemonClient.id("media_cover");
	private static final int W = 168, H = 44, C = 36;

	private long checkedAt, mtime, coverTime;
	private boolean have, playing, hasCover;
	private String title = "", artist = "";
	private long pos, at, dur;

	MediaHud() { super("media", "Now playing", "The song playing in Spotify or your browser, with cover and progress", "music", Category.HUD, false, 0.92f, 0.25f); }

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

	@Override public int width(MinecraftClient mc, boolean preview) { return visible(preview) ? W : 0; }
	@Override public int height(MinecraftClient mc, boolean preview) { return visible(preview) ? H : 0; }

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
		if (s.background) Ui.round(ctx, 0, 0, W, H, 5, 0x88000000);
		int x = 4 + C + 6;
		if (hasCover && !sample) ctx.drawTexture(RenderPipelines.GUI_TEXTURED, TEX, 4, 4, 0, 0, C, C, C, C, C, C);
		else Ui.round(ctx, 4, 4, 4 + C, 4 + C, 3, 0x33FFFFFF);
		int room = W - x - 5;
		ctx.drawText(tr, tr.trimToWidth(t, room), x, 7, s.color, s.shadow);
		ctx.drawText(tr, tr.trimToWidth(a, room), x, 18, Ui.alpha(s.color, 0.6f), s.shadow);
		int by = 33, bw = room;
		ctx.fill(x, by, x + bw, by + 2, 0x40FFFFFF);
		if (d > 0) ctx.fill(x, by, x + Math.round(bw * (p / (float) d)), by + 2, Modules.accent() | 0xFF000000);
		if (!playing && !sample) {
			// paused: two small bars over the cover
			ctx.fill(4 + C / 2 - 5, 4 + C / 2 - 6, 4 + C / 2 - 2, 4 + C / 2 + 6, 0xDDFFFFFF);
			ctx.fill(4 + C / 2 + 2, 4 + C / 2 - 6, 4 + C / 2 + 5, 4 + C / 2 + 6, 0xDDFFFFFF);
		}
		if (d > 0) {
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
