package net.lemonclient.mod.mixin;

import net.lemonclient.mod.module.Visuals;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.OptionInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Zoom: scrolling while zoomed changes the zoom instead of the hotbar, and aiming slows down with it. */
@Mixin(MouseHandler.class)
public abstract class ZoomMouseMixin {
	@Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
	private void lemon$zoomScroll(long window, double h, double v, CallbackInfo ci) {
		if (Visuals.ZOOM != null && Visuals.ZOOM.active() && v != 0) { Visuals.ZOOM.scroll(v); ci.cancel(); }
	}

	@Redirect(method = "turnPlayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/OptionInstance;get()Ljava/lang/Object;", ordinal = 0))
	private Object lemon$zoomSensitivity(OptionInstance<?> option) {
		Object v = option.get();
		if (Visuals.ZOOM != null && v instanceof Double d) return Visuals.ZOOM.sensitivity(d);
		return v;
	}
}
