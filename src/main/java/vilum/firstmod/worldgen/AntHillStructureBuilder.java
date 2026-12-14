package vilum.firstmod.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jetbrains.annotations.Nullable;
import vilum.firstmod.block.AntBroodBlock;
import vilum.firstmod.block.entity.AntMoundBlockEntity;
import vilum.firstmod.colony.AntSpecies;
import vilum.firstmod.colony.ColonyLoyalty;
import vilum.firstmod.registry.ModBlocks;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Builds realistic multi-sized anthills (SMALL = 5 rooms, MEDIUM = 9 rooms, LARGE = 14 rooms):
 * - Narrow 1x1 ant tunnels connecting every room cleanly (NO giant 2x3 caves!)
 * - Computes minimum local terrain height across the entire footprint so underground chambers
 *   and soil shells NEVER poke above ground even on slopes or hills!
 * - Strict 3-pass carving (collect air -> wrap soil shell underground -> carve air -> place contents)
 *   so no chamber wall can ever block a tunnel.
 */
public class AntHillStructureBuilder {

	private enum ChamberKind { QUEEN, NURSERY, FOOD, TRASH, GUARD }

	private record ChamberDef(BlockPos pos, int rx, int height, int rz, ChamberKind kind) {
	}

	public static BlockState getMoundBlockForSpecies(AntSpecies species) {
		return switch (species) {
			case HARVESTER -> ModBlocks.HARVESTER_MOUND.defaultBlockState();
			case PHARAOH -> ModBlocks.PHARAOH_MOUND.defaultBlockState();
			case LEAFCUTTER -> ModBlocks.LEAFCUTTER_MOUND.defaultBlockState();
		};
	}

	private static BlockState getSurfaceAccentForSpecies(AntSpecies species) {
		return switch (species) {
			case HARVESTER -> Blocks.COARSE_DIRT.defaultBlockState();
			case PHARAOH -> Blocks.SAND.defaultBlockState();
			case LEAFCUTTER -> Blocks.PODZOL.defaultBlockState();
		};
	}

