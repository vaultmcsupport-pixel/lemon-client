package net.lemonclient.mod.mixin;

import net.lemonclient.mod.ServerPin;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.multiplayer.ServerSelectionList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The pinned server cannot be deleted or edited from the list. */
@Mixin(JoinMultiplayerScreen.class)
public abstract class ServerPinScreenMixin {
	@Shadow private Button editButton;
	@Shadow private Button deleteButton;
	@Shadow protected ServerSelectionList serverSelectionList;

	@Inject(method = "onSelectedChange", at = @At("TAIL"))
	private void lemon$lock(CallbackInfo ci) {
		if (serverSelectionList.getSelected() instanceof ServerSelectionList.OnlineServerEntry e && ServerPin.isPinned(e.getServerData())) {
			editButton.active = false;
			deleteButton.active = false;
		}
	}
}
