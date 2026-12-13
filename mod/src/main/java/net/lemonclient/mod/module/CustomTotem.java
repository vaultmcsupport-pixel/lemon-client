package net.lemonclient.mod.module;

import net.minecraft.client.Minecraft;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Custom totem: any picture becomes your Totem of Undying, in hand, in the inventory and in the pop
 * animation. Lemon writes a tiny resource pack (resourcepacks/LemonTotem) with the picture as the
 * totem texture and turns it on. Only you see it.
 */
public final class CustomTotem extends Module {
	public static CustomTotem INSTANCE;
	public static final Setting PICK = toggle("pick", "Choose image", false).icon("search");
	public static final Setting FACE = toggle("face", "Face you", true).icon("smile");
	public static final Setting SIZE = new Setting("size", "search", "Size", 0.3f, 2.5f, 0.05f, 1f, "x");
	public static final Setting X = new Setting("x", "move", "Left / right", -1f, 1f, 0.02f, 0f, "");
	public static final Setting Y = new Setting("y", "move", "Up / down", -1f, 1f, 0.02f, 0f, "");
	public static final Setting MOTION = choice("motion", "Motion", 0, "None", "Float", "Sway", "Spin", "Bounce");
	public static final Setting SPEED = new Setting("speed", "timer", "Motion speed", 0.2f, 3f, 0.1f, 1f, "x");
	static final String DIR = "LemonTotem", ID = "file/" + DIR;
	private static volatile boolean picking;

	CustomTotem() {
		super("customtotem", "Custom totem", "Upload any picture (PNG, JPG, GIF) and it becomes your totem. Only you can see it", "heart", Category.VISUAL, false);
		INSTANCE = this;
	}

	@Override public List<Setting> settings() { return List.of(PICK, FACE, SIZE, X, Y, MOTION, SPEED); }

	@Override protected void onToggle(boolean on) {
		Minecraft mc = Minecraft.getInstance();
		if (on && !Files.exists(texture(mc))) { pick(mc); return; }
		apply(mc, on);
	}

	private boolean upgraded;
	public void tick(Minecraft mc) {
		if (!ready && enabled()) try { ready = Files.readString(pack(mc).resolve("assets/minecraft/models/item/totem_of_undying.json")).equals(MODEL); } catch (Exception ignored) {}
		if (on(PICK)) { setValue(PICK, 0); pick(mc); }
		// Packs made by the first version have vanilla's extruded model: give them the flat card once.
		if (!upgraded && mc.player != null) {
			upgraded = true;
			Path m = pack(mc).resolve("assets/minecraft/models/item/totem_of_undying.json");
			try { if (enabled() && Files.exists(texture(mc)) && !(Files.exists(m) && Files.readString(m).equals(MODEL))) { writeModel(mc); mc.reloadResourcePacks(); } } catch (Exception ignored) {}
		}
	}

	static Path pack(Minecraft mc) { return mc.gameDirectory.toPath().resolve("resourcepacks").resolve(DIR); }
	static Path texture(Minecraft mc) { return pack(mc).resolve("assets/minecraft/textures/item/totem_of_undying.png"); }

	/** Opens the system file picker off the game thread, then installs the picture. */
	private void pick(Minecraft mc) {
		if (picking) return;
		picking = true;
		Thread t = new Thread(() -> {
			try {
				String f = chooseFile();
				if (f == null) return;
				BufferedImage src = javax.imageio.ImageIO.read(Path.of(f).toFile());
				if (src == null) { net.lemonclient.mod.LemonClient.LOG.warn("Custom totem: {} is not a picture", f); return; }
				write(mc, src);
				mc.execute(() -> { if (!enabled()) { state().enabled = true; net.lemonclient.mod.Config.save(); } apply(mc, true); });
			} catch (Throwable e) {
				net.lemonclient.mod.LemonClient.LOG.warn("Custom totem: could not load the picture", e);
			} finally { picking = false; }
		}, "Lemon totem picker");
		t.setDaemon(true); t.start();
	}

