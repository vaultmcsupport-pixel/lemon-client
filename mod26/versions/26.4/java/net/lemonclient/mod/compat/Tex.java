package net.lemonclient.mod.compat;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;

/** 26.4 dropped DynamicTexture: an image becomes GPU texture resources handed to the texture manager. */
public final class Tex {
	private Tex() {}

	public static void register(Identifier id, Supplier<String> label, NativeImage img) {
		var tm = Minecraft.getInstance().getTextureManager();
		try { tm.release(id); } catch (Throwable ignored) {} // replacing an earlier picture under the same name
		try { tm.registerProvider(id, new ExternalTextureProvider(TextureResources.from2dImage(label, img))); }
		finally { img.close(); } // uploaded: the CPU copy is no longer needed
	}
}
