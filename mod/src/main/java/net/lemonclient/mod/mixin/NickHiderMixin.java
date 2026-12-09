package net.lemonclient.mod.mixin;

import net.lemonclient.mod.module.Tweaks;
import net.minecraft.text.TextVisitFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Nick hider: names are swapped as text is laid out, so chat, tab, name tags and the scoreboard all follow. */
@Mixin(TextVisitFactory.class)
public abstract class NickHiderMixin {
	@ModifyVariable(method = "visitFormatted(Ljava/lang/String;ILnet/minecraft/text/Style;Lnet/minecraft/text/Style;Lnet/minecraft/text/CharacterVisitor;)Z", at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private static String lemon$formatted(String text) { return Tweaks.NICK == null ? text : Tweaks.NICK.apply(text); }

	@ModifyVariable(method = "visitForwards", at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private static String lemon$forwards(String text) { return Tweaks.NICK == null ? text : Tweaks.NICK.apply(text); }

	@ModifyVariable(method = "visitBackwards", at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private static String lemon$backwards(String text) { return Tweaks.NICK == null ? text : Tweaks.NICK.apply(text); }
}
