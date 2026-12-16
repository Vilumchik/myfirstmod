package vilum.firstmod.entity.ai.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import vilum.firstmod.block.AntDomeLayerBlock;
import vilum.firstmod.block.AntEntranceBlock;
import vilum.firstmod.entity.AntEntity;

/**
 * Shared 3D geometry and block-classification helpers for bug-free ant wall & ceiling climbing.
 * Uses actual VoxelShape collision tests rather than naive block-grid guesses.
 */
public final class AntClimbHelper {
	public static final int MASK_DOWN = 1 << Direction.DOWN.ordinal();
	public static final int MASK_UP = 1 << Direction.UP.ordinal();
	public static final int MASK_NORTH = 1 << Direction.NORTH.ordinal();
	public static final int MASK_SOUTH = 1 << Direction.SOUTH.ordinal();
	public static final int MASK_WEST = 1 << Direction.WEST.ordinal();
	public static final int MASK_EAST = 1 << Direction.EAST.ordinal();
	public static final int MASK_HORIZONTAL = MASK_NORTH | MASK_SOUTH | MASK_WEST | MASK_EAST;

	private AntClimbHelper() {
	}

	public static int bit(Direction dir) {
		return 1 << dir.ordinal();
	}

	public static boolean hasSurface(int mask, Direction dir) {
		return (mask & bit(dir)) != 0;
	}

	public static boolean isHazardous(BlockState state) {
		if (!state.getFluidState().isEmpty()) {
			return true;
		}
		return state.is(Blocks.FIRE)
				|| state.is(Blocks.SOUL_FIRE)
				|| state.is(Blocks.CAMPFIRE)
				|| state.is(Blocks.SOUL_CAMPFIRE)
				|| state.is(Blocks.MAGMA_BLOCK)
				|| state.is(Blocks.CACTUS)
				|| state.is(Blocks.SWEET_BERRY_BUSH)
				|| state.is(Blocks.WITHER_ROSE)
				|| state.is(Blocks.COBWEB)
				|| state.is(Blocks.POWDER_SNOW);
	}

	/**
	 * True if an ant can safely stand on, walk across, or cling to the surface of this block.
	 */
	public static boolean isClimbableBlock(CollisionGetter level, BlockPos pos, @Nullable AntEntity ant) {
		BlockState state = level.getBlockState(pos);
		if (state.isAir() || isHazardous(state)) {
			return false;
		}
		// Open anthill burrow doorways are empty walkthrough passages for ants, never climb walls
		if (state.getBlock() instanceof AntEntranceBlock && state.getValue(AntEntranceBlock.OPEN)) {
			return false;
		}
		CollisionContext ctx = ant != null ? CollisionContext.of(ant) : CollisionContext.empty();
		VoxelShape shape = state.getCollisionShape(level, pos, ctx);
		return !shape.isEmpty();
	}

	/**
	 * True if {@code pos} is a passable cell that itself contains a solid floor layer at its bottom
	 * (such as a 1..4 layer {@link AntDomeLayerBlock}, bottom slab, or chamber pile).
	 * Ants can walk ON TOP of this block inside {@code pos}, but CANNOT phase vertically DOWN through
	 * its floor into {@code pos.below()} or UP from {@code pos.below()} through its underside!
	 */
	public static boolean hasBottomFloorBarrier(CollisionGetter level, BlockPos pos, @Nullable AntEntity ant) {
		BlockState state = level.getBlockState(pos);
		if (state.isAir() || isHazardous(state)) {
			return false;
		}
		if (state.getBlock() instanceof AntEntranceBlock && state.getValue(AntEntranceBlock.OPEN)) {
			return false;
		}
		CollisionContext ctx = ant != null ? CollisionContext.of(ant) : CollisionContext.empty();
		VoxelShape shape = state.getCollisionShape(level, pos, ctx);
		return !shape.isEmpty() && shape.min(Direction.Axis.Y) <= 0.05;
	}

