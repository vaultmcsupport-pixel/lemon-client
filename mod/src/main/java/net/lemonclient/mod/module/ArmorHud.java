package net.lemonclient.mod.module;

import net.lemonclient.mod.Config;
import net.lemonclient.mod.ui.Ui;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

/** Worn armour and the held item, each with durability left. */
final class ArmorHud extends HudModule {
	private static final EquipmentSlot[] SLOTS = { EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND };

	ArmorHud() { super("armor", "Armor status", "Your armour and held item with durability", "shield", Category.PVP, false, 0.90f, 0.60f); }

	private ItemStack[] stacks(MinecraftClient mc, boolean preview) {
		ItemStack[] out = new ItemStack[SLOTS.length];
		for (int i = 0; i < SLOTS.length; i++) out[i] = mc.player == null ? ItemStack.EMPTY : mc.player.getEquippedStack(SLOTS[i]);
		boolean any = false;
		for (ItemStack s : out) any |= !s.isEmpty();
		if (!any && preview) {
			out = new ItemStack[] { new ItemStack(Items.DIAMOND_HELMET), new ItemStack(Items.DIAMOND_CHESTPLATE), new ItemStack(Items.DIAMOND_LEGGINGS), new ItemStack(Items.DIAMOND_BOOTS), new ItemStack(Items.DIAMOND_SWORD) };
		}
		return out;
	}

	@Override public int width(MinecraftClient mc, boolean preview) { return 62; }
	@Override public int height(MinecraftClient mc, boolean preview) { return SLOTS.length * 18 + 2; }

	@Override
	public void draw(DrawContext ctx, MinecraftClient mc, boolean preview) {
		ItemStack[] st = stacks(mc, preview);
		boolean any = false;
		for (ItemStack s : st) any |= !s.isEmpty();
		if (!any) return;
		Config.ModuleState s = state();
		if (s.background) Ui.round(ctx, 0, 0, width(mc, preview), height(mc, preview), 4, 0x88000000);
		int y = 1;
		for (ItemStack stack : st) {
			if (!stack.isEmpty()) {
				ctx.drawItem(stack, 2, y);
				String t;
				if (stack.isDamageable()) {
					int left = stack.getMaxDamage() - stack.getDamage();
					t = String.valueOf(left);
					float f = left / (float) stack.getMaxDamage();
					int col = f > 0.5f ? s.color : f > 0.2f ? 0xFFFFC14D : 0xFFFF5A52;
					ctx.drawText(mc.textRenderer, t, 22, y + 4, col, s.shadow);
				} else if (stack.getCount() > 1) {
					ctx.drawText(mc.textRenderer, "x" + stack.getCount(), 22, y + 4, s.color, s.shadow);
				}
			}
			y += 18;
		}
	}
}
