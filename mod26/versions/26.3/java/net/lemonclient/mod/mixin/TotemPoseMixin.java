package net.lemonclient.mod.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.lemonclient.mod.module.CustomTotem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 26.3: first-person items moved to FirstPersonHandsAndItemsRenderer. Places the custom totem just before it is drawn. */
@Mixin(FirstPersonHandsAndItemsRenderer.class)
public class TotemPoseMixin {
	@Inject(method = "submitArmWithItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/item/ItemStackRenderState;submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;III)V"), require = 0)
	private void lemon$totemPose(PlayerRenderState player, FirstPersonHandsAndItemsRenderState state, float a, float b, InteractionHand hand, float c,
			ItemStack stack, float d, PoseStack matrices, SubmitNodeCollector out, int light, CallbackInfo ci) {
		if (!stack.is(Items.TOTEM_OF_UNDYING) || !CustomTotem.active()) return;
		HumanoidArm main = Minecraft.getInstance().options.mainHand().get();
		HumanoidArm arm = hand == InteractionHand.MAIN_HAND ? main : main.getOpposite();
		CustomTotem.place(matrices, arm == HumanoidArm.LEFT);
	}
}
