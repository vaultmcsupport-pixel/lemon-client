package net.lemonclient.mod.render;

import com.mojang.blaze3d.systems.RenderSystem;
import net.lemonclient.mod.LemonClient;
import net.lemonclient.mod.module.Tweaks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.TntEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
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

	private static void render(MatrixStack matrices, VertexConsumerProvider consumers) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.world == null || mc.player == null || consumers == null) return;
		boolean hit = Tweaks.on(Tweaks.HITBOX) && (Tweaks.HITBOX.on(Tweaks.Hitbox.ALWAYS) || mc.debugHudEntryList.isEntryVisible(net.minecraft.client.gui.hud.debug.DebugHudEntries.ENTITY_HITBOXES));
		boolean tnt = Tweaks.on(Tweaks.TNT);
		if (!hit && !tnt) return;
		Camera cam = mc.gameRenderer.getCamera();
		Vec3d c = cam.getCameraPos();
		float td = mc.getRenderTickCounter().getTickProgress(true);
		if (hit) hitboxes(mc, matrices, consumers, c, td);
		if (tnt) tnt(mc, matrices, consumers, cam, c, td);
	}

	// ---------------------------------------------------------------- hitboxes
	private static void hitboxes(MinecraftClient mc, MatrixStack matrices, VertexConsumerProvider consumers, Vec3d c, float td) {
		var h = Tweaks.HITBOX;
		Matrix4f m = matrices.peek().getPositionMatrix();
		VertexConsumer vc = consumers.getBuffer(RenderLayers.debugQuads());
		double max = h.on(Tweaks.Hitbox.MAX_ON) ? h.value(Tweaks.Hitbox.MAX) : 1e9;
		Entity target = mc.targetedEntity;
		float lw = h.value(Tweaks.Hitbox.WIDTH);
		int fillA = Math.round(h.value(Tweaks.Hitbox.FILL) / 100f * 255);
		for (Entity e : mc.world.getEntities()) {
			if (e.isInvisible() || !h.shows(e)) continue;
			if (e == mc.getCameraEntity() && (mc.options.getPerspective().isFirstPerson() || !h.on(Tweaks.Hitbox.SELF))) continue;
			if (e.squaredDistanceTo(c) > max * max) continue;
			Vec3d off = e.getLerpedPos(td).subtract(e.getEntityPos());
			Box b = e.getBoundingBox().offset(off);
			int col = h.on(Tweaks.Hitbox.TARGET_ON) && e == target ? h.colorOf(Tweaks.Hitbox.TARGET) : h.colorOf(Tweaks.Hitbox.COLOR);
			box(vc, m, c, b, col | 0xFF000000, lw);
			if (fillA > 0) fill(vc, m, c, b, (fillA << 24) | (col & 0xFFFFFF));
			if (e instanceof LivingEntity && h.on(Tweaks.Hitbox.EYE)) {
				double y = b.minY + e.getStandingEyeHeight();
				box(vc, m, c, new Box(b.minX, y, b.minZ, b.maxX, y, b.maxZ), h.colorOf(Tweaks.Hitbox.EYE_COLOR) | 0xFF000000, lw);
			}
			if (h.on(Tweaks.Hitbox.LOOK)) {
				Vec3d eye = e.getLerpedPos(td).add(0, e.getStandingEyeHeight(), 0), dir = e.getRotationVec(td).multiply(2);
				line(vc, m, c, eye, eye.add(dir), 0xFF4C7DFF, lw);
			}
		}
		if (consumers instanceof VertexConsumerProvider.Immediate imm) imm.draw(RenderLayers.debugQuads());
	}

	private static void box(VertexConsumer vc, Matrix4f m, Vec3d c, Box b, int col, float lw) {
		double[] xs = { b.minX, b.maxX }, ys = { b.minY, b.maxY }, zs = { b.minZ, b.maxZ };
		for (int i = 0; i < 2; i++) for (int j = 0; j < 2; j++) {
			line(vc, m, c, new Vec3d(b.minX, ys[i], zs[j]), new Vec3d(b.maxX, ys[i], zs[j]), col, lw);
			line(vc, m, c, new Vec3d(xs[i], b.minY, zs[j]), new Vec3d(xs[i], b.maxY, zs[j]), col, lw);
			line(vc, m, c, new Vec3d(xs[i], ys[j], b.minZ), new Vec3d(xs[i], ys[j], b.maxZ), col, lw);
		}
	}

	/** A line as a thin quad turned to face the camera, about the same width on screen at any distance. */
	private static void line(VertexConsumer vc, Matrix4f m, Vec3d c, Vec3d a, Vec3d b, int col, float lw) {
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

	private static void fill(VertexConsumer vc, Matrix4f m, Vec3d c, Box b, int col) {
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
		for (Vector3f v : new Vector3f[] { a, b, c2, d, d, c2, b, a }) vc.vertex(m, v.x, v.y, v.z).color(r, g, bl, al);
	}

	// ---------------------------------------------------------------- TNT
	private static void tnt(MinecraftClient mc, MatrixStack matrices, VertexConsumerProvider consumers, Camera cam, Vec3d c, float td) {
		var t = Tweaks.TNT;
		TextRenderer tr = mc.textRenderer;
		float size = t.value(Tweaks.TntTimer.SIZE) / 100f;
		boolean through = t.on(Tweaks.TntTimer.THROUGH);
		int bg = t.on(Tweaks.TntTimer.BG) ? 0x66000000 : 0;
		for (Entity e : mc.world.getEntities()) {
			if (!(e instanceof TntEntity tnt) || e.squaredDistanceTo(c) > 64 * 64) continue;
			Vec3d p = e.getLerpedPos(td);
			String s = t.text(tnt.getFuse(), td);
			matrices.push();
			matrices.translate(p.x - c.x, p.y - c.y + 1.4, p.z - c.z);
			matrices.multiply(cam.getRotation());
			float k = 0.025f * size;
			matrices.scale(k, -k, k);
			Matrix4f mm = matrices.peek().getPositionMatrix();
			float x = -tr.getWidth(s) / 2f;
			tr.draw(s, x, 0, t.color(tnt.getFuse()), false, mm, consumers, through ? TextRenderer.TextLayerType.SEE_THROUGH : TextRenderer.TextLayerType.NORMAL, bg, 0xF000F0);
			matrices.pop();
		}
		if (consumers instanceof VertexConsumerProvider.Immediate imm) imm.draw();
	}

	// ---------------------------------------------------------------- glint
	private static final Identifier ITEM_GLINT = Identifier.ofVanilla("textures/misc/enchanted_glint_item.png"), ARMOR_GLINT = Identifier.ofVanilla("textures/misc/enchanted_glint_armor.png");
	private static String applied = "";
	private static Object appliedItem, appliedArmor;

	/** Each tick: repaint the glint textures when the settings change or the resources reload. */
	public static void tick(MinecraftClient mc) {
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
			if (Math.abs(mc.options.getGlintSpeed().getValue() - speed) > 0.001) mc.options.getGlintSpeed().setValue(speed);
		}
	}

	private static void paint(MinecraftClient mc, Identifier id, boolean on, int col, float strength) {
		try (var in = mc.getResourceManager().getResourceOrThrow(id).getInputStream(); NativeImage img = NativeImage.read(in)) {
			if (on) {
				float r = ((col >> 16) & 255) / 255f, g = ((col >> 8) & 255) / 255f, b = (col & 255) / 255f;
				for (int y = 0; y < img.getHeight(); y++) for (int x = 0; x < img.getWidth(); x++) {
					int p = img.getColorArgb(x, y);
					float lum = (((p >> 16) & 255) * 0.3f + ((p >> 8) & 255) * 0.59f + (p & 255) * 0.11f) / 255f * strength;
					int nr = Math.min(255, Math.round(lum * r * 255 * 1.3f)), ng = Math.min(255, Math.round(lum * g * 255 * 1.3f)), nb = Math.min(255, Math.round(lum * b * 255 * 1.3f));
					img.setColorArgb(x, y, (p & 0xFF000000) | nr << 16 | ng << 8 | nb);
				}
			}
			var tex = mc.getTextureManager().getTexture(id).getGlTexture();
			RenderSystem.getDevice().createCommandEncoder().writeToTexture(tex, img);
		} catch (Throwable t) {
			LemonClient.LOG.warn("Could not repaint the glint", t);
		}
	}
}
