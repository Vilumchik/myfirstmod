package vilum.firstmod.entity.ai.navigation;

import it.unimi.dsi.fastutil.longs.Long2ByteMap;
import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.level.PathNavigationRegion;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.NodeEvaluator;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathfindingContext;
import net.minecraft.world.level.pathfinder.Target;
import org.jetbrains.annotations.Nullable;
import vilum.firstmod.entity.AntEntity;

/**
 * Full 3D surface-bound NodeEvaluator for ants:
 * - Traverses floors (preferred, malus 0), vertical walls of any height (malus 0.5),
 *   and ceilings/overhangs (malus 1.3).
 * - Strictly requires physical surface continuity (shared surface, concave inner corner,
 *   convex outer-edge wrap around a solid pivot block, or safe downward drop) so ants
 *   NEVER invent impossible mid-air paths or teleport-jumps to wall-less ceilings!
 * - Uses primitive fastutil caches per pathfinding run for near-zero GC and high TPS.
 */
public class AntClimberNodeEvaluator extends NodeEvaluator {
	private static final float WALL_MALUS = 0.45f;
	private static final float CEILING_MALUS = 1.25f;
	private static final float DROP_MALUS = 0.65f;
	private static final int MAX_SAFE_DROP = 6;

	private static final byte PASSABLE_NO = 0;
	private static final byte PASSABLE_YES = 1;

	private final Long2ByteMap passableCache = new Long2ByteOpenHashMap();
	private final Long2ByteMap floorBarrierCache = new Long2ByteOpenHashMap();
	private final Long2IntMap surfaceMaskCache = new Long2IntOpenHashMap();
	private final BlockPos.MutableBlockPos scratchPos = new BlockPos.MutableBlockPos();

	@Nullable
	private AntEntity ant;

	@Override
	public void prepare(PathNavigationRegion level, Mob mob) {
		super.prepare(level, mob);
		this.passableCache.clear();
		this.floorBarrierCache.clear();
		this.surfaceMaskCache.clear();
		this.ant = (mob instanceof AntEntity a) ? a : null;
		this.entityWidth = 1;
		this.entityHeight = 1;
		this.entityDepth = 1;
	}

	@Override
	public void done() {
		this.passableCache.clear();
		this.floorBarrierCache.clear();
		this.surfaceMaskCache.clear();
		this.ant = null;
		super.done();
	}

	@Override
	public Node getStart() {
		int sx = Mth.floor(this.mob.getX());
		int sy = Mth.floor(this.mob.getY() + 0.05);
		int sz = Mth.floor(this.mob.getZ());

		if (!isPassable(sx, sy, sz)) {
			// If ant is perched on a tall partial block (e.g. 6-layer dome), start from the air cell directly above
			if (isPassable(sx, sy + 1, sz)) {
				sy++;
			} else {
				// Search immediate 6 neighbors for a passable starting cell
				for (Direction d : Direction.values()) {
					int nx = sx + d.getStepX();
					int ny = sy + d.getStepY();
					int nz = sz + d.getStepZ();
					if (isPassable(nx, ny, nz)) {
						sx = nx;
						sy = ny;
						sz = nz;
						break;
					}
				}
			}
		}

		Node start = getNode(sx, sy, sz);
		start.type = PathType.WALKABLE;
		start.costMalus = 0.0f;
		return start;
	}

	@Override
	public Target getTarget(double x, double y, double z) {
		return getTargetNodeAt(x, y, z);
	}

