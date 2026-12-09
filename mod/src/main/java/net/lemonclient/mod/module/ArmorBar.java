package net.lemonclient.mod.module;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.AttributeModifiersComponent;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

import java.util.List;

/**
 * The armour row above your hearts, coloured by what each point comes from: diamond blue,
 * netherite dark purple, gold yellow and so on. Trims add a dot in their colour, enchanted
 * pieces shimmer, and an elytra shows at the end of the row.
 */
public final class ArmorBar extends Module {
	public static final Setting COLORS = Module.toggle("colors", "Colour by material", true);
	public static final Setting TRIMS = Module.toggle("trims", "Show trims", true);
	public static final Setting GLINT = Module.toggle("glint", "Shimmer when enchanted", true);
	public static final Setting ELYTRA = Module.toggle("elytra", "Elytra icon", true);
	public static ArmorBar INSTANCE;
	private static final Identifier FULL = Identifier.ofVanilla("hud/armor_full"), HALF = Identifier.ofVanilla("hud/armor_half"), EMPTY = Identifier.ofVanilla("hud/armor_empty");
	private static final EquipmentSlot[] ORDER = { EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET };

	ArmorBar() { super("armorbar", "Armor bar", "Colours the armour above your hearts by material, with trims, shimmer and elytra", "shield", Category.VISUAL, true); INSTANCE = this; }
	@Override public List<Setting> settings() { return List.of(COLORS, TRIMS, GLINT, ELYTRA); }

	// The trim on the 9x9 armour icon, read off the chestplate item's trim: straps over the shoulders,
	// flares under the arms and a V across the belt. {x, y, palette shade}, shade 0 is the brightest.
	private static final int[][] TRIM = {
		{ 2, 1, 1 }, { 6, 1, 1 }, { 2, 2, 0 }, { 6, 2, 0 }, { 2, 3, 1 }, { 6, 3, 1 }, { 1, 3, 3 }, { 7, 3, 3 },
		{ 2, 5, 2 }, { 6, 5, 2 }, { 3, 6, 1 }, { 4, 6, 0 }, { 5, 6, 1 },
	};
	private static final java.util.Map<String, int[]> PALETTES = new java.util.HashMap<>();

	/** The trim's real colours, from the game's palette for its material (resource packs apply). Null when untrimmed. */
	private static int[] palette(ItemStack st) {
		var trim = st.get(DataComponentTypes.TRIM);
		if (trim == null) return null;
		var assets = trim.material().value().assets();
		var eq = st.get(DataComponentTypes.EQUIPPABLE);
		var key = eq == null ? null : eq.assetId().orElse(null);
		String suffix = (key == null ? assets.base() : assets.getAssetId(key)).suffix();
		return PALETTES.computeIfAbsent(suffix, sfx -> {
			int[] out = new int[8];
			var rm = net.minecraft.client.MinecraftClient.getInstance().getResourceManager();
			try (var in = rm.open(Identifier.ofVanilla("textures/trims/color_palettes/" + sfx + ".png"));
				 var img = net.minecraft.client.texture.NativeImage.read(in)) {
				for (int i = 0; i < 8; i++) out[i] = 0xFF000000 | img.getColorArgb(Math.min(i, img.getWidth() - 1), 0);
			} catch (Exception e) {
				var c = trim.material().value().description().getStyle().getColor();
				int rgb = c == null ? 0xFFFFFF : c.getRgb();
				for (int i = 0; i < 8; i++) out[i] = 0xFF000000 | net.lemonclient.mod.ui.Ui.mix(0xFF000000 | rgb, 0xFF000000, i * 0.1f);
			}
			return out;
		});
	}

