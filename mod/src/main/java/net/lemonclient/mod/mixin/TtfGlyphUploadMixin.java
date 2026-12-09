package net.lemonclient.mod.mixin;

import com.mojang.blaze3d.platform.NativeImage;
import org.lwjgl.system.MemoryUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Stem darkening for TrueType text. Minecraft blends glyph coverage linearly, with no gamma
 * correction, so smooth fonts look a weight lighter than in Windows or a browser and thin out on
 * dark backgrounds. Lifting the coverage curve before upload gives them the weight they were drawn
 * with. Minecraft's own pixel font is not TrueType, so it is untouched.
 */
@Mixin(targets = "com.mojang.blaze3d.font.TrueTypeGlyphProvider$Glyph$1")
public class TtfGlyphUploadMixin {
	private static final byte[] CURVE = new byte[256];
	static {
		for (int i = 0; i < 256; i++) CURVE[i] = (byte) Math.round(255 * Math.pow(i / 255.0, 0.62));
	}

	@ModifyArg(method = "upload", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/CommandEncoder;writeToTexture(Lcom/mojang/blaze3d/textures/GpuTexture;Lcom/mojang/blaze3d/platform/NativeImage;IIIIIIII)V"), index = 1)
	private NativeImage lemon$darkenStems(NativeImage img) {
		if (img.format() != NativeImage.Format.LUMINANCE) return img;
		long ptr = img.getPointer();
		int n = img.getWidth() * img.getHeight();
		for (int i = 0; i < n; i++) MemoryUtil.memPutByte(ptr + i, CURVE[MemoryUtil.memGetByte(ptr + i) & 0xFF]);
		return img;
	}
}
