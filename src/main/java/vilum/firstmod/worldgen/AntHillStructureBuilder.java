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
import vilum.firstmod.block.entity.AntMoundBlockEntity;
import vilum.firstmod.colony.AntSpecies;
import vilum.firstmod.colony.ColonyLoyalty;
import vilum.firstmod.registry.ModBlocks;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Truly unique procedural Anthill Generator (5..15 chambers every time!):
 * - Natural rounded surface mound/hillock anchored into local terrain (no floating edges!)
 * - Filigree hollow-crater AntMoundBlock seamlessly integrated into the hillock crest,
 *   connected directly to a WALKABLE 1x1 spiral stepped ramp (plus organic side burrow exit)
 *   so ants freely march out to forage and carry food back underground!
 * - Organic 3D procedural chamber placement (random angles, radii, depths) guaranteeing every
 *   anthill has a completely unique layout with winding narrow 1x1 tunnels & natural loops.
 * - All underground chambers stay safely below the lowest terrain elevation in the footprint.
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

	/** Natural worldgen entry: picks a random room count anywhere from 5 to 15! */
	public static boolean buildAnthill(WorldGenLevel level, BlockPos surfacePos, AntSpecies species,
									   ColonyLoyalty loyalty, @Nullable UUID ownerUuid, RandomSource random) {
		int roomCount = (loyalty == ColonyLoyalty.PLAYER_ANTHILL)
				? (5 + random.nextInt(3))   // 5..7 rooms for player-founded anthill
				: (5 + random.nextInt(11)); // 5..15 rooms randomly for wild anthills!
		return buildAnthillWithRooms(level, surfacePos, species, loyalty, ownerUuid, roomCount, random);
	}

	/** Explicit size bracket entry (for /anthill command): still unique & randomized within size range! */
	public static boolean buildAnthill(WorldGenLevel level, BlockPos surfacePos, AntSpecies species,
									   ColonyLoyalty loyalty, @Nullable UUID ownerUuid,
									   AntHillSize size, RandomSource random) {
		int roomCount = switch (size) {
			case SMALL -> 5 + random.nextInt(3);   // 5..7
			case MEDIUM -> 8 + random.nextInt(4);  // 8..11
			case LARGE -> 12 + random.nextInt(4);  // 12..15
		};
		return buildAnthillWithRooms(level, surfacePos, species, loyalty, ownerUuid, roomCount, random);
	}

	public static boolean buildAnthillWithRooms(WorldGenLevel level, BlockPos surfacePos, AntSpecies species,
												ColonyLoyalty loyalty, @Nullable UUID ownerUuid,
												int roomCount, RandomSource random) {
		roomCount = Mth.clamp(roomCount, 5, 15);
		AntHillSize sizeBracket = roomCount <= 7 ? AntHillSize.SMALL : (roomCount <= 11 ? AntHillSize.MEDIUM : AntHillSize.LARGE);

		BlockState soil = ModBlocks.ANT_SOIL.defaultBlockState();
		BlockState accent = getSurfaceAccentForSpecies(species);
		BlockState foodBlock = (species == AntSpecies.LEAFCUTTER)
				? ModBlocks.ANT_FUNGUS.defaultBlockState()
				: ModBlocks.ANT_FOOD_STORAGE.defaultBlockState();

		int maxRadius = roomCount <= 7 ? 7 : (roomCount <= 11 ? 9 : 11);
		int minTerrainY = findMinSurfaceY(level, surfacePos, maxRadius);
		int topTierY = Math.min(surfacePos.getY() - 3, minTerrainY - 3);
		int depthSpan = roomCount <= 7 ? 4 : (roomCount <= 11 ? 7 : 10);

		if (topTierY - depthSpan < level.getMinBuildHeight() + 6) {
			return false;
		}

		// 1. Sculpt a natural rounded surface mound hillock rising gently 1..2 blocks above ground!
		//    All mound base blocks anchor down to solid ground so nothing ever floats on slopes.
		int hillRise = roomCount >= 11 ? 2 : 1;
		BlockPos moundPos = surfacePos.above(hillRise);
		Set<BlockPos> moundHillCells = buildOrganicSurfaceHillock(level, surfacePos, hillRise, roomCount, soil, accent, random);

		// 2. Plan unique procedural 3D chambers (5..15) using randomized angles, distances & wavy depths
		BlockPos vestibule = new BlockPos(surfacePos.getX(), topTierY, surfacePos.getZ());
		List<ChamberDef> chambers = generateProceduralChambers(vestibule, roomCount, maxRadius, depthSpan, random);

		// 3. Collect all air volume cells:
		//    - Walkable 1x1 spiral stepped entrance ramp from hollow crater moundPos down to vestibule!
		//    - Optional organic side burrow mouth emerging gently at the skirt of the surface hillock!
		//    - Organic meandering 1x1 tunnels connecting all chambers via randomized spanning tree + 1..3 loops!
		Set<BlockPos> airCells = new HashSet<>();
		airCells.add(vestibule);

		// Walkable 1x1 spiral stepped ramp from right beneath the hollow crater moundPos down to vestibule!
		addWalkableSpiralEntrance(airCells, moundPos, vestibule, random);

		// Add 1 (or 2 for large) natural ground-level side exit burrows at the base of the hillock so ants pour out freely!
		int sideExits = roomCount >= 11 ? 2 : 1;
		double exitBaseAngle = random.nextDouble() * Math.PI * 2.0;
		for (int e = 0; e < sideExits; e++) {
			double ang = exitBaseAngle + e * Math.PI + (random.nextDouble() - 0.5) * 0.7;
			int ex = surfacePos.getX() + (int) Math.round(Math.cos(ang) * (hillRise + 2));
			int ez = surfacePos.getZ() + (int) Math.round(Math.sin(ang) * (hillRise + 2));
			int ey = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, ex, ez);
			BlockPos exitMouth = new BlockPos(ex, ey, ez);
			// Connect side burrow mouth smoothly down to the nearest upper chamber or vestibule!
			BlockPos nearestUpper = findClosestPos(exitMouth, chambers, vestibule);
			addOrganicWindingTunnel(airCells, exitMouth.below(), nearestUpper, random);
			airCells.add(exitMouth); // Clear mouth opening right at ground edge
		}

		// Connect chambers via Minimum Spanning Tree rooted at vestibule -> guarantees 100% connectivity with unique branching!
		List<BlockPos> connected = new ArrayList<>();
		connected.add(vestibule);
		List<BlockPos> remaining = new ArrayList<>();
		for (ChamberDef ch : chambers) {
			remaining.add(ch.pos());
		}

		while (!remaining.isEmpty()) {
			BlockPos bestFrom = connected.get(0);
			BlockPos bestTo = remaining.get(0);
			double bestScore = Double.MAX_VALUE;
			for (BlockPos c : connected) {
				for (BlockPos r : remaining) {
					// Add tiny random jitter so branching looks organic rather than purely geometric
					double dist = Math.sqrt(c.distSqr(r)) + random.nextDouble() * 1.4;
					if (dist < bestScore) {
						bestScore = dist;
						bestFrom = c;
						bestTo = r;
					}
				}
			}
			addOrganicWindingTunnel(airCells, bestFrom, bestTo, random);
			connected.add(bestTo);
			remaining.remove(bestTo);
		}

		// Add 1..3 organic loop tunnels between nearby chambers (just like real branching ant galleries!)
		int extraLoops = 1 + (roomCount / 5);
		for (int l = 0; l < extraLoops && chambers.size() >= 3; l++) {
			ChamberDef a = chambers.get(random.nextInt(chambers.size()));
			ChamberDef b = chambers.stream()
					.filter(c -> c != a && c.pos().distSqr(a.pos()) <= 49.0)
					.min(Comparator.comparingDouble(c -> c.pos().distSqr(a.pos()) + random.nextDouble() * 10.0))
					.orElse(null);
			if (b != null) {
				addOrganicWindingTunnel(airCells, a.pos(), b.pos(), random);
			}
		}

		// Add compact cozy room interiors
		for (ChamberDef ch : chambers) {
			addCompactRoom(airCells, ch.pos(), ch.rx(), ch.height(), ch.rz());
		}

		// PASS 2A: Wrap underground air cells in packed AntSoilBlock (NEVER placing soil in open air outside the hillock!)
		Set<BlockPos> wallCells = new HashSet<>();
		for (BlockPos air : airCells) {
			for (int dx = -1; dx <= 1; dx++) {
				for (int dy = -1; dy <= 1; dy++) {
					for (int dz = -1; dz <= 1; dz++) {
						BlockPos neighbor = air.offset(dx, dy, dz);
						if (!airCells.contains(neighbor) && !neighbor.equals(moundPos)) {
							int localGroundY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, neighbor.getX(), neighbor.getZ());
							if (neighbor.getY() < localGroundY || moundHillCells.contains(neighbor)) {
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

		// PASS 2B: Carve EVERY interior cell as AIR so all 1x1 tunnels, spiral ramp, side exits, and rooms are 100% open!
		for (BlockPos air : airCells) {
			if (!air.equals(moundPos)) {
				level.setBlock(air, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
			}
		}

		// PASS 3: Integrate hollow-crater AntMoundBlock flush at the hillock crest + populate all chambers!
		level.setBlock(moundPos, getMoundBlockForSpecies(species), Block.UPDATE_CLIENTS);

		BlockPos primaryQueen = vestibule;
		BlockPos primaryNursery = vestibule;
		BlockPos primaryFood = vestibule;
		BlockPos primaryTrash = vestibule;

		for (ChamberDef ch : chambers) {
			switch (ch.kind()) {
				case QUEEN -> primaryQueen = ch.pos();
				case NURSERY -> {
					if (primaryNursery.equals(vestibule)) primaryNursery = ch.pos();
					placeIfAir(level, ch.pos(), ModBlocks.ANT_BROOD.defaultBlockState().setValue(AntBroodBlock.STAGE, random.nextInt(3)));
					BlockPos side = ch.pos().offset(random.nextBoolean() ? 1 : -1, 0, 0);
					placeIfAir(level, side, ModBlocks.ANT_BROOD.defaultBlockState().setValue(AntBroodBlock.STAGE, random.nextInt(2)));
				}
				case FOOD -> {
					if (primaryFood.equals(vestibule)) primaryFood = ch.pos();
					placeIfAir(level, ch.pos(), foodBlock);
					if (random.nextFloat() < 0.65f) {
						placeIfAir(level, ch.pos().north(), foodBlock);
					}
				}
				case TRASH -> {
					if (primaryTrash.equals(vestibule)) primaryTrash = ch.pos();
					placeIfAir(level, ch.pos(), ModBlocks.ANT_TRASH.defaultBlockState());
				}
				default -> { }
			}
		}

		if (level.getBlockEntity(moundPos) instanceof AntMoundBlockEntity moundBe) {
			moundBe.configureStructure(loyalty, ownerUuid, sizeBracket, roomCount, primaryQueen, primaryNursery, primaryFood, primaryTrash);
		}
		return true;
	}

	/**
	 * Builds a gently sloping organic soil hillock rising 1..2 blocks right at the anthill crest,
	 * anchoring every edge down into solid terrain below so there are zero floating blocks on slopes.
	 */
	private static Set<BlockPos> buildOrganicSurfaceHillock(WorldGenLevel level, BlockPos surfacePos,
															int hillRise, int roomCount,
															BlockState soil, BlockState accent, RandomSource random) {
		Set<BlockPos> hillCells = new HashSet<>();
		float baseRadius = (hillRise >= 2) ? 2.8f : (roomCount >= 8 ? 2.2f : 1.7f);

		for (int layer = 0; layer < hillRise; layer++) {
			float r = Math.max(1.0f, baseRadius - layer * 1.15f);
			int ri = Mth.ceil(r);
			for (int dx = -ri; dx <= ri; dx++) {
				for (int dz = -ri; dz <= ri; dz++) {
					float dist = Mth.sqrt(dx * dx + dz * dz);
					float wobble = (random.nextFloat() - 0.5f) * 0.45f;
					if (dist <= r + wobble) {
						BlockPos p = surfacePos.offset(dx, layer, dz);
						BlockState chosen = (dist < 1.1f || random.nextFloat() < 0.55f) ? soil : accent;
						level.setBlock(p, chosen, Block.UPDATE_CLIENTS);
						hillCells.add(p);

						// Anchor skirt down into sloped terrain below (up to 4 blocks)
						if (layer == 0) {
							for (int d = 1; d <= 4; d++) {
								BlockPos under = p.below(d);
								if (level.getBlockState(under).canBeReplaced()) {
									level.setBlock(under, soil, Block.UPDATE_CLIENTS);
									hillCells.add(under);
								} else {
									break;
								}
							}
						}
					}
				}
			}
		}
		return hillCells;
	}

	/**
	 * Generates 5..15 unique chamber positions in organic 3D space (never identical fixed grids!).
	 */
	private static List<ChamberDef> generateProceduralChambers(BlockPos vestibule, int roomCount,
															   int maxRadius, int depthSpan, RandomSource random) {
		List<BlockPos> positions = new ArrayList<>();
		double baseAngle = random.nextDouble() * Math.PI * 2.0;

		for (int i = 0; i < roomCount; i++) {
			BlockPos chosen = null;
			for (int attempt = 0; attempt < 40; attempt++) {
				// Golden-angle spiral + organic random jitter gives even, non-grid organic dispersion!
				double angle = baseAngle + i * 2.39996 + (random.nextDouble() - 0.5) * 0.9;
				double radius = 3.2 + random.nextDouble() * (maxRadius - 3.2);
				int dx = (int) Math.round(Math.cos(angle) * radius);
				int dz = (int) Math.round(Math.sin(angle) * radius);

				// Deeper rooms placed smoothly across 1..depthSpan below vestibule
				int dy = (i == 0)
						? -depthSpan // Deepest room reserved for Queen's Royal Chamber!
						: -random.nextInt(Math.max(1, depthSpan + 1));

				BlockPos candidate = vestibule.offset(dx, dy, dz);
				if (isFarEnough(candidate, vestibule, positions, 3.6)) {
					chosen = candidate;
					break;
				}
			}
			// Fallback if space was tight
			if (chosen == null) {
				double ang = baseAngle + i * 1.1;
				int r = 4 + (i % 4) * 2;
				chosen = vestibule.offset((int) Math.round(Math.cos(ang) * r), -(i % (depthSpan + 1)), (int) Math.round(Math.sin(ang) * r));
			}
			positions.add(chosen);
		}

		// Sort deepest first so the deepest chamber ALWAYS becomes the Royal Queen's Chamber!
		positions.sort(Comparator.comparingInt(BlockPos::getY));

		// Assign realistic chamber types (at least 1 Queen, 1 Nursery, 1 Food/Fungus, 1 Trash; rest organically varied!)
		List<ChamberDef> result = new ArrayList<>();
		for (int i = 0; i < positions.size(); i++) {
			BlockPos pos = positions.get(i);
			ChamberKind kind;
			int height = 1;
			if (i == 0) {
				kind = ChamberKind.QUEEN;
				height = 2; // Cozy royal chamber
			} else if (i == 1) {
				kind = ChamberKind.NURSERY;
			} else if (i == 2) {
				kind = ChamberKind.FOOD;
			} else if (i == 3) {
				kind = ChamberKind.TRASH;
			} else {
				int roll = random.nextInt(10);
				if (roll < 3) kind = ChamberKind.NURSERY;
				else if (roll < 7) kind = ChamberKind.FOOD;
				else if (roll < 9) kind = ChamberKind.TRASH;
				else kind = ChamberKind.GUARD;
			}
			result.add(new ChamberDef(pos, 1, height, 1, kind));
		}
		return result;
	}

	private static boolean isFarEnough(BlockPos candidate, BlockPos vestibule, List<BlockPos> existing, double minDist) {
		double minSq = minDist * minDist;
		if (candidate.distSqr(vestibule) < 9.0) {
			return false;
		}
		for (BlockPos p : existing) {
			if (candidate.distSqr(p) < minSq) {
				return false;
			}
		}
		return true;
	}

	private static BlockPos findClosestPos(BlockPos from, List<ChamberDef> chambers, BlockPos fallback) {
		BlockPos best = fallback;
		double bestDist = from.distSqr(fallback);
		for (ChamberDef ch : chambers) {
			double d = from.distSqr(ch.pos());
			if (d < bestDist) {
				bestDist = d;
				best = ch.pos();
			}
		}
		return best;
	}

	/**
	 * Carves a gentle 1x1 spiral stepped ramp from directly underneath the hollow crater AntMoundBlock
	 * down to the underground vestibule so tiny ants can effortlessly walk UP and OUT onto the surface!
	 */
	private static void addWalkableSpiralEntrance(Set<BlockPos> airCells, BlockPos moundPos, BlockPos vestibule, RandomSource random) {
		// Ring offsets around center (clockwise or counter-clockwise randomly)
		int dir = random.nextBoolean() ? 1 : -1;
		int[][] spiral = {
				{0, 0}, {1, 0}, {1, dir}, {0, dir}, {-1, dir}, {-1, 0}, {-1, -dir}, {0, -dir}
		};

		int topY = moundPos.getY() - 1;
		int bottomY = vestibule.getY();
		int idx = 0;

		// Ensure block directly beneath the hollow crater mouth is open
		airCells.add(moundPos.below());

		int prevX = moundPos.getX();
		int prevZ = moundPos.getZ();

		for (int y = topY; y >= bottomY; y--) {
			int[] off = spiral[idx % spiral.length];
			int curX = vestibule.getX() + off[0];
			int curZ = vestibule.getZ() + off[1];

			// Connect step horizontally at y+1 (upper landing) then drop 1 block to y -> 100% walkable stair!
			if (y < topY) {
				airCells.add(new BlockPos(curX, y + 1, curZ));
			}
			airCells.add(new BlockPos(curX, y, curZ));

			// Ensure corner connectivity if both X and Z moved
			if (curX != prevX && curZ != prevZ) {
				airCells.add(new BlockPos(curX, y, prevZ));
			}
			prevX = curX;
			prevZ = curZ;
			idx++;
		}
		// Connect bottom of spiral directly into vestibule
		addOrganicWindingTunnel(airCells, new BlockPos(prevX, bottomY, prevZ), vestibule, random);
	}

	private static void addCompactRoom(Set<BlockPos> airCells, BlockPos floorCenter, int rx, int height, int rz) {
		for (int dx = -rx; dx <= rx; dx++) {
			for (int dz = -rz; dz <= rz; dz++) {
				// Organic rounded cross/octagon shape (never boxy square rooms)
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
	 * Carves an organic, meandering narrow 1x1 tunnel between two points (with random natural bends
	 * instead of boring straight corridors, and smooth 1-block walkable stair steps when changing Y).
	 */
	private static void addOrganicWindingTunnel(Set<BlockPos> airCells, BlockPos from, BlockPos to, RandomSource random) {
		// Create a slight natural curve via a randomized organic bend waypoint for longer tunnels
		if (from.distSqr(to) >= 16.0) {
			int midX = (from.getX() + to.getX()) / 2 + (random.nextInt(3) - 1);
			int midY = (from.getY() + to.getY()) / 2;
			int midZ = (from.getZ() + to.getZ()) / 2 + (random.nextInt(3) - 1);
			BlockPos bend = new BlockPos(midX, midY, midZ);
			carveNarrowSegment(airCells, from, bend, random);
			carveNarrowSegment(airCells, bend, to, random);
		} else {
			carveNarrowSegment(airCells, from, to, random);
		}
	}

	private static void carveNarrowSegment(Set<BlockPos> airCells, BlockPos from, BlockPos to, RandomSource random) {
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

			// Randomly alternate X and Z steps for natural jagged/winding ant paths!
			boolean movedHoriz = false;
			if (dx != 0 && dz != 0) {
				if (random.nextBoolean()) {
					x += Integer.signum(dx);
				} else {
					z += Integer.signum(dz);
				}
				movedHoriz = true;
			} else if (dx != 0) {
				x += Integer.signum(dx);
				movedHoriz = true;
			} else if (dz != 0) {
				z += Integer.signum(dz);
				movedHoriz = true;
			}

			int remHoriz = Math.abs(to.getX() - x) + Math.abs(to.getZ() - z);
			if (dy != 0 && (!movedHoriz || Math.abs(dy) >= remHoriz || random.nextFloat() < 0.35f)) {
				// Step clearance right above lower step so tiny ants walk smoothly up/down 1-block stairs
				airCells.add(new BlockPos(x, y, z));
				y += Integer.signum(dy);
			}
		}
	}

	private static void placeIfAir(WorldGenLevel level, BlockPos pos, BlockState state) {
		if (level.getBlockState(pos).isAir()) {
			level.setBlock(pos, state, Block.UPDATE_CLIENTS);
		}
	}
}
