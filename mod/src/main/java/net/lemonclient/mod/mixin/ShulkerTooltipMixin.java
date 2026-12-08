package net.lemonclient.mod.mixin;

import net.lemonclient.mod.module.Visuals;
import net.lemonclient.mod.tooltip.ShulkerTooltip;
import net.minecraft.block.ShulkerBoxBlock;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ContainerComponent;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipData;
import net.minecraft.util.DyeColor;
import net.minecraft.util.collection.DefaultedList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

/** Shulker preview: hands the box contents to the tooltip as a grid. */
@Mixin(Item.class)
public abstract class ShulkerTooltipMixin {
	@Inject(method = "getTooltipData", at = @At("HEAD"), cancellable = true)
	private void lemon$shulker(ItemStack stack, CallbackInfoReturnable<Optional<TooltipData>> cir) {
		if (!Visuals.on(Visuals.SHULKER_PREVIEW)) return;
		if (!(stack.getItem() instanceof BlockItem b) || !(b.getBlock() instanceof ShulkerBoxBlock box)) return;
		ContainerComponent c = stack.get(DataComponentTypes.CONTAINER);
		if (c == null || c.streamNonEmpty().findAny().isEmpty()) return;
		DefaultedList<ItemStack> list = DefaultedList.ofSize(27, ItemStack.EMPTY);
		c.copyTo(list);
		DyeColor d = box.getColor();
		cir.setReturnValue(Optional.of(new ShulkerTooltip.Data(list, d == null ? 0x8E6A9E : d.getEntityColor())));
	}
}
