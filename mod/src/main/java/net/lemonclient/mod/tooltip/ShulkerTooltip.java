package net.lemonclient.mod.tooltip;

import net.lemonclient.mod.ui.Ui;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.tooltip.TooltipComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipData;

import java.util.List;

/** A shulker box's 27 slots drawn as a grid inside its tooltip, tinted with the box colour. */
public final class ShulkerTooltip {
	private ShulkerTooltip() {}

	public record Data(List<ItemStack> stacks, int color) implements TooltipData {}

	public record Component(Data data) implements TooltipComponent {
		private static final int S = 18;
		@Override public int getHeight(TextRenderer tr) { return 3 * S + 6; }
		@Override public int getWidth(TextRenderer tr) { return 9 * S + 2; }

		@Override
		public void drawItems(TextRenderer tr, int x, int y, int width, int height, DrawContext ctx) {
			int tint = (data.color & 0xFFFFFF) | 0x50000000;
			Ui.round(ctx, x, y + 1, x + 9 * S + 2, y + 3 * S + 3, 3, tint);
			for (int i = 0; i < 27; i++) {
				int sx = x + 1 + (i % 9) * S, sy = y + 2 + (i / 9) * S;
				ctx.fill(sx + 1, sy + 1, sx + S - 1, sy + S - 1, 0x40000000);
				ItemStack s = i < data.stacks.size() ? data.stacks.get(i) : ItemStack.EMPTY;
				if (s.isEmpty()) continue;
				ctx.drawItem(s, sx + 1, sy + 1);
				ctx.drawStackOverlay(tr, s, sx + 1, sy + 1);
			}
		}
	}
}