	/**
	 * True if an ant can pass through (occupy) the 1x1x1 cell at {@code pos}.
	 */
	public static boolean isPassableCell(CollisionGetter level, BlockPos pos, @Nullable AntEntity ant) {
		BlockState state = level.getBlockState(pos);
		if (state.isAir()) {
			return true;
		}
		if (isHazardous(state)) {
			return false;
		}
		if (state.getBlock() instanceof AntEntranceBlock) {
			return state.getValue(AntEntranceBlock.OPEN);
		}
		// Partial smooth anthill dome layers (<= 4 layers = <= 0.5 blocks tall) leave plenty of space for tiny ants!
		if (state.getBlock() instanceof AntDomeLayerBlock && state.getValue(AntDomeLayerBlock.LAYERS) <= 4) {
			return true;
		}
		CollisionContext ctx = ant != null ? CollisionContext.of(ant) : CollisionContext.empty();
		VoxelShape shape = state.getCollisionShape(level, pos, ctx);
		if (shape.isEmpty()) {
			return true;
		}
		// Allow walking on top of low partial blocks (carpets, thin slabs <= 0.55) inside the same cell
		double maxY = shape.max(Direction.Axis.Y);
		return maxY <= 0.55 && shape.min(Direction.Axis.Y) <= 0.05;
	}

	/**
	 * True if {@code neighborPos} provides a full climbable support face in direction {@code dirFromCell}
	 * relative to an adjacent passable cell. Prevents thin floor decorations (3px brood, 6px food piles,
	 * thin dome layers) from falsely registering as full vertical walls or elevated floors!
	 */
	public static boolean isDirectionalSurfaceSupport(CollisionGetter level, BlockPos neighborPos,
													  Direction dirFromCell, @Nullable AntEntity ant) {
		BlockState state = level.getBlockState(neighborPos);
		if (state.isAir() || isHazardous(state)) {
			return false;
		}
		if (state.getBlock() instanceof AntEntranceBlock && state.getValue(AntEntranceBlock.OPEN)) {
			return false;
		}
		CollisionContext ctx = ant != null ? CollisionContext.of(ant) : CollisionContext.empty();
		VoxelShape shape = state.getCollisionShape(level, neighborPos, ctx);
		if (shape.isEmpty()) {
			return false;
		}
		if (dirFromCell == Direction.DOWN) {
			// Continuous coverage with isPassableCell (<= 0.55): any block taller than 0.55 (including 5-layer domes & fungus)
			// acts as a valid floor for the cell directly above it, eliminating any dead zone!
			return shape.max(Direction.Axis.Y) > 0.55;
		}
		if (dirFromCell == Direction.UP) {
			// Must actually reach near the bottom of the block above to act as ceiling for the cell below
			return shape.min(Direction.Axis.Y) <= 0.25;
		}
		// Horizontal wall: must be tall enough to climb (>= 0.75 blocks), not a low floor pile
		return shape.max(Direction.Axis.Y) >= 0.75;
	}

	/**
	 * Returns a 6-bit mask of which adjacent directions from {@code cellPos} have a climbable solid surface.
	 * If {@code cellPos} itself contains a low partial block (e.g. a low dome layer, slab, or chamber pile), DOWN is included.
	 */
	public static int getSurfaceMask(CollisionGetter level, BlockPos cellPos, @Nullable AntEntity ant) {
		int mask = 0;
		BlockState selfState = level.getBlockState(cellPos);
		if (!selfState.isAir() && !(selfState.getBlock() instanceof AntEntranceBlock) && !isHazardous(selfState)) {
			CollisionContext ctx = ant != null ? CollisionContext.of(ant) : CollisionContext.empty();
			VoxelShape selfShape = selfState.getCollisionShape(level, cellPos, ctx);
			if (!selfShape.isEmpty() && selfShape.max(Direction.Axis.Y) <= 0.55) {
				mask |= MASK_DOWN;
			}
		}

		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
		for (Direction dir : Direction.values()) {
			if (dir == Direction.DOWN && (mask & MASK_DOWN) != 0) {
				continue;
			}
			cursor.setWithOffset(cellPos, dir);
			if (isDirectionalSurfaceSupport(level, cursor, dir, ant)) {
				mask |= bit(dir);
			}
		}
		return mask;
	}

