package net.lemonclient.mod.render;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.lemonclient.mod.LemonClient;
import net.lemonclient.mod.module.Visuals;
import net.minecraft.util.ARGB;

/** 26.4: repaints the hurt half of vanilla's entity overlay texture when the hit colour changes. */
public final class HitColorTexture {
	private HitColorTexture() {}
	public static GpuTextureView view;
	public static int applied;
	private static boolean failed;

	public static void tick() {
		if (view == null || failed || Visuals.HIT_COLOR == null) return;
		int want = Visuals.HIT_COLOR.argb();
		if (want == applied) return;
		try (NativeImage img = new NativeImage(16, 16, false)) {
			for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++)
				img.setPixel(x, y, y < 8 ? want : ARGB.white((int) ((1.0F - x / 15.0F * 0.75F) * 255.0F))); // bottom half as vanilla draws it
			img.writeToGpuTexture(RenderSystem.getDevice().createCommandEncoder(), view.texture());
			applied = want;
		} catch (Throwable t) { failed = true; LemonClient.LOG.warn("Hit colour could not repaint the overlay", t); }
	}
}
