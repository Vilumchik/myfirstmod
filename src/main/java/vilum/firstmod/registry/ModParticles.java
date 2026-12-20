package vilum.firstmod.registry;

import net.fabricmc.fabric.api.particle.v1.FabricParticleTypes;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import vilum.firstmod.Mymod;

/**
 * Custom vanilla-style pixel-art particle types replacing all generic vanilla particles on the Ant Empress & attacks.
 */
public class ModParticles {
	public static final SimpleParticleType ROYAL_SPORE = Registry.register(
			BuiltInRegistries.PARTICLE_TYPE,
			Mymod.id("royal_spore"),
			FabricParticleTypes.simple(true)
	);

	public static final SimpleParticleType ACID_DROPLET = Registry.register(
			BuiltInRegistries.PARTICLE_TYPE,
			Mymod.id("acid_droplet"),
			FabricParticleTypes.simple(true)
	);

	public static final SimpleParticleType CHITIN_SPARK = Registry.register(
			BuiltInRegistries.PARTICLE_TYPE,
			Mymod.id("chitin_spark"),
			FabricParticleTypes.simple(true)
	);

	public static void register() {
		// Triggers static class initialization
	}
}
