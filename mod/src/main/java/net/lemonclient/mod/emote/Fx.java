package net.lemonclient.mod.emote;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.random.Random;

import java.util.ArrayList;
import java.util.List;

/**
 * Client-side effects for emotes: particles, sounds and flying bills. Nothing here reaches the
 * server; other players see none of it. Offsets are in the player's frame: right, up, forward.
 */
public final class Fx {
	private static final Identifier BILL_MODEL = Identifier.of("lemonclient", "bill");
	private static final int BILL_LIFE = 70;
	private static final List<Bill> BILLS = new ArrayList<>();
	private static ClientWorld billWorld;
	private static int nextId = -2_000_000;

	private final Random random = Random.create();
	private ClientPlayerEntity player;
	private double rx, rz, fx, fz;

	private record Bill(ItemEntity entity, float phase, int[] age) {}

	Fx bind(ClientPlayerEntity p) {
		player = p;
		float yaw = p.getBodyYaw() * MathHelper.RADIANS_PER_DEGREE;
		fx = -MathHelper.sin(yaw); fz = MathHelper.cos(yaw);
		rx = -MathHelper.cos(yaw); rz = -MathHelper.sin(yaw);
		return this;
	}

	float rand(float min, float max) { return min + random.nextFloat() * (max - min); }

	private double wx(double r, double f) { return player.getX() + rx * r + fx * f; }
	private double wz(double r, double f) { return player.getZ() + rz * r + fz * f; }

	void particle(ParticleEffect type, double r, double u, double f, double vr, double vu, double vf) {
		player.getEntityWorld().addParticleClient(type, wx(r, f), player.getY() + u, wz(r, f), rx * vr + fx * vf, vu, rz * vr + fz * vf);
	}

	/** A ring of particles around the player at a height. */
	void burst(ParticleEffect type, int count, double height, double speed) {
		for (int i = 0; i < count; i++) {
			double a = random.nextDouble() * Math.PI * 2;
			double c = Math.cos(a), s = Math.sin(a);
			player.getEntityWorld().addParticleClient(type, player.getX() + c * 0.4, player.getY() + height, player.getZ() + s * 0.4, c * speed, speed * 0.5, s * speed);
		}
	}

	void sound(SoundEvent sound, float volume, float pitch) {
		player.getEntityWorld().playSoundClient(player.getX(), player.getY() + 1, player.getZ(), sound, SoundCategory.PLAYERS, volume, pitch, false);
	}

	/** Throws a dollar bill from the given point; it flutters down and disappears. */
	void bill(double r, double u, double f) {
		ClientWorld world = (ClientWorld) player.getEntityWorld();
		if (world != billWorld) { BILLS.clear(); billWorld = world; }
		ItemStack stack = new ItemStack(Items.PAPER);
		stack.set(DataComponentTypes.ITEM_MODEL, BILL_MODEL);
		double vr = rand(-0.12f, 0.2f), vf = rand(0.12f, 0.24f);
		ItemEntity e = new ItemEntity(world, wx(r, f), player.getY() + u, wz(r, f), stack,
			rx * vr + fx * vf, rand(0.12f, 0.22f), rz * vr + fz * vf);
		e.setId(nextId--);
		if (nextId < -2_100_000) nextId = -2_000_000;
		e.setPickupDelayInfinite();
		e.setNoGravity(true);
		world.addEntity(e);
		BILLS.add(new Bill(e, random.nextFloat() * 6.28f, new int[1]));
	}

	/** Fires a bill forward from a point, fast at first, then it flutters like the others. */
	void shoot(double r, double u, double f) {
		bill(r, u, f);
		ItemEntity e = BILLS.get(BILLS.size() - 1).entity();
		double sp = rand(0.45f, 0.6f), side = rand(-0.08f, 0.08f);
		e.setVelocity(fx * sp + rx * side, rand(0.05f, 0.15f), fz * sp + rz * side);
	}

	/** Moves the bills like paper: slow fall, sideways sway. */
	static void tickBills(MinecraftClient mc) {
		if (BILLS.isEmpty()) return;
		if (mc.world == null || mc.world != billWorld) { BILLS.clear(); return; }
		for (int i = BILLS.size() - 1; i >= 0; i--) {
			Bill b = BILLS.get(i);
			ItemEntity e = b.entity();
			int age = ++b.age()[0];
			if (age > BILL_LIFE || e.isRemoved()) {
				if (!e.isRemoved()) mc.world.removeEntity(e.getId(), Entity.RemovalReason.DISCARDED);
				BILLS.remove(i);
				continue;
			}
			var v = e.getVelocity();
			double sway = MathHelper.sin(age * 0.35f + b.phase()) * 0.025;
			double vy = e.isOnGround() ? 0 : Math.max(v.y - 0.03, -0.06);
			e.setVelocity(v.x * 0.9 + sway * MathHelper.cos(b.phase()), vy, v.z * 0.9 + sway * MathHelper.sin(b.phase()));
		}
	}
}
