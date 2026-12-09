package net.lemonclient.mod.module;

import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Reach and combo tracking from your own attacks. Client side only. */
public final class Combat {
	static double lastReach = -1;
	static long lastHitAt;
	private static int combo;
	private static int lastHurtTime;

	public static void init() {
		AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
			if (!world.isClientSide() || player != Minecraft.getInstance().player) return InteractionResult.PASS;
			Vec3 eye = player.getEyePosition();
			AABB b = entity.getBoundingBox();
			double cx = Math.max(b.minX, Math.min(eye.x, b.maxX));
			double cy = Math.max(b.minY, Math.min(eye.y, b.maxY));
			double cz = Math.max(b.minZ, Math.min(eye.z, b.maxZ));
			lastReach = eye.distanceTo(new Vec3(cx, cy, cz));
			long now = Util.getMillis();
			combo = now - lastHitAt > 2500 ? 1 : combo + 1;
			lastHitAt = now;
			return InteractionResult.PASS;
		});
	}

	/** Called every client tick: getting hit or waiting too long ends the combo. */
	public static void tick(Minecraft mc) {
		if (mc.player == null) { combo = 0; return; }
		int ht = mc.player.hurtTime;
		if (ht > lastHurtTime) combo = 0;
		lastHurtTime = ht;
		if (Util.getMillis() - lastHitAt > 2500) combo = 0;
	}

	static int combo() { return combo; }
}