	public static int findMinSurfaceY(WorldGenLevel level, BlockPos center, int radius) {
		int minY = center.getY();
		for (int dx = -radius; dx <= radius; dx += 2) {
			for (int dz = -radius; dz <= radius; dz += 2) {
				int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, center.getX() + dx, center.getZ() + dz);
				if (y < minY) {
					minY = y;
				}
			}
		}
		return minY;
	}

	public static boolean buildAnthill(WorldGenLevel level, BlockPos surfacePos, AntSpecies species,
									   ColonyLoyalty loyalty, @Nullable UUID ownerUuid, RandomSource random) {
		AntHillSize size = (loyalty == ColonyLoyalty.PLAYER_ANTHILL)
				? AntHillSize.SMALL
				: AntHillSize.pickRandom(random);
		return buildAnthill(level, surfacePos, species, loyalty, ownerUuid, size, random);
	}

	public static boolean buildAnthill(WorldGenLevel level, BlockPos surfacePos, AntSpecies species,
									   ColonyLoyalty loyalty, @Nullable UUID ownerUuid,
									   AntHillSize size, RandomSource random) {
		BlockState soil = ModBlocks.ANT_SOIL.defaultBlockState();
		BlockState accent = getSurfaceAccentForSpecies(species);
		BlockState foodBlock = (species == AntSpecies.LEAFCUTTER)
				? ModBlocks.ANT_FUNGUS.defaultBlockState()
				: ModBlocks.ANT_FOOD_STORAGE.defaultBlockState();

		int footprintRadius = switch (size) {
			case SMALL -> 6;
			case MEDIUM -> 8;
			case LARGE -> 10;
		};

		// CRITICAL: Always place the top underground tier safely below the LOWEST terrain point in the footprint!
		// This guarantees underground chambers & soil shells NEVER spawn above ground on slopes/hills.
		int minTerrainY = findMinSurfaceY(level, surfacePos, footprintRadius);
		int topTierY = Math.min(surfacePos.getY() - 3, minTerrainY - 3);
		int minAllowedY = level.getMinBuildHeight() + 14;
		if (topTierY < minAllowedY) {
			return false;
		}

		// Subtle flat surface dirt/accent scatter embedded INTO existing ground (never protruding!)
		int surfaceScatter = size == AntHillSize.LARGE ? 2 : 1;
		for (int dx = -surfaceScatter; dx <= surfaceScatter; dx++) {
			for (int dz = -surfaceScatter; dz <= surfaceScatter; dz++) {
				if ((dx != 0 || dz != 0) && random.nextFloat() < 0.65f) {
					int gy = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, surfacePos.getX() + dx, surfacePos.getZ() + dz) - 1;
					BlockPos gp = new BlockPos(surfacePos.getX() + dx, gy, surfacePos.getZ() + dz);
					if (!level.getBlockState(gp).isAir()) {
						level.setBlock(gp, random.nextBoolean() ? soil : accent, Block.UPDATE_CLIENTS);
					}
				}
			}
		}

		Set<BlockPos> airCells = new HashSet<>();
		List<ChamberDef> chambers = new ArrayList<>();

		BlockPos primaryQueen;
		BlockPos primaryNursery;
		BlockPos primaryFood;
		BlockPos primaryTrash;

		int cx = surfacePos.getX();
		int cz = surfacePos.getZ();

		if (size == AntHillSize.SMALL) {
			// SMALL: 5 cozy chambers on 1 tier, connected by narrow 1x1 ant tunnels
			BlockPos hub = new BlockPos(cx, topTierY, cz);
			addVerticalShaft(airCells, surfacePos.below(), topTierY);
			airCells.add(hub);

			primaryNursery = new BlockPos(cx + 4, topTierY, cz);
			primaryFood = new BlockPos(cx - 4, topTierY, cz);
			primaryTrash = new BlockPos(cx, topTierY, cz + 4);
			primaryQueen = new BlockPos(cx, topTierY - 2, cz - 4);
			BlockPos pantry2 = new BlockPos(cx + 4, topTierY, cz - 4);

			chambers.add(new ChamberDef(primaryNursery, 1, 1, 1, ChamberKind.NURSERY));
			chambers.add(new ChamberDef(primaryFood, 1, 1, 1, ChamberKind.FOOD));
			chambers.add(new ChamberDef(primaryTrash, 1, 1, 1, ChamberKind.TRASH));
			chambers.add(new ChamberDef(primaryQueen, 1, 2, 1, ChamberKind.QUEEN));
			chambers.add(new ChamberDef(pantry2, 1, 1, 1, ChamberKind.FOOD));

			addNarrowTunnel(airCells, hub, primaryNursery);
			addNarrowTunnel(airCells, hub, primaryFood);
			addNarrowTunnel(airCells, hub, primaryTrash);
			addNarrowTunnel(airCells, hub, primaryQueen);
			addNarrowTunnel(airCells, primaryNursery, pantry2);
		} else if (size == AntHillSize.MEDIUM) {
			// MEDIUM: 9 chambers across 2 underground tiers, all connected by 1x1 tunnels
			int t1 = topTierY;
			int t2 = topTierY - 4;
			BlockPos hub1 = new BlockPos(cx, t1, cz);
			BlockPos hub2 = new BlockPos(cx, t2, cz - 1);

			addVerticalShaft(airCells, surfacePos.below(), t1);
			airCells.add(hub1);
			airCells.add(hub2);

			// Tier 1 (5 rooms)
			primaryNursery = new BlockPos(cx + 5, t1, cz);
			primaryFood = new BlockPos(cx - 5, t1, cz);
			primaryTrash = new BlockPos(cx, t1, cz + 5);
			BlockPos guard1 = new BlockPos(cx, t1, cz - 5);
			BlockPos food2 = new BlockPos(cx - 5, t1, cz + 5);

			chambers.add(new ChamberDef(primaryNursery, 1, 1, 1, ChamberKind.NURSERY));
			chambers.add(new ChamberDef(primaryFood, 1, 1, 1, ChamberKind.FOOD));
			chambers.add(new ChamberDef(primaryTrash, 1, 1, 1, ChamberKind.TRASH));
			chambers.add(new ChamberDef(guard1, 1, 1, 1, ChamberKind.GUARD));
			chambers.add(new ChamberDef(food2, 1, 1, 1, ChamberKind.FOOD));

			addNarrowTunnel(airCells, hub1, primaryNursery);
			addNarrowTunnel(airCells, hub1, primaryFood);
			addNarrowTunnel(airCells, hub1, primaryTrash);
			addNarrowTunnel(airCells, hub1, guard1);
			addNarrowTunnel(airCells, primaryFood, food2);

			// Sloped 1x1 tunnel down to Tier 2
			addNarrowTunnel(airCells, hub1, hub2);

			// Tier 2 (4 rooms)
			primaryQueen = new BlockPos(cx, t2, cz - 6);
			BlockPos nursery2 = new BlockPos(cx + 5, t2, cz - 1);
			BlockPos food3 = new BlockPos(cx - 5, t2, cz - 1);
			BlockPos trash2 = new BlockPos(cx, t2, cz + 4);

			chambers.add(new ChamberDef(primaryQueen, 1, 2, 1, ChamberKind.QUEEN));
			chambers.add(new ChamberDef(nursery2, 1, 1, 1, ChamberKind.NURSERY));
			chambers.add(new ChamberDef(food3, 1, 1, 1, ChamberKind.FOOD));
			chambers.add(new ChamberDef(trash2, 1, 1, 1, ChamberKind.TRASH));

			addNarrowTunnel(airCells, hub2, primaryQueen);
			addNarrowTunnel(airCells, hub2, nursery2);
			addNarrowTunnel(airCells, hub2, food3);
			addNarrowTunnel(airCells, hub2, trash2);
		} else {
			// LARGE: 14 chambers across 3 underground tiers, rich realistic labyrinth of 1x1 ant tunnels!
			int t1 = topTierY;
			int t2 = topTierY - 4;
			int t3 = topTierY - 8;

			BlockPos hub1 = new BlockPos(cx, t1, cz);
			BlockPos hub2 = new BlockPos(cx + 1, t2, cz);
			BlockPos hub3 = new BlockPos(cx, t3, cz - 1);

			addVerticalShaft(airCells, surfacePos.below(), t1);
			airCells.add(hub1);
			airCells.add(hub2);
			airCells.add(hub3);

			// Tier 1 (5 rooms)
			BlockPos guard1 = new BlockPos(cx, t1, cz - 5);
			primaryFood = new BlockPos(cx - 5, t1, cz);
			BlockPos food2 = new BlockPos(cx + 5, t1, cz);
			primaryTrash = new BlockPos(cx, t1, cz + 5);
			primaryNursery = new BlockPos(cx + 5, t1, cz - 5);

			chambers.add(new ChamberDef(guard1, 1, 1, 1, ChamberKind.GUARD));
			chambers.add(new ChamberDef(primaryFood, 1, 1, 1, ChamberKind.FOOD));
			chambers.add(new ChamberDef(food2, 1, 1, 1, ChamberKind.FOOD));
			chambers.add(new ChamberDef(primaryTrash, 1, 1, 1, ChamberKind.TRASH));
			chambers.add(new ChamberDef(primaryNursery, 1, 1, 1, ChamberKind.NURSERY));

			addNarrowTunnel(airCells, hub1, guard1);
			addNarrowTunnel(airCells, hub1, primaryFood);
			addNarrowTunnel(airCells, hub1, food2);
			addNarrowTunnel(airCells, hub1, primaryTrash);
			addNarrowTunnel(airCells, food2, primaryNursery);
			addNarrowTunnel(airCells, guard1, primaryNursery);

			// Tier 2 (5 rooms)
			addNarrowTunnel(airCells, hub1, hub2);
			BlockPos nursery2 = new BlockPos(cx + 6, t2, cz);
			BlockPos nursery3 = new BlockPos(cx + 5, t2, cz + 5);
			BlockPos food3 = new BlockPos(cx - 5, t2, cz);
			BlockPos guard2 = new BlockPos(cx, t2, cz - 5);
			BlockPos trash2 = new BlockPos(cx - 4, t2, cz + 5);

			chambers.add(new ChamberDef(nursery2, 1, 1, 1, ChamberKind.NURSERY));
			chambers.add(new ChamberDef(nursery3, 1, 1, 1, ChamberKind.NURSERY));
			chambers.add(new ChamberDef(food3, 1, 1, 1, ChamberKind.FOOD));
			chambers.add(new ChamberDef(guard2, 1, 1, 1, ChamberKind.GUARD));
			chambers.add(new ChamberDef(trash2, 1, 1, 1, ChamberKind.TRASH));

			addNarrowTunnel(airCells, hub2, nursery2);
			addNarrowTunnel(airCells, nursery2, nursery3);
			addNarrowTunnel(airCells, hub2, food3);
			addNarrowTunnel(airCells, hub2, guard2);
			addNarrowTunnel(airCells, food3, trash2);
			addNarrowTunnel(airCells, nursery3, trash2);

			// Tier 3 (4 deep royal rooms)
			addNarrowTunnel(airCells, hub2, hub3);
			primaryQueen = new BlockPos(cx, t3, cz - 6);
			BlockPos nursery4 = new BlockPos(cx + 5, t3, cz - 1);
			BlockPos food4 = new BlockPos(cx - 5, t3, cz - 1);
			BlockPos trash3 = new BlockPos(cx, t3, cz + 4);

			chambers.add(new ChamberDef(primaryQueen, 1, 2, 1, ChamberKind.QUEEN));
			chambers.add(new ChamberDef(nursery4, 1, 1, 1, ChamberKind.NURSERY));
			chambers.add(new ChamberDef(food4, 1, 1, 1, ChamberKind.FOOD));
			chambers.add(new ChamberDef(trash3, 1, 1, 1, ChamberKind.TRASH));

			addNarrowTunnel(airCells, hub3, primaryQueen);
			addNarrowTunnel(airCells, hub3, nursery4);
			addNarrowTunnel(airCells, hub3, food4);
			addNarrowTunnel(airCells, hub3, trash3);
		}

		// Add every chamber's compact air volume
		for (ChamberDef ch : chambers) {
			addCompactRoom(airCells, ch.pos(), ch.rx(), ch.height(), ch.rz());
		}

		// PASS 2A: Wrap air cells in packed AntSoilBlock ONLY strictly underground (below local terrain surface!)
		Set<BlockPos> wallCells = new HashSet<>();
		for (BlockPos air : airCells) {
			for (int dx = -1; dx <= 1; dx++) {
				for (int dy = -1; dy <= 1; dy++) {
					for (int dz = -1; dz <= 1; dz++) {
						BlockPos neighbor = air.offset(dx, dy, dz);
						if (!airCells.contains(neighbor) && !neighbor.equals(surfacePos)) {
							int localGroundY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, neighbor.getX(), neighbor.getZ());
							if (neighbor.getY() < localGroundY) {
								wallCells.add(neighbor);
							}
						}
					}
				}
			}
		}
		for (BlockPos wall : wallCells) {
			level.setBlock(wall, soil, Block.UPDATE_CLIENTS);
		}

		// PASS 2B: Carve EVERY interior cell as AIR so all 1x1 tunnels & chambers are 100% open!
		for (BlockPos air : airCells) {
			if (!air.equals(surfacePos)) {
				level.setBlock(air, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
			}
		}

		// PASS 3: Place small compact surface AntMoundBlock & populate EVERY chamber!
		level.setBlock(surfacePos, getMoundBlockForSpecies(species), Block.UPDATE_CLIENTS);

		for (ChamberDef ch : chambers) {
			switch (ch.kind()) {
				case NURSERY -> {
					placeIfAir(level, ch.pos(), ModBlocks.ANT_BROOD.defaultBlockState().setValue(AntBroodBlock.STAGE, random.nextInt(3)));
					placeIfAir(level, ch.pos().north(), ModBlocks.ANT_BROOD.defaultBlockState().setValue(AntBroodBlock.STAGE, random.nextInt(2)));
				}
				case FOOD -> {
					placeIfAir(level, ch.pos(), foodBlock);
					if (random.nextBoolean()) {
						placeIfAir(level, ch.pos().east(), foodBlock);
					}
				}
				case TRASH -> {
					placeIfAir(level, ch.pos(), ModBlocks.ANT_TRASH.defaultBlockState());
				}
				default -> { }
			}
		}

		if (level.getBlockEntity(surfacePos) instanceof AntMoundBlockEntity moundBe) {
			moundBe.configureStructure(loyalty, ownerUuid, size, primaryQueen, primaryNursery, primaryFood, primaryTrash);
		}
		return true;
	}

	private static void addVerticalShaft(Set<BlockPos> airCells, BlockPos top, int bottomY) {
		for (int y = top.getY(); y >= bottomY; y--) {
			airCells.add(new BlockPos(top.getX(), y, top.getZ()));
		}
	}

	private static void addCompactRoom(Set<BlockPos> airCells, BlockPos floorCenter, int rx, int height, int rz) {
		for (int dx = -rx; dx <= rx; dx++) {
			for (int dz = -rz; dz <= rz; dz++) {
				// Round corners on 3x3 rooms so chambers feel organic & cozy instead of boxy halls
				if (Math.abs(dx) == rx && Math.abs(dz) == rz && rx >= 1 && rz >= 1) {
					continue;
				}
				for (int dy = 0; dy < height; dy++) {
					airCells.add(floorCenter.offset(dx, dy, dz));
				}
			}
		}
	}

	/**
	 * Carves a strictly narrow 1x1 ant tunnel (never 2x3!).
	 * Only adds 1-block diagonal step clearance when changing elevation so ants move smoothly between tiers.
	 */
	private static void addNarrowTunnel(Set<BlockPos> airCells, BlockPos from, BlockPos to) {
		int x = from.getX();
		int y = from.getY();
		int z = from.getZ();

		int maxSteps = Math.abs(to.getX() - x) + Math.abs(to.getY() - y) + Math.abs(to.getZ() - z) + 4;
		for (int i = 0; i <= maxSteps; i++) {
			airCells.add(new BlockPos(x, y, z));
			if (x == to.getX() && y == to.getY() && z == to.getZ()) {
				break;
			}

			int remHoriz = Math.abs(to.getX() - x) + Math.abs(to.getZ() - z);
			int remVert = Math.abs(to.getY() - y);

			if (x != to.getX()) {
				x += Integer.compare(to.getX(), x);
			} else if (z != to.getZ()) {
				z += Integer.compare(to.getZ(), z);
			}

			if (y != to.getY() && (remHoriz == 0 || remVert >= remHoriz)) {
				// Step clearance so ants can climb up/down 1-block stairs cleanly
				airCells.add(new BlockPos(x, y, z));
				y += Integer.compare(to.getY(), y);
			}
		}
	}

	private static void placeIfAir(WorldGenLevel level, BlockPos pos, BlockState state) {
		if (level.getBlockState(pos).isAir()) {
			level.setBlock(pos, state, Block.UPDATE_CLIENTS);
		}
	}
}
