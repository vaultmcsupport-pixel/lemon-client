package net.lemonclient.mod.mixin;

import net.lemonclient.mod.render.HitColorTexture;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.texture.NativeImageBackedTexture;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hit colour: keeps the overlay texture so its red half can be repainted. */
@Mixin(OverlayTexture.class)
public abstract class OverlayTextureMixin {
	@Shadow @Final private NativeImageBackedTexture texture;

	@Inject(method = "<init>", at = @At("RETURN"))
	private void lemon$keep(CallbackInfo ci) { HitColorTexture.texture = texture; HitColorTexture.applied = 0xB3FF0000; }
}
