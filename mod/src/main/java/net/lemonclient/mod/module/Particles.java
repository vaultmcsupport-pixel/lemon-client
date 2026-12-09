package net.lemonclient.mod.module;

import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.TerrainParticle;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.ParticleTypes;
import java.util.List;
import java.util.Set;

/** Hides particles: all of them, or only the kinds picked. Fewer particles also means more FPS in fights. */
public final class Particles extends Module {
	public static Particles INSTANCE;

	public static final Setting ALL = Module.toggle("all", "Hide every particle", true);
	public static final Setting BREAK = Module.toggle("break", "Block breaking", false);
	public static final Setting SMOKE = Module.toggle("smoke", "Smoke and flames", false);
	public static final Setting HITS = Module.toggle("hits", "Hits and crits", false);
	public static final Setting POTIONS = Module.toggle("potions", "Potion swirls", false);
	public static final Setting WEATHER = Module.toggle("weather", "Rain and drips", false);
	public static final Setting EXPLOSIONS = Module.toggle("explosions", "Explosions", false);

	private static final Set<ParticleType<?>> SMOKES = Set.of(ParticleTypes.SMOKE, ParticleTypes.LARGE_SMOKE, ParticleTypes.FLAME, ParticleTypes.SOUL_FIRE_FLAME,
		ParticleTypes.CAMPFIRE_COSY_SMOKE, ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, ParticleTypes.LAVA, ParticleTypes.SMALL_FLAME, ParticleTypes.WHITE_SMOKE);
	private static final Set<ParticleType<?>> HIT = Set.of(ParticleTypes.CRIT, ParticleTypes.ENCHANTED_HIT, ParticleTypes.DAMAGE_INDICATOR, ParticleTypes.SWEEP_ATTACK);
	private static final Set<ParticleType<?>> POTION = Set.of(ParticleTypes.ENTITY_EFFECT, ParticleTypes.EFFECT, ParticleTypes.INSTANT_EFFECT, ParticleTypes.WITCH);
	private static final Set<ParticleType<?>> RAIN = Set.of(ParticleTypes.RAIN, ParticleTypes.SPLASH, ParticleTypes.DRIPPING_WATER, ParticleTypes.FALLING_WATER,
		ParticleTypes.DRIPPING_LAVA, ParticleTypes.FALLING_LAVA, ParticleTypes.DRIPPING_DRIPSTONE_WATER, ParticleTypes.FALLING_DRIPSTONE_WATER);
	private static final Set<ParticleType<?>> BOOM = Set.of(ParticleTypes.EXPLOSION, ParticleTypes.EXPLOSION_EMITTER);

	Particles() {
		super("particles", "Particles", "Hide every particle, or just the kinds you pick", "sparkles", Category.VISUAL, false);
		INSTANCE = this;
	}

	@Override public List<Setting> settings() { return List.of(ALL, BREAK, SMOKE, HITS, POTIONS, WEATHER, EXPLOSIONS); }

	private static boolean active() { return INSTANCE != null && INSTANCE.enabled(); }

	/** For particles spawned by type (most of them). */
	public static boolean hide(ParticleOptions effect) {
		if (!active()) return false;
		if (INSTANCE.on(ALL)) return true;
		ParticleType<?> t = effect.getType();
		if (INSTANCE.on(BREAK) && (t == ParticleTypes.BLOCK || t == ParticleTypes.BLOCK_CRUMBLE)) return true;
		return INSTANCE.on(SMOKE) && SMOKES.contains(t) || INSTANCE.on(HITS) && HIT.contains(t) || INSTANCE.on(POTIONS) && POTION.contains(t)
			|| INSTANCE.on(WEATHER) && RAIN.contains(t) || INSTANCE.on(EXPLOSIONS) && BOOM.contains(t);
	}

	/** For particles added directly (block breaking adds its pieces this way). */
	public static boolean hide(Particle p) {
		if (!active()) return false;
		return INSTANCE.on(ALL) || INSTANCE.on(BREAK) && p instanceof TerrainParticle;
	}
}
