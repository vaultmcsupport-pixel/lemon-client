package net.lemonclient.mod.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.lemonclient.mod.module.Visuals;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShieldItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Low shield: the shield in your hand sits lower in first person so it hides less of the screen. */
@Mixin(ItemInHandRenderer.class)
public class LowShieldMixin {
	@Inject(method = "renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V", at = @At("HEAD"))
	private void lemon$lowShield(LivingEntity entity, ItemStack stack, ItemDisplayContext context, PoseStack matrices, SubmitNodeCollector queue, int light, CallbackInfo ci) {
		if (!Visuals.on(Visuals.LOW_SHIELD) || !context.firstPerson() || !(stack.getItem() instanceof ShieldItem)) return;
		matrices.translate(0, -Visuals.LOW_SHIELD.offset(), 0);
	}
}
