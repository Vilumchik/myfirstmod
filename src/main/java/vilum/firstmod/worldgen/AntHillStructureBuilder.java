package vilum.firstmod.worldgen;

import net.minecraft.core.BlockPos;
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

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Builds realistic multi-sized anthills (SMALL, MEDIUM, LARGE) using a strict 3-pass carving algorithm:
 *   Pass 1: Collect all air volume positions (shafts, tunnels, chambers) in a Set<BlockPos>.
 *   Pass 2: Wrap the entire air volume in a 1-block shell of packed AntSoilBlock, then carve EVERY air cell as AIR.
 *           Because carving happens AFTER wrapping, NO chamber wall can EVER seal off a tunnel!
 *   Pass 3: Place surface mound/hillock, chamber contents (Brood, Food/Fungus, Trash), and configure AntMoundBlockEntity.
 */
public class AntHillStructureBuilder {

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

		// Determine mound apex (slightly elevated hillock for MEDIUM and LARGE anthills)
		int hillHeight = switch (size) {
			case SMALL -> 0;
			case MEDIUM -> 1;
			case LARGE -> 2;
		};
		BlockPos moundPos = surfacePos.above(hillHeight);

		// Build natural surface hillock base BEFORE underground carving
		buildSurfaceHillock(level, surfacePos, size, soil, accent, random);

		Set<BlockPos> airCells = new HashSet<>();

		BlockPos queenChamber;
		BlockPos nurseryChamber;
		BlockPos foodChamber;
		BlockPos trashChamber;