	@Override
	public int getNeighbors(Node[] output, Node current) {
		int count = 0;
		int cx = current.x;
		int cy = current.y;
		int cz = current.z;
		int curMask = getSurfaceMask(cx, cy, cz);

		// If current node is mid-air (e.g. ant started mid-fall), only allow falling straight down to a surface
		if (curMask == 0) {
			Node drop = tryFindDropTarget(cx, cy, cz);
			if (drop != null && count < output.length) {
				output[count++] = drop;
			}
			return count;
		}

		// Track cardinal passability for clean corner-safe diagonal checks.
		// Vertical transitions through a cell's bottom floor barrier (e.g. a 1..4 layer AntDomeLayerBlock
		// sitting above an open AntEntranceBlock!) are physically blocked and must NEVER be traversed!
		boolean curHasBottomBarrier = hasFloorBarrier(cx, cy, cz);
		boolean passN = isPassable(cx, cy, cz - 1);
		boolean passS = isPassable(cx, cy, cz + 1);
		boolean passW = isPassable(cx - 1, cy, cz);
		boolean passE = isPassable(cx + 1, cy, cz);
		boolean passUp = isPassable(cx, cy + 1, cz) && !hasFloorBarrier(cx, cy + 1, cz);
		boolean passDown = !curHasBottomBarrier && isPassable(cx, cy - 1, cz);

		// 1. Orthogonal 6-direction surface-continuous steps
		for (Direction dir : Direction.values()) {
			if (dir == Direction.UP && !passUp) {
				continue;
			}
			if (dir == Direction.DOWN && !passDown) {
				continue;
			}
			int nx = cx + dir.getStepX();
			int ny = cy + dir.getStepY();
			int nz = cz + dir.getStepZ();
			if (!isPassable(nx, ny, nz)) {
				continue;
			}
			int nextMask = getSurfaceMask(nx, ny, nz);
			if (nextMask == 0) {
				continue;
			}
			// Require a shared climbable surface (covers flat walking, wall climbing, ceiling crawling,
			// and ALL concave 90-degree inner corners inside tunnels!)
			if ((curMask & nextMask) != 0) {
				count = tryAddNeighbor(output, count, nx, ny, nz, nextMask);
			}
		}

		// 2. Outer convex edge wraps around a shared solid pivot block
		for (Direction h : Direction.Plane.HORIZONTAL) {
			int hx = h.getStepX();
			int hz = h.getStepZ();
			boolean passH = isPassable(cx + hx, cy, cz + hz);

			// 2a. Crest UP over the top lip of a wall (OR step smoothly up a sloped dome/stair ledge) onto the floor above!
			if ((AntClimbHelper.hasSurface(curMask, h) || AntClimbHelper.hasSurface(curMask, Direction.DOWN)) && passUp) {
				int tx = cx + hx;
				int ty = cy + 1;
				int tz = cz + hz;
				if (isPassable(tx, ty, tz)) {
					int tMask = getSurfaceMask(tx, ty, tz);
					if (AntClimbHelper.hasSurface(tMask, Direction.DOWN)) {
						count = tryAddNeighbor(output, count, tx, ty, tz, tMask);
					}
				}
			}

			// 2b. Wrap DOWN over the outer edge of a floor onto the vertical wall OR lower sloped floor below!
			if (AntClimbHelper.hasSurface(curMask, Direction.DOWN) && passH && !hasFloorBarrier(cx + hx, cy, cz + hz)) {
				int tx = cx + hx;
				int ty = cy - 1;
				int tz = cz + hz;
				if (isPassable(tx, ty, tz)) {
					int tMask = getSurfaceMask(tx, ty, tz);
					if (AntClimbHelper.hasSurface(tMask, h.getOpposite()) || AntClimbHelper.hasSurface(tMask, Direction.DOWN)) {
						count = tryAddNeighbor(output, count, tx, ty, tz, tMask);
					}
				}
			}

			// 2c. Wrap DOWN from a wall under an overhanging ceiling lip!
			// Current touches wall `h` -> `current.below()` is clear -> `current.below().relative(h)` has ceiling (`UP`)
			if (AntClimbHelper.hasSurface(curMask, h) && passDown) {
				int tx = cx + hx;
				int ty = cy - 1;
				int tz = cz + hz;
				if (isPassable(tx, ty, tz)) {
					int tMask = getSurfaceMask(tx, ty, tz);
					if (AntClimbHelper.hasSurface(tMask, Direction.UP)) {
						count = tryAddNeighbor(output, count, tx, ty, tz, tMask);
					}
				}
			}

			// 2d. Wrap UP from a ceiling around an overhang edge onto a vertical wall!
			// Current touches ceiling (`UP`) -> `current.relative(h)` is clear -> `current.relative(h).above()` has wall `h.opposite()`
			if (AntClimbHelper.hasSurface(curMask, Direction.UP) && passH && !hasFloorBarrier(cx + hx, cy + 1, cz + hz)) {
				int tx = cx + hx;
				int ty = cy + 1;
				int tz = cz + hz;
				if (isPassable(tx, ty, tz)) {
					int tMask = getSurfaceMask(tx, ty, tz);
					if (AntClimbHelper.hasSurface(tMask, h.getOpposite())) {
						count = tryAddNeighbor(output, count, tx, ty, tz, tMask);
					}
				}
			}

			// 2e. Wrap AROUND a vertical 90-degree outer corner of a pillar/wall!
			// Current touches wall `h` -> side cell `current.relative(side)` is clear -> `current.relative(side).relative(h)` has wall `side.opposite()`
			if (AntClimbHelper.hasSurface(curMask, h)) {
				Direction left = h.getCounterClockWise();
				Direction right = h.getClockWise();
				count = tryAddPillarCorner(output, count, cx, cy, cz, h, left);
				count = tryAddPillarCorner(output, count, cx, cy, cz, h, right);
			}
		}

		// 3. Clearance-checked horizontal diagonals on shared floor or ceiling (prevents corner clipping!)
		int sharedPlaneMask = curMask & (AntClimbHelper.MASK_DOWN | AntClimbHelper.MASK_UP);
		if (sharedPlaneMask != 0) {
			if (passN && passE) {
				count = tryAddHorizontalDiagonal(output, count, cx + 1, cy, cz - 1, sharedPlaneMask);
			}
			if (passN && passW) {
				count = tryAddHorizontalDiagonal(output, count, cx - 1, cy, cz - 1, sharedPlaneMask);
			}
			if (passS && passE) {
				count = tryAddHorizontalDiagonal(output, count, cx + 1, cy, cz + 1, sharedPlaneMask);
			}
			if (passS && passW) {
				count = tryAddHorizontalDiagonal(output, count, cx - 1, cy, cz + 1, sharedPlaneMask);
			}
		}

		// 4. Safe drop-down onto a lower floor (e.g. dropping off a ceiling or ledge; ants take zero fall damage)
		if (passDown && !AntClimbHelper.hasSurface(curMask, Direction.DOWN)) {
			Node drop = tryFindDropTarget(cx, cy, cz);
			if (drop != null && !drop.closed && !containsNode(output, count, drop) && count < output.length) {
				output[count++] = drop;
			}
		}

		return count;
	}

