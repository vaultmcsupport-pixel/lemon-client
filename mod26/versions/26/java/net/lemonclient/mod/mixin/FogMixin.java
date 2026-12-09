package net.lemonclient.mod.mixin;

import net.lemonclient.mod.module.Tweaks;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FogType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 26.x: fog distance and colour. setupFog now returns a FogData, so it is edited on the way out. */
@Mixin(FogRenderer.class)
public abstract class FogMixin {
	@Inject(method = "setupFog", at = @At("RETURN"))
	private void lemon$fog(Camera camera, int viewDistance, DeltaTracker tick, float darken, ClientLevel world, CallbackInfoReturnable<FogData> cir) {
		if (!Tweaks.on(Tweaks.FOG)) return;
		FogData d = cir.getReturnValue();
		var fog = Tweaks.FOG;
		FogType sub = camera.getFluidInCamera();
		boolean other = world.dimension() != Level.OVERWORLD;
		var density = switch (sub) {
			case WATER -> Tweaks.Fog.WATER;
			case LAVA -> Tweaks.Fog.LAVA;
			default -> other ? Tweaks.Fog.DIM : Tweaks.Fog.ATMOS;
		};
		float k = fog.stretch(density);
		d.environmentalStart *= k;
		d.environmentalEnd *= k;
		if (sub == FogType.NONE) {
			float b = fog.stretch(Tweaks.Fog.BORDER);
			d.renderDistanceStart *= b;
			d.renderDistanceEnd *= b;
		}
		int col = 0;
		if (sub == FogType.WATER && fog.on(Tweaks.Fog.WATER_ON)) col = fog.colorOf(Tweaks.Fog.WATER_COLOR);
		else if (sub == FogType.NONE && !other && fog.on(Tweaks.Fog.ATMOS_ON)) col = fog.colorOf(Tweaks.Fog.ATMOS_COLOR);
		else if (sub == FogType.NONE && other && fog.on(Tweaks.Fog.DIM_ON)) col = fog.colorOf(Tweaks.Fog.DIM_COLOR);
		if (col != 0) d.color.set(((col >> 16) & 255) / 255f, ((col >> 8) & 255) / 255f, (col & 255) / 255f, d.color.w);
	}
}
