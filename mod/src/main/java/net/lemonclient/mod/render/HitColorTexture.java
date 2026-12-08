package net.lemonclient.mod.render;

import net.lemonclient.mod.module.Visuals;
import net.minecraft.client.texture.NativeImageBackedTexture;

/** Repaints the hurt half of vanilla's entity overlay texture when the hit colour changes. */
public final class HitColorTexture {
	private HitColorTexture() {}
	public static NativeImageBackedTexture texture;
	public static int applied;

	public static void tick() {
		if (texture == null || Visuals.HIT_COLOR == null) return;
		int want = Visuals.HIT_COLOR.argb();
		if (want == applied) return;
		var img = texture.getImage();
		if (img == null) return;
		for (int y = 0; y < 8; y++) for (int x = 0; x < 16; x++) img.setColorArgb(x, y, want);
		texture.upload();
		applied = want;
	}
}
