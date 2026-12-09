package net.lemonclient.mod.mixin;

import net.lemonclient.mod.ServerPin;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.multiplayer.ServerSelectionList;
import net.minecraft.client.multiplayer.ServerData;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A pin beside the pinned server's name, and it stays first: nothing moves above or below it. */
@Mixin(ServerSelectionList.OnlineServerEntry.class)
public abstract class ServerPinEntryMixin {
	@Shadow @Final private ServerData serverData;
	@Shadow @Final private JoinMultiplayerScreen screen;

	@Inject(method = "renderContent", at = @At("TAIL"))
	private void lemon$pinIcon(GuiGraphics ctx, int mouseX, int mouseY, boolean hovered, float delta, CallbackInfo ci) {
		if (!ServerPin.isPinned(serverData)) return;
		var self = (ServerSelectionList.OnlineServerEntry) (Object) this;
		var tr = Minecraft.getInstance().font;
		int x = self.getContentX() + 35 + tr.width(serverData.name) + 5, y = self.getContentY() + 1;
		// a small push pin: round head, short collar, thin needle, tilted like a pinned note
		int head = 0xFFFFD83D, dark = 0xFFB8961C, needle = 0xFFCFCFCF;
		ctx.fill(x + 3, y, x + 7, y + 1, head);
		ctx.fill(x + 2, y + 1, x + 8, y + 4, head);
		ctx.fill(x + 3, y + 4, x + 7, y + 5, dark);
		ctx.fill(x + 1, y + 5, x + 9, y + 6, dark);
		ctx.fill(x + 4, y + 6, x + 6, y + 9, needle);
		if (hovered && mouseX >= x && mouseX < x + 10 && mouseY >= y && mouseY < y + 9)
			ctx.setTooltipForNextFrame(tr, net.minecraft.network.chat.Component.literal("Pinned by Lemon Client"), mouseX, mouseY);
	}

	@Inject(method = "swap", at = @At("HEAD"), cancellable = true)
	private void lemon$stayFirst(int i, int j, CallbackInfo ci) {
		var list = screen.getServers();
		if ((i == 0 || j == 0) && list.size() > 0 && ServerPin.isPinned(list.get(0))) ci.cancel();
	}
}
