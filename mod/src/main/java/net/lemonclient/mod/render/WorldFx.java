package net.lemonclient.mod.render;

import net.lemonclient.mod.LemonClient;
import net.lemonclient.mod.module.Visuals;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Util;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * Glow effects drawn in the world with additive blending: a trail behind you, a mark where you land,
 * and particles drifting in the air around you. Everything is client side and only you see it.
 */
public final class WorldFx {
	private WorldFx() {}

	private static final Random RNG = new Random();

	// ---------- trail ----------
	private record P(double x, double y, double z, long t) {}
	private static final ArrayDeque<P> trail = new ArrayDeque<>();

	// ---------- landing ----------
	private record Land(double x, double y, double z, long t, float size, int style, int seed) {}
	private static final List<Land> lands = new ArrayList<>();
	private static boolean wasOnGround = true;
	private static double peakY;

	// ---------- sparks (sparkle trail, shockwave landing) ----------
	private static final class Spark { double x, y, z, vx, vy, vz; long t; float life, size, gravity = 9; int color; }
	private static final List<Spark> sparks = new ArrayList<>();

	// ---------- ambient ----------
	private static final class Mote { double x, y, z, vx, vy, vz; float phase, size; long born; float life; }
	private static final List<Mote> motes = new ArrayList<>();

	private static long lastFrame;

	public static void init() {
		net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents.AFTER_ENTITIES.register(ctx -> {
			try { render(ctx.matrices(), ctx.consumers()); }
			catch (Throwable t) { LemonClient.LOG.error("World effects failed", t); }
		});
	}

	/** Each client tick: landings are found here, where on-ground is exact. */
	public static void tick(MinecraftClient mc) {
		PlayerEntity p = mc.player;
		if (p == null || mc.world == null) { trail.clear(); lands.clear(); sparks.clear(); motes.clear(); wasOnGround = true; return; }
		boolean ground = p.isOnGround();
		if (!ground) peakY = wasOnGround ? p.getY() : Math.max(peakY, p.getY());
		if (ground && !wasOnGround && Visuals.on(Visuals.LANDING) && !p.isTouchingWater() && !p.isClimbing()) {
			double fall = peakY - p.getY();
			if (fall >= Visuals.LANDING.value(Visuals.Landing.MIN_FALL)) {
				float size = Visuals.LANDING.value(Visuals.Landing.SIZE) / 100f * (float) MathHelper.clamp(0.75 + fall * 0.12, 0.75, 1.8);
				int style = Math.round(Visuals.LANDING.value(Visuals.Landing.STYLE));
				long now = Util.getMeasuringTimeMs();
				lands.add(new Land(p.getX(), p.getY() + 0.03, p.getZ(), now, size, style, RNG.nextInt(1 << 16)));
				if (style == 3) burst(p.getX(), p.getY() + 0.1, p.getZ(), size, now);
			}
		}
		wasOnGround = ground;
	}

	private static void burst(double x, double y, double z, float size, long now) {
		int n = 26;
		for (int i = 0; i < n; i++) {
			Spark s = new Spark();
			double a = i * Math.PI * 2 / n + RNG.nextDouble() * 0.2;
			double v = (3.2 + RNG.nextDouble() * 2.2) * size;
			s.x = x; s.y = y; s.z = z;
			s.vx = Math.cos(a) * v; s.vz = Math.sin(a) * v; s.vy = 2.2 + RNG.nextDouble() * 2.6;
			s.t = now; s.life = 0.55f + RNG.nextFloat() * 0.35f; s.size = 0.07f + RNG.nextFloat() * 0.05f;
			s.color = Visuals.LANDING.colorAt(i / (float) n);
			sparks.add(s);
		}
	}

