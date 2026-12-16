package vilum.firstmod.entity.ai;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.pathfinder.Path;
import vilum.firstmod.block.AntEntranceBlock;
import vilum.firstmod.block.entity.AntMoundBlockEntity;
import vilum.firstmod.colony.AntCaste;
import vilum.firstmod.colony.ColonyData;
import vilum.firstmod.colony.ColonyLoyalty;
import vilum.firstmod.colony.ColonyManager;
import vilum.firstmod.colony.ColonyWarManager;
import vilum.firstmod.entity.AntEntity;
import vilum.firstmod.registry.ModBlocks;

import java.util.EnumSet;

/**
 * Marches colony soldiers (and mobilized forager workers) toward an enemy anthill
 * when two colonies' invisible territories overlap and war breaks out.
 * Once raiders reach the enemy mound (and defeat local guards), they gnaw down
 * the rival mound until it collapses!
 */
public class AntColonyWarGoal extends Goal {
	private final AntEntity ant;
	private int repathCooldown = 0;
	private int siegeCooldown = 0;

	public AntColonyWarGoal(AntEntity ant) {
		this.ant = ant;
		this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
	}

	private boolean isWarRaider() {
		if (ant.getLoyalty() == ColonyLoyalty.FORMICARIUM) {
			return false;
		}
		AntCaste caste = ant.getCaste();
		if (caste == AntCaste.SOLDIER) {
			return true;
		}
		// Half of forager workers join war raids while the rest keep gathering food & tending brood
		return caste == AntCaste.WORKER
				&& ant.getRole() == AntEntity.ROLE_FORAGER
				&& (ant.getUUID().getLeastSignificantBits() & 1L) == 0L;
	}

	@Override
	public boolean canUse() {
		if (!isWarRaider() || ant.getTarget() != null) {
			return false;
		}
		if (!(ant.level() instanceof ServerLevel serverLevel)) {
			return false;
		}
		ColonyData own = ant.getColony(serverLevel);
		if (own == null || !own.isAtWar()) {
			return false;
		}
		ColonyData enemy = ColonyManager.get(serverLevel).getColony(own.getWarTargetColonyId());
		return enemy != null && serverLevel.isLoaded(enemy.getHomePos());
	}

	@Override
	public boolean canContinueToUse() {
		if (ant.getTarget() != null) {
			return false;
		}
		if (!(ant.level() instanceof ServerLevel serverLevel)) {
			return false;
		}
		ColonyData own = ant.getColony(serverLevel);
		if (own == null || !own.isAtWar()) {
			return false;
		}
		ColonyData enemy = ColonyManager.get(serverLevel).getColony(own.getWarTargetColonyId());
		return enemy != null && serverLevel.isLoaded(enemy.getHomePos());
	}

	@Override
	public void start() {
		this.repathCooldown = 0;
		this.siegeCooldown = 10;
	}

	@Override
	public void tick() {
		if (!(ant.level() instanceof ServerLevel serverLevel)) {
			return;
		}
		ColonyData own = ant.getColony(serverLevel);
		if (own == null || !own.isAtWar()) {
			return;
		}
		ColonyData enemy = ColonyManager.get(serverLevel).getColony(own.getWarTargetColonyId());
		if (enemy == null) {
			return;
		}

		BlockPos enemyHome = enemy.getHomePos();
		double dx = (enemyHome.getX() + 0.5) - ant.getX();
		double dz = (enemyHome.getZ() + 0.5) - ant.getZ();
		double dy = Math.abs((enemyHome.getY() + 0.5) - ant.getY());
		double horizDistSq = dx * dx + dz * dz;

		// Within siege biting reach of the enemy mound dome/crest!
		if (horizDistSq <= 3.6 * 3.6 && dy <= 3.5) {
			ant.getNavigation().stop();
			ant.getLookControl().setLookAt(enemyHome.getX() + 0.5, enemyHome.getY() + 0.5, enemyHome.getZ() + 0.5);
			if (this.siegeCooldown > 0) {
				this.siegeCooldown--;
				return;
			}
			this.siegeCooldown = 25;
			ColonyWarManager.applySiegeBite(serverLevel, ant, own, enemy);
			return;
		}

		// March toward the enemy mound using stepped surface waypoints for long distances (> 16 blocks)
		if (this.repathCooldown > 0) {
			this.repathCooldown--;
			return;
		}
		this.repathCooldown = 20;

		double speed = ant.getCaste() == AntCaste.SOLDIER ? 1.22 : 1.12;
		double horizDist = Math.sqrt(horizDistSq);
		if (horizDist > 16.0) {
			double step = 14.0;
			int wx = (int) Math.round(ant.getX() + (dx / horizDist) * step);
			int wz = (int) Math.round(ant.getZ() + (dz / horizDist) * step);
			int wy = serverLevel.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, wx, wz);
			BlockPos waypoint = new BlockPos(wx, wy, wz);
			Path p = ant.getNavigation().createPath(waypoint, 1);
			if (p != null && p.canReach()) {
				ant.getNavigation().moveTo(p, speed);
			} else {
				routeOutViaNearestOpenEntrance(serverLevel, own, enemy, speed);
			}
		} else {
			Path direct = ant.getNavigation().createPath(enemyHome, 1);
			if (direct != null && direct.canReach()) {
				ant.getNavigation().moveTo(direct, speed);
			} else {
				routeOutViaNearestOpenEntrance(serverLevel, own, enemy, speed);
			}
		}
	}

	private void routeOutViaNearestOpenEntrance(ServerLevel level, ColonyData own, ColonyData enemy, double speed) {
		BlockPos bestEnt = null;
		Path bestPath = null;
		double bestDist = Double.MAX_VALUE;
		BlockPos[] mounds = {own.getHomePos(), enemy.getHomePos()};
		for (BlockPos moundPos : mounds) {
			if (moundPos == null || !(level.getBlockEntity(moundPos) instanceof AntMoundBlockEntity moundBe)) {
				continue;
			}
			for (BlockPos ent : moundBe.getEntrancePositions()) {
				BlockState st = level.getBlockState(ent);
				if (!st.is(ModBlocks.ANT_ENTRANCE) || !st.getValue(AntEntranceBlock.OPEN)) {
					continue;
				}
				boolean alreadyInDoorway = Math.abs(ant.getY() - ent.getY()) < 0.65 && ant.blockPosition().distSqr(ent) <= 1.5;
				if (alreadyInDoorway) {
					continue;
				}
				double d = ant.blockPosition().distSqr(ent);
				if (d < bestDist) {
					Path p = ant.getNavigation().createPath(ent, 0);
					if (p != null && p.canReach()) {
						bestDist = d;
						bestEnt = ent;
						bestPath = p;
					}
				}
			}
		}
		if (bestPath != null && bestEnt != null) {
			ant.getNavigation().moveTo(bestPath, speed);
		}
	}
}
