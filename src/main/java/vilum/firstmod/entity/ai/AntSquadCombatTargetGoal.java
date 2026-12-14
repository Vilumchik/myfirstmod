package vilum.firstmod.entity.ai;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.player.Player;
import vilum.firstmod.colony.ColonyLoyalty;
import vilum.firstmod.colony.SquadMode;
import vilum.firstmod.entity.AntEntity;

/**
 * TargetGoal (like vanilla Wolf OwnerHurtTargetGoal + OwnerHurtByTargetGoal):
 * Automatically makes Formicarium Combat Soldiers attack any mob that the player hits
 * (with hand, sword, bow, etc.) or any mob that attacks the player — NO wand required!
 */
public class AntSquadCombatTargetGoal extends TargetGoal {
	private final AntEntity ant;
	private LivingEntity chosenTarget;
	private int lastHurtTimestamp;
	private int lastHurtByTimestamp;

	public AntSquadCombatTargetGoal(AntEntity ant) {
		super(ant, false, false);
		this.ant = ant;
	}

	@Override
	public boolean canUse() {
		if (ant.getLoyalty() != ColonyLoyalty.FORMICARIUM || ant.getSquadMode() != SquadMode.COMBAT) {
			return false;
		}
		if (!(ant.level() instanceof ServerLevel serverLevel)) {
			return false;
		}
		Player owner = ant.getOwner(serverLevel);
		if (owner == null || !owner.isAlive()) {
			return false;
		}

		// 1. Check mob the owner attacked!
		LivingEntity victim = owner.getLastHurtMob();
		int victimTs = owner.getLastHurtMobTimestamp();
		if (victim != null && isValidTarget(victim, owner)) {
			if (victimTs != this.lastHurtTimestamp || ant.getTarget() != victim) {
				if (owner.tickCount - victimTs <= 200) {
					this.chosenTarget = victim;
					this.lastHurtTimestamp = victimTs;
					return true;
				}
			}
		}

		// 2. Check mob that attacked the owner!
		LivingEntity attacker = owner.getLastHurtByMob();
		int attackerTs = owner.getLastHurtByMobTimestamp();
		if (attacker != null && isValidTarget(attacker, owner)) {
			if (attackerTs != this.lastHurtByTimestamp || ant.getTarget() != attacker) {
				if (owner.tickCount - attackerTs <= 200) {
					this.chosenTarget = attacker;
					this.lastHurtByTimestamp = attackerTs;
					return true;
				}
			}
		}

		return false;
	}

	@Override
	public void start() {
		this.ant.setTarget(this.chosenTarget);
		super.start();
	}

	@Override
	public boolean canContinueToUse() {
		if (ant.getLoyalty() != ColonyLoyalty.FORMICARIUM || ant.getSquadMode() != SquadMode.COMBAT) {
			return false;
		}
		if (this.chosenTarget == null || !this.chosenTarget.isAlive() || this.chosenTarget instanceof Player) {
			return false;
		}
		return ant.distanceToSqr(this.chosenTarget) <= 900.0;
	}

	private boolean isValidTarget(LivingEntity candidate, Player owner) {
		if (candidate == null || !candidate.isAlive() || candidate == owner || candidate instanceof Player) {
			return false;
		}
		if (candidate instanceof AntEntity otherAnt && owner.getUUID().equals(otherAnt.getOwnerUuid())) {
			return false;
		}
		return ant.distanceToSqr(candidate) <= 625.0;
	}
}
