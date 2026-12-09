package net.lemonclient.mod.compat;

import net.minecraft.world.item.DyeColor;

/** 26.4 removed DyeColor's texture colour; these are vanilla's values. */
public final class Dye {
	private Dye() {}
	private static final int[] RGB = { 0xF9FFFE, 0xF9801D, 0xC74EBD, 0x3AB3DA, 0xFED83D, 0x80C71F, 0xF38BAA, 0x474F52,
		0x9D9D97, 0x169C9C, 0x8932B8, 0x3C44AA, 0x835432, 0x5E7C16, 0xB02E26, 0x1D1D21 };
	public static int rgb(DyeColor d) { return 0xFF000000 | RGB[d.getId() & 15]; }
}
