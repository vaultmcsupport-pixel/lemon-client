package net.lemonclient.mod.mixin;

import net.lemonclient.mod.module.Tweaks;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FogType;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

/** Fog customizer: stretches or shrinks each kind of fog and recolours it. */
@Mixin(FogRenderer.class)
public abstract class FogMixin {
	@ModifyArgs(method = "setupFog(Lnet/minecraft/client/Camera;ILnet/minecraft/client/DeltaTracker;FLnet/minecraft/client/multiplayer/ClientLevel;)Lorg/joml/Vector4f;",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/fog/FogRenderer;updateBuffer(Ljava/nio/ByteBuffer;ILorg/joml/Vector4f;FFFFFF)V"))
	private void lemon$fog(Args args, Camera camera, int viewDistance, DeltaTracker tick, float f, ClientLevel world) {
		if (!Tweaks.on(Tweaks.FOG)) return;
		var fog = Tweaks.FOG;
		FogType sub = camera.getFluidInCamera();
		boolean other = world.dimension() != Level.OVERWORLD;
		var density = switch (sub) {
			case WATER -> Tweaks.Fog.WATER;
			case LAVA -> Tweaks.Fog.LAVA;
			default -> other ? Tweaks.Fog.DIM : Tweaks.Fog.ATMOS;
		};
		float k = fog.stretch(density);
		args.set(3, (float) args.get(3) * k);
		args.set(4, (float) args.get(4) * k);
		if (sub == FogType.NONE) {
			float b = fog.stretch(Tweaks.Fog.BORDER);
			args.set(5, (float) args.get(5) * b);
			args.set(6, (float) args.get(6) * b);
		}
		int col = 0;
		if (sub == FogType.WATER && fog.on(Tweaks.Fog.WATER_ON)) col = fog.colorOf(Tweaks.Fog.WATER_COLOR);
		else if (sub == FogType.NONE && !other && fog.on(Tweaks.Fog.ATMOS_ON)) col = fog.colorOf(Tweaks.Fog.ATMOS_COLOR);
		else if (sub == FogType.NONE && other && fog.on(Tweaks.Fog.DIM_ON)) col = fog.colorOf(Tweaks.Fog.DIM_COLOR);
		if (col != 0) {
			Vector4f v = args.get(2);
			args.set(2, new Vector4f(((col >> 16) & 255) / 255f, ((col >> 8) & 255) / 255f, (col & 255) / 255f, v.w));
		}
	}
}