		if (size == AntHillSize.SMALL) {
			// Compact 1-tier anthill with clear 2-block-tall open tunnels connecting all 4 chambers
			BlockPos hub = surfacePos.offset(0, -4, 0);
			nurseryChamber = surfacePos.offset(4, -4, 0);
			foodChamber = surfacePos.offset(-4, -4, 0);
			trashChamber = surfacePos.offset(0, -4, 4);
			queenChamber = surfacePos.offset(0, -5, -4);

			// Vertical entry shaft from below mound down to hub
			addVerticalShaft(airCells, moundPos.below(), hub.getY(), 0);
			// Hub room (3x2x3)
			addRoom(airCells, hub, 1, 2, 1);

			// 4 spacious chambers (3x2x3)
			addRoom(airCells, nurseryChamber, 1, 2, 1);
			addRoom(airCells, foodChamber, 1, 2, 1);
			addRoom(airCells, trashChamber, 1, 2, 1);
			addRoom(airCells, queenChamber, 1, 2, 1);

			// Guaranteed 2-block-tall tunnels from hub to every chamber!
			addTunnel(airCells, hub, nurseryChamber);
			addTunnel(airCells, hub, foodChamber);
			addTunnel(airCells, hub, trashChamber);
			addTunnel(airCells, hub, queenChamber);
		} else if (size == AntHillSize.MEDIUM) {
			// 2-tier mature anthill with 6 interconnected chambers & sloped staircase tunnels
			BlockPos upperHub = surfacePos.offset(0, -4, 0);
			nurseryChamber = surfacePos.offset(5, -4, 0);
			foodChamber = surfacePos.offset(-5, -4, 0);
			trashChamber = surfacePos.offset(0, -4, 5);
			BlockPos guardChamber = surfacePos.offset(0, -4, -4);

			BlockPos lowerHub = surfacePos.offset(0, -8, -2);
			queenChamber = surfacePos.offset(0, -8, -7);
			BlockPos nursery2 = surfacePos.offset(5, -8, -2);
			BlockPos food2 = surfacePos.offset(-5, -8, -2);

			addVerticalShaft(airCells, moundPos.below(), upperHub.getY(), 0);
			addRoom(airCells, upperHub, 1, 2, 1);

			// Upper tier rooms
			addRoom(airCells, nurseryChamber, 2, 2, 1);
			addRoom(airCells, foodChamber, 2, 2, 1);
			addRoom(airCells, trashChamber, 1, 2, 1);
			addRoom(airCells, guardChamber, 1, 2, 1);

			addTunnel(airCells, upperHub, nurseryChamber);
			addTunnel(airCells, upperHub, foodChamber);
			addTunnel(airCells, upperHub, trashChamber);
			addTunnel(airCells, upperHub, guardChamber);

			// Sloped tunnel connecting upper tier -> lower tier
			addTunnel(airCells, upperHub, lowerHub);

			// Lower tier rooms
			addRoom(airCells, lowerHub, 1, 2, 1);
			addRoom(airCells, queenChamber, 2, 3, 2);
			addRoom(airCells, nursery2, 1, 2, 1);
			addRoom(airCells, food2, 1, 2, 1);

			addTunnel(airCells, lowerHub, queenChamber);
			addTunnel(airCells, lowerHub, nursery2);
			addTunnel(airCells, lowerHub, food2);
		} else {
			// LARGE ancient colony: 2-3 rich interconnected tiers, 2 side entrances, big vaulted chambers!
			BlockPos upperHub = surfacePos.offset(0, -4, 0);
			BlockPos guardChamber = surfacePos.offset(0, -4, -5);
			nurseryChamber = surfacePos.offset(6, -4, 0);
			foodChamber = surfacePos.offset(-6, -4, 0);
			trashChamber = surfacePos.offset(0, -4, 6);

			// Secondary side entrance tunnels leading into upper wings
			addVerticalShaft(airCells, moundPos.below(), upperHub.getY(), 0);
			addTunnel(airCells, surfacePos.offset(3, 0, 0), nurseryChamber);
			addTunnel(airCells, surfacePos.offset(-3, 0, 0), foodChamber);

			// Upper tier big rooms
			addRoom(airCells, upperHub, 2, 2, 2);
			addRoom(airCells, guardChamber, 2, 2, 2);
			addRoom(airCells, nurseryChamber, 2, 3, 2);
			addRoom(airCells, foodChamber, 2, 3, 2);
			addRoom(airCells, trashChamber, 2, 2, 2);

			addTunnel(airCells, upperHub, guardChamber);
			addTunnel(airCells, upperHub, nurseryChamber);
			addTunnel(airCells, upperHub, foodChamber);
			addTunnel(airCells, upperHub, trashChamber);
			// Ring corridor connecting wings!
			addTunnel(airCells, nurseryChamber, trashChamber);
			addTunnel(airCells, foodChamber, trashChamber);

			// Deep royal tier
			BlockPos lowerHub = surfacePos.offset(0, -9, 0);
			queenChamber = surfacePos.offset(0, -10, -6);
			BlockPos deepNursery = surfacePos.offset(6, -9, -3);
			BlockPos deepFood = surfacePos.offset(-6, -9, -3);
			BlockPos deepTrash = surfacePos.offset(0, -9, 5);

			addTunnel(airCells, upperHub, lowerHub);
			addTunnel(airCells, guardChamber, lowerHub);

			addRoom(airCells, lowerHub, 2, 2, 2);
			addRoom(airCells, queenChamber, 2, 3, 2);
			addRoom(airCells, deepNursery, 2, 2, 2);
			addRoom(airCells, deepFood, 2, 2, 2);
			addRoom(airCells, deepTrash, 1, 2, 1);

			addTunnel(airCells, lowerHub, queenChamber);
			addTunnel(airCells, lowerHub, deepNursery);
			addTunnel(airCells, lowerHub, deepFood);
			addTunnel(airCells, lowerHub, deepTrash);
		}

		// PASS 2A: Surround EVERY air cell with a 1-block shell of AntSoilBlock (where not air & below surface)
		Set<BlockPos> wallCells = new HashSet<>();
		for (BlockPos air : airCells) {
			for (int dx = -1; dx <= 1; dx++) {
				for (int dy = -1; dy <= 1; dy++) {
					for (int dz = -1; dz <= 1; dz++) {
						BlockPos neighbor = air.offset(dx, dy, dz);
						if (!airCells.contains(neighbor) && neighbor.getY() <= surfacePos.getY() + hillHeight - 1) {
							wallCells.add(neighbor);
						}
					}
				}
			}
		}
		for (BlockPos wall : wallCells) {
			if (!wall.equals(moundPos)) {
				level.setBlock(wall, soil, Block.UPDATE_CLIENTS);
			}
		}

