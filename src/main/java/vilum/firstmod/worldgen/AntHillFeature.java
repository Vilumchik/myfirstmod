package vilum.firstmod.worldgen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import vilum.firstmod.colony.AntSpecies;
import vilum.firstmod.colony.ColonyLoyalty;

public class AntHillFeature extends Feature<AntHillFeature.Config> {

	public record Config(AntSpecies species) implements FeatureConfiguration {
		public static final Codec<Config> CODEC = RecordCodecBuilder.create(instance ->
				instance.group(
						StringRepresentable.fromEnum(AntSpecies::values).fieldOf("species").forGetter(Config::species)
				).apply(instance, Config::new)
		);
	}

	public AntHillFeature(Codec<Config> codec) {
		super(codec);
	}

	@Override
	public boolean place(FeaturePlaceContext<Config> context) {
		WorldGenLevel level = context.level();
		BlockPos origin = context.origin();
		AntSpecies species = context.config().species();

		// Ensure we are on solid natural ground (not water, leaves, or mid-air) and have room underground
		BlockPos below = origin.below();
		BlockState ground = level.getBlockState(below);
		if (!isValidGround(ground) || !level.getBlockState(origin).canBeReplaced()) {
			return false;
		}
		if (origin.getY() < level.getMinBuildHeight() + 18) {
			return false;
		}
		// Reject steep cliff edges where terrain drops dramatically nearby
		int minSurroundingY = AntHillStructureBuilder.findMinSurfaceY(level, origin, 6);
		if (origin.getY() - minSurroundingY > 5) {
			return false;
		}
		// Verify underground isn't open water/cave
		if (!level.getFluidState(origin.below(2)).isEmpty()
				|| !level.getFluidState(origin.below(5)).isEmpty()
				|| !level.getFluidState(origin.below(9)).isEmpty()) {
			return false;
		}

		return AntHillStructureBuilder.buildAnthill(level, origin, species, ColonyLoyalty.WILD, null, context.random());
	}

	private boolean isValidGround(BlockState state) {
		return state.is(BlockTags.DIRT)
				|| state.is(BlockTags.SAND)
				|| state.is(BlockTags.TERRACOTTA);
	}
}
