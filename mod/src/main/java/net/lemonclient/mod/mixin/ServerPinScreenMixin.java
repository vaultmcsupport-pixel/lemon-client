package net.lemonclient.mod.mixin;

import net.lemonclient.mod.ServerPin;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerServerListWidget;
import net.minecraft.client.gui.widget.ButtonWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The pinned server cannot be deleted or edited from the list. */
@Mixin(MultiplayerScreen.class)
public abstract class ServerPinScreenMixin {
	@Shadow private ButtonWidget buttonEdit;
	@Shadow private ButtonWidget buttonDelete;
	@Shadow protected MultiplayerServerListWidget serverListWidget;

	@Inject(method = "updateButtonActivationStates", at = @At("TAIL"))
	private void lemon$lock(CallbackInfo ci) {
		if (serverListWidget.getSelectedOrNull() instanceof MultiplayerServerListWidget.ServerEntry e && ServerPin.isPinned(e.getServer())) {
			buttonEdit.active = false;
			buttonDelete.active = false;
		}
	}
}
