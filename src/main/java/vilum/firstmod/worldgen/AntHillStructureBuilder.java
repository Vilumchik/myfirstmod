package vilum.firstmod.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import vilum.firstmod.block.AntBroodBlock;
import vilum.firstmod.block.entity.AntMoundBlockEntity;
import vilum.firstmod.colony.AntSpecies;
import vilum.firstmod.colony.ColonyLoyalty;
import vilum.firstmod.registry.ModBlocks;

import java.util.UUID;

/**
 * Carves a compact, realistic anthill:
 * - Small 1-block surface mound on top
 * - Vertical entrance shaft leading down to a compact underground hub
 * - 4 real-life chambers:
 *   1. Royal / Queen's Chamber (deepest)
 *   2. Nursery / Brood Chamber (with visible Eggs/Larvae/Pupae blocks)
 *   3. Food Chamber / Granary (or Fungus Garden for Leafcutter ants!)
 *   4. Trash / Refuse Chamber (with AntTrashBlock)
 */
public class AntHillStructureBuilder {

	public static BlockState getMoundBlockForSpecies(AntSpecies species) {
		return switch (species) {
			case HARVESTER -> ModBlocks.HARVESTER_MOUND.defaultBlockState();
			case PHARAOH -> ModBlocks.PHARAOH_MOUND.defaultBlockState();
			case LEAFCUTTER -> ModBlocks.LEAFCUTTER_MOUND.defaultBlockState();
		};
	}

	public static boolean buildAnthill(WorldGenLevel level, BlockPos surfacePos, AntSpecies species,
									   ColonyLoyalty loyalty, @Nullable UUID ownerUuid, RandomSource random) {
		BlockState soil = ModBlocks.ANT_SOIL.defaultBlockState();
		BlockState air = Blocks.AIR.defaultBlockState();

		// 1. Place small surface mound at surfacePos & subtle ant soil base underneath
		level.setBlock(surfacePos, getMoundBlockForSpecies(species), Block.UPDATE_CLIENTS);
		level.setBlock(surfacePos.below(1), air, Block.UPDATE_CLIENTS);
		level.setBlock(surfacePos.below(2), air, Block.UPDATE_CLIENTS);
		level.setBlock(surfacePos.below(3), air, Block.UPDATE_CLIENTS);

		// Surround shaft with packed ant soil
		for (int dy = -1; dy >= -3; dy--) {
			BlockPos shaft = surfacePos.offset(0, dy, 0);
			setIfSolidOrAir(level, shaft.north(), soil);
			setIfSolidOrAir(level, shaft.south(), soil);
			setIfSolidOrAir(level, shaft.east(), soil);
			setIfSolidOrAir(level, shaft.west(), soil);
		}

		// 2. Central small hub at y - 3 (1 block wide cross-tunnel)
		BlockPos hub = surfacePos.offset(0, -3, 0);
		carveTunnel(level, hub, hub.offset(3, 0, 0), soil);   // East -> Nursery
		carveTunnel(level, hub, hub.offset(-3, 0, 0), soil);  // West -> Food / Fungus
		carveTunnel(level, hub, hub.offset(0, 0, 3), soil);   // South -> Trash

		// 3. Nursery Chamber (Ясла) at (+3, -3, 0)
		BlockPos nursery = surfacePos.offset(3, -3, 0);
		carveSmallChamber(level, nursery, soil);
		level.setBlock(nursery, ModBlocks.ANT_BROOD.defaultBlockState().setValue(AntBroodBlock.STAGE, 1), Block.UPDATE_CLIENTS);
		level.setBlock(nursery.north(), ModBlocks.ANT_BROOD.defaultBlockState().setValue(AntBroodBlock.STAGE, 0), Block.UPDATE_CLIENTS);

		// 4. Food Chamber / Fungus Garden (Комора / Грибний сад) at (-3, -3, 0)
		BlockPos food = surfacePos.offset(-3, -3, 0);
		carveSmallChamber(level, food, soil);
		BlockState foodBlock = species == AntSpecies.LEAFCUTTER
				? ModBlocks.ANT_FUNGUS.defaultBlockState()
				: ModBlocks.ANT_FOOD_STORAGE.defaultBlockState();
		level.setBlock(food, foodBlock, Block.UPDATE_CLIENTS);
		if (species == AntSpecies.LEAFCUTTER) {
			level.setBlock(food.north(), foodBlock, Block.UPDATE_CLIENTS);
		}

		// 5. Trash Chamber (Смітник) at (0, -3, +3)
		BlockPos trash = surfacePos.offset(0, -3, 3);
		carveSmallChamber(level, trash, soil);
		level.setBlock(trash, ModBlocks.ANT_TRASH.defaultBlockState(), Block.UPDATE_CLIENTS);

		// 6. Queen's Royal Chamber (Королівська камера) deepest at (0, -4, 0)
		BlockPos queenChamber = surfacePos.offset(0, -4, 0);
		carveSmallChamber(level, queenChamber, soil);
		// Keep vertical drop connecting hub to queen chamber open
		level.setBlock(hub, air, Block.UPDATE_CLIENTS);
		level.setBlock(queenChamber, air, Block.UPDATE_CLIENTS);
		level.setBlock(queenChamber.above(), air, Block.UPDATE_CLIENTS);

		// 7. Configure AntMoundBlockEntity for player-founded colonies (worldgen colonies default to WILD)
		if (level instanceof ServerLevel && level.getBlockEntity(surfacePos) instanceof AntMoundBlockEntity moundBe) {
			moundBe.configureFounding(loyalty, ownerUuid, null);
		}
		return true;
	}

	private static void carveTunnel(WorldGenLevel level, BlockPos from, BlockPos to, BlockState wall) {
		int minX = Math.min(from.getX(), to.getX());
		int maxX = Math.max(from.getX(), to.getX());
		int minZ = Math.min(from.getZ(), to.getZ());
		int maxZ = Math.max(from.getZ(), to.getZ());
		int y = from.getY();

		for (int x = minX; x <= maxX; x++) {
			for (int z = minZ; z <= maxZ; z++) {
				BlockPos p = new BlockPos(x, y, z);
				level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
				// Floor and ceiling
				level.setBlock(p.below(), wall, Block.UPDATE_CLIENTS);
				level.setBlock(p.above(), wall, Block.UPDATE_CLIENTS);
			}
		}
	}

	private static void carveSmallChamber(WorldGenLevel level, BlockPos center, BlockState wall) {
		// Compact 3x2x3 inner shell: 2x1x2 air interior wrapped by AntSoilBlock walls
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				for (int dy = -1; dy <= 1; dy++) {
					BlockPos p = center.offset(dx, dy, dz);
					boolean isFloorOrCeiling = (dy == -1 || dy == 1);
					boolean isInterior = (dy == 0 && dx >= -1 && dx <= 0 && dz >= -1 && dz <= 0) || (dy == 0 && dx == 0 && dz == 0);
					if (isFloorOrCeiling) {
						level.setBlock(p, wall, Block.UPDATE_CLIENTS);
					} else if (isInterior) {
						level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
					} else if (level.getBlockState(p).isAir()) {
						// Preserve connecting tunnels
					} else {
						level.setBlock(p, wall, Block.UPDATE_CLIENTS);
					}
				}
			}
		}
	}

	private static void setIfSolidOrAir(WorldGenLevel level, BlockPos pos, BlockState state) {
		if (!level.getBlockState(pos).is(ModBlocks.ANT_MOUND_BLOCKS_TAG)) {
			level.setBlock(pos, state, Block.UPDATE_CLIENTS);
		}
	}
}