	/**
	 * Exact AABB face-contact probe: builds a razor-thin slice immediately outside the {@code dir} face
	 * of the entity's bounding box and checks whether any climbable solid block intersects it.
	 * Because this uses the actual AABB (inset slightly on orthogonal axes), a ceiling 0.7 blocks above
	 * a floor-standing ant will NEVER register as touching!
	 */
	public static boolean hasSolidContact(CollisionGetter level, AntEntity ant, Direction dir, double probeDist) {
		return findContactBlockPos(level, ant, dir, probeDist) != null;
	}

	/**
	 * Like {@link #hasSolidContact}, but returns the exact {@link BlockPos} of the climbable block
	 * touching the entity's {@code dir} face, or {@code null} if no climbable block touches that face.
	 */
	@Nullable
	public static BlockPos findContactBlockPos(CollisionGetter level, AntEntity ant, Direction dir, double probeDist) {
		AABB box = ant.getBoundingBox();
		double insetX = Math.min(0.03, (box.maxX - box.minX) * 0.15);
		double insetY = Math.min(0.03, (box.maxY - box.minY) * 0.15);
		double insetZ = Math.min(0.03, (box.maxZ - box.minZ) * 0.15);

		AABB probe = switch (dir) {
			case DOWN -> new AABB(box.minX + insetX, box.minY - probeDist, box.minZ + insetZ,
					box.maxX - insetX, box.minY + 0.01, box.maxZ - insetZ);
			case UP -> new AABB(box.minX + insetX, box.maxY - 0.01, box.minZ + insetZ,
					box.maxX - insetX, box.maxY + probeDist, box.maxZ - insetZ);
			case NORTH -> new AABB(box.minX + insetX, box.minY + insetY, box.minZ - probeDist,
					box.maxX - insetX, box.maxY - insetY, box.minZ + 0.01);
			case SOUTH -> new AABB(box.minX + insetX, box.minY + insetY, box.maxZ - 0.01,
					box.maxX - insetX, box.maxY - insetY, box.maxZ + probeDist);
			case WEST -> new AABB(box.minX - probeDist, box.minY + insetY, box.minZ + insetZ,
					box.minX + 0.01, box.maxY - insetY, box.maxZ - insetZ);
			case EAST -> new AABB(box.maxX - 0.01, box.minY + insetY, box.minZ + insetZ,
					box.maxX + probeDist, box.maxY - insetY, box.maxZ - insetZ);
		};

		int minX = (int) Math.floor(probe.minX);
		int minY = (int) Math.floor(probe.minY);
		int minZ = (int) Math.floor(probe.minZ);
		int maxX = (int) Math.floor(probe.maxX);
		int maxY = (int) Math.floor(probe.maxY);
		int maxZ = (int) Math.floor(probe.maxZ);

		CollisionContext ctx = CollisionContext.of(ant);
		BlockPos bestPos = null;
		double bestDistSq = Double.MAX_VALUE;
		double cx = (box.minX + box.maxX) * 0.5;
		double cy = (box.minY + box.maxY) * 0.5;
		double cz = (box.minZ + box.maxZ) * 0.5;

		BlockPos.MutableBlockPos mutable = new BlockPos.MutableBlockPos();
		for (int x = minX; x <= maxX; x++) {
			for (int y = minY; y <= maxY; y++) {
				for (int z = minZ; z <= maxZ; z++) {
					mutable.set(x, y, z);
					BlockState state = level.getBlockState(mutable);
					if (state.isAir() || isHazardous(state)) {
						continue;
					}
					if (state.getBlock() instanceof AntEntranceBlock && state.getValue(AntEntranceBlock.OPEN)) {
						continue;
					}
					VoxelShape shape = state.getCollisionShape(level, mutable, ctx);
					if (shape.isEmpty()) {
						continue;
					}
					if (shape.move(x, y, z).bounds().intersects(probe) && intersectsShape(shape, x, y, z, probe)) {
						double dx = (x + 0.5) - cx;
						double dy = (y + 0.5) - cy;
						double dz = (z + 0.5) - cz;
						double dSq = dx * dx + dy * dy + dz * dz;
						if (dSq < bestDistSq) {
							bestDistSq = dSq;
							bestPos = mutable.immutable();
						}
					}
				}
			}
		}
		return bestPos;
	}

