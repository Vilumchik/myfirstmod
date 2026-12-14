package vilum.firstmod.worldgen;

import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import vilum.firstmod.Mymod;

public class ModWorldGen {
	public static final Feature<AntHillFeature.Config> ANT_HILL_FEATURE = Registry.register(
			BuiltInRegistries.FEATURE,
			Mymod.id("ant_hill"),
			new AntHillFeature(AntHillFeature.Config.CODEC)
	);

	public static final ResourceKey<PlacedFeature> HARVESTER_ANTHILL_PLACED = ResourceKey.create(
			Registries.PLACED_FEATURE, Mymod.id("harvester_anthill"));
	public static final ResourceKey<PlacedFeature> PHARAOH_ANTHILL_PLACED = ResourceKey.create(
			Registries.PLACED_FEATURE, Mymod.id("pharaoh_anthill"));
	public static final ResourceKey<PlacedFeature> LEAFCUTTER_ANTHILL_PLACED = ResourceKey.create(
			Registries.PLACED_FEATURE, Mymod.id("leafcutter_anthill"));

	public static void register() {
		// Harvester ants (Messor): Plains, Savanna, Desert
		BiomeModifications.addFeature(
				BiomeSelectors.includeByKey(
						Biomes.PLAINS,
						Biomes.SUNFLOWER_PLAINS,
						Biomes.SAVANNA,
						Biomes.SAVANNA_PLATEAU,
						Biomes.WINDSWEPT_SAVANNA,
						Biomes.DESERT
				),
				GenerationStep.Decoration.SURFACE_STRUCTURES,
				HARVESTER_ANTHILL_PLACED
		);

		// Pharaoh ants (Monomorium pharaonis): Warm dry biomes (overlap with Harvester in Desert/Savanna for species competition!)
		BiomeModifications.addFeature(
				BiomeSelectors.includeByKey(
						Biomes.DESERT,
						Biomes.BADLANDS,
						Biomes.ERODED_BADLANDS,
						Biomes.WOODED_BADLANDS,
						Biomes.SAVANNA
				),
				GenerationStep.Decoration.SURFACE_STRUCTURES,
				PHARAOH_ANTHILL_PLACED
		);

		// Leafcutter ants (Atta): Jungles
		BiomeModifications.addFeature(
				BiomeSelectors.includeByKey(
						Biomes.JUNGLE,
						Biomes.SPARSE_JUNGLE,
						Biomes.BAMBOO_JUNGLE
				),
				GenerationStep.Decoration.SURFACE_STRUCTURES,
				LEAFCUTTER_ANTHILL_PLACED
		);
	}
}
