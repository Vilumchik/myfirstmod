package vilum.firstmod.worldgen;

import net.minecraft.core.BlockPos;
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
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Biologically authentic Anthill Generator inspired by real myrmecology casts (Walter Tschinkel)
 * & Ukrainian Wikipedia (Мурашник):
 *
 * 1. Smooth Sculpted Conical Surface Dome (1.4..2.9 blocks tall, 5..8 blocks wide) built from
 *    8-layer AntDomeLayerBlocks — organically rounded like real forest/earthen cones, anchored to slopes!
 * 2. Solarium ("Солярій") warm horizontal warming chambers tucked right inside the sun-heated dome roof!
 * 3. Microclimate Burrow Entrances (AntEntranceBlock) around the dome skirt that open at dawn so ants
 *    stream out freely and close at dusk to conserve nest warmth!
 * 4. Dense Upper Crown Cluster directly under the dome: tightly stacked flat 1-block-tall pancake
 *    chambers (Nurseries, Granaries / Leafcutter Fungus Gardens, Cemetery/Refuse chamber).
 * 5. 1 to 3 DEEP Helical / Zigzagging Vertical 1x1 Walkable Shafts plunging 14..26 blocks underground,
 *    with flat horizontal pancake side-chambers branching off like petals (denser near top, sparser deeper),
 *    ending at the deep Royal Queen's Chamber and Wintering ("Зимувальна") Chamber below frost line!
 */
public class AntHillStructureBuilder {

	private enum ChamberKind { SOLARIUM, NURSERY, FOOD, CEMETERY, GUARD, QUEEN, WINTERING }

