package net.lemonclient.mod;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;

/** TEST ONLY, never shipped. */
public final class LemonTest {
	private static int t = -1, joined = -1, idle = 0;
	private static boolean proceeded, joinedOk;
	private static void shot(Minecraft mc, String n) { Screenshot.grab(mc.gameDirectory, n + ".png", mc.getMainRenderTarget(), 1, m -> {}); }
	// ---- frame-time benchmark: 15 s warm-up, then 40 s of a slow 360 degree pan, every frame timed ----
	private static final long[] FT = new long[2_000_000]; private static int fn; private static long last; private static boolean rec;
	private static int unfocused, bt;
	private static void bench(Minecraft mc) {
		bt++;
		if (bt == 1) { mc.player.setXRot(4f); org.lwjgl.glfw.GLFW.glfwFocusWindow(mc.getWindow().handle()); }
		if (bt == 300) { rec = true; last = 0; fn = 0; }
		if (rec) { mc.player.setYRot(mc.player.getYRot() + 0.45f); if (!mc.isWindowActive()) unfocused++; }
		if (bt == 1100) {
			rec = false;
			long[] a = java.util.Arrays.copyOf(FT, fn); java.util.Arrays.sort(a);
			double sum = 0; for (long x : a) sum += x;
			int n = a.length;
			double avg = n / (sum / 1e9);
			double p1 = 0; int k1 = Math.max(1, n / 100); for (int i = n - k1; i < n; i++) p1 += a[i]; p1 = k1 / (p1 / 1e9);
			double p01 = 0; int k01 = Math.max(1, n / 1000); for (int i = n - k01; i < n; i++) p01 += a[i]; p01 = k01 / (p01 / 1e9);
			String out = String.format(java.util.Locale.ROOT, "{\"label\":\"%s\",\"frames\":%d,\"avg\":%.1f,\"low1\":%.1f,\"low01\":%.1f,\"worstMs\":%.2f,\"unfocusedTicks\":%d,\"gpu\":\"%s\"}",
				System.getProperty("lemon.bench"), n, avg, p1, p01, a[n - 1] / 1e6, unfocused, com.mojang.blaze3d.systems.RenderSystem.getDevice().getRenderer().replace("\"", ""));
			try { java.nio.file.Files.writeString(mc.gameDirectory.toPath().resolve("bench.json"), out); } catch (Exception e) {}
			LemonClient.LOG.info("LEMONBENCH {}", out);
		}
		if (bt == 1110) try { java.nio.file.Files.writeString(mc.gameDirectory.toPath().resolve("lyricsdemo.done"), "ok"); } catch (Exception e) {}
	}
	public static void init() {
		if (System.getProperty("lemon.bench") != null)
			net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(LemonClient.id("bench"), (ctx, tick) -> {
				long now = System.nanoTime(); if (rec && last != 0 && fn < FT.length) FT[fn++] = now - last; last = now; });
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (mc.player == null || mc.level == null) {
				if (mc.screen instanceof net.minecraft.client.gui.screens.ConfirmScreen c && !joinedOk) {
					joinedOk = true; // "Upgrading world completed, join now?"
					try { var f = net.minecraft.client.gui.screens.ConfirmScreen.class.getDeclaredField("callback"); f.setAccessible(true);
						((it.unimi.dsi.fastutil.booleans.BooleanConsumer) f.get(c)).accept(true); } catch (Exception e) { LemonClient.LOG.error("test", e); }
				}
				if (mc.screen instanceof net.minecraft.client.gui.screens.BackupConfirmScreen b && !proceeded) {
					proceeded = true; // the test world is from 1.21.11: upgrade it without a backup
					try { var f = net.minecraft.client.gui.screens.BackupConfirmScreen.class.getDeclaredField("onProceed"); f.setAccessible(true);
						((net.minecraft.client.gui.screens.BackupConfirmScreen.Listener) f.get(b)).proceed(false, false); } catch (Exception e) { LemonClient.LOG.error("test", e); }
				}
				if (++idle % 200 == 0) { LemonClient.LOG.info("LEMONTEST stuck on screen {}", mc.screen == null ? "none" : mc.screen.getClass().getName()); shot(mc, "p26-stuck"); }
				return;
			}
			if (joined < 0) { joined = 0; return; }
			if (++joined < 80) return;
			t++;
			try {
				if (System.getProperty("lemon.bench") != null) { bench(mc); return; }
				if (System.getProperty("lemon.backdrop") != null) { // clean scenery shots for the launcher, no HUD
					if (t == 1 && mc.getSingleplayerServer() != null) { // clear the grass in front of the lens (throwaway test world)
						var srv = mc.getSingleplayerServer(); var at = mc.player.blockPosition();
						srv.execute(() -> { var lvl = srv.overworld();
							for (int dx = -10; dx <= 10; dx++) for (int dz = -10; dz <= 10; dz++) for (int dy = -1; dy <= 3; dy++) {
								var bp = at.offset(dx, dy, dz); var st = lvl.getBlockState(bp);
								if (!st.isAir() && st.canBeReplaced() && st.getFluidState().isEmpty()) lvl.setBlock(bp, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
							} });
					}
					if (t == 5) { mc.options.hideGui = true; mc.player.setXRot(-8f); }
					if (t >= 15 && t <= 75 && (t - 15) % 20 == 0) shot(mc, "bg" + ((t - 15) / 20));
					if (t >= 16 && t <= 76 && (t - 16) % 20 == 0) mc.player.setYRot(mc.player.getYRot() + 90f);
					if (t == 80) mc.options.hideGui = false;
					if (t == 90) try { java.nio.file.Files.writeString(mc.gameDirectory.toPath().resolve("lyricsdemo.done"), "ok"); } catch (Exception e) {}
					return;
				}
				if (t == 40) shot(mc, "p26-world");
				if (t == 45) mc.setScreen(new net.lemonclient.mod.ui.LemonMenuScreen(null));
				if (t == 65) shot(mc, "p26-menu");
				if (t == 70) mc.setScreen(null);
				if (t == 80) try { java.nio.file.Files.writeString(mc.gameDirectory.toPath().resolve("lyricsdemo.done"), "ok"); } catch (Exception e) {}
			} catch (Throwable e) { LemonClient.LOG.error("test {}", t, e); }
		});
	}
}
