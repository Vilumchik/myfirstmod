package vilum.firstmod.entity.ai;

import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import vilum.firstmod.colony.AntCaste;
import vilum.firstmod.colony.ColonyLoyalty;
import vilum.firstmod.colony.SquadMode;
import vilum.firstmod.entity.AntEntity;

import java.util.Comparator;
import java.util.List;

/**
 * Inter-species & inter-colony competition: ants from different colonies/species fight over territory & food.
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
		// Formicarium ants in Gather mode stay focused on work unless attacked
		if (ant.getLoyalty() == ColonyLoyalty.FORMICARIUM && ant.getSquadMode() == SquadMode.GATHER) {
			return false;
		}
		if (this.scanCooldown > 0) {
			this.scanCooldown--;
			return false;
		}
		this.scanCooldown = 25;

		double range = ant.getCaste() == AntCaste.SOLDIER ? 9.0 : 5.5;
		List<AntEntity> others = ant.level().getEntitiesOfClass(AntEntity.class, ant.getBoundingBox().inflate(range),
				other -> other != ant
						&& other.isAlive()
						&& !ant.isSameColony(other)
						&& other.getCaste() != AntCaste.ALATE_MALE
						&& other.getCaste() != AntCaste.ALATE_PRINCESS
						// Don't let two formicarium squads owned by the same player kill each other
						&& !(ant.getOwnerUuid() != null && ant.getOwnerUuid().equals(other.getOwnerUuid())));

		if (others.isEmpty()) {
			return false;
		}
		others.sort(Comparator.comparingDouble(ant::distanceToSqr));
		this.rival = others.get(0);
		return true;
	}

	@Override
	public void start() {
		ant.setTarget(this.rival);
		super.start();
	}

	@Override
	public boolean canContinueToUse() {
		return this.rival != null && this.rival.isAlive() && ant.distanceToSqr(this.rival) < 144.0;
	}
}