	/**
	 * Checks whether a horizontal wall in direction {@code dir} extends above {@code minHeightAboveFeet}
	 * relative to the ant's current Y, so ants step over gentle low dome layers instead of wall-climbing them.
	 */
	public static boolean hasTallWallContact(CollisionGetter level, AntEntity ant, Direction dir, double probeDist, double minHeightAboveFeet) {
		if (!dir.getAxis().isHorizontal()) {
			return false;
		}
		AABB box = ant.getBoundingBox();
		double checkMinY = box.minY + minHeightAboveFeet;
		double checkMaxY = Math.max(checkMinY + 0.12, box.maxY + 0.35);
		double inset = Math.min(0.03, (box.maxX - box.minX) * 0.15);

		AABB probe = switch (dir) {
			case NORTH -> new AABB(box.minX + inset, checkMinY, box.minZ - probeDist,
					box.maxX - inset, checkMaxY, box.minZ + 0.01);
			case SOUTH -> new AABB(box.minX + inset, checkMinY, box.maxZ - 0.01,
					box.maxX - inset, checkMaxY, box.maxZ + probeDist);
			case WEST -> new AABB(box.minX - probeDist, checkMinY, box.minZ + inset,
					box.minX + 0.01, checkMaxY, box.maxZ - inset);
			case EAST -> new AABB(box.maxX - 0.01, checkMinY, box.minZ + inset,
					box.maxX + probeDist, checkMaxY, box.maxZ - inset);
			default -> box;
		};

		int minX = (int) Math.floor(probe.minX);
		int minY = (int) Math.floor(probe.minY);
		int minZ = (int) Math.floor(probe.minZ);
		int maxX = (int) Math.floor(probe.maxX);
		int maxY = (int) Math.floor(probe.maxY);
		int maxZ = (int) Math.floor(probe.maxZ);

		CollisionContext ctx = CollisionContext.of(ant);
		BlockPos.MutableBlockPos mutable = new BlockPos.MutableBlockPos();
		for (int x = minX; x <= maxX; x++) {
			for (int y = minY; y <= maxY; y++) {
				for (int z = minZ; z <= maxZ; z++) {
					mutable.set(x, y, z);
					BlockState state = level.getBlockState(mutable);
					if (state.isAir() || isHazardous(state)) {
						continue;
					}
					if (state.getBlock() instanceof AntEntranceBlock && state.getValue(AntEntranceBlock.OPEN)) {
						continue;
					}
					VoxelShape shape = state.getCollisionShape(level, mutable, ctx);
					if (!shape.isEmpty() && intersectsShape(shape, x, y, z, probe)) {
						return true;
					}
				}
			}
		}
		return false;
	}