	private int tryAddPillarCorner(Node[] output, int count, int cx, int cy, int cz, Direction wallDir, Direction sideDir) {
		int mx = cx + sideDir.getStepX();
		int mz = cz + sideDir.getStepZ();
		if (!isPassable(mx, cy, mz)) {
			return count;
		}
		int tx = mx + wallDir.getStepX();
		int tz = mz + wallDir.getStepZ();
		if (!isPassable(tx, cy, tz)) {
			return count;
		}
		int tMask = getSurfaceMask(tx, cy, tz);
		if (AntClimbHelper.hasSurface(tMask, sideDir.getOpposite())) {
			return tryAddNeighbor(output, count, tx, cy, tz, tMask);
		}
		return count;
	}

	private int tryAddHorizontalDiagonal(Node[] output, int count, int nx, int ny, int nz, int sharedPlaneMask) {
		if (!isPassable(nx, ny, nz)) {
			return count;
		}
		int nextMask = getSurfaceMask(nx, ny, nz);
		if ((nextMask & sharedPlaneMask) != 0) {
			return tryAddNeighbor(output, count, nx, ny, nz, nextMask);
		}
		return count;
	}

	@Nullable
	private Node tryFindDropTarget(int cx, int cy, int cz) {
		if (hasFloorBarrier(cx, cy, cz)) {
			return null;
		}
		for (int dy = 1; dy <= MAX_SAFE_DROP; dy++) {
			int ny = cy - dy;
			if (!isPassable(cx, ny, cz)) {
				return null;
			}
			int mask = getSurfaceMask(cx, ny, cz);
			if (AntClimbHelper.hasSurface(mask, Direction.DOWN)) {
				Node node = getNode(cx, ny, cz);
				if (node.closed) {
					return null;
				}
				node.type = PathType.WALKABLE;
				node.costMalus = Math.max(node.costMalus, DROP_MALUS);
				return node;
			}
			if (hasFloorBarrier(cx, ny, cz)) {
				return null;
			}
		}
		return null;
	}

