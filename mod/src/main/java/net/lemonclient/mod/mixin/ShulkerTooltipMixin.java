package net.lemonclient.mod.mixin;

import net.lemonclient.mod.module.Visuals;
import net.lemonclient.mod.tooltip.ShulkerTooltip;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

/** Shulker preview: hands the box contents to the tooltip as a grid. */
@Mixin(Item.class)
public abstract class ShulkerTooltipMixin {
	@Inject(method = "getTooltipImage", at = @At("HEAD"), cancellable = true)
	private void lemon$shulker(ItemStack stack, CallbackInfoReturnable<Optional<TooltipComponent>> cir) {
		if (!Visuals.on(Visuals.SHULKER_PREVIEW)) return;
		if (!(stack.getItem() instanceof BlockItem b) || !(b.getBlock() instanceof ShulkerBoxBlock box)) return;
		ItemContainerContents c = stack.get(DataComponents.CONTAINER);
		if (c == null || c.nonEmptyStream().findAny().isEmpty()) return;
		NonNullList<ItemStack> list = NonNullList.withSize(27, ItemStack.EMPTY);
		c.copyInto(list);
		DyeColor d = box.getColor();
		cir.setReturnValue(Optional.of(new ShulkerTooltip.Data(list, d == null ? 0x8E6A9E : d.getTextureDiffuseColor())));
	}
}
