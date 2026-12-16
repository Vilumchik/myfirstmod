package vilum.firstmod.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jetbrains.annotations.Nullable;
import vilum.firstmod.block.AntBroodBlock;
import vilum.firstmod.block.AntDomeLayerBlock;
import vilum.firstmod.block.AntEntranceBlock;
import vilum.firstmod.block.entity.AntMoundBlockEntity;
import vilum.firstmod.colony.AntSpecies;
import vilum.firstmod.colony.ColonyLoyalty;
import vilum.firstmod.registry.ModBlocks;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Biologically authentic Anthill Generator (Walter Tschinkel cast + Ukrainian Wikipedia):
 * - Watertight smooth 8-layer conical surface dome (ZERO accidental holes or floating skirt layers!)
 * - Cardinal-aligned species-matched AntEntranceBlock doorways embedded flush into the dome skirt,
 *   facing outward with guaranteed solid dome roof directly above every entry tunnel!
 * - Solarium ("Солярій") carved ONLY under solid dome roof inside the thick core!
 * - Dense upper crown + 1..3 deep helical/zigzagging 1x1 shafts with flat horizontal pancake chambers,
 *   deep Royal Queen's Chamber, and Wintering ("Зимувальна") Chamber.
 * - 100% uniform AntSoilBlock lining on ALL underground chamber walls, floors, ceilings, and tunnels!
 */
public class AntHillStructureBuilder {

	private enum ChamberKind { SOLARIUM, NURSERY, FOOD, CEMETERY, GUARD, QUEEN, WINTERING }

	private record FlatChamber(BlockPos center, int rx, int rz, int height, ChamberKind kind) {
	}

	private record EntrancePlacement(BlockPos pos, Direction facing) {
	}

	public static BlockState getMoundBlockForSpecies(AntSpecies species) {
		return switch (species) {
			case HARVESTER -> ModBlocks.HARVESTER_MOUND.defaultBlockState();
			case PHARAOH -> ModBlocks.PHARAOH_MOUND.defaultBlockState();
			case LEAFCUTTER -> ModBlocks.LEAFCUTTER_MOUND.defaultBlockState();
		};
	}