	private static void render(MatrixStack matrices, VertexConsumerProvider consumers) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player == null || consumers == null) return;
		boolean trailOn = Visuals.on(Visuals.TRAIL), ambientOn = Visuals.on(Visuals.AMBIENT), ringOn = Visuals.on(Visuals.RING);
		if (!trailOn) trail.clear();
		if (!ringOn) ringY = Double.NaN;
		if (!trailOn && lands.isEmpty() && sparks.isEmpty() && !ambientOn && !ringOn) return;

		long now = Util.getMeasuringTimeMs();
		float dt = lastFrame == 0 ? 0 : Math.min(0.1f, (now - lastFrame) / 1000f);
		lastFrame = now;
		Camera cam = mc.gameRenderer.getCamera();
		Vec3d c = cam.getCameraPos();
		Vector3f right = new Vector3f(1, 0, 0).rotate(cam.getRotation()), up = new Vector3f(0, 1, 0).rotate(cam.getRotation());

		matrices.push();
		Matrix4f m = matrices.peek().getPositionMatrix();
		Fx fx = new Fx(m, c, right, up);

		if (ringOn) drawRing(mc, fx, now, dt);
		if (trailOn) drawTrail(mc, fx, now);
		drawLands(fx, now);
		drawSparks(fx, now, dt);
		if (ambientOn) drawAmbient(mc, fx, now, dt);
		else motes.clear();
		// Two passes: a coloured core with normal blending so it reads on bright ground in daylight,
		// then the same shapes plus soft halos added as light, which is what glows at night.
		if (!fx.quads.isEmpty()) {
			VertexConsumer core = consumers.getBuffer(RenderLayers.debugQuads());
			fx.flush(core, true);
			if (consumers instanceof VertexConsumerProvider.Immediate imm) imm.draw(RenderLayers.debugQuads());
			VertexConsumer add = consumers.getBuffer(RenderLayers.lightning());
			fx.flush(add, false);
			if (consumers instanceof VertexConsumerProvider.Immediate imm) imm.draw(RenderLayers.lightning());
		}
		matrices.pop();
	}

	// ======================================================================
	// follow ring
	// ======================================================================

	private static double ringY = Double.NaN;

	/** A ring on the ground centred on you. It sits on the block under you, so it stays flat while you jump. */
	private static void drawRing(MinecraftClient mc, Fx fx, long now, float dt) {
		PlayerEntity p = mc.player;
		if (p.isSpectator() || p.isInvisible()) return;
		float td = mc.getRenderTickCounter().getTickProgress(true);
		Vec3d lp = p.getLerpedPos(td);
		double x = lp.x, y = lp.y, z = lp.z;
		double ground = y;
		if (!p.isOnGround()) {
			ground = Double.NaN;
			net.minecraft.util.math.BlockPos.Mutable bp = new net.minecraft.util.math.BlockPos.Mutable();
			int bx = MathHelper.floor(x), bz = MathHelper.floor(z), top = MathHelper.floor(y - 0.001);
			for (int i = 0; i < 12; i++) {
				bp.set(bx, top - i, bz);
				var shape = mc.world.getBlockState(bp).getCollisionShape(mc.world, bp);
				if (!shape.isEmpty()) { ground = bp.getY() + shape.getMax(net.minecraft.util.math.Direction.Axis.Y); break; }
			}
			if (Double.isNaN(ground)) return;
			ground = Math.min(ground, y);
		}
		// steps and slabs ease instead of snapping
		if (Double.isNaN(ringY) || Math.abs(ringY - ground) > 3) ringY = ground;
		else ringY += (ground - ringY) * (1 - Math.exp(-dt * 18));
		float high = (float) (y - ringY);
		float a = Visuals.RING.value(Visuals.FollowRing.OPACITY) / 100f * (1 - smooth(4, 12, high));
		if (a <= 0.01f) return;
		float r = Visuals.RING.value(Visuals.FollowRing.RADIUS) / 10f;
		int style = Math.round(Visuals.RING.value(Visuals.FollowRing.STYLE));
		double gy = ringY + 0.02;
		float spin = (now % 12000) / 12000f * (float) (Math.PI * 2);
		int segs = Math.max(48, Math.round(r * 24));
		float th = 0.06f + r * 0.012f;
		for (int i = 0; i < segs; i++) {
			if (style == 1 && (i / Math.max(1, segs / 32)) % 2 == 1) continue; // dashes
			double a0 = spin + i * Math.PI * 2 / segs, a1 = spin + (i + 1) * Math.PI * 2 / segs;
			float t = i / (float) segs;
			int col = Fx.alpha(Visuals.RING.colorAt(t < 0.5f ? t * 2 : 2 - t * 2), a);
			fx.ringSeg(x, gy, z, r, th, a0, a1, col);
		}
		if (style == 2) { // a wave that runs out to the ring every 1.2 seconds
			float k = (now % 1200) / 1200f;
			float rr = r * (0.15f + 0.85f * (1 - (1 - k) * (1 - k)));
			int col = Fx.alpha(Visuals.RING.colorAt(0.5f), a * (1 - k) * 0.8f);
			for (int i = 0; i < segs; i++) fx.ringSeg(x, gy, z, rr, th * 0.8f, i * Math.PI * 2 / segs, (i + 1) * Math.PI * 2 / segs, col);
		}
		fx.flatDisc(x, gy, z, r, 48, 0, Fx.alpha(Visuals.RING.colorAt(0), a * 0.08f));
	}

	// ======================================================================
	// trail
	// ======================================================================

	private static void drawTrail(MinecraftClient mc, Fx fx, long now) {
		PlayerEntity p = mc.player;
		float td = mc.getRenderTickCounter().getTickProgress(true);
		Vec3d pos = p.getLerpedPos(td);
		int style = Math.round(Visuals.TRAIL.value(Visuals.Trail.STYLE));
		float length = Visuals.TRAIL.value(Visuals.Trail.LENGTH) / 10f; // seconds
		float width = Visuals.TRAIL.value(Visuals.Trail.WIDTH) / 100f;
		long life = Math.round(length * 1000);

		// where the trail is anchored on the body for this style
		double ax = pos.x, ay = pos.y, az = pos.z;
		float t = now / 1000f;
		switch (style) {
			case 0 -> { // wisp: curls around above your head
				double a = t * 3.1;
				ax += Math.cos(a) * 0.42; az += Math.sin(a) * 0.42; ay += p.getHeight() + 0.25 + Math.sin(t * 2.3) * 0.18;
			}
			case 1 -> ay += p.getHeight() * 0.55; // streak at the waist
			case 2, 3 -> ay += 0.15;
			default -> ay += p.getHeight() * 0.5;
		}
		P last = trail.peekLast();
		if (last == null || now - last.t >= 12 || sq(last.x - ax, last.y - ay, last.z - az) > 0.0025) trail.addLast(new P(ax, ay, az, now));
		while (!trail.isEmpty() && now - trail.peekFirst().t > life) trail.pollFirst();
		if (trail.size() > 400) trail.pollFirst();

		if (style == 3) { // sparkles: drop a few glinting stars as you move
			if (last != null && sq(last.x - ax, last.y - ay, last.z - az) > 0.0004 && RNG.nextFloat() < 0.55f) {
				Spark s = new Spark();
				s.x = ax + (RNG.nextDouble() - 0.5) * 0.5; s.y = ay + RNG.nextDouble() * p.getHeight(); s.z = az + (RNG.nextDouble() - 0.5) * 0.5;
				s.vx = (RNG.nextDouble() - 0.5) * 0.3; s.vy = 0.25 + RNG.nextDouble() * 0.4; s.vz = (RNG.nextDouble() - 0.5) * 0.3;
				s.t = now; s.life = length * (0.6f + RNG.nextFloat() * 0.4f); s.size = width * (0.6f + RNG.nextFloat() * 0.6f) * 0.35f;
				s.color = Visuals.TRAIL.colorAt(RNG.nextFloat());
				s.gravity = -0.15f; // drifts up
				sparks.add(s);
			}
			return;
		}

		P[] pts = trail.toArray(new P[0]);
		int n = pts.length;
		if (n < 2) return;
		boolean first = mc.options.getPerspective().isFirstPerson();
		for (int strand = 0; strand < (style == 2 ? 2 : 1); strand++) {
			Vector3f prevL = null, prevR = null;
			int prevCol = 0;
			for (int i = 0; i < n; i++) {
				P q = pts[i];
				float age = (now - q.t) / (float) life;      // 0 new, 1 old
				float along = i / (float) (n - 1);           // 0 tail, 1 head
				double x = q.x, y = q.y, z = q.z;
				if (style == 2) { // helix: two strands winding around your path
					double a = q.t / 1000.0 * 9 + strand * Math.PI;
					double r = 0.38 * width / 0.25;
					x += Math.cos(a) * r; z += Math.sin(a) * r; y += Math.sin(a * 0.5) * 0.15 + p.getHeight() * 0.4 * along;
				}
				float fade = (1 - age) * (1 - age);
				float w = width * (style == 1 ? 0.25f + 0.75f * along : 0.35f + 0.65f * (1 - age)) * (style == 2 ? 0.35f : 1);
				// in first person the head of the trail sits on the camera: fade it out there
				if (first) fade *= smooth(0.7f, 1.8f, (float) Math.sqrt(sq(x - fx.c.x, y - fx.c.y, z - fx.c.z)));
				Vector3f pos3 = fx.rel(x, y, z);
				// widen across the screen: perpendicular to the path and the view direction
				P nb = pts[Math.min(n - 1, i + 1)], pb = pts[Math.max(0, i - 1)];
				Vector3f dir = new Vector3f((float) (nb.x - pb.x), (float) (nb.y - pb.y), (float) (nb.z - pb.z));
				Vector3f toCam = new Vector3f(pos3).negate();
				Vector3f side = dir.cross(toCam, new Vector3f());
				if (side.lengthSquared() < 1e-8f) side.set(fx.up); else side.normalize();
				side.mul(w * 0.5f);
				Vector3f L = new Vector3f(pos3).add(side), R = new Vector3f(pos3).sub(side);
				int col = Fx.alpha(Visuals.TRAIL.colorAt(along * 0.6f + (q.t % 4000) / 4000f * 0.4f), fade * 0.85f);
				if (prevL != null) {
					// core band plus a wider faint glow band
					fx.quad(prevL, L, R, prevR, prevCol, col);
					Vector3f gL = new Vector3f(pos3).add(new Vector3f(side).mul(2.6f)), gR = new Vector3f(pos3).sub(new Vector3f(side).mul(2.6f));
					Vector3f pgL = new Vector3f(prevL).add(prevR).mul(0.5f), pc = new Vector3f(pgL);
					Vector3f pside = new Vector3f(prevL).sub(pc);
					fx.solid = false;
					fx.quad(new Vector3f(pc).add(new Vector3f(pside).mul(2.6f)), gL, gR, new Vector3f(pc).sub(new Vector3f(pside).mul(2.6f)), Fx.alpha(prevCol, 0.22f), Fx.alpha(col, 0.22f));
					fx.solid = true;
				}
				prevL = L; prevR = R; prevCol = col;
			}
		}
		// a bright head on the wisp, like a comet
		if (style == 0 || style == 1) {
			P h = pts[n - 1];
			int col = Visuals.TRAIL.colorAt(0.9f);
			float hf = first ? smooth(0.7f, 1.8f, (float) Math.sqrt(sq(h.x - fx.c.x, h.y - fx.c.y, h.z - fx.c.z))) : 1;
			fx.glow(h.x, h.y, h.z, width * 0.9f, Fx.alpha(col, 0.5f * hf));
			fx.glow(h.x, h.y, h.z, width * 0.3f, Fx.alpha(0xFFFFFFFF, 0.8f * hf));
		}
	}

	// ======================================================================
	// landing marks
	// ======================================================================

	private static void drawLands(Fx fx, long now) {
		Iterator<Land> it = lands.iterator();
		while (it.hasNext()) {
			Land l = it.next();
			float dur = 900;
			float k = (now - l.t) / dur;
			if (k >= 1) { it.remove(); continue; }
			float e = 1 - (1 - k) * (1 - k) * (1 - k); // ease out
			float a = (1 - k) * (1 - k);
			switch (l.style) {
				case 0 -> { // squares: three outlines that grow out one after another
					for (int i = 0; i < 3; i++) {
						float kk = MathHelper.clamp(k * 1.25f - i * 0.12f, 0, 1);
						if (kk <= 0) continue;
						float ee = 1 - (1 - kk) * (1 - kk) * (1 - kk);
						float r = (0.35f + ee * 1.7f) * l.size;
						int col = Fx.alpha(Visuals.LANDING.colorAt(i / 3f), (1 - kk) * (1 - kk) * 0.95f);
						float rot = (float) (Math.PI / 4 * i * 0.5 + ee * 0.25);
						fx.flatRing(l.x, l.y, l.z, r, 0.07f * l.size + 0.05f * (1 - kk), 4, rot, col);
					}
					fx.flatDisc(l.x, l.y, l.z, (0.5f + e) * l.size, 4, 0, Fx.alpha(Visuals.LANDING.colorAt(0), a * 0.25f));
				}
				case 1 -> { // ring: one smooth ring and a soft flash in the middle
					float r = (0.3f + e * 2.2f) * l.size;
					fx.flatRing(l.x, l.y, l.z, r, (0.12f + 0.1f * (1 - k)) * l.size, 48, 0, Fx.alpha(Visuals.LANDING.colorAt(0.3f), a));
					fx.flatRing(l.x, l.y, l.z, r * 0.72f, 0.04f * l.size, 48, 0, Fx.alpha(Visuals.LANDING.colorAt(0.7f), a * 0.6f));
					fx.flatDisc(l.x, l.y, l.z, (0.4f + e * 0.6f) * l.size, 24, 0, Fx.alpha(0xFFFFFFFF, a * a * 0.35f));
				}
				case 2 -> { // cracks: jagged lines that split out across the ground
					Random r = new Random(l.seed);
					int arms = 7;
					for (int i = 0; i < arms; i++) {
						double ang = i * Math.PI * 2 / arms + r.nextDouble() * 0.5;
						float len = (1.1f + r.nextFloat() * 1.0f) * l.size * Math.min(1, e * 1.6f);
						double px = 0, pz = 0;
						int segs = 6;
						for (int s = 0; s < segs; s++) {
							double seg = len / segs;
							double jag = ang + (r.nextDouble() - 0.5) * 1.1;
							double nx = px + Math.cos(jag) * seg, nz = pz + Math.sin(jag) * seg;
							float thick = 0.07f * l.size * (1 - s / (float) segs) + 0.015f;
							int col = Fx.alpha(Visuals.LANDING.colorAt(s / (float) segs), a * (1 - s * 0.1f));
							fx.flatLine(l.x + px, l.y, l.z + pz, l.x + nx, l.y, l.z + nz, thick, col);
							if (s == 2 && r.nextBoolean()) { // a branch
								double bj = jag + (r.nextBoolean() ? 0.7 : -0.7);
								fx.flatLine(l.x + nx, l.y, l.z + nz, l.x + nx + Math.cos(bj) * seg * 1.4, l.y, l.z + nz + Math.sin(bj) * seg * 1.4, thick * 0.6f, Fx.alpha(col, 0.7f));
							}
							px = nx; pz = nz;
						}
					}
					fx.flatDisc(l.x, l.y, l.z, 0.45f * l.size, 16, 0, Fx.alpha(Visuals.LANDING.colorAt(0), a * 0.5f));
				}
				default -> { // shockwave: a fast ring, sparks fly out (spawned in tick)
					float r = (0.2f + e * 2.8f) * l.size;
					fx.flatRing(l.x, l.y, l.z, r, 0.22f * l.size * (1 - k), 40, 0, Fx.alpha(Visuals.LANDING.colorAt(0.2f), a * 0.9f));
				}
			}
		}
	}

	private static void drawSparks(Fx fx, long now, float dt) {
		Iterator<Spark> it = sparks.iterator();
		while (it.hasNext()) {
			Spark s = it.next();
			float k = (now - s.t) / 1000f / s.life;
			if (k >= 1) { it.remove(); continue; }
			s.x += s.vx * dt; s.y += s.vy * dt; s.z += s.vz * dt;
			s.vx *= Math.pow(0.12, dt); s.vz *= Math.pow(0.12, dt);
			s.vy -= s.gravity * dt;
			float tw = 0.75f + 0.25f * (float) Math.sin((now - s.t) / 40.0 + s.size * 100);
			fx.star(s.x, s.y, s.z, s.size * (1 - k * 0.5f), Fx.alpha(s.color, (1 - k) * tw));
		}
		if (sparks.size() > 600) sparks.subList(0, sparks.size() - 600).clear();
	}

	// ======================================================================
	// ambient particles
	// ======================================================================

	private static void drawAmbient(MinecraftClient mc, Fx fx, long now, float dt) {
		int style = Math.round(Visuals.AMBIENT.value(Visuals.Ambient.STYLE));
		int want = Math.round(Visuals.AMBIENT.value(Visuals.Ambient.DENSITY) * 1.6f);
		Vec3d c = fx.c;
		double R = 18;
		while (motes.size() < want) {
			Mote m = new Mote();
			m.x = c.x + (RNG.nextDouble() * 2 - 1) * R; m.z = c.z + (RNG.nextDouble() * 2 - 1) * R;
			m.y = c.y + (RNG.nextDouble() * 2 - 1) * 8;
			m.phase = RNG.nextFloat() * 100; m.size = 0.05f + RNG.nextFloat() * 0.06f;
			m.born = now; m.life = 6 + RNG.nextFloat() * 8;
			switch (style) {
				case 1 -> { m.vy = -(0.5 + RNG.nextDouble() * 0.5); m.vx = 0.15; m.size *= 1.4f; } // snow
				case 2 -> { m.vy = 0.05; m.size *= 1.2f; }                                        // fireflies
				case 3 -> { m.vy = 0.4 + RNG.nextDouble() * 0.6; m.size *= 0.9f; }                // embers
				default -> m.vy = -0.04;                                                           // stars
			}
			motes.add(m);
		}
		if (motes.size() > want) motes.subList(want, motes.size()).clear();
		for (Mote m : motes) {
			float age = (now - m.born) / 1000f;
			float t = now / 1000f + m.phase;
			if (style == 2) { m.vx = Math.sin(t * 0.7) * 0.35; m.vz = Math.cos(t * 0.6) * 0.35; m.vy = Math.sin(t * 0.9) * 0.2; }
			if (style == 3) { m.vx = Math.sin(t * 1.3) * 0.25; }
			if (style == 1) { m.vx = 0.15 + Math.sin(t * 0.8) * 0.2; m.vz = Math.cos(t * 0.5) * 0.15; }
			m.x += m.vx * dt; m.y += m.vy * dt; m.z += m.vz * dt;
			// recycle what drifts out of range or runs out of life
			if (age > m.life || Math.abs(m.x - c.x) > R || Math.abs(m.z - c.z) > R || Math.abs(m.y - c.y) > 9) {
				m.x = c.x + (RNG.nextDouble() * 2 - 1) * R; m.z = c.z + (RNG.nextDouble() * 2 - 1) * R;
				m.y = style == 1 ? c.y + 6 + RNG.nextDouble() * 3 : style == 3 ? c.y - 4 - RNG.nextDouble() * 3 : c.y + (RNG.nextDouble() * 2 - 1) * 8;
				m.born = now; age = 0;
			}
			float in = Math.min(1, age / 1.2f), out = Math.min(1, (m.life - age) / 1.5f);
			float tw = switch (style) {
				case 0 -> 0.35f + 0.65f * (float) Math.pow(0.5 + 0.5 * Math.sin(t * 3.1), 3);
				case 2 -> 0.2f + 0.8f * (float) Math.pow(0.5 + 0.5 * Math.sin(t * 1.7), 2);
				default -> 0.85f;
			};
			int base = switch (style) {
				case 1 -> 0xFFEAF2FF;
				case 2 -> 0xFFC8FF5A;
				case 3 -> Fx.mix(0xFFFF7A2E, 0xFFFFD24A, (float) (0.5 + 0.5 * Math.sin(m.phase)));
				default -> Fx.mix(0xFFFFFFFF, 0xFFB9A8FF, (float) (0.5 + 0.5 * Math.sin(m.phase * 3)));
			};
			float a = in * out * tw;
			if (style == 0) fx.star(m.x, m.y, m.z, m.size * 1.5f, Fx.alpha(base, a));
			else {
				fx.glow(m.x, m.y, m.z, m.size * 3, Fx.alpha(base, a * 0.25f));
				fx.glow(m.x, m.y, m.z, m.size, Fx.alpha(base, a));
			}
		}
		// now and then a shooting star on the star style, like the sky in the video
		if (style == 0 && RNG.nextFloat() < dt * 0.25f) {
			Spark s = new Spark();
			double a = RNG.nextDouble() * Math.PI * 2;
			s.x = c.x + Math.cos(a) * 14; s.z = c.z + Math.sin(a) * 14; s.y = c.y + 6 + RNG.nextDouble() * 4;
			s.vx = -Math.sin(a) * 14; s.vz = Math.cos(a) * 14; s.vy = -6;
			s.t = now; s.life = 0.45f; s.size = 0.06f; s.color = 0xFFFFFFFF; s.gravity = 0;
			sparks.add(s);
		}
	}

	private static double sq(double x, double y, double z) { return x * x + y * y + z * z; }
	private static float smooth(float a, float b, float x) { float t = MathHelper.clamp((x - a) / (b - a), 0, 1); return t * t * (3 - 2 * t); }

	// ======================================================================
	// drawing: additive quads relative to the camera, both faces so nothing culls
	// ======================================================================

	private static final class Fx {
		final Matrix4f m; final Vec3d c; final Vector3f right, up;
		/** Quads as 4 corners of x, y, z, then 4 colours, then 1 if the quad also gets a solid core. */
		final List<float[]> quads = new ArrayList<>();
		boolean solid = true;
		Fx(Matrix4f m, Vec3d c, Vector3f right, Vector3f up) { this.m = m; this.c = c; this.right = right; this.up = up; }

		void flush(VertexConsumer vc, boolean core) {
			for (float[] q : quads) {
				if (core && q[16] == 0) continue;
				for (int k : new int[] { 0, 1, 2, 3, 3, 2, 1, 0 }) {
					int col = Float.floatToRawIntBits(q[12 + k]);
					int a = (col >>> 24) & 0xFF;
					if (core) {
						vc.vertex(m, q[k * 3], q[k * 3 + 1], q[k * 3 + 2]).color((col >> 16) & 0xFF, (col >> 8) & 0xFF, col & 0xFF, Math.round(a * 0.75f));
					} else vc.vertex(m, q[k * 3], q[k * 3 + 1], q[k * 3 + 2]).color((col >> 16) & 0xFF, (col >> 8) & 0xFF, col & 0xFF, a);
				}
			}
		}

		Vector3f rel(double x, double y, double z) { return new Vector3f((float) (x - c.x), (float) (y - c.y), (float) (z - c.z)); }

		static int alpha(int col, float a) { return (Math.round(MathHelper.clamp(a, 0, 1) * ((col >>> 24) & 0xFF)) << 24) | (col & 0xFFFFFF); }
		static int mix(int a, int b, float t) { return net.lemonclient.mod.ui.Ui.mix(a, b, t); }


		/** Corners in order; a and d take colAD, b and c take colBC. Both faces, so nothing culls. */
		void quad(Vector3f a, Vector3f b, Vector3f c2, Vector3f d, int colAD, int colBC) {
			if (((colAD | colBC) >>> 24) == 0) return;
			float ad = Float.intBitsToFloat(colAD), bc = Float.intBitsToFloat(colBC);
			quads.add(new float[] { a.x, a.y, a.z, b.x, b.y, b.z, c2.x, c2.y, c2.z, d.x, d.y, d.z, ad, bc, bc, ad, solid ? 1 : 0 });
		}

		void quad4(Vector3f a, Vector3f b, Vector3f c2, Vector3f d, int col) { quad(a, b, c2, d, col, col); }

		/** A camera-facing soft square. */
		void glow(double x, double y, double z, float s, int col) {
			if ((col >>> 24) == 0) return;
			Vector3f p = rel(x, y, z), r = new Vector3f(right).mul(s), u = new Vector3f(up).mul(s);
			boolean was = solid; solid = false;
			quad4(new Vector3f(p).sub(r).sub(u), new Vector3f(p).add(r).sub(u), new Vector3f(p).add(r).add(u), new Vector3f(p).sub(r).add(u), col);
			solid = was;
		}

		/** A four-point star: two thin crossed diamonds and a small core. */
		void star(double x, double y, double z, float s, int col) {
			if ((col >>> 24) == 0) return;
			Vector3f p = rel(x, y, z);
			Vector3f r = new Vector3f(right).mul(s), u = new Vector3f(up).mul(s);
			Vector3f rt = new Vector3f(right).mul(s * 0.22f), ut = new Vector3f(up).mul(s * 0.22f);
			quad4(new Vector3f(p).sub(r), new Vector3f(p).sub(ut), new Vector3f(p).add(r), new Vector3f(p).add(ut), col);
			quad4(new Vector3f(p).sub(u), new Vector3f(p).add(rt), new Vector3f(p).add(u), new Vector3f(p).sub(rt), col);
			glow(x, y, z, s * 0.35f, alpha(0xFFFFFFFF, ((col >>> 24) / 255f) * 0.6f));
		}

		/** A flat ring on the ground with `sides` corners (4 for a square). */
		void flatRing(double x, double y, double z, float r, float th, int sides, float rot, int col) {
			if ((col >>> 24) == 0) return;
			Vector3f o = rel(x, y, z);
			for (int i = 0; i < sides; i++) {
				double a0 = rot + i * Math.PI * 2 / sides + (sides == 4 ? Math.PI / 4 : 0), a1 = rot + (i + 1) * Math.PI * 2 / sides + (sides == 4 ? Math.PI / 4 : 0);
				float ro = r + th * 0.5f, ri = Math.max(0, r - th * 0.5f);
				// sharp core
				quad4(pt(o, a0, ro), pt(o, a1, ro), pt(o, a1, ri), pt(o, a0, ri), col);
				// soft glow on both sides
				int g = alpha(col, ((col >>> 24) / 255f) * 0.3f);
				solid = false;
				quad4(pt(o, a0, ro + th * 1.5f), pt(o, a1, ro + th * 1.5f), pt(o, a1, ro), pt(o, a0, ro), g);
				quad4(pt(o, a0, ri), pt(o, a1, ri), pt(o, a1, Math.max(0, ri - th * 1.5f)), pt(o, a0, Math.max(0, ri - th * 1.5f)), g);
				solid = true;
			}
		}

		/** One piece of a flat ring between two angles, with the same soft glow as flatRing. */
		void ringSeg(double x, double y, double z, float r, float th, double a0, double a1, int col) {
			if ((col >>> 24) == 0) return;
			Vector3f o = rel(x, y, z);
			float ro = r + th * 0.5f, ri = Math.max(0, r - th * 0.5f);
			quad4(pt(o, a0, ro), pt(o, a1, ro), pt(o, a1, ri), pt(o, a0, ri), col);
			int g = alpha(col, ((col >>> 24) / 255f) * 0.3f);
			solid = false;
			quad4(pt(o, a0, ro + th * 1.5f), pt(o, a1, ro + th * 1.5f), pt(o, a1, ro), pt(o, a0, ro), g);
			quad4(pt(o, a0, ri), pt(o, a1, ri), pt(o, a1, Math.max(0, ri - th * 1.5f)), pt(o, a0, Math.max(0, ri - th * 1.5f)), g);
			solid = true;
		}

		void flatDisc(double x, double y, double z, float r, int sides, float rot, int col) {
			if ((col >>> 24) == 0) return;
			Vector3f o = rel(x, y, z);
			boolean was = solid; solid = false;
			for (int i = 0; i < sides; i++) {
				double a0 = rot + i * Math.PI * 2 / sides + (sides == 4 ? Math.PI / 4 : 0), a1 = rot + (i + 1) * Math.PI * 2 / sides + (sides == 4 ? Math.PI / 4 : 0);
				quad(new Vector3f(o), pt(o, a0, r), pt(o, a1, r), new Vector3f(o), col, alpha(col, 0));
			}
			solid = was;
		}

		void flatLine(double x0, double y0, double z0, double x1, double y1, double z1, float th, int col) {
			Vector3f a = rel(x0, y0, z0), b = rel(x1, y1, z1);
			Vector3f d = new Vector3f(b).sub(a);
			Vector3f s = new Vector3f(-d.z, 0, d.x);
			if (s.lengthSquared() < 1e-8f) return;
			s.normalize().mul(th * 0.5f);
			quad4(new Vector3f(a).add(s), new Vector3f(b).add(s), new Vector3f(b).sub(s), new Vector3f(a).sub(s), col);
			Vector3f g = new Vector3f(s).mul(3);
			int gc = alpha(col, ((col >>> 24) / 255f) * 0.25f);
			solid = false;
			quad4(new Vector3f(a).add(g), new Vector3f(b).add(g), new Vector3f(b).sub(g), new Vector3f(a).sub(g), gc);
			solid = true;
		}

		private static Vector3f pt(Vector3f o, double a, float r) { return new Vector3f(o.x + (float) Math.cos(a) * r, o.y, o.z + (float) Math.sin(a) * r); }
	}
}
