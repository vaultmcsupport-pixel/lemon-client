package net.lemonclient.mod.compat;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix4f;

/**
 * 26.2 removed vanilla's MultiBufferSource; world drawing is now handed to a SubmitNodeCollector.
 * This keeps Lemon's world code (hitboxes, TNT timer, effects) unchanged: it records the vertices
 * it is given, already placed by the caller's pose, and submits them on endBatch.
 */
public interface MultiBufferSource {
	VertexConsumer getBuffer(RenderType type);

	static BufferSource of(SubmitNodeCollector out) { return new BufferSource(out); }

	final class BufferSource implements MultiBufferSource {
		private final SubmitNodeCollector out;
		private final Map<RenderType, Recorder> open = new LinkedHashMap<>();

		BufferSource(SubmitNodeCollector out) { this.out = out; }

		@Override public VertexConsumer getBuffer(RenderType type) { return open.computeIfAbsent(type, t -> new Recorder()); }

		public void endBatch(RenderType type) { endBatch(); }

		public void endBatch() {
			for (var e : open.entrySet()) {
				Recorder r = e.getValue();
				if (!r.v.isEmpty()) out.submitCustomGeometry(new PoseStack(), e.getKey(), (pose, vc) -> r.replay(vc));
			}
			open.clear();
		}

		/** Font.drawInBatch with this source: the same arguments, minus the source. */
		public void text(Font font, String s, float x, float y, int color, boolean shadow, Matrix4f pose, Font.DisplayMode mode, int bg, int light) {
			PoseStack ps = new PoseStack();
			ps.last().pose().set(pose);
			out.submitText(ps, x, y, FormattedCharSequence.forward(s, Style.EMPTY), shadow, mode, light, color, bg, 0);
		}
	}

	final class Recorder implements VertexConsumer {
		static final class V { float x, y, z, u, v, nx, ny, nz, w; int color = -1, u1x, u1y, u2x, u2y; int set; }
		static final int COLOR = 1, UV = 2, UV1 = 4, UV2 = 8, NORMAL = 16, WIDTH = 32;
		final List<V> v = new ArrayList<>();
		private V cur;

		@Override public VertexConsumer addVertex(float x, float y, float z) { cur = new V(); cur.x = x; cur.y = y; cur.z = z; v.add(cur); return this; }
		@Override public VertexConsumer setColor(int r, int g, int b, int a) { return setColor(a << 24 | r << 16 | g << 8 | b); }
		@Override public VertexConsumer setColor(int argb) { cur.color = argb; cur.set |= COLOR; return this; }
		@Override public VertexConsumer setUv(float u, float v) { cur.u = u; cur.v = v; cur.set |= UV; return this; }
		@Override public VertexConsumer setUv1(int u, int v) { cur.u1x = u; cur.u1y = v; cur.set |= UV1; return this; }
		@Override public VertexConsumer setUv2(int u, int v) { cur.u2x = u; cur.u2y = v; cur.set |= UV2; return this; }
		@Override public VertexConsumer setNormal(float x, float y, float z) { cur.nx = x; cur.ny = y; cur.nz = z; cur.set |= NORMAL; return this; }
		public VertexConsumer setUv3(float u, float v) { return this; } // 26.3+, unused by Lemon's layers
		@Override public VertexConsumer setLineWidth(float w) { cur.w = w; cur.set |= WIDTH; return this; }

		void replay(VertexConsumer to) {
			for (V p : v) {
				to.addVertex(p.x, p.y, p.z);
				if ((p.set & COLOR) != 0) to.setColor(p.color);
				if ((p.set & UV) != 0) to.setUv(p.u, p.v);
				if ((p.set & UV1) != 0) to.setUv1(p.u1x, p.u1y);
				if ((p.set & UV2) != 0) to.setUv2(p.u2x, p.u2y);
				if ((p.set & NORMAL) != 0) to.setNormal(p.nx, p.ny, p.nz);
				if ((p.set & WIDTH) != 0) to.setLineWidth(p.w);
			}
		}
	}
}
