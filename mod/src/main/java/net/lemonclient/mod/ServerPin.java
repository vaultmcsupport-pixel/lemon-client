package net.lemonclient.mod;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.option.ServerList;

/** Keeps the VaultMC server at the top of the multiplayer list. Your own servers stay as they are, below it. */
public final class ServerPin {
	private ServerPin() {}

	private static final String NAME = "VaultMC", ADDRESS = "play.vaultmc.net";

	public static void init() {
		// Before the multiplayer screen reads servers.dat, so it shows the pinned entry straight away.
		ScreenEvents.BEFORE_INIT.register((client, screen, w, h) -> { if (screen instanceof MultiplayerScreen) pin(client); });
	}

	public static boolean isPinned(ServerInfo s) {
		if (s == null || s.address == null) return false;
		String a = s.address.trim().toLowerCase();
		return a.equals(ADDRESS) || a.equals(ADDRESS + ":25565");
	}

	public static void pin(MinecraftClient mc) {
		try {
			ServerList list = new ServerList(mc);
			list.loadFile();
			int at = -1;
			for (int i = 0; i < list.size(); i++) {
				String a = list.get(i).address.trim().toLowerCase();
				if (a.equals(ADDRESS) || a.equals(ADDRESS + ":25565")) { at = i; break; }
			}
			if (at == 0) return;
			if (at > 0) {
				ServerInfo s = list.get(at);
				list.remove(s);
				list.add(s, false);
				at = list.size() - 1;
			} else {
				list.add(new ServerInfo(NAME, ADDRESS, ServerInfo.ServerType.OTHER), false);
				at = list.size() - 1;
			}
			for (int i = at; i > 0; i--) list.swapEntries(i, i - 1);
			list.saveFile();
		} catch (Throwable t) {
			LemonClient.LOG.warn("Could not pin the VaultMC server", t);
		}
	}
}
