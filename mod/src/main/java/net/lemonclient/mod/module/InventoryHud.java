package net.lemonclient.mod.module;

import net.lemonclient.mod.ui.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** The 27 slots of the main inventory, so you can see what you carry without opening it. */
final class InventoryHud extends HudModule {
	private static final int S = 18, P = 3;
	private static final class Sample { static final ItemStack[] SAMPLE = {
		new ItemStack(Items.COBBLESTONE, 64), new ItemStack(Items.GOLDEN_APPLE, 12), ItemStack.EMPTY, new ItemStack(Items.ENDER_PEARL, 16),
		ItemStack.EMPTY, new ItemStack(Items.OAK_LOG, 32), new ItemStack(Items.DIAMOND, 7), ItemStack.EMPTY, new ItemStack(Items.ARROW, 48),
	}; }

	InventoryHud() { super("inventory", "Inventory", "Your main inventory on screen", "box", Category.HUD, false, 1f, 1f); }

	@Override protected boolean defaultBackground() { return true; }
	@Override public int width(Minecraft mc, boolean preview) { return 9 * S + P * 2; }
	@Override public int height(Minecraft mc, boolean preview) { return 3 * S + P * 2; }

	private ItemStack stack(Minecraft mc, int i, boolean preview) {
		if (mc.player == null) return preview && i < Sample.SAMPLE.length ? Sample.SAMPLE[i] : ItemStack.EMPTY;
		return mc.player.getInventory().getItem(9 + i);
	}

	@Override
	public void draw(GuiGraphics ctx, Minecraft mc, boolean preview) {
		int w = width(mc, preview), h = height(mc, preview);
		if (state().background) Ui.round(ctx, 0, 0, w, h, 4, 0x80000000);
		for (int i = 0; i < 27; i++) {
			int x = P + (i % 9) * S, y = P + (i / 9) * S;
			ctx.fill(x + 1, y + 1, x + S - 1, y + S - 1, 0x22FFFFFF);
			ItemStack s = stack(mc, i, preview);
			if (s.isEmpty()) continue;
			ctx.renderItem(s, x + 1, y + 1);
			ctx.renderItemDecorations(mc.font, s, x + 1, y + 1);
		}
	}
}
