package net.lemonclient.mod;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.lemonclient.mod.emote.EmoteWheelScreen;
import net.lemonclient.mod.emote.Emotes;
import net.lemonclient.mod.module.Combat;
import net.lemonclient.mod.module.Modules;
import net.lemonclient.mod.ui.LemonMenuScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

public final class LemonClient implements ClientModInitializer {
	public static final String ID = "lemonclient";
	public static final KeyBinding.Category CATEGORY = KeyBinding.Category.create(Identifier.of(ID, "main"));

	public static KeyBinding menuKey;
	public static KeyBinding emoteKey;
	public static KeyBinding zoomKey;
	private static boolean featuresApplied;
	public static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(ID);

	public static Identifier id(String path) { return Identifier.of(ID, path); }

	@Override
	public void onInitializeClient() {
		Config.load();
		Modules.init();
		Combat.init();

		menuKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.lemonclient.menu", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, CATEGORY));
		emoteKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.lemonclient.emote", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_B, CATEGORY));

		zoomKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.lemonclient.zoom", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_C, CATEGORY));
		net.fabricmc.fabric.api.client.rendering.v1.TooltipComponentCallback.EVENT.register(d -> d instanceof net.lemonclient.mod.tooltip.ShulkerTooltip.Data s ? new net.lemonclient.mod.tooltip.ShulkerTooltip.Component(s) : null);

		// With the shulker grid showing, vanilla's "Diamond x5 ... and 3 more" lines would say it twice.
		net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback.EVENT.register((stack, context, type, lines) -> {
			if (!net.lemonclient.mod.module.Visuals.on(net.lemonclient.mod.module.Visuals.SHULKER_PREVIEW)) return;
			if (!(stack.getItem() instanceof net.minecraft.item.BlockItem b) || !(b.getBlock() instanceof net.minecraft.block.ShulkerBoxBlock)) return;
			lines.removeIf(t -> t.getContent() instanceof net.minecraft.text.TranslatableTextContent tc && tc.getKey().startsWith("item.container."));
		});

		HudElementRegistry.addLast(id("hud"), Modules::render);
		HudElementRegistry.addLast(id("onepixelfire"), (ctx, tick) -> net.lemonclient.mod.module.Visuals.LowFire.drawStrip(ctx));
		net.lemonclient.mod.render.WorldFx.init();
		ServerPin.init();
		// media buttons can be clicked while chat frees the mouse
		net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (screen instanceof net.minecraft.client.gui.screen.TitleScreen && !(screen instanceof net.lemonclient.mod.ui.LemonTitleScreen)) {
				// the vanilla menu was picked: a way back, and Right Shift still opens the Lemon menu
				net.fabricmc.fabric.api.client.screen.v1.Screens.getButtons(screen).add(net.minecraft.client.gui.widget.ButtonWidget.builder(
					net.minecraft.text.Text.literal("Lemon menu"), b -> { net.lemonclient.mod.module.TitleMenu.INSTANCE.setEnabled(true); mc.setScreen(new net.lemonclient.mod.ui.LemonTitleScreen()); })
					.dimensions(4, 4, 80, 20).build());
				net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents.allowKeyPress(screen).register((sc, key) -> {
					if (!menuKey.matchesKey(key)) return true;
					mc.setScreen(new LemonMenuScreen(sc));
					return false;
				});
				return;
			}
			if (!(screen instanceof net.minecraft.client.gui.screen.ChatScreen)) return;
			net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents.allowMouseClick(screen).register((sc, click) ->
				net.lemonclient.mod.module.MediaHud.INSTANCE == null || !net.lemonclient.mod.module.MediaHud.INSTANCE.click(mc, click.x(), click.y()));
		});
		net.lemonclient.mod.render.Extras.init();

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			if (!featuresApplied && client.options != null) { featuresApplied = true; Modules.applyFeatures(); }
			Combat.tick(client);
			if (net.lemonclient.mod.module.MediaHud.INSTANCE != null) net.lemonclient.mod.module.MediaHud.INSTANCE.tick(client);
			if (net.lemonclient.mod.module.Tweaks.SNAPLOOK != null) net.lemonclient.mod.module.Tweaks.SNAPLOOK.tick(client);
			net.lemonclient.mod.render.Extras.tick(client);
			if (net.lemonclient.mod.module.AttackIndicatorHud.INSTANCE != null) net.lemonclient.mod.module.AttackIndicatorHud.INSTANCE.tick(client);
			while (menuKey.wasPressed()) {
				if (client.currentScreen == null) client.setScreen(new LemonMenuScreen(null));
			}
			while (emoteKey.wasPressed()) {
				if (client.currentScreen == null && client.player != null) client.setScreen(new EmoteWheelScreen());
			}
			Emotes.tick(client);
			net.lemonclient.mod.render.HitColorTexture.tick();
			net.lemonclient.mod.render.SkyRenderer.tick(client);
			net.lemonclient.mod.render.WorldFx.tick(client);
		});
	}

	public static MinecraftClient mc() { return MinecraftClient.getInstance(); }
}
