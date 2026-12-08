package net.lemonclient.mod.emote;

import net.minecraft.util.math.MathHelper;

/**
 * Lemon emotes, posed procedurally on the player model (angles in radians).
 * Model conventions: negative pitch swings an arm forward and up, positive roll on the
 * right arm (and negative on the left) lifts it out to the side, negative yaw on the right
 * arm (positive on the left) turns it in toward the chest.
 */
public enum Emote {
	WAVE("Wave", 3000) {
		@Override void pose(Pose p, float t) {
			p.rightArm(0, 0, 2.55f + 0.35f * MathHelper.sin(t * 10));
			p.head(Float.NaN, Float.NaN, 0.08f * MathHelper.sin(t * 5));
		}
	},
	CLAP("Clap", 3000) {
		@Override void pose(Pose p, float t) {
			float c = (MathHelper.sin(t * 16) + 1) / 2;
			p.rightArm(-1.25f, -(0.12f + 0.42f * c), 0);
			p.leftArm(-1.25f, 0.12f + 0.42f * c, 0);
		}
	},
	CHEER("Cheer", 3000) {
		@Override void pose(Pose p, float t) {
			float pump = 0.25f * MathHelper.sin(t * 12);
			p.rightArm(-2.9f + pump, 0, 0.35f);
			p.leftArm(-2.9f - pump, 0, -0.35f);
			p.head(-0.25f, Float.NaN, 0);
		}
	},
	DANCE("Dance", 0) {
		@Override void pose(Pose p, float t) {
			float s = MathHelper.sin(t * 7), c = MathHelper.cos(t * 7);
			p.body(Float.NaN, 0.35f * s, 0);
			p.rightArm(-0.6f + 0.6f * s, 0, 0.9f + 0.4f * c);
			p.leftArm(-0.6f - 0.6f * s, 0, -0.9f - 0.4f * c);
			p.rightLeg(0.45f * s, 0, 0.08f);
			p.leftLeg(-0.45f * s, 0, -0.08f);
			p.head(0.15f * c, 0.35f * s, 0.12f * c);
		}
	},
	SALUTE("Salute", 2500) {
		@Override void pose(Pose p, float t) {
			p.rightArm(-2.35f, -0.75f, 0);
			p.head(-0.05f, Float.NaN, 0);
		}
	},
	FACEPALM("Facepalm", 2500) {
		@Override void pose(Pose p, float t) {
			p.rightArm(-2.05f, -0.55f, 0);
			p.head(0.4f + 0.04f * MathHelper.sin(t * 3), Float.NaN, 0.1f);
		}
	},
	SHRUG("Shrug", 2000) {
		@Override void pose(Pose p, float t) {
			float lift = 0.15f * Math.max(0, MathHelper.sin(t * 4));
			p.rightArm(-0.35f, 0, 0.75f + lift);
			p.leftArm(-0.35f, 0, -0.75f - lift);
			p.head(0, Float.NaN, 0.18f);
		}
	},
	POINT("Point", 2500) {
		@Override void pose(Pose p, float t) {
			p.rightArm(-1.6f + 0.05f * MathHelper.sin(t * 6), -0.1f, 0);
		}
	};

	public final String label;
	/** Length in ms; 0 loops until the player moves or picks another. */
	public final int duration;

	Emote(String label, int duration) { this.label = label; this.duration = duration; }

	abstract void pose(Pose p, float seconds);

	/** Target angles for this frame. NaN leaves that angle to vanilla. */
	public static final class Pose {
		public final float[] head = new float[3], body = new float[3], rightArm = new float[3], leftArm = new float[3], rightLeg = new float[3], leftLeg = new float[3];
		void clear() {
			for (float[] a : new float[][] { head, body, rightArm, leftArm, rightLeg, leftLeg }) java.util.Arrays.fill(a, Float.NaN);
		}
		private static void set(float[] a, float pitch, float yaw, float roll) { a[0] = pitch; a[1] = yaw; a[2] = roll; }
		void head(float p, float y, float r) { set(head, p, y, r); }
		void body(float p, float y, float r) { set(body, p, y, r); }
		void rightArm(float p, float y, float r) { set(rightArm, p, y, r); }
		void leftArm(float p, float y, float r) { set(leftArm, p, y, r); }
		void rightLeg(float p, float y, float r) { set(rightLeg, p, y, r); }
		void leftLeg(float p, float y, float r) { set(leftLeg, p, y, r); }
	}
}