	private static int tint(ItemStack st) {
		String id = Registries.ITEM.getId(st.getItem()).getPath();
		if (id.startsWith("leather_")) { var d = st.get(DataComponentTypes.DYED_COLOR); return d != null ? 0xFF000000 | d.rgb() : 0xFFB06C3E; }
		if (id.startsWith("diamond_")) return 0xFF4FE3EC;
		if (id.startsWith("netherite_")) return 0xFF7A5A96;
		if (id.startsWith("golden_")) return 0xFFFFD54A;
		if (id.startsWith("chainmail_")) return 0xFF9C9CA6;
		if (id.startsWith("copper_")) return 0xFFE38B5C;
		if (id.startsWith("turtle_")) return 0xFF62C150;
		return 0xFFFFFFFF; // iron and anything else: vanilla look
	}

	private static double points(ItemStack st, EquipmentSlot slot) {
		double[] v = { 0 };
		st.getOrDefault(DataComponentTypes.ATTRIBUTE_MODIFIERS, AttributeModifiersComponent.DEFAULT)
			.applyModifiers(slot, (attr, mod) -> { if (attr.equals(EntityAttributes.ARMOR)) v[0] += mod.value(); });
		return v[0];
	}

	/** Called instead of vanilla's armour row. Returns false to let vanilla draw it. */
	public boolean render(DrawContext ctx, PlayerEntity player, int y, int lines, int healthBarLines, int x) {
		if (!enabled()) return false;
		int total = player.getArmor();
		ItemStack chest = player.getEquippedStack(EquipmentSlot.CHEST);
		boolean ely = on(ELYTRA) && chest.isOf(Items.ELYTRA);
		if (total <= 0 && !ely) return true;
		int ry = y - (lines - 1) * healthBarLines - 10;
		// which piece each armour point belongs to, helmet first, like the row fills
		ItemStack[] owner = new ItemStack[Math.max(total, 1) + 2];
		int n = 0;
		for (EquipmentSlot s : ORDER) {
			ItemStack st = player.getEquippedStack(s);
			int p = (int) Math.round(points(st, s));
			for (int k = 0; k < p && n < owner.length; k++) owner[n++] = st;
		}
		long now = System.currentTimeMillis();
		if (total > 0) for (int l = 0; l < 10; l++) {
			int ix = x + l * 8;
			ItemStack st = l * 2 < n ? owner[l * 2] : null;
			int col = on(COLORS) && st != null ? tint(st) : 0xFFFFFFFF;
			if (l * 2 + 1 < total) ctx.drawGuiTexture(RenderPipelines.GUI_TEXTURED, FULL, ix, ry, 9, 9, col);
			else if (l * 2 + 1 == total) ctx.drawGuiTexture(RenderPipelines.GUI_TEXTURED, HALF, ix, ry, 9, 9, col);
			else { ctx.drawGuiTexture(RenderPipelines.GUI_TEXTURED, EMPTY, ix, ry, 9, 9); continue; }
			if (st == null) continue;
			if (on(GLINT) && st.hasGlint()) {
				float ph = (float) (Math.sin(now / 420.0 - l * 0.55) * 0.5 + 0.5);
				int a = Math.round(ph * ph * 150);
				if (a > 4) ctx.drawGuiTexture(RenderPipelines.GUI_TEXTURED, l * 2 + 1 == total ? HALF : FULL, ix, ry, 9, 9, (a << 24) | 0xE6C8FF);
			}
			if (on(TRIMS)) {
				// every icon of a trimmed piece carries the trim, laid out like it sits on a chestplate
				int[] pal = palette(st);
				if (pal != null) {
					boolean half = l * 2 + 1 == total;
					for (int[] px : TRIM) if (!half || px[0] <= 4) ctx.fill(ix + px[0], ry + px[1], ix + px[0] + 1, ry + px[1] + 1, pal[px[2]]);
				}
			}
		}
		if (ely) {
			int ex = x + (total > 0 ? 81 : 0);
			ctx.getMatrices().pushMatrix();
			ctx.getMatrices().translate(ex, ry);
			ctx.getMatrices().scale(9 / 16f, 9 / 16f);
			ctx.drawItem(chest, 0, 0);
			ctx.getMatrices().popMatrix();
		}
		return true;
	}
}