		// PASS 2B: Carve EVERY interior cell as AIR so all tunnels & chambers are 100% open and connected!
		for (BlockPos air : airCells) {
			if (!air.equals(moundPos)) {
				level.setBlock(air, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
			}
		}

		// PASS 3: Place surface AntMoundBlock at apex + populate chambers with Brood, Food/Fungus, and Trash!
		level.setBlock(moundPos, getMoundBlockForSpecies(species), Block.UPDATE_CLIENTS);

		// Populate primary Nursery (Ясла)
		placeIfAir(level, nurseryChamber, ModBlocks.ANT_BROOD.defaultBlockState().setValue(AntBroodBlock.STAGE, 1));
		placeIfAir(level, nurseryChamber.north(), ModBlocks.ANT_BROOD.defaultBlockState().setValue(AntBroodBlock.STAGE, 0));
		if (size != AntHillSize.SMALL) {
			placeIfAir(level, nurseryChamber.east(), ModBlocks.ANT_BROOD.defaultBlockState().setValue(AntBroodBlock.STAGE, 2));
		}

		// Populate primary Food / Fungus Chamber
		placeIfAir(level, foodChamber, foodBlock);
		placeIfAir(level, foodChamber.north(), foodBlock);
		if (size == AntHillSize.LARGE) {
			placeIfAir(level, foodChamber.west(), foodBlock);
			placeIfAir(level, foodChamber.south(), foodBlock);
		}

		// Populate Trash Chamber (Смітник)
		placeIfAir(level, trashChamber, ModBlocks.ANT_TRASH.defaultBlockState());
		if (size != AntHillSize.SMALL) {
			placeIfAir(level, trashChamber.east(), ModBlocks.ANT_TRASH.defaultBlockState());
		}

		// Populate extra deep chambers for MEDIUM / LARGE anthills
		if (size == AntHillSize.MEDIUM) {
			placeIfAir(level, surfacePos.offset(5, -8, -2), ModBlocks.ANT_BROOD.defaultBlockState().setValue(AntBroodBlock.STAGE, 2));
			placeIfAir(level, surfacePos.offset(-5, -8, -2), foodBlock);
		} else if (size == AntHillSize.LARGE) {
			placeIfAir(level, surfacePos.offset(6, -9, -3), ModBlocks.ANT_BROOD.defaultBlockState().setValue(AntBroodBlock.STAGE, 2));
			placeIfAir(level, surfacePos.offset(5, -9, -3), ModBlocks.ANT_BROOD.defaultBlockState().setValue(AntBroodBlock.STAGE, 1));
			placeIfAir(level, surfacePos.offset(-6, -9, -3), foodBlock);
			placeIfAir(level, surfacePos.offset(-5, -9, -3), foodBlock);
			placeIfAir(level, surfacePos.offset(0, -9, 5), ModBlocks.ANT_TRASH.defaultBlockState());
		}

		// Configure AntMoundBlockEntity with exact chamber coordinates & size!
		if (level.getBlockEntity(moundPos) instanceof AntMoundBlockEntity moundBe) {
			moundBe.configureStructure(loyalty, ownerUuid, size, queenChamber, nurseryChamber, foodChamber, trashChamber);
		}
		return true;
	}

