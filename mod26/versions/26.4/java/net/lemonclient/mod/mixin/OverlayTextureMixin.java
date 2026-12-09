package net.lemonclient.mod.mixin;

import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.lemonclient.mod.render.HitColorTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import com.mojang.renderpearl.api.textures.GpuTexture;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 26.4: the overlay keeps only a texture view and closes the texture, which would stop the hit colour repainting it. */
@Mixin(OverlayTexture.class)
public abstract class OverlayTextureMixin {
	@Shadow @Final private GpuTextureView textureView;

	@Inject(method = "<init>", at = @At("RETURN"))
	private void lemon$keep(CallbackInfo ci) { HitColorTexture.view = textureView; HitColorTexture.applied = 0xB3FF0000; }

	@Redirect(method = "<init>", at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/textures/GpuTexture;close()V"), require = 0)
	private void lemon$keepOpen(GpuTexture texture) {} // the view still uses it; it lives as long as the game
}
