package net.lemonclient.mod.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.textures.GpuTexture;
import org.lwjgl.system.MemoryUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 26.4: the glyph image uploads itself, so its pixels are darkened just before. */
@Mixin(targets = "com.mojang.blaze3d.font.TrueTypeGlyphProvider$Glyph$1")
public class TtfGlyphUploadMixin {
	private static final byte[] CURVE = new byte[256];
	static {
		for (int i = 0; i < 256; i++) CURVE[i] = (byte) Math.round(255 * Math.pow(i / 255.0, 0.62));
	}

	@WrapOperation(method = "upload(IILcom/mojang/renderpearl/api/textures/GpuTexture;)V", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/NativeImage;writeToGpuTexture(Lcom/mojang/renderpearl/api/commands/CommandEncoder;Lcom/mojang/renderpearl/api/textures/GpuTexture;)V"), require = 0)
	private void lemon$darkenStems(NativeImage img, CommandEncoder enc, GpuTexture tex, Operation<Void> op) {
		if (img.format() == NativeImage.Format.LUMINANCE) {
			long ptr = img.getPointer();
			int n = img.getWidth() * img.getHeight();
			for (int i = 0; i < n; i++) MemoryUtil.memPutByte(ptr + i, CURVE[MemoryUtil.memGetByte(ptr + i) & 0xFF]);
		}
		op.call(img, enc, tex);
	}
}
