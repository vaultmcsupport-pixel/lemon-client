package net.lemonclient.mod.emote;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Emote props: the money fan in your hand and the car beside you. Drawn on your own screen only. */
public final class Props {
	private Props() {}

	// built on first use: on 26.x items can't be created while the game is still starting
	private static final class P { static final ItemStack STACK = model("bill_stack"), FAN = model("bill_fan"), CAR = model("car"), GUN = model("money_gun"), THRONE = model("throne"); }
	private static final ItemStackRenderState CAR_STATE = new ItemStackRenderState();
	/** Car size in blocks per model block, and how far behind you it stands. */
	private static final float CAR_SCALE = 1.5f, CAR_BEHIND = 1.15f;

	private static ItemStack model(String name) {
		ItemStack s = new ItemStack(Items.PAPER);
		s.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath("lemonclient", name));
		return s;
	}

	private static Emote.Prop prop() {
		Emote e = Emotes.current();
		return e == null ? Emote.Prop.NONE : e.prop();
	}

	/** Puts the fan in the right hand, after vanilla filled in what you are really holding. */
	public static void hand(LivingEntity entity, AvatarRenderState state) {
		if (prop() == Emote.Prop.STACK && Emotes.weight() >= 0.3f) {
			Minecraft.getInstance().getItemModelResolver().updateForLiving(state.leftHandItemState, P.STACK, ItemDisplayContext.THIRD_PERSON_LEFT_HAND, entity);
			state.leftHandItemStack = P.STACK;
			return;
		}
		ItemStack held = prop() == Emote.Prop.FAN ? P.FAN : prop() == Emote.Prop.GUN ? P.GUN : null;
		if (held == null || Emotes.weight() < 0.3f) return;
		Minecraft.getInstance().getItemModelResolver().updateForLiving(state.rightHandItemState, held, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, entity);
		state.rightHandItemStack = held;
	}

	/** The car behind you or the throne under you; it pops in with a small overshoot and shrinks away at the end. */
	public static void world(AvatarRenderState state, PoseStack m, SubmitNodeCollector queue) {
		Emote.Prop pr = prop();
		if (pr != Emote.Prop.CAR && pr != Emote.Prop.THRONE) return;
		ItemStack stack = pr == Emote.Prop.CAR ? P.CAR : P.THRONE;
		float base = pr == Emote.Prop.CAR ? CAR_SCALE : 1.15f, behind = pr == Emote.Prop.CAR ? CAR_BEHIND : 0.08f;
		float w = Emotes.weight();
		if (w <= 0.001f) return;
		Minecraft mc = Minecraft.getInstance();
		mc.getItemModelResolver().updateForTopItem(CAR_STATE, stack, ItemDisplayContext.NONE, mc.level, null, 0);
		float pop = w < 1 ? w * (1 + 0.35f * (float) Math.sin(w * Math.PI)) : 1;
		float s = base * pop;
		// the car goes where it fits: behind you, else to a side, else in front; nowhere means no car
		float turn = 0;
		if (pr == Emote.Prop.CAR) {
			Float free = freeSide(mc, state.bodyRot, behind);
			if (free == null) return;
			turn = free;
		}
		m.pushPose();
		m.mulPose(Axis.YP.rotationDegrees(180 - state.bodyRot + turn));
		m.translate(0, 0.5f * s, behind);
		m.scale(s, s, s);
		CAR_STATE.submit(m, queue, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
		m.popPose();
	}

	private static Float freeSide(Minecraft mc, float bodyYaw, float behind) {
		if (mc.player == null || mc.level == null) return null;
		for (float a : new float[] { 0, 90, -90, 180 }) {
			double th = Math.toRadians(180 - bodyYaw + a), sin = Math.sin(th), cos = Math.cos(th);
			boolean ok = true;
			outer:
			for (double dx = -1.3; dx <= 1.31; dx += 0.65)
				for (double dz = behind - 0.55; dz <= behind + 0.56; dz += 0.55)
					for (double dy = 0.3; dy <= 1.1; dy += 0.8) {
						// local (dx, dz) turned by th around Y
						double wx = mc.player.getX() + dx * cos + dz * sin, wz = mc.player.getZ() - dx * sin + dz * cos;
						var bp = net.minecraft.core.BlockPos.containing(wx, mc.player.getY() + dy, wz);
						if (!mc.level.getBlockState(bp).getCollisionShape(mc.level, bp).isEmpty()) { ok = false; break outer; }
					}
			if (ok) return a;
		}
		return null;
	}
}
