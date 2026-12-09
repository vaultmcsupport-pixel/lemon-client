package net.lemonclient.mod.mixin;

import net.lemonclient.mod.module.BossBarModule;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.BossHealthOverlay;
import net.minecraft.client.gui.components.LerpingBossEvent;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;
import java.util.UUID;

/** The Boss bar module draws the bars itself, where and how the player wants. */
@Mixin(BossHealthOverlay.class)
public abstract class BossBarHudMixin {
	@Shadow @Final Map<UUID, LerpingBossEvent> events;

	@Inject(method = "render", at = @At("HEAD"), cancellable = true)
	private void lemon$bars(GuiGraphics ctx, CallbackInfo ci) {
		BossBarModule.bars = events;
		if (BossBarModule.active()) ci.cancel();
	}
}
