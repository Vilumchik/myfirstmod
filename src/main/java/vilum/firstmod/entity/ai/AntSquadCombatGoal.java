package vilum.firstmod.entity.ai;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import vilum.firstmod.colony.ColonyLoyalty;
import vilum.firstmod.colony.SquadMode;
import vilum.firstmod.entity.AntEntity;

import java.util.EnumSet;

/**
 * Formicarium Combat Squad AI:
 * Follows the player and attacks any mob the player attacks (or that hurts the player).
 * Strictly NEVER attacks its owner or fellow friendly ants.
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
				&& ant.getOwnerUuid() != null;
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

		// Acquire target: mob the owner recently attacked, or mob that recently attacked the owner
		LivingEntity currentTarget = ant.getTarget();
		if (currentTarget == null || !currentTarget.isAlive() || currentTarget == owner) {
			LivingEntity ownerVictim = owner.getLastHurtMob();
			LivingEntity ownerAttacker = owner.getLastHurtByMob();

			LivingEntity chosen = null;
			if (isValidCombatTarget(ownerVictim, owner)) {
				chosen = ownerVictim;
			} else if (isValidCombatTarget(ownerAttacker, owner)) {
				chosen = ownerAttacker;
			}

			if (chosen != null) {
				ant.setTarget(chosen);
				return;
			}
		}

		// Follow owner smoothly when no active target
		if (ant.getTarget() == null) {
			double distSq = ant.distanceToSqr(owner);
			if (distSq > 784.0) { // > 28 blocks: teleport near owner so squad stays together
				ant.teleportTo(owner.getX() + (ant.getRandom().nextDouble() - 0.5) * 2.0,
						owner.getY(),
						owner.getZ() + (ant.getRandom().nextDouble() - 0.5) * 2.0);
			} else if (distSq > 12.0 && this.followCooldown <= 0) {
				ant.getNavigation().moveTo(owner, 1.25);
				this.followCooldown = 10;
			}
			if (this.followCooldown > 0) {
				this.followCooldown--;
			}
		}
	}

	private boolean isValidCombatTarget(LivingEntity candidate, Player owner) {
		if (candidate == null || !candidate.isAlive() || candidate == owner) {
			return false;
		}
		if (candidate instanceof Player) {
			return false;
		}
		if (candidate instanceof AntEntity otherAnt && owner.getUUID().equals(otherAnt.getOwnerUuid())) {
			return false;
		}
		return ant.distanceToSqr(candidate) <= 400.0;
	}
}
