package net.lemonclient.mod.mixin;

import net.minecraft.client.renderer.CloudRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 26.3: clouds draw from CloudRenderer; the custom skies have their own, so vanilla's are skipped. */
@Mixin(CloudRenderer.class)
public class CloudsMixin {
	@Inject(method = {"render(Lnet/minecraft/client/CloudStatus;Lcom/mojang/renderpearl/api/commands/RenderPass;)V", "renderOit"}, at = @At("HEAD"), cancellable = true)
	private void lemon$noClouds(CallbackInfo ci) {
		if (net.lemonclient.mod.render.SkyRenderer.active()) ci.cancel();
	}
}
