package net.lemonclient.mod.emote;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Client-side effects for emotes: particles, sounds and flying bills. Nothing here reaches the
 * server; other players see none of it. Offsets are in the player's frame: right, up, forward.
 */
public final class Fx {
	private static final Identifier BILL_MODEL = Identifier.fromNamespaceAndPath("lemonclient", "bill");
	private static final int BILL_LIFE = 70;
	private static final List<Bill> BILLS = new ArrayList<>();
	private static ClientLevel billWorld;
	private static int nextId = -2_000_000;

	private final RandomSource random = RandomSource.create();
	private LocalPlayer player;
	private double rx, rz, fx, fz;

	private record Bill(ItemEntity entity, float phase, int[] age) {}

	Fx bind(LocalPlayer p) {
		player = p;
		float yaw = p.getVisualRotationYInDegrees() * Mth.DEG_TO_RAD;
		fx = -Mth.sin(yaw); fz = Mth.cos(yaw);
		rx = -Mth.cos(yaw); rz = -Mth.sin(yaw);
		return this;
	}

	float rand(float min, float max) { return min + random.nextFloat() * (max - min); }

	private double wx(double r, double f) { return player.getX() + rx * r + fx * f; }
	private double wz(double r, double f) { return player.getZ() + rz * r + fz * f; }

	void particle(ParticleOptions type, double r, double u, double f, double vr, double vu, double vf) {
		player.level().addParticle(type, wx(r, f), player.getY() + u, wz(r, f), rx * vr + fx * vf, vu, rz * vr + fz * vf);
	}

	/** A ring of particles around the player at a height. */
	void burst(ParticleOptions type, int count, double height, double speed) {
		for (int i = 0; i < count; i++) {
			double a = random.nextDouble() * Math.PI * 2;
			double c = Math.cos(a), s = Math.sin(a);
			player.level().addParticle(type, player.getX() + c * 0.4, player.getY() + height, player.getZ() + s * 0.4, c * speed, speed * 0.5, s * speed);
		}
	}

	void sound(SoundEvent sound, float volume, float pitch) {
		player.level().playLocalSound(player.getX(), player.getY() + 1, player.getZ(), sound, SoundSource.PLAYERS, volume, pitch, false);
	}

	/** Throws a dollar bill from the given point; it flutters down and disappears. */
	void bill(double r, double u, double f) {
		ClientLevel world = (ClientLevel) player.level();
		if (world != billWorld) { BILLS.clear(); billWorld = world; }
		ItemStack stack = new ItemStack(Items.PAPER);
		stack.set(DataComponents.ITEM_MODEL, BILL_MODEL);
		double vr = rand(-0.12f, 0.2f), vf = rand(0.12f, 0.24f);
		ItemEntity e = new ItemEntity(world, wx(r, f), player.getY() + u, wz(r, f), stack,
			rx * vr + fx * vf, rand(0.12f, 0.22f), rz * vr + fz * vf);
		e.setId(nextId--);
		if (nextId < -2_100_000) nextId = -2_000_000;
		e.setNeverPickUp();
		e.setNoGravity(true);
		world.addEntity(e);
		BILLS.add(new Bill(e, random.nextFloat() * 6.28f, new int[1]));
	}

	/** Fires a bill forward from a point, fast at first, then it flutters like the others. */
	void shoot(double r, double u, double f) {
		bill(r, u, f);
		ItemEntity e = BILLS.get(BILLS.size() - 1).entity();
		double sp = rand(0.45f, 0.6f), side = rand(-0.08f, 0.08f);
		e.setDeltaMovement(fx * sp + rx * side, rand(0.05f, 0.15f), fz * sp + rz * side);
	}

	/** Moves the bills like paper: slow fall, sideways sway. */
	static void tickBills(Minecraft mc) {
		if (BILLS.isEmpty()) return;
		if (mc.level == null || mc.level != billWorld) { BILLS.clear(); return; }
		for (int i = BILLS.size() - 1; i >= 0; i--) {
			Bill b = BILLS.get(i);
			ItemEntity e = b.entity();
			int age = ++b.age()[0];
			if (age > BILL_LIFE || e.isRemoved()) {
				if (!e.isRemoved()) mc.level.removeEntity(e.getId(), Entity.RemovalReason.DISCARDED);
				BILLS.remove(i);
				continue;
			}
			var v = e.getDeltaMovement();
			double sway = Mth.sin(age * 0.35f + b.phase()) * 0.025;
			double vy = e.onGround() ? 0 : Math.max(v.y - 0.03, -0.06);
			e.setDeltaMovement(v.x * 0.9 + sway * Mth.cos(b.phase()), vy, v.z * 0.9 + sway * Mth.sin(b.phase()));
		}
	}
}