	/** Centre-crops to a square, scales to 512 px and writes the pack. */
	private static void write(Minecraft mc, BufferedImage src) throws Exception {
		int s = Math.min(src.getWidth(), src.getHeight()), n = Math.min(512, Math.max(16, Integer.highestOneBit(s)));
		BufferedImage out = new BufferedImage(n, n, BufferedImage.TYPE_INT_ARGB);
		var g = out.createGraphics();
		g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC);
		g.setRenderingHint(java.awt.RenderingHints.KEY_RENDERING, java.awt.RenderingHints.VALUE_RENDER_QUALITY);
		g.drawImage(src, 0, 0, n, n, (src.getWidth() - s) / 2, (src.getHeight() - s) / 2, (src.getWidth() + s) / 2, (src.getHeight() + s) / 2, null);
		g.dispose();
		Path tex = texture(mc);
		Files.createDirectories(tex.getParent());
		javax.imageio.ImageIO.write(out, "png", tex.toFile());
		int fmt = net.minecraft.SharedConstants.getCurrentVersion().packVersion(net.minecraft.server.packs.PackType.CLIENT_RESOURCES).major();
		Files.writeString(pack(mc).resolve("pack.mcmeta"), "{\"pack\":{\"description\":\"Lemon Client custom totem\",\"pack_format\":" + fmt
			+ ",\"min_format\":" + fmt + ",\"max_format\":" + fmt + "}}");
	}

	// A flat card instead of vanilla's extruded item: the extrusion turns photos into a black slab with speckles.
	// Same hand, ground and frame positions as vanilla's item/generated; no shading, so the picture keeps its colours.
	private static final String MODEL = "{\"gui_light\":\"front\",\"textures\":{\"0\":\"minecraft:item/totem_of_undying\",\"particle\":\"minecraft:item/totem_of_undying\"},"
		+ "\"elements\":[{\"from\":[0,0,8],\"to\":[16,16,8],\"shade\":false,\"faces\":{"
		+ "\"south\":{\"uv\":[0,0,16,16],\"texture\":\"#0\"},\"north\":{\"uv\":[16,0,0,16],\"texture\":\"#0\"}}}],"
		+ "\"display\":{\"ground\":{\"rotation\":[0,0,0],\"translation\":[0,2,0],\"scale\":[0.5,0.5,0.5]},"
		+ "\"head\":{\"rotation\":[0,180,0],\"translation\":[0,13,7],\"scale\":[1,1,1]},"
		+ "\"thirdperson_righthand\":{\"rotation\":[0,0,0],\"translation\":[0,3,1],\"scale\":[0.55,0.55,0.55]},"
		+ "\"firstperson_righthand\":{\"rotation\":[0,0,0],\"translation\":[0,0,0],\"scale\":[1,1,1]},"
		+ "\"fixed\":{\"rotation\":[0,180,0],\"scale\":[1,1,1]}}}";

	private static void writeModel(Minecraft mc) {
		ready = true;
		try {
			Path m = pack(mc).resolve("assets/minecraft/models/item/totem_of_undying.json");
			if (Files.exists(m) && Files.readString(m).equals(MODEL)) return;
			Files.createDirectories(m.getParent());
			Files.writeString(m, MODEL);
		} catch (Exception e) { net.lemonclient.mod.LemonClient.LOG.warn("Custom totem: could not write the model", e); }
	}

	/** Puts the pack on top of the player's packs (or takes it off) and reloads textures. */
	private static void apply(Minecraft mc, boolean on) {
		if (on && Files.exists(texture(mc))) writeModel(mc);
		var repo = mc.getResourcePackRepository();
		repo.reload();
		List<String> sel = new ArrayList<>(repo.getSelectedIds());
		sel.remove(ID);
		if (on && repo.getAvailableIds().contains(ID)) sel.add(ID);
		if (sel.equals(new ArrayList<>(repo.getSelectedIds()))) { if (on) mc.reloadResourcePacks(); return; }
		repo.setSelected(sel);
		mc.options.updateResourcePacks(repo);
	}

	/** The Windows file picker, through PowerShell, so it works on every Minecraft version. */
	private static String chooseFile() throws Exception {
		if (!System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("win")) return null;
		String ps = "[Console]::OutputEncoding=[Text.Encoding]::UTF8;Add-Type -AssemblyName System.Windows.Forms;$d=New-Object System.Windows.Forms.OpenFileDialog;"
			+ "$d.Title='Pick your totem picture';$d.Filter='Pictures|*.png;*.jpg;*.jpeg;*.gif;*.bmp';"
			+ "$o=New-Object System.Windows.Forms.Form -Property @{TopMost=$true};"
			+ "if($d.ShowDialog($o) -eq 'OK'){[Console]::Out.Write($d.FileName)}";
		Process p = new ProcessBuilder("powershell", "-NoProfile", "-STA", "-Command", ps).redirectErrorStream(true).start();
		String out = new String(p.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).trim();
		p.waitFor();
		return out.isEmpty() || !Files.isRegularFile(Path.of(out)) ? null : out;
	}

	/** True while our flat totem model is in use, so the first-person transform is ours to apply. */
	public static boolean active() { return INSTANCE != null && INSTANCE.enabled() && ready; }
	static volatile boolean ready;

	/** First-person placement: vanilla's spot plus the player's offsets, facing the camera or side-on, plus motion. */
	public static void place(com.mojang.blaze3d.vertex.PoseStack ps, boolean left) {
		CustomTotem m = INSTANCE;
		float side = left ? -1 : 1;
		float t = (System.nanoTime() % 3_600_000_000_000L) / 1_000_000_000f * m.value(SPEED);
		float bob = 0, sway = 0, spin = 0, bounce = 0;
		switch (m.choice(MOTION)) {
			case 1 -> bob = (float) Math.sin(t * 2.2) * 0.06f;
			case 2 -> sway = (float) Math.sin(t * 1.8) * 12f;
			case 3 -> spin = (t * 90f) % 360f;
			case 4 -> bounce = (float) Math.abs(Math.sin(t * 3.0)) * 0.12f;
			default -> {}
		}
		ps.translate(side * (1.13f / 16f + m.value(X) * 0.5f), 3.2f / 16f + m.value(Y) * 0.5f + bob + bounce, 1.13f / 16f);
		float ry = m.on(FACE) ? 0 : -90f, rz = m.on(FACE) ? 0 : 25f;
		ps.mulPose(new org.joml.Quaternionf().rotationXYZ(0, (float) Math.toRadians(side * (ry + spin)), (float) Math.toRadians(side * (rz + sway))));
		float sc = 0.68f * m.value(SIZE);
		ps.scale(sc, sc, sc);
	}
}
