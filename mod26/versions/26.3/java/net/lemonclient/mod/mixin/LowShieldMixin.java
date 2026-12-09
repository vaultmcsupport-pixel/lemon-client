package net.lemonclient.mod.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.lemonclient.mod.module.Visuals;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShieldItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 26.3: first-person items moved to FirstPersonHandsAndItemsRenderer. Lowers the shield inside its own push. */
@Mixin(FirstPersonHandsAndItemsRenderer.class)
public class LowShieldMixin {
	@Inject(method = "submitArmWithItem", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", ordinal = 0, shift = At.Shift.AFTER))
	private void lemon$lowShield(PlayerRenderState player, FirstPersonHandsAndItemsRenderState state, float a, float b, InteractionHand hand, float c,
			ItemStack stack, float d, PoseStack matrices, SubmitNodeCollector out, int light, CallbackInfo ci) {
		if (!Visuals.on(Visuals.LOW_SHIELD) || !(stack.getItem() instanceof ShieldItem)) return;
		matrices.translate(0, -Visuals.LOW_SHIELD.offset(), 0);
	}
}