	private static void buildSurfaceHillock(WorldGenLevel level, BlockPos surfacePos, AntHillSize size,
											BlockState soil, BlockState accent, RandomSource random) {
		if (size == AntHillSize.SMALL) {
			// Subtle packed soil patches around the 1-block mound
			for (int dx = -1; dx <= 1; dx++) {
				for (int dz = -1; dz <= 1; dz++) {
					if ((dx != 0 || dz != 0) && random.nextFloat() < 0.6f) {
						BlockPos p = surfacePos.offset(dx, -1, dz);
						if (!level.getBlockState(p).isAir()) {
							level.setBlock(p, random.nextBoolean() ? soil : accent, Block.UPDATE_CLIENTS);
						}
					}
				}
			}
			return;
		}

		// MEDIUM (3x3 base, 1 block rise) & LARGE (5x5 base, 2 block gentle dome)
		int maxRadius = (size == AntHillSize.LARGE) ? 2 : 1;
		int layers = (size == AntHillSize.LARGE) ? 2 : 1;
		for (int layer = 0; layer < layers; layer++) {
			int r = maxRadius - layer;
			for (int dx = -r; dx <= r; dx++) {
				for (int dz = -r; dz <= r; dz++) {
					if (Math.abs(dx) == r && Math.abs(dz) == r && r >= 2) {
						continue; // Round off corners for a natural conical anthill silhouette
					}
					BlockPos p = surfacePos.offset(dx, layer, dz);
					BlockState chosen = (random.nextFloat() < 0.65f) ? soil : accent;
					level.setBlock(p, chosen, Block.UPDATE_CLIENTS);
					// Fill tiny gaps under skirt on sloped terrain
					BlockPos under = p.below();
					if (layer == 0 && level.getBlockState(under).canBeReplaced()) {
						level.setBlock(under, soil, Block.UPDATE_CLIENTS);
					}
				}
			}
		}
	}

	private static void addVerticalShaft(Set<BlockPos> airCells, BlockPos top, int bottomY, int radius) {
		for (int y = top.getY(); y >= bottomY; y--) {
			for (int dx = -radius; dx <= radius; dx++) {
				for (int dz = -radius; dz <= radius; dz++) {
					airCells.add(new BlockPos(top.getX() + dx, y, top.getZ() + dz));
				}
			}
		}
	}

	private static void addRoom(Set<BlockPos> airCells, BlockPos floorCenter, int rx, int height, int rz) {
		for (int dx = -rx; dx <= rx; dx++) {
			for (int dz = -rz; dz <= rz; dz++) {
				for (int dy = 0; dy < height; dy++) {
					// Slight dome ceiling trim on tall 3-block rooms for organic feel
					if (dy == height - 1 && height >= 3 && Math.abs(dx) == rx && Math.abs(dz) == rz) {
						continue;
					}
					airCells.add(floorCenter.offset(dx, dy, dz));
				}
			}
		}
	}

	/**
	 * Carves a continuous 2-block-tall navigable tunnel (with smooth steps if Y changes)
	 * from start to end so ants AND exploring players can freely walk between every chamber!
	 */
	private static void addTunnel(Set<BlockPos> airCells, BlockPos from, BlockPos to) {
		int x = from.getX();
		int y = from.getY();
		int z = from.getZ();

		int steps = Math.abs(to.getX() - x) + Math.abs(to.getY() - y) + Math.abs(to.getZ() - z) + 2;
		for (int i = 0; i <= steps; i++) {
			// Carve 2 blocks tall at current step so tunnels are never cramped or blocked
			airCells.add(new BlockPos(x, y, z));
			airCells.add(new BlockPos(x, y + 1, z));

			if (x == to.getX() && y == to.getY() && z == to.getZ()) {
				break;
			}
			// Move horizontally first, stepping Y smoothly along the way to create natural sloped ramps
			boolean moved = false;
			if (x != to.getX()) {
				x += Integer.compare(to.getX(), x);
				moved = true;
			} else if (z != to.getZ()) {
				z += Integer.compare(to.getZ(), z);
				moved = true;
			}
			// Step Y alongside horizontal movement when possible (gives clean 45-degree walkable stairs!)
			if (y != to.getY() && (!moved || Math.abs(to.getY() - y) >= Math.abs(to.getX() - x) + Math.abs(to.getZ() - z))) {
				// Keep headroom at step transition
				airCells.add(new BlockPos(x, y, z));
				airCells.add(new BlockPos(x, y + 1, z));
				y += Integer.compare(to.getY(), y);
				airCells.add(new BlockPos(x, y, z));
				airCells.add(new BlockPos(x, y + 1, z));
			}
		}
	}

	private static void placeIfAir(WorldGenLevel level, BlockPos pos, BlockState state) {
		if (level.getBlockState(pos).isAir()) {
			level.setBlock(pos, state, Block.UPDATE_CLIENTS);
		}
	}
}
