package vilum.firstmod.entity.ai;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.LandRandomPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import vilum.firstmod.block.AntEntranceBlock;
import vilum.firstmod.block.entity.AntMoundBlockEntity;
import vilum.firstmod.colony.AntCaste;
import vilum.firstmod.colony.ColonyData;
import vilum.firstmod.entity.AntEntity;
import vilum.firstmod.entity.ai.navigation.AntClimbHelper;
import vilum.firstmod.registry.ModBlocks;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

/**
 * Anthill-aware strolling AI replacing vanilla WaterAvoidingRandomStrollGoal:
 * - Vanilla LandRandomPos shoots upward through solid rock underground, forcing every underground
 *   ant to chase unreachable surface coordinates and clump in chamber corners on partial paths!
 * - AntStrollGoal samples real passable underground chambers/tunnels when under a roof,
 *   occasionally patrols between colony chambers & open entrances, and ALWAYS verifies
 *   {@code path.canReach()} so ants never pile up in dead-end corners!
 */
public class AntStrollGoal extends Goal {
	private final AntEntity ant;
	private final double speedModifier;
	@Nullable
	private Path plannedPath;
	private int cooldownTicks = 0;
	private int activeTicks = 0;

	public AntStrollGoal(AntEntity ant, double speedModifier) {
		this.ant = ant;
		this.speedModifier = speedModifier;
		this.setFlags(EnumSet.of(Goal.Flag.MOVE));
	}

	@Override
	public boolean canUse() {
		if (ant.isNuptialFlying() || ant.getTarget() != null || ant.isVehicle()) {
			return false;
		}
		if (!ant.getNavigation().isDone()) {
			return false;
		}
		if (this.cooldownTicks > 0) {
			this.cooldownTicks--;
			return false;
		}
		if (!(ant.level() instanceof ServerLevel serverLevel)) {
			return false;
		}

		this.plannedPath = findReachableStrollPath(serverLevel);
		if (this.plannedPath == null) {
			this.cooldownTicks = 25 + ant.getRandom().nextInt(25);
			return false;
		}
		return true;
	}

	@Override
	public boolean canContinueToUse() {
		return !ant.isNuptialFlying()
				&& ant.getTarget() == null
				&& !ant.getNavigation().isDone()
				&& this.activeTicks < 180;
	}

	@Override
	public void start() {
		this.activeTicks = 0;
		if (this.plannedPath != null) {
			ant.getNavigation().moveTo(this.plannedPath, this.speedModifier);
			this.plannedPath = null;
		}
	}

	@Override
	public void tick() {
		this.activeTicks++;
	}

	@Override
	public void stop() {
		this.plannedPath = null;
		this.cooldownTicks = 20 + ant.getRandom().nextInt(35);
	}

	@Nullable
	private Path findReachableStrollPath(ServerLevel level) {
		RandomSource random = ant.getRandom();
		BlockPos origin = ant.blockPosition();
		boolean underground = !level.canSeeSky(origin);

		// 1. Underground non-queen colony ants occasionally patrol to another chamber or open surface entrance
		if (underground && ant.getCaste() != AntCaste.QUEEN && random.nextFloat() < 0.35f) {
			BlockPos hubTarget = pickColonyPatrolTarget(level, random);
			if (hubTarget != null && hubTarget.distSqr(origin) >= 6.0) {
				int accuracy = level.getBlockState(hubTarget).is(ModBlocks.ANT_ENTRANCE) ? 0 : 1;
				Path p = ant.getNavigation().createPath(hubTarget, accuracy);
				if (p != null && p.canReach()) {
					return p;
				}
			}
		}

		// 2. Underground: sample actual passable surface-supported cells in nearby chambers & tunnels
		if (underground) {
			int radiusXZ = (ant.getCaste() == AntCaste.QUEEN) ? 3 : 8;
			int radiusY = (ant.getCaste() == AntCaste.QUEEN) ? 1 : 5;
			int pathTests = 0;
			BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

			for (int attempt = 0; attempt < 28 && pathTests < 3; attempt++) {
				int dx = random.nextInt(radiusXZ * 2 + 1) - radiusXZ;
				int dy = random.nextInt(radiusY * 2 + 1) - radiusY;
				int dz = random.nextInt(radiusXZ * 2 + 1) - radiusXZ;
				if (dx * dx + dy * dy + dz * dz < 4) {
					continue;
				}
				cursor.set(origin.getX() + dx, origin.getY() + dy, origin.getZ() + dz);
				if (!AntClimbHelper.isPassableCell(level, cursor, ant)) {
					continue;
				}
				int mask = AntClimbHelper.getSurfaceMask(level, cursor, ant);
				if (mask == 0) {
					continue;
				}
				// Prefer floor-supported stroll destinations so ants don't randomly stroll onto dead-end ceilings
				if (!AntClimbHelper.hasSurface(mask, net.minecraft.core.Direction.DOWN) && random.nextFloat() < 0.75f) {
					continue;
				}
				pathTests++;
				Path p = ant.getNavigation().createPath(cursor.immutable(), 1);
				if (p != null && p.canReach()) {
					return p;
				}
			}
			return null;
		}

		// 3. Outdoors: use LandRandomPos and require a reachable path (never partial-path corner clumping)
		for (int attempt = 0; attempt < 3; attempt++) {
			Vec3 pos = LandRandomPos.getPos(ant, 10, 5);
			if (pos == null) {
				continue;
			}
			BlockPos bp = BlockPos.containing(pos);
			Path p = ant.getNavigation().createPath(bp, 1);
			if (p != null && p.canReach()) {
				return p;
			}
		}
		return null;
	}

	@Nullable
	private BlockPos pickColonyPatrolTarget(ServerLevel level, RandomSource random) {
		ColonyData colony = ant.getColony(level);
		BlockPos home = colony != null ? colony.getHomePos() : ant.getHomePos();
		if (home == null) {
			return null;
		}

		List<BlockPos> candidates = new ArrayList<>();
		if (colony != null) {
			if (colony.getNurseryChamber() != null) candidates.add(colony.getNurseryChamber());
			if (colony.getFoodChamber() != null) candidates.add(colony.getFoodChamber());
			if (colony.getTrashChamber() != null) candidates.add(colony.getTrashChamber());
		}
		if (level.getBlockEntity(home) instanceof AntMoundBlockEntity moundBe) {
			if (moundBe.getSolariumChamber() != null) {
				candidates.add(moundBe.getSolariumChamber());
			}
			for (BlockPos ent : moundBe.getEntrancePositions()) {
				BlockState st = level.getBlockState(ent);
				if (st.is(ModBlocks.ANT_ENTRANCE) && st.getValue(AntEntranceBlock.OPEN)) {
					candidates.add(ent);
				}
			}
		}
		if (candidates.isEmpty()) {
			return null;
		}
		return candidates.get(random.nextInt(candidates.size()));
	}
}