	private int tryAddNeighbor(Node[] output, int count, int x, int y, int z, int surfaceMask) {
		if (count >= output.length) {
			return count;
		}
		Node node = getNode(x, y, z);
		if (node.closed || containsNode(output, count, node)) {
			return count;
		}
		node.type = PathType.WALKABLE;
		node.costMalus = surfaceMalus(surfaceMask);
		output[count++] = node;
		return count;
	}

	private static boolean containsNode(Node[] output, int count, Node candidate) {
		for (int i = 0; i < count; i++) {
			if (output[i] == candidate) {
				return true;
			}
		}
		return false;
	}

	private static float surfaceMalus(int surfaceMask) {
		if (AntClimbHelper.hasSurface(surfaceMask, Direction.DOWN)) {
			return 0.0f;
		}
		if ((surfaceMask & AntClimbHelper.MASK_HORIZONTAL) != 0) {
			return WALL_MALUS;
		}
		return CEILING_MALUS;
	}

	private boolean hasFloorBarrier(int x, int y, int z) {
		long key = BlockPos.asLong(x, y, z);
		byte cached = this.floorBarrierCache.getOrDefault(key, (byte) -1);
		if (cached != -1) {
			return cached == PASSABLE_YES;
		}
		CollisionGetter level = this.currentContext.level();
		this.scratchPos.set(x, y, z);
		boolean barrier = AntClimbHelper.hasBottomFloorBarrier(level, this.scratchPos, this.ant);
		this.floorBarrierCache.put(key, barrier ? PASSABLE_YES : PASSABLE_NO);
		return barrier;
	}

	private boolean isPassable(int x, int y, int z) {
		long key = BlockPos.asLong(x, y, z);
		byte cached = this.passableCache.getOrDefault(key, (byte) -1);
		if (cached != -1) {
			return cached == PASSABLE_YES;
		}
		CollisionGetter level = this.currentContext.level();
		this.scratchPos.set(x, y, z);
		boolean pass = AntClimbHelper.isPassableCell(level, this.scratchPos, this.ant);
		this.passableCache.put(key, pass ? PASSABLE_YES : PASSABLE_NO);
		return pass;
	}

	private int getSurfaceMask(int x, int y, int z) {
		long key = BlockPos.asLong(x, y, z);
		int cached = this.surfaceMaskCache.getOrDefault(key, -1);
		if (cached != -1) {
			return cached;
		}
		CollisionGetter level = this.currentContext.level();
		this.scratchPos.set(x, y, z);
		int mask = AntClimbHelper.getSurfaceMask(level, this.scratchPos, this.ant);
		this.surfaceMaskCache.put(key, mask);
		return mask;
	}

	@Override
	public PathType getPathTypeOfMob(PathfindingContext context, int x, int y, int z, Mob mob) {
		return getPathType(context, x, y, z);
	}

	@Override
	public PathType getPathType(PathfindingContext context, int x, int y, int z) {
		this.scratchPos.set(x, y, z);
		CollisionGetter level = context.level();
		if (AntClimbHelper.isHazardous(level.getBlockState(this.scratchPos))) {
			return PathType.DANGER_OTHER;
		}
		if (!AntClimbHelper.isPassableCell(level, this.scratchPos, this.ant)) {
			return PathType.BLOCKED;
		}
		int mask = AntClimbHelper.getSurfaceMask(level, this.scratchPos, this.ant);
		return mask != 0 ? PathType.WALKABLE : PathType.OPEN;
	}
}