	public static Block getDomeBlockForSpecies(AntSpecies species) {
		return switch (species) {
			case HARVESTER -> ModBlocks.HARVESTER_DOME;
			case PHARAOH -> ModBlocks.PHARAOH_DOME;
			case LEAFCUTTER -> ModBlocks.LEAFCUTTER_DOME;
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
		if (loyalty == ColonyLoyalty.PLAYER_ANTHILL) {
			return buildAnthill(level, surfacePos, species, loyalty, ownerUuid, AntHillSize.SMALL, random);
		}
		AntHillSize size = AntHillSize.pickRandom(random);
		return buildAnthill(level, surfacePos, species, loyalty, ownerUuid, size, random);
	}

	public static boolean buildAnthill(WorldGenLevel level, BlockPos surfacePos, AntSpecies species,
									   ColonyLoyalty loyalty, @Nullable UUID ownerUuid,
									   AntHillSize size, RandomSource random) {
		int shaftCount = switch (size) {
			case SMALL -> 1;
			case MEDIUM -> 2;
			case LARGE -> 3;
		};
		float domeRadius = switch (size) {
			case SMALL -> 2.8f + random.nextFloat() * 0.4f;  // ~6 blocks across
			case MEDIUM -> 3.4f + random.nextFloat() * 0.5f; // ~7-8 blocks across
			case LARGE -> 4.1f + random.nextFloat() * 0.6f;  // ~9 blocks across
		};
		float domePeakHeight = switch (size) {
			case SMALL -> 1.65f + random.nextFloat() * 0.35f; // ~1.8 blocks tall
			case MEDIUM -> 2.15f + random.nextFloat() * 0.45f; // ~2.3 blocks tall
			case LARGE -> 2.65f + random.nextFloat() * 0.55f;  // ~2.9 blocks tall
		};
		int maxDepth = switch (size) {
			case SMALL -> 12 + random.nextInt(5);
			case MEDIUM -> 17 + random.nextInt(6);
			case LARGE -> 22 + random.nextInt(7);
		};

		int minBuildLimit = level.getMinBuildHeight() + 8;
		if (surfacePos.getY() - maxDepth < minBuildLimit) {
			maxDepth = Math.max(8, surfacePos.getY() - minBuildLimit);
		}

		Block domeBlock = getDomeBlockForSpecies(species);
		BlockState fullDome = domeBlock.defaultBlockState().setValue(AntDomeLayerBlock.LAYERS, 8);
		BlockState soil = ModBlocks.ANT_SOIL.defaultBlockState();
		BlockState foodBlock = (species == AntSpecies.LEAFCUTTER)
				? ModBlocks.ANT_FUNGUS.defaultBlockState()
				: ModBlocks.ANT_FOOD_STORAGE.defaultBlockState();

		// =========================================================================
		// PART 1: SCULPT WATERTIGHT SMOOTH CONICAL SURFACE DOME (Photos 2 & 3)
		// =========================================================================
		double phaseA = random.nextDouble() * Math.PI * 2.0;
		double phaseB = random.nextDouble() * Math.PI * 2.0;
		int rCeil = Mth.ceil(domeRadius) + 1;

		Set<BlockPos> domeSolidCells = new HashSet<>();
		Map<Long, Integer> columnHeightEighths = new HashMap<>();
		int apexTopY = surfacePos.getY();

		for (int dx = -rCeil; dx <= rCeil; dx++) {
			for (int dz = -rCeil; dz <= rCeil; dz++) {
				double dist = Math.sqrt(dx * dx + dz * dz);
				double angle = Math.atan2(dz, dx);
				double wobble = 0.06 * Math.sin(angle * 3.0 + phaseA) + 0.04 * Math.cos(angle * 5.0 + phaseB);
				double rNorm = Math.max(0.0, (dist / domeRadius) + wobble);
				if (rNorm >= 1.0) {
					continue;
				}
				double profile = Math.pow(Math.cos(rNorm * Math.PI * 0.5), 1.08);
				double totalHeight = domePeakHeight * profile;
				int totalEighths = Math.max(1, (int) Math.round(totalHeight * 8.0));

				int fullBlocks = totalEighths / 8;
				int remLayers = totalEighths % 8;

				int gx = surfacePos.getX() + dx;
				int gz = surfacePos.getZ() + dz;
				columnHeightEighths.put(BlockPos.asLong(gx, 0, gz), totalEighths);

				int localGroundY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, gx, gz);
				int baseY = Math.min(surfacePos.getY(), localGroundY);
				for (int y = baseY; y < surfacePos.getY(); y++) {
					BlockPos fill = new BlockPos(gx, y, gz);
					level.setBlock(fill, fullDome, Block.UPDATE_CLIENTS);
					domeSolidCells.add(fill);
				}

				for (int b = 0; b < fullBlocks; b++) {
					BlockPos p = new BlockPos(gx, surfacePos.getY() + b, gz);
					level.setBlock(p, fullDome, Block.UPDATE_CLIENTS);
					domeSolidCells.add(p);
					if (dx == 0 && dz == 0) {
						apexTopY = p.getY();
					}
				}
				if (remLayers > 0) {
					BlockPos topP = new BlockPos(gx, surfacePos.getY() + fullBlocks, gz);
					level.setBlock(topP, domeBlock.defaultBlockState().setValue(AntDomeLayerBlock.LAYERS, remLayers), Block.UPDATE_CLIENTS);
					domeSolidCells.add(topP);
					if (dx == 0 && dz == 0) {
						apexTopY = topP.getY();
					}
				}
			}
		}

		// =========================================================================
		// PART 2: CARVE WATERTIGHT SOLARIUM + CARDINAL ENTRANCES + CROWN + DEEP HELICAL SHAFTS
		// =========================================================================
		Set<BlockPos> airCells = new HashSet<>();
		List<FlatChamber> chambers = new ArrayList<>();
		List<EntrancePlacement> entrances = new ArrayList<>();
		Set<BlockPos> entrancePosSet = new HashSet<>();

		int cx = surfacePos.getX();
		int cz = surfacePos.getZ();
		int groundY = surfacePos.getY();

		// 2A. Solarium ("Солярій") tucked ONLY inside the thick central core (strictly under dome roof!)
		BlockPos solariumCenter = new BlockPos(cx, groundY, cz);
		airCells.add(solariumCenter);
		// Only expand Solarium into adjacent cardinal cells that have a FULL roof above groundY!
		for (Direction d : Direction.Plane.HORIZONTAL) {
			BlockPos adj = solariumCenter.relative(d);
			int h8 = columnHeightEighths.getOrDefault(BlockPos.asLong(adj.getX(), 0, adj.getZ()), 0);
			if (h8 >= 12) { // >= 1.5 blocks tall -> guaranteed thick dome roof above Solarium!
				airCells.add(adj);
			}
		}
		chambers.add(new FlatChamber(solariumCenter, 0, 0, 1, ChamberKind.SOLARIUM));

		// 2B. Cardinal-aligned AntEntranceBlock burrow mouths embedded FLUSH into the dome slope!
		//     Every archway faces strictly OUTWARD along its cardinal direction & matches species texture!
		List<Direction> dirs = new ArrayList<>(List.of(Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST));
		Collections.shuffle(dirs, new java.util.Random(random.nextLong()));
		int entranceCount = (size == AntHillSize.LARGE) ? 4 : (size == AntHillSize.MEDIUM ? 3 : 2);

		for (int e = 0; e < entranceCount; e++) {
			Direction dir = dirs.get(e);
			// Find the exact outermost column along `dir` where the dome is at least 1 block tall (>= 8 eighths)
			int chosenDist = 1;
			for (int d = 1; d <= rCeil; d++) {
				int tx = cx + dir.getStepX() * d;
				int tz = cz + dir.getStepZ() * d;
				int h8 = columnHeightEighths.getOrDefault(BlockPos.asLong(tx, 0, tz), 0);
				if (h8 >= 8) {
					chosenDist = d;
				}
			}

			BlockPos entPos = new BlockPos(cx + dir.getStepX() * chosenDist, groundY, cz + dir.getStepZ() * chosenDist);
			entrances.add(new EntrancePlacement(entPos, dir));
			entrancePosSet.add(entPos);

			// Straight 1x1 inward passage from entPos back to solariumCenter (NEVER breaking sideways out of the dome!)
			for (int d = 1; d < chosenDist; d++) {
				BlockPos step = new BlockPos(cx + dir.getStepX() * d, groundY, cz + dir.getStepZ() * d);
				airCells.add(step);
				// Guarantee solid dome roof over every single block of the inward passage!
				if (!domeSolidCells.contains(step.above())) {
					level.setBlock(step.above(), domeBlock.defaultBlockState().setValue(AntDomeLayerBlock.LAYERS, 6), Block.UPDATE_CLIENTS);
					domeSolidCells.add(step.above());
				}
			}

			// Clear ONLY the thin outer skirt lip directly in front of the archway so ants walk cleanly out onto grass!
			for (int outD = chosenDist + 1; outD <= rCeil; outD++) {
				BlockPos outside = new BlockPos(cx + dir.getStepX() * outD, groundY, cz + dir.getStepZ() * outD);
				if (domeSolidCells.contains(outside)) {
					level.setBlock(outside, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
					domeSolidCells.remove(outside);
				}
				if (domeSolidCells.contains(outside.above())) {
					level.setBlock(outside.above(), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
					domeSolidCells.remove(outside.above());
				}
			}
		}

		// 2C. Dense Upper Crown Cluster directly under the dome (y = groundY - 2 down to groundY - 6)
		int minTerrainNearby = findMinSurfaceY(level, surfacePos, Mth.ceil(domeRadius) + 2);
		int crownTopY = Math.min(groundY - 2, minTerrainNearby - 2);
		BlockPos crownHub = new BlockPos(cx, crownTopY, cz);

		carveWalkableHelixSegment(airCells, solariumCenter, crownHub, random);

		int crownChamberCount = (size == AntHillSize.LARGE) ? 8 : (size == AntHillSize.MEDIUM ? 6 : 4);
		double crownBaseAng = random.nextDouble() * Math.PI * 2.0;
		List<BlockPos> crownNodes = new ArrayList<>();
		crownNodes.add(crownHub);

		for (int i = 0; i < crownChamberCount; i++) {
			double ang = crownBaseAng + i * 2.39996 + (random.nextDouble() - 0.5) * 0.5;
			double rad = 2.2 + random.nextDouble() * (domeRadius * 0.85);
			int dy = -(i % 3) * 2;
			BlockPos cPos = new BlockPos(
					cx + (int) Math.round(Math.cos(ang) * rad),
					crownTopY + dy,
					cz + (int) Math.round(Math.sin(ang) * rad)
			);
			ChamberKind kind;
			if (i == 0) kind = ChamberKind.NURSERY;
			else if (i == 1) kind = ChamberKind.FOOD;
			else if (i == 2) kind = ChamberKind.CEMETERY;
			else kind = (i % 2 == 0) ? ChamberKind.NURSERY : ChamberKind.FOOD;

			int rx = 1 + (random.nextFloat() < 0.35f ? 1 : 0);
			int rz = 1;
			chambers.add(new FlatChamber(cPos, rx, rz, 1, kind));
			BlockPos parent = findNearest(cPos, crownNodes);
			carveWalkableConnector(airCells, parent, cPos, random);
			crownNodes.add(cPos);
		}

		// 2D. 1 to 3 DEEP Winding Helical / Zigzagging Vertical Shafts + Flat Pancake Chambers (Photo 1!)
		double shaftAngleBase = random.nextDouble() * Math.PI * 2.0;
		BlockPos primaryQueenPos = crownHub;
		BlockPos primaryWinteringPos = crownHub;
		int deepestQueenY = Integer.MAX_VALUE;

		for (int s = 0; s < shaftCount; s++) {
			int startX, startZ;
			if (shaftCount == 1) {
				startX = cx;
				startZ = cz;
			} else {
				double ang = shaftAngleBase + (s * Math.PI * 2.0 / shaftCount) + (random.nextDouble() - 0.5) * 0.4;
				double spread = 3.2 + random.nextDouble() * 1.4;
				startX = cx + (int) Math.round(Math.cos(ang) * spread);
				startZ = cz + (int) Math.round(Math.sin(ang) * spread);
			}
			int shaftStartY = crownTopY - 4;
			int thisShaftDepth = (s == 0) ? maxDepth : (int) (maxDepth * (0.72f + random.nextFloat() * 0.25f));
			int shaftBottomY = groundY - thisShaftDepth;

			BlockPos shaftTop = new BlockPos(startX, shaftStartY, startZ);
			carveWalkableConnector(airCells, findNearest(shaftTop, crownNodes), shaftTop, random);

			int curX = startX;
			int curZ = startZ;
			int curY = shaftStartY;
			int helixPhase = random.nextInt(4);
			int helixDir = random.nextBoolean() ? 1 : -1;
			int[][] cardinals = {{1, 0}, {0, 1}, {-1, 0}, {0, -1}};
			int blocksSinceLastChamber = 0;

			while (curY > shaftBottomY) {
				airCells.add(new BlockPos(curX, curY, curZ));

				if (random.nextFloat() < 0.72f) {
					helixPhase = (helixPhase + helixDir + 4) % 4;
				} else {
					helixDir = -helixDir;
					helixPhase = (helixPhase + helixDir + 4) % 4;
				}
				int nextX = curX + cardinals[helixPhase][0];
				int nextZ = curZ + cardinals[helixPhase][1];
				if (Math.abs(nextX - startX) > 2 || Math.abs(nextZ - startZ) > 2) {
					nextX = curX + Integer.compare(startX, curX);
					nextZ = curZ + Integer.compare(startZ, curZ);
				}
				// Prevent sealed diagonal corner pinches when both X and Z step back toward shaft axis
				if (nextX != curX && nextZ != curZ) {
					airCells.add(new BlockPos(nextX, curY, curZ));
				}

				airCells.add(new BlockPos(nextX, curY, nextZ));
				curX = nextX;
				curZ = nextZ;
				curY--;
				airCells.add(new BlockPos(curX, curY, curZ));
				blocksSinceLastChamber++;

				float progress = (float) (shaftStartY - curY) / Math.max(1, (shaftStartY - shaftBottomY));
				int desiredGap = progress < 0.45f ? (2 + random.nextInt(2)) : (3 + random.nextInt(3));

				if (blocksSinceLastChamber >= desiredGap && curY > shaftBottomY + 2) {
					blocksSinceLastChamber = 0;
					double branchAng = random.nextDouble() * Math.PI * 2.0;
					int distOut = 2 + random.nextInt(2);
					int bx = curX + (int) Math.round(Math.cos(branchAng) * distOut);
					int bz = curZ + (int) Math.round(Math.sin(branchAng) * distOut);
					BlockPos sideChamberPos = new BlockPos(bx, curY, bz);

					ChamberKind sideKind;
					if (progress < 0.35f) {
						sideKind = random.nextBoolean() ? ChamberKind.FOOD : ChamberKind.NURSERY;
					} else if (progress < 0.75f) {
						int r = random.nextInt(10);
						if (r < 4) sideKind = ChamberKind.NURSERY;
						else if (r < 7) sideKind = ChamberKind.FOOD;
						else if (r < 9) sideKind = ChamberKind.CEMETERY;
						else sideKind = ChamberKind.GUARD;
					} else {
						sideKind = random.nextBoolean() ? ChamberKind.WINTERING : ChamberKind.FOOD;
					}

					int rx = (progress < 0.5f && random.nextBoolean()) ? 2 : 1;
					int rz = 1;
					chambers.add(new FlatChamber(sideChamberPos, rx, rz, 1, sideKind));
					carveWalkableConnector(airCells, new BlockPos(curX, curY, curZ), sideChamberPos, random);
				}
			}

			BlockPos terminalPos = new BlockPos(curX, curY, curZ);
			if (s == 0) {
				chambers.add(new FlatChamber(terminalPos, 2, 1, 2, ChamberKind.QUEEN));
				primaryQueenPos = terminalPos;
				deepestQueenY = curY;
				BlockPos winterPos = terminalPos.offset(random.nextBoolean() ? 3 : -3, -1, 0);
				chambers.add(new FlatChamber(winterPos, 1, 1, 1, ChamberKind.WINTERING));
				carveWalkableConnector(airCells, terminalPos, winterPos, random);
				primaryWinteringPos = winterPos;
			} else {
				chambers.add(new FlatChamber(terminalPos, 1, 1, 1, ChamberKind.WINTERING));
				if (curY < deepestQueenY) {
					primaryWinteringPos = terminalPos;
				}
			}
		}

		// Add every flat underground pancake chamber's interior (skip Solarium since it was already safely carved!)
		for (FlatChamber ch : chambers) {
			if (ch.kind() != ChamberKind.SOLARIUM) {
				addFlatPancakeChamber(airCells, ch.center(), ch.rx(), ch.rz(), ch.height());
			}
		}

		// =========================================================================
		// PART 3: 100% UNIFORM ANT_SOIL UNDERGROUND LINING + CARVE OPEN AIR!
		// =========================================================================
		// Wrap EVERY underground air cell's surrounding 3x3x3 neighbors strictly below local ground
		// with packed AntSoilBlock so NO vanilla dirt/stone ever mixes into underground chamber walls!
		Set<BlockPos> soilLiningCells = new HashSet<>();
		for (BlockPos air : airCells) {
			for (int dx = -1; dx <= 1; dx++) {
				for (int dy = -1; dy <= 1; dy++) {
					for (int dz = -1; dz <= 1; dz++) {
						BlockPos nb = air.offset(dx, dy, dz);
						if (!airCells.contains(nb) && !domeSolidCells.contains(nb) && !entrancePosSet.contains(nb)) {
							int localG = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, nb.getX(), nb.getZ());
							if (nb.getY() < localG && nb.getY() < groundY) {
								soilLiningCells.add(nb);
							}
						}
					}
				}
			}
		}
		for (BlockPos p : soilLiningCells) {
			level.setBlock(p, soil, Block.UPDATE_CLIENTS);
		}

		// Carve EVERY interior cell cleanly as AIR!
		for (BlockPos air : airCells) {
			level.setBlock(air, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
		}

		// Place directional, species-matched AntEntranceBlock burrow doors flush in the dome!
		List<BlockPos> entrancePosList = new ArrayList<>();
		for (EntrancePlacement ep : entrances) {
			BlockPos pos = ep.pos();
			entrancePosList.add(pos);
			level.setBlock(pos, ModBlocks.ANT_ENTRANCE.defaultBlockState()
					.setValue(AntEntranceBlock.FACING, ep.facing())
					.setValue(AntEntranceBlock.OPEN, true)
					.setValue(AntEntranceBlock.SPECIES, species), Block.UPDATE_CLIENTS);
			// Ensure solid packed soil directly beneath the entrance threshold
			level.setBlock(pos.below(), soil, Block.UPDATE_CLIENTS);
		}

		// Seamlessly integrate the Colony Core AntMoundBlock right at the crest of the smooth dome!
		BlockPos moundCorePos = new BlockPos(cx, apexTopY, cz);
		level.setBlock(moundCorePos, getMoundBlockForSpecies(species), Block.UPDATE_CLIENTS);

		// Populate chambers with species-accurate contents!
		BlockPos primaryNursery = crownHub;
		BlockPos primaryFood = crownHub;
		BlockPos primaryTrash = crownHub;

		for (FlatChamber ch : chambers) {
			switch (ch.kind()) {
				case NURSERY -> {
					if (primaryNursery.equals(crownHub)) primaryNursery = ch.center();
					placeIfAir(level, ch.center(), ModBlocks.ANT_BROOD.defaultBlockState().setValue(AntBroodBlock.STAGE, random.nextInt(3)));
					if (random.nextFloat() < 0.7f) {
						placeIfAir(level, ch.center().east(), ModBlocks.ANT_BROOD.defaultBlockState().setValue(AntBroodBlock.STAGE, random.nextInt(2)));
					}
				}
				case FOOD -> {
					if (primaryFood.equals(crownHub)) primaryFood = ch.center();
					placeIfAir(level, ch.center(), foodBlock);
					if (species == AntSpecies.LEAFCUTTER || random.nextFloat() < 0.55f) {
						placeIfAir(level, ch.center().west(), foodBlock);
					}
				}
				case CEMETERY -> {
					if (primaryTrash.equals(crownHub)) primaryTrash = ch.center();
					placeIfAir(level, ch.center(), ModBlocks.ANT_TRASH.defaultBlockState());
				}
				case WINTERING -> {
					placeIfAir(level, ch.center().north(), foodBlock);
				}
				default -> { }
			}
		}

		if (level.getBlockEntity(moundCorePos) instanceof AntMoundBlockEntity moundBe) {
			moundBe.configureStructure(
					loyalty, ownerUuid, size, chambers.size(),
					primaryQueenPos, primaryNursery, primaryFood, primaryTrash,
					solariumCenter, primaryWinteringPos, entrancePosList
			);
		}
		return true;
	}

	private static void addFlatPancakeChamber(Set<BlockPos> airCells, BlockPos center, int rx, int rz, int height) {
		for (int dx = -rx; dx <= rx; dx++) {
			for (int dz = -rz; dz <= rz; dz++) {
				double norm = ((double) (dx * dx) / Math.max(1.0, (rx + 0.35) * (rx + 0.35)))
						+ ((double) (dz * dz) / Math.max(1.0, (rz + 0.35) * (rz + 0.35)));
				if (norm <= 1.0) {
					for (int dy = 0; dy < height; dy++) {
						airCells.add(center.offset(dx, dy, dz));
					}
				}
			}
		}
	}

	private static void carveWalkableConnector(Set<BlockPos> airCells, BlockPos from, BlockPos to, RandomSource random) {
		int x = from.getX();
		int y = from.getY();
		int z = from.getZ();

		int maxSteps = Math.abs(to.getX() - x) + Math.abs(to.getY() - y) + Math.abs(to.getZ() - z) + 8;
		for (int i = 0; i <= maxSteps; i++) {
			airCells.add(new BlockPos(x, y, z));
			if (x == to.getX() && y == to.getY() && z == to.getZ()) {
				break;
			}
			int dx = to.getX() - x;
			int dz = to.getZ() - z;
			int dy = to.getY() - y;

			boolean movedHoriz = false;
			if (dx != 0 && dz != 0) {
				if (random.nextBoolean()) x += Integer.signum(dx);
				else z += Integer.signum(dz);
				movedHoriz = true;
			} else if (dx != 0) {
				x += Integer.signum(dx);
				movedHoriz = true;
			} else if (dz != 0) {
				z += Integer.signum(dz);
				movedHoriz = true;
			}

			int remHoriz = Math.abs(to.getX() - x) + Math.abs(to.getZ() - z);
			if (dy != 0 && (!movedHoriz || Math.abs(dy) >= remHoriz || random.nextFloat() < 0.45f)) {
				airCells.add(new BlockPos(x, y, z));
				y += Integer.signum(dy);
			}
		}
	}

	private static void carveWalkableHelixSegment(Set<BlockPos> airCells, BlockPos top, BlockPos bottom, RandomSource random) {
		int dir = random.nextBoolean() ? 1 : -1;
		int[][] ring = {{1, 0}, {1, dir}, {0, dir}, {-1, dir}, {-1, 0}, {0, 0}};
		int curX = top.getX();
		int curZ = top.getZ();
		int idx = 0;
		for (int y = top.getY(); y > bottom.getY(); y--) {
			airCells.add(new BlockPos(curX, y, curZ));
			int[] off = ring[idx % ring.length];
			int nx = top.getX() + off[0];
			int nz = top.getZ() + off[1];
			airCells.add(new BlockPos(nx, y, nz));
			airCells.add(new BlockPos(nx, y - 1, nz));
			curX = nx;
			curZ = nz;
			idx++;
		}
		carveWalkableConnector(airCells, new BlockPos(curX, bottom.getY(), curZ), bottom, random);
	}

	private static BlockPos findNearest(BlockPos target, List<BlockPos> candidates) {
		BlockPos best = candidates.get(0);
		double bestDist = target.distSqr(best);
		for (BlockPos p : candidates) {
			double d = target.distSqr(p);
			if (d < bestDist) {
				bestDist = d;
				best = p;
			}
		}
		return best;
	}

	private static void placeIfAir(WorldGenLevel level, BlockPos pos, BlockState state) {
		if (level.getBlockState(pos).isAir()) {
			level.setBlock(pos, state, Block.UPDATE_CLIENTS);
		}
	}
}
