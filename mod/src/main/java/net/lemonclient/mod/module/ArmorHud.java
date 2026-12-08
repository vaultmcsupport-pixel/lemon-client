package net.lemonclient.mod.module;

import net.lemonclient.mod.Config;
import net.lemonclient.mod.ui.Ui;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

import java.util.List;

/**
 * Worn armour with durability left. By default it sits in a row just left of the hotbar (past the
 * offhand slot); the Layout setting switches to the old column with the held item.
 */
final class ArmorHud extends HudModule {
	public static final Setting LAYOUT = new Setting("layout", "layout-grid", "Layout", 0, 1, 1, 0, "");
	private static final EquipmentSlot[] ROW = { EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET };
	private static final EquipmentSlot[] COLUMN = { EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND };
	private static final int CELL = 20; // icon 16 + gap; the number sits in the icon's corner like a stack count

	ArmorHud() { super("armor", "Armor status", "Your armour with durability, next to the hotbar", "shield", Category.PVP, false, 0.90f, 0.60f); }

	@Override public List<Setting> settings() { return List.of(LAYOUT); }
	@Override public String display(Setting s, float v) { return s == LAYOUT ? (v >= 0.5f ? "Column" : "By the hotbar") : null; }

	private boolean row() { return value(LAYOUT) < 0.5f; }
	private EquipmentSlot[] slots() { return row() ? ROW : COLUMN; }

	private ItemStack[] stacks(MinecraftClient mc, boolean preview) {
		EquipmentSlot[] slots = slots();
		ItemStack[] out = new ItemStack[slots.length];
		for (int i = 0; i < slots.length; i++) out[i] = mc.player == null ? ItemStack.EMPTY : mc.player.getEquippedStack(slots[i]);
		boolean any = false;
		for (ItemStack s : out) any |= !s.isEmpty();
		if (!any && preview) {
			ItemStack[] demo = { new ItemStack(Items.DIAMOND_HELMET), new ItemStack(Items.DIAMOND_CHESTPLATE), new ItemStack(Items.DIAMOND_LEGGINGS), new ItemStack(Items.DIAMOND_BOOTS), new ItemStack(Items.DIAMOND_SWORD) };
			out = java.util.Arrays.copyOf(demo, slots.length);
		}
		return out;
	}

	@Override public int width(MinecraftClient mc, boolean preview) { return row() ? ROW.length * CELL + 2 : 62; }
	@Override public int height(MinecraftClient mc, boolean preview) { return row() ? 18 : COLUMN.length * 18 + 2; }

	// Until the player drags it, the row hugs the hotbar: its right edge 30 px left of the hotbar
	// (room for the offhand slot), bottom aligned with it.
	@Override public float x(int screenW) {
		if (state().x >= 0 || !row()) return super.x(screenW);
		MinecraftClient mc = MinecraftClient.getInstance();
		return Math.max(0, screenW / 2f - 91 - 30 - width(mc, false) * state().scale);
	}
	@Override public float y(int screenH) {
		if (state().y >= 0 || !row()) return super.y(screenH);
		MinecraftClient mc = MinecraftClient.getInstance();
		return screenH - 1 - height(mc, false) * state().scale;
	}

	@Override
	public void draw(DrawContext ctx, MinecraftClient mc, boolean preview) {
		ItemStack[] st = stacks(mc, preview);
		boolean any = false;
		for (ItemStack s : st) any |= !s.isEmpty();
		if (!any) return;
		Config.ModuleState s = state();
		if (s.background) Ui.round(ctx, 0, 0, width(mc, preview), height(mc, preview), 4, 0x88000000);
		boolean row = row();
		int x = row ? 2 : 2, y = 1;
		for (ItemStack stack : st) {
			if (!stack.isEmpty()) {
				ctx.drawItem(stack, x, y);
				String t = null;
				int col = s.color;
				if (stack.isDamageable()) {
					int left = stack.getMaxDamage() - stack.getDamage();
					t = String.valueOf(left);
					float f = left / (float) stack.getMaxDamage();
					col = f > 0.5f ? s.color : f > 0.2f ? 0xFFFFC14D : 0xFFFF5A52;
				} else if (stack.getCount() > 1) t = "x" + stack.getCount();
				if (t != null && row) {
					// three quarter size in the bottom right corner, like a stack count, so four fit beside the hotbar
					var m = ctx.getMatrices();
					m.pushMatrix();
					m.translate(x + 17 - mc.textRenderer.getWidth(t) * 0.75f, y + 11);
					m.scale(0.75f, 0.75f);
					ctx.drawText(mc.textRenderer, t, 0, 0, col, true);
					m.popMatrix();
				} else if (t != null) ctx.drawText(mc.textRenderer, t, x + 18, y + 4, col, s.shadow);
			}
			if (row) x += CELL; else y += 18;
		}
	}
}
