package vilum.firstmod.entity.ai;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.level.pathfinder.Path;
import vilum.firstmod.colony.AntCaste;
import vilum.firstmod.colony.ColonyData;
import vilum.firstmod.colony.ColonyLoyalty;
import vilum.firstmod.colony.ColonyWarManager;
import vilum.firstmod.entity.AntEntity;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Territorial defense & inter-colony war targeting:
 * - Outdoor colony ants at PEACE kill any foreign ant that enters their invisible territory radius.
 * - Outdoor colony ants at WAR aggressively hunt rival colony ants anywhere in combat range (as well as territorial intruders).
 * - Unowned standalone ants keep basic close-range species rivalry.
 * - Formicarium squads stay loyal to player orders and ignore wild territorial disputes.
 */
public class AntSpeciesCompetitionGoal extends TargetGoal {
	private final AntEntity ant;
	private AntEntity rival;
	private int scanCooldown = 0;

	public AntSpeciesCompetitionGoal(AntEntity ant) {
		super(ant, false, false);
		this.ant = ant;
	}

	@Override
	public boolean canUse() {
		if (ant.getCaste() == AntCaste.QUEEN || ant.getCaste() == AntCaste.ALATE_PRINCESS || ant.getCaste() == AntCaste.ALATE_MALE) {
			return false;
		}
		// Formicarium squads stay loyal to player orders and don't wander off fighting random wild ants
		if (ant.getLoyalty() == ColonyLoyalty.FORMICARIUM) {
			return false;
		}
		if (this.scanCooldown > 0) {
			this.scanCooldown--;
			return false;
		}
		this.scanCooldown = 16;

		if (!(ant.level() instanceof ServerLevel serverLevel)) {
			return false;
		}

		ColonyData colony = ant.getColony(serverLevel);
		boolean isSoldier = ant.getCaste() == AntCaste.SOLDIER;

		if (colony != null && !colony.isFormicarium()) {
			boolean atWar = colony.isAtWar();
			UUID warTargetId = colony.getWarTargetColonyId();
			double range = atWar ? (isSoldier ? 18.0 : 12.0) : (isSoldier ? 14.0 : 8.0);

			List<AntEntity> candidates = serverLevel.getEntitiesOfClass(AntEntity.class, ant.getBoundingBox().inflate(range),
					other -> other != ant
							&& ColonyWarManager.isForeignIntruder(colony, other)
							&& (colony.isInsideTerritory(other.blockPosition())
								|| (atWar && warTargetId != null && warTargetId.equals(other.getColonyId()))));

			if (candidates.isEmpty()) {
				return false;
			}
			// Prioritize closer threats and skip rivals sealed behind solid walls with no reachable path!
			candidates.sort(Comparator.comparingDouble(ant::distanceToSqr));
			this.rival = pickFirstReachable(candidates);
			return this.rival != null;
		}

		// Standalone unowned ant (e.g., from spawn egg): small personal rivalry radius against different species
		double range = isSoldier ? 7.0 : 5.0;
		List<AntEntity> others = serverLevel.getEntitiesOfClass(AntEntity.class, ant.getBoundingBox().inflate(range),
				other -> other != ant
						&& other.isAlive()
						&& !ant.isSameColony(other)
						&& other.getCaste() != AntCaste.ALATE_MALE
						&& other.getCaste() != AntCaste.ALATE_PRINCESS
						&& !(ant.getOwnerUuid() != null && ant.getOwnerUuid().equals(other.getOwnerUuid())));

		if (others.isEmpty()) {
			return false;
		}
		others.sort(Comparator.comparingDouble(ant::distanceToSqr));
		this.rival = pickFirstReachable(others);
		return this.rival != null;
	}

	private AntEntity pickFirstReachable(List<AntEntity> sortedCandidates) {
		int checked = 0;
		for (AntEntity candidate : sortedCandidates) {
			if (checked >= 4) {
				break;
			}
			checked++;
			if (ant.hasLineOfSight(candidate)) {
				return candidate;
			}
			Path path = ant.getNavigation().createPath(candidate, 1);
			if (path != null && path.canReach()) {
				return candidate;
			}
		}
		return null;
	}

	@Override
	public void start() {
		ant.setTarget(this.rival);
		super.start();
	}

	@Override
	public boolean canContinueToUse() {
		if (this.rival == null || !this.rival.isAlive()) {
			return false;
		}
		if (!(ant.level() instanceof ServerLevel serverLevel)) {
			return false;
		}
		ColonyData colony = ant.getColony(serverLevel);
		if (colony != null && !colony.isFormicarium()) {
			if (colony.isAtWarWith(this.rival.getColonyId())) {
				return ant.distanceToSqr(this.rival) < 576.0; // 24 blocks chase during active war
			}
			// In peacetime, guard our invisible territory (with a small 4-block chase grace beyond border)
			int graceR = colony.getTerritoryRadius() + 4;
			long dx = (long) this.rival.blockPosition().getX() - colony.getHomePos().getX();
			long dz = (long) this.rival.blockPosition().getZ() - colony.getHomePos().getZ();
			return (dx * dx + dz * dz) <= (long) graceR * graceR && ant.distanceToSqr(this.rival) < 256.0;
		}
		return ant.distanceToSqr(this.rival) < 144.0;
	}
}
