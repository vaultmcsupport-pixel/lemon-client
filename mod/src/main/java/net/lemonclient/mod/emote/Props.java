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

	private static final ItemStack FAN = model("bill_fan"), CAR = model("car");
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
		if (prop() != Emote.Prop.FAN || Emotes.weight() < 0.3f) return;
		MinecraftClient.getInstance().getItemModelManager().updateForLivingEntity(state.rightHandItemState, FAN, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, entity);
		state.rightHandItem = FAN;
	}

	/** The car, standing behind you; it pops in with a small overshoot and shrinks away at the end. */
	public static void world(PlayerEntityRenderState state, MatrixStack m, OrderedRenderCommandQueue queue) {
		if (prop() != Emote.Prop.CAR) return;
		float w = Emotes.weight();
		if (w <= 0.001f) return;
		MinecraftClient mc = MinecraftClient.getInstance();
		mc.getItemModelManager().update(CAR_STATE, CAR, ItemDisplayContext.NONE, mc.world, null, 0);
		float pop = w < 1 ? w * (1 + 0.35f * (float) Math.sin(w * Math.PI)) : 1;
		float s = CAR_SCALE * pop;
		m.push();
		m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180 - state.bodyYaw));
		m.translate(0, 0.5f * s, CAR_BEHIND);
		m.scale(s, s, s);
		CAR_STATE.render(m, queue, state.light, OverlayTexture.DEFAULT_UV, 0);
		m.pop();
	}
}
