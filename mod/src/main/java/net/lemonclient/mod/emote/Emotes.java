package net.lemonclient.mod.emote;

import net.lemonclient.mod.Config;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.util.Util;
import net.minecraft.util.math.MathHelper;

/** Plays one emote at a time on your own player. Nothing is sent to the server. */
public final class Emotes {
	private static final int BLEND_MS = 220;
	private static Emote current;
	private static long startedAt, endingAt;
	private static Perspective before;
	private static final Emote.Pose POSE = new Emote.Pose();

	public static Emote current() { return current; }

	public static void play(Emote e) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player == null) return;
		if (current == null && Config.get.emoteThirdPerson) {
			before = mc.options.getPerspective();
			if (before == Perspective.FIRST_PERSON) mc.options.setPerspective(Perspective.THIRD_PERSON_FRONT);
		}
		current = e;
		startedAt = Util.getMeasuringTimeMs();
		endingAt = 0;
	}

	public static void stop() {
		if (current != null && endingAt == 0) endingAt = Util.getMeasuringTimeMs();
	}

	private static void finish() {
		current = null;
		endingAt = 0;
		MinecraftClient mc = MinecraftClient.getInstance();
		if (before != null && mc.options.getPerspective() == Perspective.THIRD_PERSON_FRONT) mc.options.setPerspective(before);
		before = null;
	}

	public static void tick(MinecraftClient mc) {
		if (current == null) return;
		if (mc.player == null || mc.world == null) { current = null; before = null; return; }
		long now = Util.getMeasuringTimeMs();
		if (endingAt != 0 && now - endingAt >= BLEND_MS) { finish(); return; }
		if (endingAt == 0 && current.duration > 0 && now - startedAt >= current.duration) stop();
		GameOptions o = mc.options;
		if (endingAt == 0 && Config.get.emoteStopOnMove && mc.currentScreen == null
			&& (o.forwardKey.isPressed() || o.backKey.isPressed() || o.leftKey.isPressed() || o.rightKey.isPressed()
				|| o.jumpKey.isPressed() || o.attackKey.isPressed() || o.useKey.isPressed() || o.sneakKey.isPressed())) {
			stop();
		}
	}

	/** Called from the player model after vanilla posed it. */
	public static void apply(BipedEntityModel<?> model) {
		if (current == null) return;
		long now = Util.getMeasuringTimeMs();
		float w = MathHelper.clamp((now - startedAt) / (float) BLEND_MS, 0, 1);
		if (endingAt != 0) w = Math.min(w, 1 - MathHelper.clamp((now - endingAt) / (float) BLEND_MS, 0, 1));
		w = w * w * (3 - 2 * w); // smoothstep
		POSE.clear();
		current.pose(POSE, (now - startedAt) / 1000f);
		blend(model.head, POSE.head, w);
		blend(model.body, POSE.body, w);
		blend(model.rightArm, POSE.rightArm, w);
		blend(model.leftArm, POSE.leftArm, w);
		blend(model.rightLeg, POSE.rightLeg, w);
		blend(model.leftLeg, POSE.leftLeg, w);
	}

	private static void blend(ModelPart part, float[] t, float w) {
		if (!Float.isNaN(t[0])) part.pitch = MathHelper.lerp(w, part.pitch, t[0]);
		if (!Float.isNaN(t[1])) part.yaw = MathHelper.lerp(w, part.yaw, t[1]);
		if (!Float.isNaN(t[2])) part.roll = MathHelper.lerp(w, part.roll, t[2]);
	}
}
