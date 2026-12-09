package net.lemonclient.mod.module;

import net.lemonclient.mod.Config;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The resource packs (and shader pack) you are using, with their icons. */
final class PackDisplay extends HudModule {
	static final String G = "General";
	public static final Setting ORDER = Module.choice("order", "Show", 2, "Top pack", "Bottom pack", "All packs").in(G);
	public static final Setting ICON = Module.toggle("icon", "Display pack icon", true).in(G);
	public static final Setting DESC = Module.toggle("desc", "Display description", false).in(G);
	public static final Setting EXT = Module.toggle("ext", "Display pack extension", false).in(G);
	public static final Setting SERVER = Module.toggle("server", "Ignore server resource pack", false).in(G);
	public static final Setting BUILTIN = Module.toggle("builtin", "Include built-in packs", false).in(G);
	public static final Setting SHADER = Module.toggle("shader", "Shader pack display", true).in(G);
	public static final Setting FORMAT = Module.toggle("format", "Keep formatting codes", true).in(G);

	private final Map<String, Identifier> icons = new HashMap<>();

	PackDisplay() { super("packdisplay", "Pack display", "Shows the resource packs and shader pack you are using", "layers", Category.HUD, false, 0.006f, 0.45f); }

	@Override public List<Setting> settings() { return List.of(ORDER, ICON, DESC, EXT, SERVER, BUILTIN, SHADER, FORMAT); }

	private record Pack(String name, String desc, Identifier icon) {}

	private List<Pack> packs(Minecraft mc, boolean preview) {
		List<Pack> out = new ArrayList<>();
		List<net.minecraft.server.packs.repository.Pack> en = new ArrayList<>(mc.getResourcePackRepository().getSelectedPacks());
		java.util.Collections.reverse(en); // top of the list first, like the pack screen
		for (net.minecraft.server.packs.repository.Pack p : en) {
			String id = p.getId();
			boolean file = id.startsWith("file/"), server = id.startsWith("server/") || id.startsWith("download/");
			if (server && on(SERVER)) continue;
			if (!file && !server && !on(BUILTIN)) continue;
			String name = p.getTitle().getString();
			if (!on(EXT)) name = name.replaceAll("(?i)\\.zip$", "");
			if (!on(FORMAT)) name = ChatFormatting.stripFormatting(name);
			String desc = on(DESC) ? p.getDescription().getString() : null;
			if (desc != null && !on(FORMAT)) desc = ChatFormatting.stripFormatting(desc);
			out.add(new Pack(name, desc, on(ICON) ? icon(mc, p) : null));
		}
		if (!out.isEmpty()) {
			int o = choice(ORDER);
			if (o == 0) out = new ArrayList<>(out.subList(0, 1));
			else if (o == 1) out = new ArrayList<>(out.subList(out.size() - 1, out.size()));
		}
		if (on(SHADER)) { String s = shaderPack(); if (s != null) out.add(new Pack("Shaders: " + s, null, null)); }
		if (out.isEmpty() && preview) out.add(new Pack("My Pack 16x", on(DESC) ? "A clean PvP pack" : null, null));
		return out;
	}

	private Identifier icon(Minecraft mc, net.minecraft.server.packs.repository.Pack p) {
		String key = p.getId();
		if (icons.containsKey(key)) return icons.get(key);
		Identifier id = null;
		try (var pack = p.open()) {
			var sup = pack.getRootResource("pack.png");
			if (sup != null) try (InputStream in = sup.get(); NativeImage img = NativeImage.read(in)) {
				id = Identifier.fromNamespaceAndPath("lemonclient", "pack/" + Integer.toHexString(key.hashCode()));
				Identifier fid = id;
				NativeImage copy = new NativeImage(img.getWidth(), img.getHeight(), false);
				copy.copyFrom(img);
				mc.getTextureManager().register(id, new DynamicTexture(fid::toString, copy));
			}
		} catch (Throwable t) { id = null; }
		icons.put(key, id);
		return id;
	}

	private static String shaderPack() {
		try {
			Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
			Object inst = api.getMethod("getInstance").invoke(null);
			if (!(boolean) api.getMethod("isShaderPackInUse").invoke(inst)) return null;
			Object cfg = api.getMethod("getConfig").invoke(inst);
			Object name = cfg.getClass().getMethod("getShaderPackName").invoke(cfg);
			if (name instanceof java.util.Optional<?> o) return o.map(Object::toString).map(s -> s.replaceAll("(?i)\\.zip$", "")).orElse(null);
			return name == null ? null : name.toString();
		} catch (Throwable t) { return null; }
	}

	private int rowH() { return on(DESC) ? 20 : on(ICON) ? 18 : 11; }

	@Override public int width(Minecraft mc, boolean preview) {
		List<Pack> ps = packs(mc, preview);
		if (ps.isEmpty()) return 0;
		int w = 0;
		for (Pack p : ps) {
			int tw = mc.font.width(p.name);
			if (p.desc != null) tw = Math.max(tw, Math.min(160, mc.font.width(p.desc)));
			w = Math.max(w, tw + (on(ICON) ? 20 : 0));
		}
		return w + pad() * 2;
	}
	@Override public int height(Minecraft mc, boolean preview) {
		List<Pack> ps = packs(mc, preview);
		return ps.isEmpty() ? 0 : ps.size() * rowH() + pad() * 2 - 2;
	}

	@Override
	public void draw(GuiGraphics ctx, Minecraft mc, boolean preview) {
		List<Pack> ps = packs(mc, preview);
		if (ps.isEmpty()) return;
		Config.ModuleState s = state();
		background(ctx, width(mc, preview), height(mc, preview));
		var tr = mc.font;
		int y = pad() - 1, rh = rowH();
		for (Pack p : ps) {
			int x = pad();
			if (on(ICON)) {
				if (p.icon != null) ctx.blit(RenderPipelines.GUI_TEXTURED, p.icon, x, y + (rh - 16) / 2, 0, 0, 16, 16, 16, 16);
				else ctx.fill(x, y + (rh - 16) / 2, x + 16, y + (rh - 16) / 2 + 16, 0x33FFFFFF);
				x += 20;
			}
			if (p.desc != null) {
				ctx.drawString(tr, p.name, x, y + 1, s.color, s.shadow);
				String d = tr.plainSubstrByWidth(p.desc, 160);
				ctx.drawString(tr, d, x, y + 11, 0xFF9A9AA2, s.shadow);
			} else ctx.drawString(tr, p.name, x, y + (rh - 8) / 2, s.color, s.shadow);
			y += rh;
		}
	}
}
