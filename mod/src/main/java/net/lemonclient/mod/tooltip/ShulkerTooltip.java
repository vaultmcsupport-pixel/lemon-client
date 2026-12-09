package net.lemonclient.mod.tooltip;

import net.lemonclient.mod.ui.Ui;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import java.util.List;

/** A shulker box's 27 slots drawn as a grid inside its tooltip, tinted with the box colour. */
public final class ShulkerTooltip {
	private ShulkerTooltip() {}

	public record Data(List<ItemStack> stacks, int color) implements TooltipComponent {}

	public record Component(Data data) implements ClientTooltipComponent {
		private static final int S = 18;
		@Override public int getHeight(Font tr) { return 3 * S + 6; }
		@Override public int getWidth(Font tr) { return 9 * S + 2; }

		@Override
		public void renderImage(Font tr, int x, int y, int width, int height, GuiGraphics ctx) {
			// a vanilla inventory panel and bevelled slots, gently tinted with the box colour
			int c = data.color | 0xFF000000;
			int panel = Ui.mix(0xFFC6C6C6, c, 0.30f), light = Ui.mix(0xFFFFFFFF, c, 0.15f), dark = Ui.mix(0xFF555555, c, 0.25f);
			int x0 = x, y0 = y + 1, x1 = x + 9 * S + 2, y1 = y + 3 * S + 3;
			ctx.fill(x0, y0, x1, y1, panel);
			ctx.fill(x0, y0, x1 - 1, y0 + 1, light); ctx.fill(x0, y0, x0 + 1, y1 - 1, light);
			ctx.fill(x0 + 1, y1 - 1, x1, y1, dark); ctx.fill(x1 - 1, y0 + 1, x1, y1, dark);
			int slot = Ui.mix(0xFF8B8B8B, c, 0.30f), sDark = Ui.mix(0xFF373737, c, 0.20f), sLight = Ui.mix(0xFFFFFFFF, c, 0.10f);
			for (int i = 0; i < 27; i++) {
				int sx = x + 1 + (i % 9) * S, sy = y + 2 + (i / 9) * S;
				ctx.fill(sx, sy, sx + S, sy + S, slot);
				ctx.fill(sx, sy, sx + S - 1, sy + 1, sDark); ctx.fill(sx, sy, sx + 1, sy + S - 1, sDark);
				ctx.fill(sx + 1, sy + S - 1, sx + S, sy + S, sLight); ctx.fill(sx + S - 1, sy + 1, sx + S, sy + S, sLight);
				ItemStack s = i < data.stacks.size() ? data.stacks.get(i) : ItemStack.EMPTY;
				if (s.isEmpty()) continue;
				ctx.renderItem(s, sx + 1, sy + 1);
				ctx.renderItemDecorations(tr, s, sx + 1, sy + 1);
			}
		}
	}
}