	private static boolean intersectsShape(VoxelShape shape, int bx, int by, int bz, AABB probe) {
		for (AABB part : shape.toAabbs()) {
			if (part.move(bx, by, bz).intersects(probe)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Floor height inside {@code cellPos} (accounts for partial blocks like AntDomeLayerBlock or slabs).
	 */
	public static double getFloorY(CollisionGetter level, BlockPos cellPos, @Nullable AntEntity ant) {
		BlockState selfState = level.getBlockState(cellPos);
		if (!selfState.isAir() && !(selfState.getBlock() instanceof AntEntranceBlock)) {
			CollisionContext ctx = ant != null ? CollisionContext.of(ant) : CollisionContext.empty();
			VoxelShape selfShape = selfState.getCollisionShape(level, cellPos, ctx);
			if (!selfShape.isEmpty()) {
				return cellPos.getY() + selfShape.max(Direction.Axis.Y);
			}
		}
		BlockPos below = cellPos.below();
		BlockState belowState = level.getBlockState(below);
		if (!belowState.isAir()) {
			CollisionContext ctx = ant != null ? CollisionContext.of(ant) : CollisionContext.empty();
			VoxelShape belowShape = belowState.getCollisionShape(level, below, ctx);
			if (!belowShape.isEmpty()) {
				return below.getY() + belowShape.max(Direction.Axis.Y);
			}
		}
		return cellPos.getY();
	}

	public record SurfaceWaypoint(Vec3 pos, Direction preferredFace) {
	}

	/**
	 * Computes the exact 3D waypoint position and preferred surface inside {@code nodePos},
	 * hugging the floor on floor nodes, hugging the best shared wall on wall nodes,
	 * and hugging the ceiling on ceiling-only nodes so ants never lose surface contact in tunnels!
	 */
	public static SurfaceWaypoint computeWaypoint(CollisionGetter level, BlockPos nodePos,
												  @Nullable BlockPos nextNodePos, AntEntity ant) {
		int mask = getSurfaceMask(level, nodePos, ant);
		int nextMask = nextNodePos != null ? getSurfaceMask(level, nextNodePos, ant) : 0;
		Direction currentFace = ant.getClimbFace();

		double halfW = ant.getBbWidth() * 0.5;
		double antH = ant.getBbHeight();

		boolean goingUp = nextNodePos != null && nextNodePos.getY() > nodePos.getY();
		boolean nextHasFloor = hasSurface(nextMask, Direction.DOWN);

		// CRITICAL OVERHANG FIX:
		// If the ant is still on a DIFFERENT Y level than nodePos (e.g. ant is at Y=63 climbing UP into nodePos at Y=64),
		// ONLY pick a horizontal wall that ACTUALLY EXISTS at BOTH the ant's current level AND nodePos!
		// Otherwise an overhanging wall that exists only at Y=64 (with air underneath at Y=63) will pull the ant
		// under the overhang where it has nothing to climb!
		BlockPos antPos = ant.blockPosition();
		boolean sameColumn = antPos.getX() == nodePos.getX() && antPos.getZ() == nodePos.getZ();
		if (antPos.getY() != nodePos.getY()
				&& Math.abs(antPos.getX() - nodePos.getX()) <= 1
				&& Math.abs(antPos.getZ() - nodePos.getZ()) <= 1
				&& (sameColumn || !hasSurface(mask, Direction.DOWN))) {
			int antMask = getSurfaceMask(level, antPos, ant);
			int bridgeWalls = mask & antMask & MASK_HORIZONTAL;
			if (bridgeWalls != 0) {
				Direction bridgeDir = pickWallFromMask(bridgeWalls, nextMask, currentFace);
				if (bridgeDir != null) {
					double yFrac = nodePos.getY() > antPos.getY() ? 0.72 : 0.25;
					return wallWaypoint(nodePos, bridgeDir, halfW, antH, yFrac);
				}
			}
		}

		// 1. If this node has a floor and we aren't actively climbing vertically up a shaft with no floor next
		if (hasSurface(mask, Direction.DOWN) && (!goingUp || nextHasFloor || currentFace == Direction.DOWN)) {
			// Check if we need to climb straight up a wall right out of this floor node
			if (goingUp && !nextHasFloor) {
				Direction bestWall = pickBestHorizontalWall(mask, nextMask, nodePos, nextNodePos, currentFace);
				if (bestWall != null) {
					return wallWaypoint(nodePos, bestWall, halfW, antH, 0.35);
				}
			}
			double floorY = getFloorY(level, nodePos, ant);
			return new SurfaceWaypoint(new Vec3(nodePos.getX() + 0.5, floorY, nodePos.getZ() + 0.5), Direction.DOWN);
		}

		// 2. If moving horizontally across a ceiling bridge where both nodes share a ceiling (UP)
		//    and share neither a floor nor a horizontal wall, hug the ceiling cleanly!
		if (nextNodePos != null && !goingUp && nextNodePos.getY() == nodePos.getY()
				&& hasSurface(mask, Direction.UP) && hasSurface(nextMask, Direction.UP)
				&& ((mask & nextMask & MASK_HORIZONTAL) == 0)
				&& (!hasSurface(mask, Direction.DOWN) || !hasSurface(nextMask, Direction.DOWN))) {
			double ceilY = nodePos.getY() + 1.0 - antH + 0.02;
			return new SurfaceWaypoint(new Vec3(nodePos.getX() + 0.5, ceilY, nodePos.getZ() + 0.5), Direction.UP);
		}

		// 3. Wall node: pick wall shared with nextNodePos (or wall whose top is nextNodePos's floor, or current wall!)
		Direction wallDir = pickBestHorizontalWall(mask, nextMask, nodePos, nextNodePos, currentFace);
		if (wallDir != null) {
			double yFrac = 0.5;
			if (nextNodePos != null) {
				if (nextNodePos.getY() > nodePos.getY()) {
					yFrac = 0.72; // Aim high in cell when ascending / cresting a ledge
				} else if (nextNodePos.getY() < nodePos.getY()) {
					yFrac = 0.25; // Aim low in cell when descending
				}
			}
			return wallWaypoint(nodePos, wallDir, halfW, antH, yFrac);
		}

		// 4. Ceiling node: hug the underside of the ceiling block so ant stays firmly attached!
		if (hasSurface(mask, Direction.UP)) {
			double ceilY = nodePos.getY() + 1.0 - antH + 0.02;
			return new SurfaceWaypoint(new Vec3(nodePos.getX() + 0.5, ceilY, nodePos.getZ() + 0.5), Direction.UP);
		}

		// 5. Fallback (e.g. drop-down air cell): center of cell
		return new SurfaceWaypoint(new Vec3(nodePos.getX() + 0.5, nodePos.getY() + 0.1, nodePos.getZ() + 0.5), Direction.DOWN);
	}

	private static SurfaceWaypoint wallWaypoint(BlockPos nodePos, Direction wallDir, double halfW, double antH, double yFrac) {
		double hug = Math.max(0.05, 0.5 - halfW - 0.01);
		double wx = nodePos.getX() + 0.5 + wallDir.getStepX() * hug;
		double wz = nodePos.getZ() + 0.5 + wallDir.getStepZ() * hug;
		double wy = nodePos.getY() + Math.max(0.05, Math.min(1.0 - antH, yFrac - antH * 0.5));
		return new SurfaceWaypoint(new Vec3(wx, wy, wz), wallDir);
	}

	@Nullable
	private static Direction pickWallFromMask(int wallMask, int nextMask, Direction currentFace) {
		if (currentFace.getAxis().isHorizontal() && hasSurface(wallMask, currentFace)) {
			return currentFace;
		}
		int sharedNext = wallMask & nextMask;
		if (sharedNext != 0) {
			for (Direction d : Direction.Plane.HORIZONTAL) {
				if (hasSurface(sharedNext, d)) {
					return d;
				}
			}
		}
		for (Direction d : Direction.Plane.HORIZONTAL) {
			if (hasSurface(wallMask, d)) {
				return d;
			}
		}
		return null;
	}

	@Nullable
	private static Direction pickBestHorizontalWall(int mask, int nextMask, BlockPos nodePos,
													@Nullable BlockPos nextNodePos, Direction currentFace) {
		int horiz = mask & MASK_HORIZONTAL;
		if (horiz == 0) {
			return null;
		}
		// Priority 1: If nextNodePos is diagonally up-and-over a wall (cresting a ledge), climb THAT wall!
		if (nextNodePos != null && nextNodePos.getY() > nodePos.getY()) {
			int dx = nextNodePos.getX() - nodePos.getX();
			int dz = nextNodePos.getZ() - nodePos.getZ();
			for (Direction d : Direction.Plane.HORIZONTAL) {
				if (hasSurface(mask, d) && (d.getStepX() * dx > 0 || d.getStepZ() * dz > 0)) {
					return d;
				}
			}
		}
		// Priority 2: Keep current wall if still present and shared with next node
		if (currentFace.getAxis().isHorizontal() && hasSurface(mask, currentFace) && hasSurface(nextMask, currentFace)) {
			return currentFace;
		}
		// Priority 3: Any horizontal wall shared by both current node and next node
		int shared = horiz & nextMask;
		if (shared != 0) {
			for (Direction d : Direction.Plane.HORIZONTAL) {
				if (hasSurface(shared, d)) {
					return d;
				}
			}
		}
		// Priority 4: Keep current wall if present on current node
		if (currentFace.getAxis().isHorizontal() && hasSurface(mask, currentFace)) {
			return currentFace;
		}
		// Priority 5: Any available horizontal wall on current node
		for (Direction d : Direction.Plane.HORIZONTAL) {
			if (hasSurface(mask, d)) {
				return d;
			}
		}
		return null;
	}
}
