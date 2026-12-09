package net.lemonclient.mod.render;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.lemonclient.mod.LemonClient;
import net.lemonclient.mod.module.Tweaks;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Hitboxes, TNT countdowns and the recoloured enchantment glint. */
public final class Extras {
	private Extras() {}

	public static void init() {
		net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents.AFTER_ENTITIES.register(ctx -> {
			try { render(ctx.matrices(), ctx.consumers()); }
			catch (Throwable t) { LemonClient.LOG.error("Extras failed", t); }
		});
	}

	private static void render(PoseStack matrices, MultiBufferSource consumers) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null || consumers == null) return;
		boolean hit = Tweaks.on(Tweaks.HITBOX) && (Tweaks.HITBOX.on(Tweaks.Hitbox.ALWAYS) || mc.debugEntries.isCurrentlyEnabled(net.minecraft.client.gui.components.debug.DebugScreenEntries.ENTITY_HITBOXES));
		boolean tnt = Tweaks.on(Tweaks.TNT);
		if (!hit && !tnt) return;
		Camera cam = mc.gameRenderer.getMainCamera();
		Vec3 c = cam.position();
		float td = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
		if (hit) hitboxes(mc, matrices, consumers, c, td);
		if (tnt) tnt(mc, matrices, consumers, cam, c, td);
	}

	// ---------------------------------------------------------------- hitboxes
	private static void hitboxes(Minecraft mc, PoseStack matrices, MultiBufferSource consumers, Vec3 c, float td) {
		var h = Tweaks.HITBOX;
		Matrix4f m = matrices.last().pose();
		VertexConsumer vc = consumers.getBuffer(RenderTypes.debugQuads());
		double max = h.on(Tweaks.Hitbox.MAX_ON) ? h.value(Tweaks.Hitbox.MAX) : 1e9;
		Entity target = mc.crosshairPickEntity;
		float lw = h.value(Tweaks.Hitbox.WIDTH);
		int fillA = Math.round(h.value(Tweaks.Hitbox.FILL) / 100f * 255);
		for (Entity e : mc.level.entitiesForRendering()) {
			if (e.isInvisible() || !h.shows(e)) continue;
			if (e == mc.getCameraEntity() && (mc.options.getCameraType().isFirstPerson() || !h.on(Tweaks.Hitbox.SELF))) continue;
			if (e.distanceToSqr(c) > max * max) continue;
			Vec3 off = e.getPosition(td).subtract(e.position());
			AABB b = e.getBoundingBox().move(off);
			int col = h.on(Tweaks.Hitbox.TARGET_ON) && e == target ? h.colorOf(Tweaks.Hitbox.TARGET) : h.colorOf(Tweaks.Hitbox.COLOR);
			box(vc, m, c, b, col | 0xFF000000, lw);
			if (fillA > 0) fill(vc, m, c, b, (fillA << 24) | (col & 0xFFFFFF));
			if (e instanceof LivingEntity && h.on(Tweaks.Hitbox.EYE)) {
				double y = b.minY + e.getEyeHeight();
				box(vc, m, c, new AABB(b.minX, y, b.minZ, b.maxX, y, b.maxZ), h.colorOf(Tweaks.Hitbox.EYE_COLOR) | 0xFF000000, lw);
			}
			if (h.on(Tweaks.Hitbox.LOOK)) {
				Vec3 eye = e.getPosition(td).add(0, e.getEyeHeight(), 0), dir = e.getViewVector(td).scale(2);
				line(vc, m, c, eye, eye.add(dir), 0xFF4C7DFF, lw);
			}
		}
		if (consumers instanceof MultiBufferSource.BufferSource imm) imm.endBatch(RenderTypes.debugQuads());
	}

	private static void box(VertexConsumer vc, Matrix4f m, Vec3 c, AABB b, int col, float lw) {
		double[] xs = { b.minX, b.maxX }, ys = { b.minY, b.maxY }, zs = { b.minZ, b.maxZ };
		for (int i = 0; i < 2; i++) for (int j = 0; j < 2; j++) {
			line(vc, m, c, new Vec3(b.minX, ys[i], zs[j]), new Vec3(b.maxX, ys[i], zs[j]), col, lw);
			line(vc, m, c, new Vec3(xs[i], b.minY, zs[j]), new Vec3(xs[i], b.maxY, zs[j]), col, lw);
			line(vc, m, c, new Vec3(xs[i], ys[j], b.minZ), new Vec3(xs[i], ys[j], b.maxZ), col, lw);
		}
	}

	/** A line as a thin quad turned to face the camera, about the same width on screen at any distance. */
	private static void line(VertexConsumer vc, Matrix4f m, Vec3 c, Vec3 a, Vec3 b, int col, float lw) {
		Vector3f pa = new Vector3f((float) (a.x - c.x), (float) (a.y - c.y), (float) (a.z - c.z));
		Vector3f pb = new Vector3f((float) (b.x - c.x), (float) (b.y - c.y), (float) (b.z - c.z));
		Vector3f d = new Vector3f(pb).sub(pa);
		if (d.lengthSquared() < 1e-8f) return;
		Vector3f mid = new Vector3f(pa).add(pb).mul(0.5f);
		Vector3f side = new Vector3f(d).cross(mid);
		if (side.lengthSquared() < 1e-10f) return;
		float w = mid.length() * 0.0028f * lw;
		side.normalize().mul(w);
		quad(vc, m, new Vector3f(pa).add(side), new Vector3f(pb).add(side), new Vector3f(pb).sub(side), new Vector3f(pa).sub(side), col);
	}

	private static void fill(VertexConsumer vc, Matrix4f m, Vec3 c, AABB b, int col) {
		float x0 = (float) (b.minX - c.x), x1 = (float) (b.maxX - c.x), y0 = (float) (b.minY - c.y), y1 = (float) (b.maxY - c.y), z0 = (float) (b.minZ - c.z), z1 = (float) (b.maxZ - c.z);
		quad(vc, m, new Vector3f(x0, y0, z0), new Vector3f(x1, y0, z0), new Vector3f(x1, y0, z1), new Vector3f(x0, y0, z1), col);
		quad(vc, m, new Vector3f(x0, y1, z0), new Vector3f(x1, y1, z0), new Vector3f(x1, y1, z1), new Vector3f(x0, y1, z1), col);
		quad(vc, m, new Vector3f(x0, y0, z0), new Vector3f(x1, y0, z0), new Vector3f(x1, y1, z0), new Vector3f(x0, y1, z0), col);
		quad(vc, m, new Vector3f(x0, y0, z1), new Vector3f(x1, y0, z1), new Vector3f(x1, y1, z1), new Vector3f(x0, y1, z1), col);
		quad(vc, m, new Vector3f(x0, y0, z0), new Vector3f(x0, y0, z1), new Vector3f(x0, y1, z1), new Vector3f(x0, y1, z0), col);
		quad(vc, m, new Vector3f(x1, y0, z0), new Vector3f(x1, y0, z1), new Vector3f(x1, y1, z1), new Vector3f(x1, y1, z0), col);
	}

	private static void quad(VertexConsumer vc, Matrix4f m, Vector3f a, Vector3f b, Vector3f c2, Vector3f d, int col) {
		int r = (col >> 16) & 255, g = (col >> 8) & 255, bl = col & 255, al = (col >>> 24) & 255;
		// both faces, so nothing culls
		for (Vector3f v : new Vector3f[] { a, b, c2, d, d, c2, b, a }) vc.addVertex(m, v.x, v.y, v.z).setColor(r, g, bl, al);
	}

	// ---------------------------------------------------------------- TNT
	private static void tnt(Minecraft mc, PoseStack matrices, MultiBufferSource consumers, Camera cam, Vec3 c, float td) {
		var t = Tweaks.TNT;
		Font tr = mc.font;
		float size = t.value(Tweaks.TntTimer.SIZE) / 100f;
		boolean through = t.on(Tweaks.TntTimer.THROUGH);
		int bg = t.on(Tweaks.TntTimer.BG) ? 0x66000000 : 0;
		for (Entity e : mc.level.entitiesForRendering()) {
			if (!(e instanceof PrimedTnt tnt) || e.distanceToSqr(c) > 64 * 64) continue;
			Vec3 p = e.getPosition(td);
			String s = t.text(tnt.getFuse(), td);
			matrices.pushPose();
			matrices.translate(p.x - c.x, p.y - c.y + 1.4, p.z - c.z);
			matrices.mulPose(cam.rotation());
			float k = 0.025f * size;
			matrices.scale(k, -k, k);
			Matrix4f mm = matrices.last().pose();
			float x = -tr.width(s) / 2f;
			tr.drawInBatch(s, x, 0, t.color(tnt.getFuse()), false, mm, consumers, through ? Font.DisplayMode.SEE_THROUGH : Font.DisplayMode.NORMAL, bg, 0xF000F0);
			matrices.popPose();
		}
		if (consumers instanceof MultiBufferSource.BufferSource imm) imm.endBatch();
	}

	// ---------------------------------------------------------------- glint
	private static final Identifier ITEM_GLINT = Identifier.withDefaultNamespace("textures/misc/enchanted_glint_item.png"), ARMOR_GLINT = Identifier.withDefaultNamespace("textures/misc/enchanted_glint_armor.png");
	private static String applied = "";
	private static Object appliedItem, appliedArmor;

	/** Each tick: repaint the glint textures when the settings change or the resources reload. */
	public static void tick(Minecraft mc) {
		var g = Tweaks.GLINT;
		if (g == null) return;
		boolean on = g.enabled();
		boolean rainbow = on && g.on(Tweaks.Glint.RAINBOW);
		int col = !on ? 0 : rainbow ? java.awt.Color.HSBtoRGB((System.currentTimeMillis() % 6000) / 6000f, 0.7f, 1f) : g.colorOf(Tweaks.Glint.COLOR);
		float strength = on ? g.value(Tweaks.Glint.STRENGTH) / 100f : 1;
		boolean items = !on || g.on(Tweaks.Glint.ITEMS), armor = !on || g.on(Tweaks.Glint.ARMOR);
		var tm = mc.getTextureManager();
		Object it = tm.getTexture(ITEM_GLINT), ar = tm.getTexture(ARMOR_GLINT);
		// rainbow repaints a few times a second, not every tick
		float armorStrength = on ? g.value(Tweaks.Glint.ARMOR_STRENGTH) / 100f : 1;
		int armorCol = on && !rainbow && g.on(Tweaks.Glint.ARMOR_OWN) ? g.colorOf(Tweaks.Glint.ARMOR_COLOR) : col;
		String key = on + ":" + (rainbow ? (System.currentTimeMillis() / 150) : col) + ":" + strength + ":" + items + ":" + armor + ":" + armorStrength + ":" + armorCol;
		if (key.equals(applied) && it == appliedItem && ar == appliedArmor) return;
		if (!on && applied.isEmpty()) { appliedItem = it; appliedArmor = ar; return; } // never touched: nothing to undo
		applied = on ? key : "";
		appliedItem = it; appliedArmor = ar;
		paint(mc, ITEM_GLINT, on, col, items ? strength : 0);
		paint(mc, ARMOR_GLINT, on, armorCol, armor ? armorStrength : 0);
		if (on) {
			double speed = g.value(Tweaks.Glint.SPEED) / 100.0;
			if (Math.abs(mc.options.glintSpeed().get() - speed) > 0.001) mc.options.glintSpeed().set(speed);
		}
	}

	private static void paint(Minecraft mc, Identifier id, boolean on, int col, float strength) {
		try (var in = mc.getResourceManager().getResourceOrThrow(id).open(); NativeImage img = NativeImage.read(in)) {
			if (on) {
				float r = ((col >> 16) & 255) / 255f, g = ((col >> 8) & 255) / 255f, b = (col & 255) / 255f;
				for (int y = 0; y < img.getHeight(); y++) for (int x = 0; x < img.getWidth(); x++) {
					int p = img.getPixel(x, y);
					float lum = (((p >> 16) & 255) * 0.3f + ((p >> 8) & 255) * 0.59f + (p & 255) * 0.11f) / 255f * strength;
					int nr = Math.min(255, Math.round(lum * r * 255 * 1.3f)), ng = Math.min(255, Math.round(lum * g * 255 * 1.3f)), nb = Math.min(255, Math.round(lum * b * 255 * 1.3f));
					img.setPixel(x, y, (p & 0xFF000000) | nr << 16 | ng << 8 | nb);
				}
			}
			var tex = mc.getTextureManager().getTexture(id).getTexture();
			RenderSystem.getDevice().createCommandEncoder().writeToTexture(tex, img);
		} catch (Throwable t) {
			LemonClient.LOG.warn("Could not repaint the glint", t);
		}
	}
}
