package vilum.firstmod.entity.ai;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import vilum.firstmod.colony.ColonyLoyalty;
import vilum.firstmod.colony.SquadMode;
import vilum.firstmod.entity.AntEntity;

import java.util.EnumSet;

/**
 * Formicarium Combat Squad follow behavior:
 * Keeps Combat Soldiers close to their owner when not currently engaging a mob.
 * Target selection is handled cleanly by AntSquadCombatTargetGoal + AttackEntityCallback!
 */
public class AntSquadCombatGoal extends Goal {
	private final AntEntity ant;
	private int followCooldown = 0;

	public AntSquadCombatGoal(AntEntity ant) {
		this.ant = ant;
		this.setFlags(EnumSet.of(Goal.Flag.MOVE));
	}

	@Override
	public boolean canUse() {
		return ant.getLoyalty() == ColonyLoyalty.FORMICARIUM
				&& ant.getSquadMode() == SquadMode.COMBAT
				&& ant.getOwnerUuid() != null
				&& ant.getTarget() == null;
	}

	@Override
	public boolean canContinueToUse() {
		return canUse();
	}

	@Override
	public void tick() {
		if (!(ant.level() instanceof ServerLevel serverLevel)) {
			return;
		}
		Player owner = ant.getOwner(serverLevel);
		if (owner == null || !owner.isAlive()) {
			return;
		}

		double distSq = ant.distanceToSqr(owner);
		if (distSq > 784.0) { // > 28 blocks: teleport near owner so squad stays together
			ant.teleportTo(owner.getX() + (ant.getRandom().nextDouble() - 0.5) * 2.0,
					owner.getY(),
					owner.getZ() + (ant.getRandom().nextDouble() - 0.5) * 2.0);
		} else if (distSq > 9.0 && this.followCooldown <= 0) {
			ant.getNavigation().moveTo(owner, 1.25);
			this.followCooldown = 8;
		}
		if (this.followCooldown > 0) {
			this.followCooldown--;
		}
	}
}
