package net.lemonclient.mod;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;

/** Keeps the VaultMC server at the top of the multiplayer list. Your own servers stay as they are, below it. */
public final class ServerPin {
	private ServerPin() {}

	private static final String NAME = "VaultMC", ADDRESS = "play.vaultmc.net";

	public static void init() {
		// Before the multiplayer screen reads servers.dat, so it shows the pinned entry straight away.
		ScreenEvents.BEFORE_INIT.register((client, screen, w, h) -> { if (screen instanceof JoinMultiplayerScreen) pin(client); });
	}

	public static boolean isPinned(ServerData s) {
		if (s == null || s.ip == null) return false;
		String a = s.ip.trim().toLowerCase();
		return a.equals(ADDRESS) || a.equals(ADDRESS + ":25565");
	}

	public static void pin(Minecraft mc) {
		try {
			ServerList list = new ServerList(mc);
			list.load();
			int at = -1;
			for (int i = 0; i < list.size(); i++) {
				String a = list.get(i).ip.trim().toLowerCase();
				if (a.equals(ADDRESS) || a.equals(ADDRESS + ":25565")) { at = i; break; }
			}
			if (at == 0) return;
			if (at > 0) {
				ServerData s = list.get(at);
				list.remove(s);
				list.add(s, false);
				at = list.size() - 1;
			} else {
				list.add(new ServerData(NAME, ADDRESS, ServerData.Type.OTHER), false);
				at = list.size() - 1;
			}
			for (int i = at; i > 0; i--) list.swap(i, i - 1);
			list.save();
		} catch (Throwable t) {
			LemonClient.LOG.warn("Could not pin the VaultMC server", t);
		}
	}
}
