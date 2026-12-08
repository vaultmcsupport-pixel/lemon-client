package net.lemonclient.mod.emote;

import net.lemonclient.mod.Config;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Util;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

/** Plays one emote at a time on your own player. Nothing is sent to the server. */
public final class Emotes {
	private static final int BLEND_MS = 220;
	/** Height of the point the whole body turns around, in blocks. */
	private static final float PIVOT = 0.9f;
	private static Emote current;
	private static long startedAt, endingAt;
	private static int ticks;
	private static Perspective before;
	private static final Emote.Pose POSE = new Emote.Pose();
	private static final Fx FX = new Fx();

	public static Emote current() { return current; }

	public static void play(Emote e) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player == null) return;
		if (Config.get.emoteThirdPerson) {
			if (current == null) before = mc.options.getPerspective();
			if (before == Perspective.FIRST_PERSON) mc.options.setPerspective(e.view);
		}
		current = e;
		startedAt = Util.getMeasuringTimeMs();
		endingAt = 0;
		ticks = 0;
	}

	public static void stop() {
		if (current != null && endingAt == 0) endingAt = Util.getMeasuringTimeMs();
	}

	private static void finish() {
		current = null;
		endingAt = 0;
		MinecraftClient mc = MinecraftClient.getInstance();
		if (before == Perspective.FIRST_PERSON && mc.options.getPerspective() != Perspective.FIRST_PERSON) mc.options.setPerspective(before);
		before = null;
	}

	public static void tick(MinecraftClient mc) {
		Fx.tickBills(mc);
		if (current == null) return;
		if (mc.player == null || mc.world == null) { current = null; before = null; return; }
		long now = Util.getMeasuringTimeMs();
		if (endingAt != 0 && now - endingAt >= BLEND_MS) { finish(); return; }
		if (endingAt == 0 && current.duration > 0 && now - startedAt >= current.duration) stop();
		if (endingAt == 0) current.tick(FX.bind(mc.player), ticks++);
		GameOptions o = mc.options;
		if (endingAt == 0 && Config.get.emoteStopOnMove && mc.currentScreen == null && ticks > 2
			&& (o.forwardKey.isPressed() || o.backKey.isPressed() || o.leftKey.isPressed() || o.rightKey.isPressed()
				|| o.jumpKey.isPressed() || o.attackKey.isPressed() || o.useKey.isPressed() || o.sneakKey.isPressed())) {
			stop();
		}
	}

	/** Blend weight of the current emote, 0 to 1, after posing POSE for this moment. */
	private static float frame() {
		long now = Util.getMeasuringTimeMs();
		float w = MathHelper.clamp((now - startedAt) / (float) BLEND_MS, 0, 1);
		if (endingAt != 0) w = Math.min(w, 1 - MathHelper.clamp((now - endingAt) / (float) BLEND_MS, 0, 1));
		POSE.clear();
		current.pose(POSE, (now - startedAt) / 1000f);
		return w * w * (3 - 2 * w); // smoothstep
	}

	/** How far in the current emote is, 0 to 1, for props that grow in and shrink away. */
	public static float weight() { return current == null ? 0 : frame(); }

	/** Called from the player model after vanilla posed it. */
	public static void apply(BipedEntityModel<?> model) {
		if (current == null) return;
		float w = frame();
		blend(model.head, POSE.head, w);
		blend(model.body, POSE.body, w);
		blend(model.rightArm, POSE.rightArm, w);
		blend(model.leftArm, POSE.leftArm, w);
		blend(model.rightLeg, POSE.rightLeg, w);
		blend(model.leftLeg, POSE.leftLeg, w);
	}

	/** Moves and turns the whole body; called after the renderer set up the player's facing. */
	public static void applyRoot(MatrixStack m) {
		if (current == null) return;
		float w = frame();
		if (POSE.rootX == 0 && POSE.rootY == 0 && POSE.rootPitch == 0 && POSE.rootYaw == 0 && POSE.rootRoll == 0) return;
		m.translate(-POSE.rootX * w, POSE.rootY * w + PIVOT, 0);
		if (POSE.rootYaw != 0) m.multiply(RotationAxis.POSITIVE_Y.rotation(POSE.rootYaw * w));
		if (POSE.rootPitch != 0) m.multiply(RotationAxis.POSITIVE_X.rotation(POSE.rootPitch * w));
		if (POSE.rootRoll != 0) m.multiply(RotationAxis.POSITIVE_Z.rotation(POSE.rootRoll * w));
		m.translate(0, -PIVOT, 0);
	}

	/** Whether the current emote wants the sneaking pose this frame. */
	public static boolean sneaking() {
		if (current == null || endingAt != 0) return false;
		frame();
		return POSE.sneak;
	}

	private static void blend(ModelPart part, float[] t, float w) {
		if (!Float.isNaN(t[0])) part.pitch = MathHelper.lerp(w, part.pitch, t[0]);
		if (!Float.isNaN(t[1])) part.yaw = MathHelper.lerp(w, part.yaw, t[1]);
		if (!Float.isNaN(t[2])) part.roll = MathHelper.lerp(w, part.roll, t[2]);
	}
}
