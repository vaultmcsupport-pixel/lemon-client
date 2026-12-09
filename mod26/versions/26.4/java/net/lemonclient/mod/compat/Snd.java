package net.lemonclient.mod.compat;

import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;

/** 26.4 mixes plain sound events and holders: these accept either. */
public final class Snd {
	private Snd() {}
	public static SoundEvent ev(SoundEvent e) { return e; }
	public static SoundEvent ev(Holder<SoundEvent> h) { return h.value(); }
	public static Holder<SoundEvent> h(SoundEvent e) { return Holder.direct(e); }
	public static Holder<SoundEvent> h(Holder<SoundEvent> h) { return h; }
}