	private record FlatChamber(BlockPos center, int rx, int rz, int height, ChamberKind kind) {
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
		// Continuous organic parameters per colony so NO two anthills are ever alike!
		int shaftCount = switch (size) {
			case SMALL -> 1;
			case MEDIUM -> 2;
			case LARGE -> 3;
		};
		float domeRadius = switch (size) {
			case SMALL -> 2.4f + random.nextFloat() * 0.6f;  // ~5 blocks across
			case MEDIUM -> 3.1f + random.nextFloat() * 0.7f; // ~6-7 blocks across
			case LARGE -> 3.8f + random.nextFloat() * 0.8f;  // ~8-9 blocks across
		};
		float domePeakHeight = switch (size) {
			case SMALL -> 1.35f + random.nextFloat() * 0.45f; // ~1.5 blocks tall
			case MEDIUM -> 1.85f + random.nextFloat() * 0.55f; // ~2.1 blocks tall
			case LARGE -> 2.45f + random.nextFloat() * 0.65f; // ~2.8 blocks tall (matches Photo 2 & 3!)
		};
		int maxDepth = switch (size) {
			case SMALL -> 12 + random.nextInt(5);   // 12..16 blocks deep
			case MEDIUM -> 17 + random.nextInt(6);  // 17..22 blocks deep
			case LARGE -> 22 + random.nextInt(7);   // 22..28 blocks deep (matches Photo 1!)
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
		// PART 1: SCULPT SMOOTH CONICAL SURFACE DOME (Photos 2 & 3)
		// =========================================================================
		double phaseA = random.nextDouble() * Math.PI * 2.0;
		double phaseB = random.nextDouble() * Math.PI * 2.0;
		int rCeil = Mth.ceil(domeRadius) + 1;

		Set<BlockPos> domeSolidCells = new HashSet<>();
		int apexTopY = surfacePos.getY();

		for (int dx = -rCeil; dx <= rCeil; dx++) {
			for (int dz = -rCeil; dz <= rCeil; dz++) {
				double dist = Math.sqrt(dx * dx + dz * dz);
				double angle = Math.atan2(dz, dx);
				double wobble = 0.08 * Math.sin(angle * 3.0 + phaseA) + 0.05 * Math.cos(angle * 5.0 + phaseB);
				double rNorm = Math.max(0.0, (dist / domeRadius) + wobble);
				if (rNorm >= 1.0) {
					continue;
				}
				// Authentic rounded cone silhouette: steep organic earthen cone with smooth peak
				double profile = Math.pow(Math.cos(rNorm * Math.PI * 0.5), 1.12);
				double totalHeight = domePeakHeight * profile;
				int totalEighths = Math.max(1, (int) Math.round(totalHeight * 8.0));

				int fullBlocks = totalEighths / 8;
				int remLayers = totalEighths % 8;

				int gx = surfacePos.getX() + dx;
				int gz = surfacePos.getZ() + dz;
				int localGroundY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, gx, gz);
				// Anchor skirt cleanly into slopes so nothing ever floats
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
		// PART 2: CARVE SOLARIUM + DENSE UPPER CROWN + 1..3 DEEP HELICAL SHAFTS (Photo 1!)
		// =========================================================================
		Set<BlockPos> airCells = new HashSet<>();
		List<FlatChamber> chambers = new ArrayList<>();
		List<BlockPos> entrancePositions = new ArrayList<>();

		int cx = surfacePos.getX();
		int cz = surfacePos.getZ();
		int groundY = surfacePos.getY();

		// 2A. Solarium ("Солярій") inside the warm sun-heated lower dome (groundY)!
		BlockPos solariumCenter = new BlockPos(cx, groundY, cz);
		chambers.add(new FlatChamber(solariumCenter, 1, 1, 1, ChamberKind.SOLARIUM));

		// 2B. Natural ground-level burrow entrances (AntEntranceBlock) around dome perimeter (2..4 doors)
		//     Connect straight into the Solarium via short level 1x1 walkable corridors so ants NEVER get stuck!
		int entranceCount = (size == AntHillSize.LARGE) ? 4 : (size == AntHillSize.MEDIUM ? 3 : 2);
		double entBaseAng = random.nextDouble() * Math.PI * 2.0;
		for (int e = 0; e < entranceCount; e++) {
			double ang = entBaseAng + (e * Math.PI * 2.0 / entranceCount) + (random.nextDouble() - 0.5) * 0.35;
			int ex = cx + (int) Math.round(Math.cos(ang) * (domeRadius - 0.2));
			int ez = cz + (int) Math.round(Math.sin(ang) * (domeRadius - 0.2));
			BlockPos entPos = new BlockPos(ex, groundY, ez);
			entrancePositions.add(entPos);

			// Clear outside doorstep right in front of the entrance mouth
			int outX = cx + (int) Math.round(Math.cos(ang) * (domeRadius + 1.0));
			int outZ = cz + (int) Math.round(Math.sin(ang) * (domeRadius + 1.0));
			BlockPos outsidePos = new BlockPos(outX, groundY, outZ);
			if (domeSolidCells.contains(outsidePos)) {
				airCells.add(outsidePos);
			}
			// Walkable level 1x1 tunnel from entrance straight into Solarium!
			carveWalkableConnector(airCells, entPos, solariumCenter, random);
		}

		// 2C. Dense Upper Crown Cluster right below the dome (y = groundY - 2 down to groundY - 6)
		//     Mirrors the dense tightly-stacked top cluster in Walter Tschinkel's real ant nest cast (Photo 1)!
		int minTerrainNearby = findMinSurfaceY(level, surfacePos, Mth.ceil(domeRadius) + 2);
		int crownTopY = Math.min(groundY - 2, minTerrainNearby - 2);
		BlockPos crownHub = new BlockPos(cx, crownTopY, cz);

		// Walkable spiral connector from Solarium down into Crown Hub
		carveWalkableHelixSegment(airCells, solariumCenter, crownHub, random);

		int crownChamberCount = (size == AntHillSize.LARGE) ? 8 : (size == AntHillSize.MEDIUM ? 6 : 4);
		double crownBaseAng = random.nextDouble() * Math.PI * 2.0;
		List<BlockPos> crownNodes = new ArrayList<>();
		crownNodes.add(crownHub);

		for (int i = 0; i < crownChamberCount; i++) {
			double ang = crownBaseAng + i * 2.39996 + (random.nextDouble() - 0.5) * 0.5;
			double rad = 2.0 + random.nextDouble() * (domeRadius * 0.85);
			int dy = -(i % 3) * 2; // Tightly stacked horizontal layers separated by 1-block soil ceilings!
			BlockPos cPos = new BlockPos(
					cx + (int) Math.round(Math.cos(ang) * rad),
					crownTopY + dy,
					cz + (int) Math.round(Math.sin(ang) * rad)
			);
			ChamberKind kind;
			if (i == 0) kind = ChamberKind.NURSERY;
			else if (i == 1) kind = ChamberKind.FOOD;
			else if (i == 2) kind = ChamberKind.CEMETERY; // "Кладовище" / смітник in upper side zone!
			else kind = (i % 2 == 0) ? ChamberKind.NURSERY : ChamberKind.FOOD;

			int rx = 1 + (random.nextFloat() < 0.35f ? 1 : 0);
			int rz = 1;
			chambers.add(new FlatChamber(cPos, rx, rz, 1, kind));
			BlockPos parent = findNearest(cPos, crownNodes);
			carveWalkableConnector(airCells, parent, cPos, random);
			crownNodes.add(cPos);
		}

		// 2D. 1 to 3 DEEP Winding Helical / Zigzagging Vertical Shafts (EXACTLY like Photo 1!)
		//     Each shaft plunges deep underground with flat horizontal pancake chambers branching off like leaves!
		double shaftAngleBase = random.nextDouble() * Math.PI * 2.0;
		BlockPos primaryQueenPos = crownHub;
		BlockPos primaryWinteringPos = crownHub;
		int deepestQueenY = Integer.MAX_VALUE;

		for (int s = 0; s < shaftCount; s++) {
			// Spread multiple shafts gracefully apart (like the 3 parallel winding columns in Photo 1!)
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
			// Central/first shaft goes deepest; side shafts vary organically in depth just like Photo 1!
			int thisShaftDepth = (s == 0) ? maxDepth : (int) (maxDepth * (0.72f + random.nextFloat() * 0.25f));
			int shaftBottomY = groundY - thisShaftDepth;

			BlockPos shaftTop = new BlockPos(startX, shaftStartY, startZ);
			// Connect top of this shaft to nearest crown node
			carveWalkableConnector(airCells, findNearest(shaftTop, crownNodes), shaftTop, random);

			// Walk down the winding helical / zigzagging 1x1 walkable shaft!
			int curX = startX;
			int curZ = startZ;
			int curY = shaftStartY;
			int helixPhase = random.nextInt(4);
			int helixDir = random.nextBoolean() ? 1 : -1;
			int[][] cardinals = {{1, 0}, {0, 1}, {-1, 0}, {0, -1}};
			int blocksSinceLastChamber = 0;

			while (curY > shaftBottomY) {
				airCells.add(new BlockPos(curX, curY, curZ));

				// Advance horizontally by 1 block along a winding corkscrew/zigzag (Photo 1 signature!)
				if (random.nextFloat() < 0.72f) {
					helixPhase = (helixPhase + helixDir + 4) % 4;
				} else {
					helixDir = -helixDir; // Occasional gentle zigzag reversal!
					helixPhase = (helixPhase + helixDir + 4) % 4;
				}
				int nextX = curX + cardinals[helixPhase][0];
				int nextZ = curZ + cardinals[helixPhase][1];
				// Keep each winding shaft meandering smoothly around its own vertical column (never drifting 20 blocks sideways)
				if (Math.abs(nextX - startX) > 2 || Math.abs(nextZ - startZ) > 2) {
					nextX = curX + Integer.compare(startX, curX);
					nextZ = curZ + Integer.compare(startZ, curZ);
				}

				// Carve 1x1 walkable step: horizontal step at curY, then drop 1 block to curY - 1!
				airCells.add(new BlockPos(nextX, curY, nextZ));
				curX = nextX;
				curZ = nextZ;
				curY--;
				airCells.add(new BlockPos(curX, curY, curZ));
				blocksSinceLastChamber++;

				// Branch flat horizontal pancake chambers along the shaft!
				// Denser near upper half (every 2-3 blocks), sparser near bottom (every 4-5 blocks) — just like Photo 1!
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
					// Short narrow 1x1 horizontal neck connecting shaft -> flat pancake chamber!
					carveWalkableConnector(airCells, new BlockPos(curX, curY, curZ), sideChamberPos, random);
				}
			}

			// Bottom terminal chamber of each shaft:
			// Shaft 0 (deepest) ends in the Royal Queen's Chamber + nearby Wintering Chamber!
			// Additional shafts end in deep Wintering / Hibernation Chambers ("Зимувальні камери" — Wikipedia)!
			BlockPos terminalPos = new BlockPos(curX, curY, curZ);
			if (s == 0) {
				chambers.add(new FlatChamber(terminalPos, 2, 1, 2, ChamberKind.QUEEN));
				primaryQueenPos = terminalPos;
				deepestQueenY = curY;
				// Adjacent deep wintering alcove 3 blocks off the bottom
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

		// Add every flat horizontal pancake chamber's interior to airCells!
		for (FlatChamber ch : chambers) {
			addFlatPancakeChamber(airCells, ch.center(), ch.rx(), ch.rz(), ch.height());
		}

		// =========================================================================
		// PART 3: CLEAN EARTHEN LINING + CARVE OPEN AIR + POPULATE CHAMBERS!
		// =========================================================================
		// Line floors underneath every air cell and seal any accidental cave leaks with packed AntSoilBlock
		// (without bloating the delicate thin zigzag shaft geometry into a giant ugly solid box!)
		Set<BlockPos> floorAndLeakCells = new HashSet<>();
		for (BlockPos air : airCells) {
			BlockPos floor = air.below();
			if (!airCells.contains(floor) && !domeSolidCells.contains(floor)) {
				floorAndLeakCells.add(floor);
			}
			// Seal side/ceiling openings ONLY if they break into an existing natural cave/water pocket
			for (int dx = -1; dx <= 1; dx++) {
				for (int dy = -1; dy <= 1; dy++) {
					for (int dz = -1; dz <= 1; dz++) {
						if (Math.abs(dx) + Math.abs(dy) + Math.abs(dz) != 1) continue;
						BlockPos nb = air.offset(dx, dy, dz);
						if (!airCells.contains(nb) && !domeSolidCells.contains(nb) && !entrancePositions.contains(nb)) {
							int localG = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, nb.getX(), nb.getZ());
							if (nb.getY() < localG && (level.getBlockState(nb).isAir() || !level.getFluidState(nb).isEmpty())) {
								floorAndLeakCells.add(nb);
							}
						}
					}
				}
			}
		}
		for (BlockPos p : floorAndLeakCells) {
			level.setBlock(p, soil, Block.UPDATE_CLIENTS);
		}

		// Carve EVERY interior cell cleanly as AIR!
		for (BlockPos air : airCells) {
			level.setBlock(air, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
		}

		// Place AntEntranceBlock burrow doors around the dome base skirt!
		for (BlockPos entPos : entrancePositions) {
			level.setBlock(entPos, ModBlocks.ANT_ENTRANCE.defaultBlockState().setValue(AntEntranceBlock.OPEN, true), Block.UPDATE_CLIENTS);
			// Ensure solid soil directly underneath entrance mouth
			if (level.getBlockState(entPos.below()).isAir()) {
				level.setBlock(entPos.below(), soil, Block.UPDATE_CLIENTS);
			}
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
					// Wintering chamber below frost line stores winter reserves!
					placeIfAir(level, ch.center().north(), foodBlock);
				}
				default -> { }
			}
		}

		// Configure AntMoundBlockEntity with all chamber coordinates & day/night burrow doors!
		if (level.getBlockEntity(moundCorePos) instanceof AntMoundBlockEntity moundBe) {
			moundBe.configureStructure(
					loyalty, ownerUuid, size, chambers.size(),
					primaryQueenPos, primaryNursery, primaryFood, primaryTrash,
					solariumCenter, primaryWinteringPos, entrancePositions
			);
		}
		return true;
	}

	/**
	 * Carves a realistic flat, horizontal pancake-like oval chamber (1 block tall, wide & flat — Photo 1!).
	 */
	private static void addFlatPancakeChamber(Set<BlockPos> airCells, BlockPos center, int rx, int rz, int height) {
		for (int dx = -rx; dx <= rx; dx++) {
			for (int dz = -rz; dz <= rz; dz++) {
				// Elliptical/rounded pancake silhouette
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

	/**
	 * Carves a narrow 1x1 walkable horizontal/sloped connector with organic winding turns.
	 */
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
				// Step clearance so ants walk smoothly up/down 1-block steps
				airCells.add(new BlockPos(x, y, z));
				y += Integer.signum(dy);
			}
		}
	}

	/**
	 * Short walkable 1x1 helical step-down from the dome's Solarium into the upper crown hub.
	 */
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
