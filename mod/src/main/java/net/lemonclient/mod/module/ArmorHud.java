package net.lemonclient.mod.module;

import net.lemonclient.mod.Config;
import net.lemonclient.mod.ui.Ui;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

import java.util.ArrayList;
import java.util.List;

/**
 * Worn armour with durability left. The number sits beside each piece, never on top of it.
 * By default a 2 by 2 block just left of the hotbar; a row or a column if you prefer.
 */
final class ArmorHud extends HudModule {
	public static final Setting LAYOUT = Module.choice("arrangement", "Layout", 0, "By the hotbar", "Row", "Column").in("Layout");
	public static final Setting SHOW = Module.choice("show", "Durability", 0, "Number", "Percent", "Bar", "Hidden").in("Layout");
	public static final Setting HELD = Module.toggle("held", "Held item", false).in("Show");
	public static final Setting OFFHAND = Module.toggle("offhand", "Offhand item", false).in("Show");
	public static final Setting COLORS = Module.toggle("colors", "Colour by durability", true).in("Show");
	public static final Setting EMPTY = Module.toggle("empty", "Keep empty slots", false).in("Show");
	private static final EquipmentSlot[] ARMOR = { EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET };

	ArmorHud() { super("armor", "Armor status", "Your armour with durability, next to the hotbar", "shield", Category.PVP, false, 0.90f, 0.60f); }

	@Override public List<Setting> settings() { return List.of(LAYOUT, SHOW, HELD, OFFHAND, COLORS, EMPTY); }

	private int layout() { return choice(LAYOUT); }

	private List<ItemStack> stacks(MinecraftClient mc, boolean preview) {
		List<EquipmentSlot> slots = new ArrayList<>(List.of(ARMOR));
		if (on(HELD)) slots.add(EquipmentSlot.MAINHAND);
		if (on(OFFHAND)) slots.add(EquipmentSlot.OFFHAND);
		List<ItemStack> out = new ArrayList<>();
		boolean any = false;
		for (EquipmentSlot s : slots) {
			ItemStack st = mc.player == null ? ItemStack.EMPTY : mc.player.getEquippedStack(s);
			any |= !st.isEmpty();
			if (!st.isEmpty() || on(EMPTY)) out.add(st);
		}
		if (!any && preview) {
			out.clear();
			out.add(new ItemStack(Items.DIAMOND_HELMET)); out.add(new ItemStack(Items.DIAMOND_CHESTPLATE));
			out.add(new ItemStack(Items.DIAMOND_LEGGINGS)); out.add(new ItemStack(Items.DIAMOND_BOOTS));
			if (on(HELD)) out.add(new ItemStack(Items.DIAMOND_SWORD));
			if (on(OFFHAND)) out.add(new ItemStack(Items.TOTEM_OF_UNDYING));
			for (int i = 0; i < out.size(); i++) out.get(i).setDamage(out.get(i).getMaxDamage() * i / 7);
		}
		return out;
	}

	private String label(ItemStack st) {
		if (st.isEmpty()) return null;
		int mode = choice(SHOW);
		if (st.isDamageable()) {
			int left = st.getMaxDamage() - st.getDamage();
			return switch (mode) { case 0 -> String.valueOf(left); case 1 -> Math.round(100f * left / st.getMaxDamage()) + "%"; default -> null; };
		}
		return st.getCount() > 1 && mode != 3 ? String.valueOf(st.getCount()) : null;
	}

	/** Width of one item with its number, the same for all so they line up. */
	private int cellW(MinecraftClient mc, List<ItemStack> st) {
		int tw = 0;
		for (ItemStack s : st) { String l = label(s); if (l != null) tw = Math.max(tw, mc.textRenderer.getWidth(l)); }
		if (choice(SHOW) == 2) tw = 22;
		return 16 + (tw > 0 ? tw + 3 : 0) + 3;
	}

	private int cols(int n) { return switch (layout()) { case 0 -> 2; case 1 -> Math.max(1, n); default -> 1; }; }

	@Override public int width(MinecraftClient mc, boolean preview) {
		List<ItemStack> st = stacks(mc, preview);
		if (st.isEmpty()) return 0;
		return cols(st.size()) * cellW(mc, st) + 2;
	}
	@Override public int height(MinecraftClient mc, boolean preview) {
		List<ItemStack> st = stacks(mc, preview);
		if (st.isEmpty()) return 0;
		int c = cols(st.size());
		return (st.size() + c - 1) / c * 18 + 1;
	}

	// Until the player drags it, the block hugs the hotbar: right edge 30 px left of the hotbar
	// (room for the offhand slot), bottom aligned with it.
	@Override public float x(int screenW) {
		if (state().x >= 0 || layout() == 2) return super.x(screenW);
		MinecraftClient mc = MinecraftClient.getInstance();
		return Math.max(0, screenW / 2f - 91 - 30 - width(mc, false) * state().scale);
	}
	@Override public float y(int screenH) {
		if (state().y >= 0 || layout() == 2) return super.y(screenH);
		MinecraftClient mc = MinecraftClient.getInstance();
		return screenH - 1 - height(mc, false) * state().scale;
	}

	@Override
	public void draw(DrawContext ctx, MinecraftClient mc, boolean preview) {
		List<ItemStack> st = stacks(mc, preview);
		if (st.isEmpty()) return;
		Config.ModuleState s = state();
		int w = width(mc, preview), h = height(mc, preview);
		if (s.background) Ui.round(ctx, 0, 0, w, h, 4, 0x88000000);
		int cw = cellW(mc, st), cols = cols(st.size()), mode = choice(SHOW);
		for (int i = 0; i < st.size(); i++) {
			ItemStack stack = st.get(i);
			int x = 1 + (i % cols) * cw, y = 1 + (i / cols) * 18;
			if (stack.isEmpty()) { Ui.round(ctx, x, y, x + 16, y + 16, 3, 0x33FFFFFF); continue; }
			ctx.drawItem(stack, x, y);
			float f = stack.isDamageable() ? (stack.getMaxDamage() - stack.getDamage()) / (float) stack.getMaxDamage() : 1;
			int col = !on(COLORS) || f > 0.5f ? s.color : f > 0.2f ? 0xFFFFC14D : 0xFFFF5A52;
			if (mode == 2 && stack.isDamageable()) {
				int bx = x + 19, by = y + 7;
				ctx.fill(bx, by, bx + 22, by + 3, 0x66000000);
				ctx.fill(bx, by, bx + Math.round(22 * f), by + 3, col | 0xFF000000);
				continue;
			}
			String t = label(stack);
			if (t != null) ctx.drawText(mc.textRenderer, t, x + 19, y + 4, col, s.shadow);
		}
	}
}
