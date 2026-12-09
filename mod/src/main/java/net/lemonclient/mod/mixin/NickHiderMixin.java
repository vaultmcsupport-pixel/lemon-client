package net.lemonclient.mod.mixin;

import net.lemonclient.mod.module.Tweaks;
import net.minecraft.util.StringDecomposer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Nick hider: names are swapped as text is laid out, so chat, tab, name tags and the scoreboard all follow. */
@Mixin(StringDecomposer.class)
public abstract class NickHiderMixin {
	@ModifyVariable(method = "iterateFormatted(Ljava/lang/String;ILnet/minecraft/network/chat/Style;Lnet/minecraft/network/chat/Style;Lnet/minecraft/util/FormattedCharSink;)Z", at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private static String lemon$formatted(String text) { return Tweaks.NICK == null ? text : Tweaks.NICK.apply(text); }

	@ModifyVariable(method = "iterate", at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private static String lemon$forwards(String text) { return Tweaks.NICK == null ? text : Tweaks.NICK.apply(text); }

	@ModifyVariable(method = "iterateBackwards", at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private static String lemon$backwards(String text) { return Tweaks.NICK == null ? text : Tweaks.NICK.apply(text); }
}
