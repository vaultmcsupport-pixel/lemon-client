package net.lemonclient.mod;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/** Everything the player changes in the Right Shift menu, saved to config/lemonclient.json. */
public final class Config {
	public static final class ModuleState {
		public boolean enabled;
		public float x = -1, y = -1;     // position as a fraction of the screen, -1 means default
		public float scale = 1f;
		public boolean background = true;
		public boolean shadow = true;
		public int color = 0xFFFFFFFF;
		public boolean colorSet; // picked by the player, so white means white
		public java.util.Map<String, Float> values; // module sliders, see Module.settings()
		public java.util.Map<String, Integer> colors; // colour settings
		public java.util.Map<String, String> texts;   // text settings
		public ModuleState() {}
		public ModuleState(boolean enabled) { this.enabled = enabled; }
	}

	public int version = 0;
	public Map<String, ModuleState> modules = new LinkedHashMap<>();
	public int accent = 0xFFFFD83D;
	public boolean emoteThirdPerson = true;
	public boolean emoteStopOnMove = true;
	public int uiSound = 60;

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("lemonclient.json");
	public static Config get = new Config();
	static { get.version = 3; }

	public static void load() {
		try {
			if (Files.exists(FILE)) {
				Config c = GSON.fromJson(Files.readString(FILE), Config.class);
				if (c != null) { if (c.modules == null) c.modules = new LinkedHashMap<>(); get = c; }
				if (get.version < 2) {
					// 0.3.3: text modules dropped the grey box by default
					get.modules.forEach((id, st) -> { if (!id.equals("keystrokes") && !id.equals("target")) st.background = false; });
					get.version = 2;
					save();
				}
				if (get.version < 3) {
					// 0.3.22: the scoreboard and boss bar are Lemon's by default, so they can be moved and resized
					for (String id : new String[] { "scoreboard", "bossbar" }) { var st = get.modules.get(id); if (st != null) st.enabled = true; }
					get.version = 3;
					save();
				}
			}
		} catch (Exception e) {
			System.err.println("[Lemon Client] Could not read config, using defaults: " + e);
		}
	}

	public static void save() {
		try {
			Files.createDirectories(FILE.getParent());
			Path tmp = FILE.resolveSibling("lemonclient.json.tmp");
			Files.writeString(tmp, GSON.toJson(get));
			Files.move(tmp, FILE, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			System.err.println("[Lemon Client] Could not save config: " + e);
		}
	}

	public static ModuleState module(String id, boolean defaultOn) { return module(id, defaultOn, true); }

	public static ModuleState module(String id, boolean defaultOn, boolean background) {
		return get.modules.computeIfAbsent(id, k -> { ModuleState st = new ModuleState(defaultOn); st.background = background; return st; });
	}
}
