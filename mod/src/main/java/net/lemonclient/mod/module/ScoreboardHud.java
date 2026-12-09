package net.lemonclient.mod.module;

import net.lemonclient.mod.Config;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.ScoreboardEntry;
import net.minecraft.scoreboard.ScoreboardObjective;
import net.minecraft.scoreboard.Team;
import net.minecraft.scoreboard.number.NumberFormat;
import net.minecraft.scoreboard.number.StyledNumberFormat;
import net.minecraft.text.Text;
import net.minecraft.util.Util;

import java.util.Comparator;
import java.util.List;

/** The server's sidebar, drawn by us so it can be moved, resized and restyled. */
public final class ScoreboardHud extends HudModule {
	public static ScoreboardHud INSTANCE;
	private static final Comparator<ScoreboardEntry> ORDER = Comparator.comparing(ScoreboardEntry::value).reversed()
		.thenComparing(ScoreboardEntry::owner, String.CASE_INSENSITIVE_ORDER);

	public static final Setting NUMBERS = Module.toggle("numbers", "Show numbers", true).in("Display");
	public static final Setting TITLE = Module.toggle("title", "Show title", true).in("Display");
	public static final Setting CENTER = Module.toggle("center", "Centre lines", false).in("Display");
	public static final Setting LINES = Module.slider("lines", "Max lines", 3, 15, 1, 15, "").in("Display");
	public static final Setting BG = Module.slider("bg", "Background", 0, 100, 5, 30, "%").in("Background");
	public static final Setting TITLE_BG = Module.slider("titlebg", "Title background", 0, 100, 5, 40, "%").in("Background");
	public static final Setting ROUND = Module.toggle("round", "Rounded corners", false).in("Background");

	private static ScoreboardObjective objective;
	private static long seenAt;

	ScoreboardHud() {
		super("scoreboard", "Scoreboard", "Move, resize and restyle the server's sidebar", "layout-grid", Category.HUD, false, 0.98f, 0.5f);
		INSTANCE = this;
	}

	@Override public List<Setting> settings() { return List.of(NUMBERS, TITLE, CENTER, LINES, BG, TITLE_BG, ROUND); }
	@Override protected boolean defaultBackground() { return false; }

	/** Called instead of vanilla's sidebar; true when we draw it. */
	public static boolean take(ScoreboardObjective o) {
		if (INSTANCE == null || !INSTANCE.enabled()) return false;
		objective = o; seenAt = Util.getMeasuringTimeMs();
		return true;
	}

	private record Line(Text name, Text score) {}

	private ScoreboardObjective current() { return objective != null && Util.getMeasuringTimeMs() - seenAt < 500 ? objective : null; }

	private List<Line> lines(boolean preview) {
		ScoreboardObjective o = current();
		if (o == null) {
			if (!preview) return List.of();
			return List.of(new Line(Text.literal("Your server"), null), new Line(Text.literal("Kills: 12"), Text.literal("3").formatted(net.minecraft.util.Formatting.RED)),
				new Line(Text.literal("Coins: 4,210"), Text.literal("2").formatted(net.minecraft.util.Formatting.RED)), new Line(Text.literal("play.example.net"), Text.literal("1").formatted(net.minecraft.util.Formatting.RED)));
		}
		Scoreboard sb = o.getScoreboard();
		NumberFormat nf = o.getNumberFormatOr(StyledNumberFormat.RED);
		List<Line> out = new java.util.ArrayList<>();
		out.add(new Line(o.getDisplayName(), null));
		sb.getScoreboardEntries(o).stream().filter(e -> !e.hidden()).sorted(ORDER).limit(Math.round(value(LINES))).forEach(e -> {
			Team team = sb.getScoreHolderTeam(e.owner());
			out.add(new Line(Team.decorateName(team, e.name()), e.formatted(nf)));
		});
		return out;
	}

	@Override public int width(MinecraftClient mc, boolean preview) {
		List<Line> ls = lines(preview);
		if (ls.isEmpty()) return 0;
		var tr = mc.textRenderer;
		int w = 0, colon = tr.getWidth(": ");
		for (int i = 0; i < ls.size(); i++) {
			Line l = ls.get(i);
			if (i == 0 && !on(TITLE)) continue;
			int sw = on(NUMBERS) && l.score != null ? tr.getWidth(l.score) : 0;
			w = Math.max(w, tr.getWidth(l.name) + (sw > 0 ? colon + sw : 0));
		}
		return w + 4;
	}
	@Override public int height(MinecraftClient mc, boolean preview) {
		List<Line> ls = lines(preview);
		if (ls.isEmpty()) return 0;
		return (ls.size() - (on(TITLE) ? 0 : 1)) * 9 + 2 + (on(TITLE) ? 1 : 0);
	}

	// Right edge, a little above the middle, like vanilla, until moved.
	@Override public float x(int sw) {
		if (state().x >= 0) return super.x(sw);
		return sw - 1 - width(MinecraftClient.getInstance(), false) * state().scale;
	}
	@Override public float y(int sh) {
		if (state().y >= 0) return super.y(sh);
		return sh / 2f - height(MinecraftClient.getInstance(), false) * state().scale * 0.6f;
	}

	@Override
	public void draw(DrawContext ctx, MinecraftClient mc, boolean preview) {
		List<Line> ls = lines(preview);
		if (ls.isEmpty()) return;
		Config.ModuleState s = state();
		var tr = mc.textRenderer;
		int w = width(mc, preview), h = height(mc, preview);
		int bg = Math.round(value(BG) / 100f * 255) << 24, tbg = Math.round(value(TITLE_BG) / 100f * 255) << 24;
		boolean round = on(ROUND);
		int y = 0;
		if (on(TITLE)) {
			fill(ctx, 0, 0, w, 10, tbg, round);
			Text t = ls.get(0).name;
			ctx.drawText(tr, t, (w - tr.getWidth(t)) / 2, 1, 0xFFFFFFFF, s.shadow);
			y = 10;
		}
		fill(ctx, 0, y, w, h, bg, round);
		for (int i = 1; i < ls.size(); i++) {
			Line l = ls.get(i);
			int ly = y + 1 + (i - 1) * 9;
			if (on(CENTER)) ctx.drawText(tr, l.name, (w - tr.getWidth(l.name)) / 2, ly, 0xFFFFFFFF, s.shadow);
			else ctx.drawText(tr, l.name, 2, ly, 0xFFFFFFFF, s.shadow);
			if (on(NUMBERS) && l.score != null && !on(CENTER)) ctx.drawText(tr, l.score, w - 2 - tr.getWidth(l.score), ly, 0xFFFFFFFF, s.shadow);
		}
	}

	private static void fill(DrawContext ctx, int x1, int y1, int x2, int y2, int col, boolean round) {
		if ((col >>> 24) == 0) return;
		if (round) net.lemonclient.mod.ui.Ui.round(ctx, x1, y1, x2, y2, 3, col);
		else ctx.fill(x1, y1, x2, y2, col);
	}
}
