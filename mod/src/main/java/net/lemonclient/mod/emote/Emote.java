package net.lemonclient.mod.emote;

import net.minecraft.client.option.Perspective;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.MathHelper;

/**
 * Lemon emotes, posed procedurally on the player model (angles in radians), with client-side effects.
 * Model conventions: negative pitch swings an arm forward and up, positive roll on the
 * right arm (and negative on the left) lifts it out to the side, negative yaw on the right
 * arm (positive on the left) turns it in toward the chest.
 * Root values move the whole body: x/y in blocks, angles in radians around the hips.
 */
public enum Emote {
	TWERK("Twerk", "music", 6000, Perspective.THIRD_PERSON_BACK) {
		@Override void pose(Pose p, float t) {
			// Feet wide, a small lean (not bent double), hands on the knees, looking back over the
			// shoulder. The hips do the work: a quick bounce, then a fast side to side shake, then
			// both together with one hand up. Nothing moves forward and back, and the feet never move.
			float in = Math.min(1, t / 0.3f);
			float lean = 0.62f * in;
			float bounce = 0, shake = 0;
			float beat = t * 4.5f, ph = beat - (float) Math.floor(beat);
			float hop = (float) Math.pow(1 - ph, 2.2); // sharp up on the beat, eases down
			if (t < 2.0f) bounce = hop;
			else if (t < 4.0f) shake = MathHelper.sin(t * MathHelper.TAU * 3.2f);
			else { bounce = hop * 0.7f; shake = MathHelper.sin(t * MathHelper.TAU * 3.2f) * 0.8f; }
			p.rootPitch = -(lean + 0.1f * bounce * in);
			p.rootY = 0.07f * bounce * in;
			p.rootYaw = 0.26f * shake * in;
			p.rootRoll = 0.1f * shake * in;
			// legs stay planted under the hips and a little apart
			p.rightLeg(-(lean + 0.1f * bounce) * 0.82f, -0.26f * shake, 0.24f + 0.06f * shake);
			p.leftLeg(-(lean + 0.1f * bounce) * 0.82f, -0.26f * shake, -0.24f + 0.06f * shake);
			boolean wave = t >= 4.0f;
			if (wave) p.rightArm(-2.75f, 0, 0.25f + 0.22f * MathHelper.sin(t * 9));
			else p.rightArm(-lean * 0.55f - 0.25f, 0.35f, 0.12f);
			p.leftArm(-lean * 0.55f - 0.25f, -0.35f, -0.12f);
			p.head(-lean * 0.55f, 0.55f * in, 0.1f * shake);
		}
		@Override void tick(Fx fx, int tick) {
			if (tick % 9 == 0) fx.particle(ParticleTypes.NOTE, fx.rand(-0.5f, 0.5f), 2.1, fx.rand(-0.3f, 0.3f), fx.rand(0, 1), 0, 0);
			if (tick % 9 == 0) fx.sound(SoundEvents.BLOCK_NOTE_BLOCK_BASEDRUM.value(), 0.35f, 0.9f);
			if (tick % 9 == 4) fx.sound(SoundEvents.BLOCK_NOTE_BLOCK_HAT.value(), 0.25f, 1.2f);
		}
	},
	MAKE_IT_RAIN("Make It Rain", "banknote", 4500, Perspective.THIRD_PERSON_FRONT) {
		@Override void pose(Pose p, float t) {
			// The stack sits in the left hand at chest height; the right thumb flicks bills off the top,
			// so the right hand keeps coming back to the stack.
			float flick = (float) Math.pow(Math.max(0, MathHelper.sin(t * 12)), 3);
			p.leftArm(-1.25f, 0.55f, 0);
			p.rightArm(-1.2f - 0.55f * flick, 0.5f - 0.75f * flick, 0.15f * flick);
			p.head(0.25f, 0.15f, 0);
			p.rootY = 0.025f * Math.abs(MathHelper.sin(t * 6f));
			p.rootYaw = 0.08f * MathHelper.sin(t * 2.2f);
		}
		@Override public Prop prop() { return Prop.STACK; }
		@Override void tick(Fx fx, int tick) {
			// in time with the flick: 12 rad/s is one flick every ~10.5 ticks
			float t = tick / 20f, s = MathHelper.sin(t * 12), next = MathHelper.sin((tick + 1) / 20f * 12);
			if (s > 0.85f && next <= s) { fx.bill(0.05, 1.45, 0.55); fx.bill(0.15, 1.5, 0.5); }
			if (tick % 6 == 0) fx.sound(SoundEvents.ITEM_BOOK_PAGE_TURN, 0.45f, 1.4f + fx.rand(0, 0.3f));
			if (tick == 0) fx.sound(SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, 0.4f, 0.8f);
		}
	},
	BACKFLIP("Backflip", "rotate-ccw", 1300, Perspective.THIRD_PERSON_FRONT) {
		@Override void pose(Pose p, float t) {
			float s = t / 1.3f;
			if (s < 0.15f) {
				float c = s / 0.15f;
				p.sneak = true;
				p.rightArm(0.7f * c, 0, 0.1f);
				p.leftArm(0.7f * c, 0, -0.1f);
			} else if (s < 0.82f) {
				float a = (s - 0.15f) / 0.67f;
				float spin = a * a * (3 - 2 * a);
				p.rootY = 1.3f * MathHelper.sin(a * MathHelper.PI);
				p.rootPitch = MathHelper.TAU * spin;
				float tuck = MathHelper.sin(a * MathHelper.PI);
				p.rightArm(-2.9f + 1.6f * tuck, 0, 0.25f);
				p.leftArm(-2.9f + 1.6f * tuck, 0, -0.25f);
				p.rightLeg(-1.3f * tuck, 0, 0.05f);
				p.leftLeg(-1.3f * tuck, 0, -0.05f);
			} else {
				float c = 1 - (s - 0.82f) / 0.18f;
				p.sneak = c > 0.4f;
				p.rightArm(-0.4f * c, 0, 0.9f * c);
				p.leftArm(-0.4f * c, 0, -0.9f * c);
			}
		}
		@Override void tick(Fx fx, int tick) {
			if (tick == 3) {
				fx.burst(ParticleTypes.CLOUD, 6, 0.1, 0.05);
				fx.sound(SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, 0.5f, 1.5f);
			}
			if (tick == 21) {
				fx.burst(ParticleTypes.POOF, 10, 0.1, 0.08);
				fx.sound(SoundEvents.ENTITY_GENERIC_SMALL_FALL, 0.8f, 1f);
			}
		}
	},
	FLOSS("Floss", "move-horizontal", 0, Perspective.THIRD_PERSON_FRONT) {
		@Override void pose(Pose p, float t) {
			float s = MathHelper.sin(t * 9), c = MathHelper.cos(t * 18);
			p.rightArm(0.45f * c, 0, 0.12f + 0.55f * s);
			p.leftArm(-0.45f * c, 0, -0.12f + 0.55f * s);
			p.rootX = -0.12f * s;
			p.rootRoll = 0.1f * s;
			p.rightLeg(0, 0, -0.1f * s);
			p.leftLeg(0, 0, -0.1f * s);
			p.head(0, 0, -0.1f * s);
		}
	},
	DAB("Dab", "sparkles", 2200, Perspective.THIRD_PERSON_FRONT) {
		@Override void pose(Pose p, float t) {
			float snap = Math.min(1, t / 0.12f);
			p.rightArm(-1.95f * snap, -1.15f * snap, -0.2f * snap);
			p.leftArm(-0.3f * snap, 0, -2.05f * snap);
			p.head(0.6f * snap, 0.55f * snap, 0);
			p.rootRoll = -0.12f * snap;
		}
		@Override void tick(Fx fx, int tick) {
			if (tick == 2) {
				fx.burst(ParticleTypes.CRIT, 18, 1.4, 0.35);
				fx.sound(SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, 0.7f, 1.8f);
			}
		}
	},
	RAGE("Rage", "flame", 3000, Perspective.THIRD_PERSON_FRONT) {
		@Override void pose(Pose p, float t) {
			float f = MathHelper.sin(t * 24);
			p.rightArm(-2.4f + 0.9f * f, 0, 0.35f);
			p.leftArm(-2.4f - 0.9f * f, 0, -0.35f);
			p.head(-0.2f, 0.45f * MathHelper.sin(t * 30), 0);
			p.rightLeg(0.35f * f, 0, 0);
			p.leftLeg(-0.35f * f, 0, 0);
			p.rootY = 0.08f * Math.abs(f);
			p.rootX = 0.03f * MathHelper.sin(t * 60);
		}
		@Override void tick(Fx fx, int tick) {
			if (tick == 0) fx.sound(SoundEvents.ENTITY_PIGLIN_ANGRY, 0.7f, 1.2f);
			if (tick % 4 == 0) fx.particle(ParticleTypes.ANGRY_VILLAGER, fx.rand(-0.4f, 0.4f), 2.1, fx.rand(-0.4f, 0.4f), 0, 0, 0);
			if (tick % 12 == 6) fx.sound(SoundEvents.ENTITY_VILLAGER_NO, 0.5f, 1.3f);
		}
	},
	FART("Fart", "wind", 2600, Perspective.THIRD_PERSON_FRONT) {
		@Override void pose(Pose p, float t) {
			if (t < 0.7f) {
				float c = Math.min(1, t / 0.3f);
				p.rootPitch = -0.3f * c;
				p.rightArm(-0.6f * c, 0, 0.1f);
				p.leftArm(-0.6f * c, 0, -0.1f);
				p.head(-0.3f * c, 0, 0);
			} else if (t < 0.85f) {
				float c = (t - 0.7f) / 0.15f;
				p.rootPitch = -0.3f + 0.3f * c;
				p.rootY = 0.15f * MathHelper.sin(c * MathHelper.PI);
			} else {
				p.rightArm(-2.1f, -0.7f + 0.35f * MathHelper.sin(t * 20), 0);
				p.head(-0.25f, 0.4f, 0);
			}
		}
		@Override void tick(Fx fx, int tick) {
			if (tick == 14) {
				fx.sound(SoundEvents.ENTITY_PANDA_SNEEZE, 1f, 0.55f);
			}
			if (tick >= 14 && tick < 30) {
				for (int i = 0; i < 3; i++) fx.particle(ParticleTypes.SNEEZE, fx.rand(-0.15f, 0.15f), 0.75, -0.35, fx.rand(-0.03f, 0.03f), fx.rand(-0.01f, 0.03f), -0.06 - fx.rand(0, 0.05f));
			}
		}
	},
	MONEY_FAN("Money Fan", "hand-metal", 0, Perspective.THIRD_PERSON_FRONT) {
		@Override void pose(Pose p, float t) {
			// Fan held up by the face and fanned with small wrist-like flicks; the other hand on the hip.
			float fan = MathHelper.sin(t * 10);
			p.rightArm(-1.95f, 0.55f + 0.1f * fan, -0.05f + 0.12f * fan);
			p.leftArm(-0.2f, 0, -0.55f);
			p.head(0.05f, -0.3f, 0.05f);
			p.rootYaw = -0.15f;
			p.rootRoll = 0.03f;
			p.rootY = 0.015f * Math.abs(MathHelper.sin(t * 3f));
		}
		@Override public Prop prop() { return Prop.FAN; }
		@Override void tick(Fx fx, int tick) {
			if (tick % 6 == 0) fx.sound(SoundEvents.ITEM_BOOK_PAGE_TURN, 0.3f, 1.7f + fx.rand(0, 0.2f));
			if (tick == 0) fx.sound(SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, 0.4f, 0.9f);
		}
	},
	WHIP("Whip", "power", 0, Perspective.THIRD_PERSON_FRONT) {
		@Override void pose(Pose p, float t) {
			float in = Math.min(1, Math.max(0, (t - 0.35f) / 0.4f));
			float nod = MathHelper.sin(t * 3.2f);
			// leaning back on the car, arms crossed, one foot over the other
			p.rightArm(-0.95f * in, -0.75f * in, 0.1f);
			p.leftArm(-0.85f * in, 0.75f * in, -0.1f);
			p.rightLeg(0.05f, 0.25f * in, -0.18f * in);
			p.leftLeg(-0.05f, 0, 0.04f * in);
			p.head(-0.12f * in + 0.06f * nod, 0.2f * in, 0);
			p.rootPitch = 0.16f * in;
		}
		@Override public Prop prop() { return Prop.CAR; }
		@Override void tick(Fx fx, int tick) {
			if (tick == 0) {
				fx.sound(SoundEvents.BLOCK_PISTON_EXTEND, 0.6f, 0.6f);
				for (int i = 0; i < 24; i++) fx.particle(ParticleTypes.POOF, fx.rand(-2.2f, 2.2f), fx.rand(0.1f, 1.2f), -1.15 + fx.rand(-0.8f, 0.8f), 0, 0.02, 0);
			}
			if (tick == 12 || tick == 16) fx.sound(SoundEvents.BLOCK_NOTE_BLOCK_BIT.value(), 0.7f, 0.9f);
		}
	},
	MONEY_GUN("Money Gun", "target", 0, Perspective.THIRD_PERSON_FRONT) {
		@Override void pose(Pose p, float t) {
			float kick = (float) Math.pow(1 - ((t * 6) % 1), 3); // recoil on every shot
			p.rightArm(-1.5f - 0.18f * kick, -0.1f, 0);
			p.leftArm(-0.25f, 0.15f, -0.25f);
			p.head(0.05f, -0.1f, 0);
			p.rootPitch = 0.03f * kick;
			p.rootYaw = 0.25f * MathHelper.sin(t * 1.6f);
		}
		@Override public Prop prop() { return Prop.GUN; }
		@Override void tick(Fx fx, int tick) {
			if (tick % 3 == 0 && tick > 2) {
				fx.shoot(0.35, 1.45, 0.9);
				fx.sound(SoundEvents.ITEM_BOOK_PAGE_TURN, 0.35f, 1.8f + fx.rand(0, 0.2f));
			}
		}
	},
	THRONE("Throne", "party-popper", 0, Perspective.THIRD_PERSON_FRONT) {
		@Override void pose(Pose p, float t) {
			float in = Math.min(1, Math.max(0, (t - 0.3f) / 0.35f));
			p.rootY = -0.13f * in;
			p.rightLeg(-1.45f * in, 0.1f * in, 0.05f);
			p.leftLeg(-1.45f * in, -0.1f * in, -0.05f);
			p.rightArm(-0.55f * in, 0, 0.18f * in);
			p.leftArm(-0.55f * in, 0, -0.18f * in);
			p.head(0.05f * in, 0.35f * MathHelper.sin(t * 0.9f) * in, 0);
		}
		@Override public Prop prop() { return Prop.THRONE; }
		@Override void tick(Fx fx, int tick) {
			if (tick == 0) {
				fx.sound(SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 0.8f);
				fx.burst(ParticleTypes.END_ROD, 14, 0.6, 0.06);
			}
			if (tick == 8) fx.sound(SoundEvents.ENTITY_PLAYER_LEVELUP, 0.35f, 1.4f);
			if (tick % 25 == 10) fx.bill(fx.rand(-0.5f, 0.5f), 2.4, fx.rand(-0.3f, 0.4f));
		}
	},
	HELICOPTER("Helicopter", "fan", 3200, Perspective.THIRD_PERSON_FRONT) {
		@Override void pose(Pose p, float t) {
			float up = Math.min(1, t / 0.25f) * Math.min(1, (3.2f - t) / 0.4f);
			p.rightArm(0, 0, 1.57f * up);
			p.leftArm(0, 0, -1.57f * up);
			p.head(-0.2f * up, 0, 0);
			float spin = t < 2.6f ? t * t * 3.2f : 2.6f * 2.6f * 3.2f + (t - 2.6f) * 16.6f * (1 - (t - 2.6f) / 1.2f);
			p.rootYaw = spin * MathHelper.TAU / 6f;
			p.rootY = 0.35f * up * Math.min(1, t / 1.2f);
		}
		@Override void tick(Fx fx, int tick) {
			if (tick % 2 == 0) fx.particle(ParticleTypes.CLOUD, fx.rand(-0.5f, 0.5f), 0.05, fx.rand(-0.5f, 0.5f), fx.rand(-0.1f, 0.1f), 0.02, fx.rand(-0.1f, 0.1f));
			if (tick % 8 == 0 && tick < 56) fx.sound(SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, 0.35f, 0.6f + tick / 80f);
		}
	};

