package net.lemonclient.mod.emote;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemDisplayContext;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;

/** Emote props: the money fan in your hand and the car beside you. Drawn on your own screen only. */
public final class Props {
	private Props() {}

	private static final ItemStack STACK = model("bill_stack"), FAN = model("bill_fan"), CAR = model("car"), GUN = model("money_gun"), THRONE = model("throne");
	private static final ItemRenderState CAR_STATE = new ItemRenderState();
	/** Car size in blocks per model block, and how far behind you it stands. */
	private static final float CAR_SCALE = 1.5f, CAR_BEHIND = 1.15f;

	private static ItemStack model(String name) {
		ItemStack s = new ItemStack(Items.PAPER);
		s.set(DataComponentTypes.ITEM_MODEL, Identifier.of("lemonclient", name));
		return s;
	}

	private static Emote.Prop prop() {
		Emote e = Emotes.current();
		return e == null ? Emote.Prop.NONE : e.prop();
	}

	/** Puts the fan in the right hand, after vanilla filled in what you are really holding. */
	public static void hand(LivingEntity entity, PlayerEntityRenderState state) {
		if (prop() == Emote.Prop.STACK && Emotes.weight() >= 0.3f) {
			MinecraftClient.getInstance().getItemModelManager().updateForLivingEntity(state.leftHandItemState, STACK, ItemDisplayContext.THIRD_PERSON_LEFT_HAND, entity);
			state.leftHandItem = STACK;
			return;
		}
		ItemStack held = prop() == Emote.Prop.FAN ? FAN : prop() == Emote.Prop.GUN ? GUN : null;
		if (held == null || Emotes.weight() < 0.3f) return;
		MinecraftClient.getInstance().getItemModelManager().updateForLivingEntity(state.rightHandItemState, held, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, entity);
		state.rightHandItem = held;
	}

	/** The car behind you or the throne under you; it pops in with a small overshoot and shrinks away at the end. */
	public static void world(PlayerEntityRenderState state, MatrixStack m, OrderedRenderCommandQueue queue) {
		Emote.Prop pr = prop();
		if (pr != Emote.Prop.CAR && pr != Emote.Prop.THRONE) return;
		ItemStack stack = pr == Emote.Prop.CAR ? CAR : THRONE;
		float base = pr == Emote.Prop.CAR ? CAR_SCALE : 1.15f, behind = pr == Emote.Prop.CAR ? CAR_BEHIND : 0.08f;
		float w = Emotes.weight();
		if (w <= 0.001f) return;
		MinecraftClient mc = MinecraftClient.getInstance();
		mc.getItemModelManager().clearAndUpdate(CAR_STATE, stack, ItemDisplayContext.NONE, mc.world, null, 0);
		float pop = w < 1 ? w * (1 + 0.35f * (float) Math.sin(w * Math.PI)) : 1;
		float s = base * pop;
		// the car goes where it fits: behind you, else to a side, else in front; nowhere means no car
		float turn = 0;
		if (pr == Emote.Prop.CAR) {
			Float free = freeSide(mc, state.bodyYaw, behind);
			if (free == null) return;
			turn = free;
		}
		m.push();
		m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180 - state.bodyYaw + turn));
		m.translate(0, 0.5f * s, behind);
		m.scale(s, s, s);
		CAR_STATE.render(m, queue, state.light, OverlayTexture.DEFAULT_UV, 0);
		m.pop();
	}

	private static Float freeSide(MinecraftClient mc, float bodyYaw, float behind) {
		if (mc.player == null || mc.world == null) return null;
		for (float a : new float[] { 0, 90, -90, 180 }) {
			double th = Math.toRadians(180 - bodyYaw + a), sin = Math.sin(th), cos = Math.cos(th);
			boolean ok = true;
			outer:
			for (double dx = -1.3; dx <= 1.31; dx += 0.65)
				for (double dz = behind - 0.55; dz <= behind + 0.56; dz += 0.55)
					for (double dy = 0.3; dy <= 1.1; dy += 0.8) {
						// local (dx, dz) turned by th around Y
						double wx = mc.player.getX() + dx * cos + dz * sin, wz = mc.player.getZ() - dx * sin + dz * cos;
						var bp = net.minecraft.util.math.BlockPos.ofFloored(wx, mc.player.getY() + dy, wz);
						if (!mc.world.getBlockState(bp).getCollisionShape(mc.world, bp).isEmpty()) { ok = false; break outer; }
					}
			if (ok) return a;
		}
		return null;
	}
}
