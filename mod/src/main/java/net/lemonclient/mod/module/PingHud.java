package net.lemonclient.mod.module;

import net.lemonclient.mod.Config;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.PlayerListEntry;

/** Signal bars coloured by latency, then the number. Singleplayer has no network delay, so it reads 0 ms. */
final class PingHud extends HudModule {
	PingHud() { super("ping", "Ping", "Latency to the server with signal bars", "wifi", Category.HUD, false, 0.006f, 0.17f); }

	private int ping(MinecraftClient mc, boolean preview) {
		if (mc.player == null || mc.getNetworkHandler() == null) return preview ? 42 : -1;
		PlayerListEntry e = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
		if (e != null) return e.getLatency();
		return mc.isInSingleplayer() ? 0 : -1;
	}

	private String txt(int ms) { return ms + " ms"; }

	@Override public int width(MinecraftClient mc, boolean preview) {
		int p = ping(mc, preview);
		return p < 0 ? 0 : pad() * 2 + 11 + 4 + mc.textRenderer.getWidth(txt(p));
	}
	@Override public int height(MinecraftClient mc, boolean preview) { return ping(mc, preview) < 0 ? 0 : H; }

	@Override
	public void draw(DrawContext ctx, MinecraftClient mc, boolean preview) {
		int p = ping(mc, preview);
		if (p < 0) return;
		Config.ModuleState s = state();
		background(ctx, width(mc, preview), H);
		int bars = p < 80 ? 4 : p < 150 ? 3 : p < 300 ? 2 : 1;
		int col = p < 80 ? 0xFF5BD46F : p < 150 ? 0xFFB6E35A : p < 300 ? 0xFFFFC14D : 0xFFFF5A52;
		for (int i = 0; i < 4; i++) {
			int bh = 3 + i * 2, x = pad() + i * 3, y = 12 - bh;
			if (s.shadow) ctx.fill(x + 1, y + 1, x + 3, 13, 0x66000000);
			ctx.fill(x, y, x + 2, 12, i < bars ? col : 0x55FFFFFF);
		}
		ctx.drawText(mc.textRenderer, txt(p), pad() + 15, 5, s.color, s.shadow);
	}
}