	public final String label, icon;
	/** Length in ms; 0 loops until the player moves or picks another. */
	public final int duration;
	/** Camera used when the emote starts from first person. */
	public final Perspective view;

	Emote(String label, String icon, int duration, Perspective view) { this.label = label; this.icon = icon; this.duration = duration; this.view = view; }

	abstract void pose(Pose p, float seconds);

	/** Something the emote shows besides the player: held in the hand or standing in the world. */
	public enum Prop { NONE, FAN, STACK, CAR, GUN, THRONE }
	public Prop prop() { return Prop.NONE; }

	/** Called once per client tick while playing; tick counts from 0. */
	void tick(Fx fx, int tick) {}

	/** Target angles for this frame. NaN leaves that angle to vanilla. */
	public static final class Pose {
		public final float[] head = new float[3], body = new float[3], rightArm = new float[3], leftArm = new float[3], rightLeg = new float[3], leftLeg = new float[3];
		public float rootX, rootY, rootPitch, rootYaw, rootRoll;
		public boolean sneak;
		void clear() {
			for (float[] a : new float[][] { head, body, rightArm, leftArm, rightLeg, leftLeg }) java.util.Arrays.fill(a, Float.NaN);
			rootX = rootY = rootPitch = rootYaw = rootRoll = 0;
			sneak = false;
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
