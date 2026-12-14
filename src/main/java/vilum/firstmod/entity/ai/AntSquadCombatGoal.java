package vilum.firstmod.entity.ai;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.Heightmap;
import vilum.firstmod.colony.ColonyLoyalty;
import vilum.firstmod.colony.SquadMode;
import vilum.firstmod.entity.AntEntity;

import java.util.EnumSet;

/**
 * Responsive Wolf-style follow behavior for Formicarium Combat Soldiers:
 * - Always follows the owner closely (starts following beyond 2.5 blocks, speeds up when catching up).
 * - Smoothly teleports onto solid ground next to the owner if > 16 blocks away or stuck behind obstacles.
 * - Watches the owner attentively while idling nearby.
 */
public class AntSquadCombatGoal extends Goal {
	private final AntEntity ant;
	private int repathCooldown = 0;
	private int stuckTicks = 0;

	public AntSquadCombatGoal(AntEntity ant) {
		this.ant = ant;
		this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
	}

	@Override
	public boolean canUse() {
		if (ant.getLoyalty() != ColonyLoyalty.FORMICARIUM
				|| ant.getSquadMode() != SquadMode.COMBAT
				|| ant.getOwnerUuid() == null
				|| ant.getTarget() != null) {
			return false;
		}
		if (!(ant.level() instanceof ServerLevel serverLevel)) {
			return false;
		}
		Player owner = ant.getOwner(serverLevel);
		return owner != null && owner.isAlive() && ant.distanceToSqr(owner) > 5.0;
	}

	@Override
	public boolean canContinueToUse() {
		if (ant.getLoyalty() != ColonyLoyalty.FORMICARIUM
				|| ant.getSquadMode() != SquadMode.COMBAT
				|| ant.getTarget() != null) {
			return false;
		}
		if (!(ant.level() instanceof ServerLevel serverLevel)) {
			return false;
		}
		Player owner = ant.getOwner(serverLevel);
		return owner != null && owner.isAlive() && ant.distanceToSqr(owner) > 3.2;
	}

	@Override
	public void start() {
		this.repathCooldown = 0;
		this.stuckTicks = 0;
	}

	@Override
	public void stop() {
		ant.getNavigation().stop();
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

		ant.getLookControl().setLookAt(owner, 12.0f, ant.getMaxHeadXRot());
		double distSq = ant.distanceToSqr(owner);

		// Teleport safely near owner if > 16 blocks away (or stuck while > 9 blocks away)
		if (distSq > 256.0 || (distSq > 81.0 && this.stuckTicks > 35)) {
			teleportNearOwner(serverLevel, owner);
			this.stuckTicks = 0;
			this.repathCooldown = 5;
			return;
		}

		if (this.repathCooldown <= 0) {
			double followSpeed = distSq > 49.0 ? 1.65 : 1.35;
			boolean moved = ant.getNavigation().moveTo(owner, followSpeed);
			if (!moved || ant.getNavigation().isStuck()) {
				this.stuckTicks += 5;
			} else {
				this.stuckTicks = 0;
			}
			this.repathCooldown = 5;
		} else {
			this.repathCooldown--;
		}
	}

	private void teleportNearOwner(ServerLevel level, Player owner) {
		BlockPos ownerPos = owner.blockPosition();
		for (int attempt = 0; attempt < 12; attempt++) {
			int dx = ant.getRandom().nextInt(5) - 2;
			int dz = ant.getRandom().nextInt(5) - 2;
			if (Math.abs(dx) <= 1 && Math.abs(dz) <= 1) {
				continue;
			}
			int tx = ownerPos.getX() + dx;
			int tz = ownerPos.getZ() + dz;
			int ty = ownerPos.getY();
			// Find a safe standing Y near owner's elevation
			for (int dy = 2; dy >= -2; dy--) {
				BlockPos candidate = new BlockPos(tx, ty + dy, tz);
				if (level.getBlockState(candidate).isAir()
						&& !level.getBlockState(candidate.below()).getCollisionShape(level, candidate.below()).isEmpty()) {
					ant.teleportTo(candidate.getX() + 0.5, candidate.getY() + 0.05, candidate.getZ() + 0.5);
					ant.getNavigation().stop();
					return;
				}
			}
		}
		int surfaceY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, ownerPos.getX(), ownerPos.getZ());
		ant.teleportTo(owner.getX() + (ant.getRandom().nextDouble() - 0.5) * 1.5, surfaceY + 0.05, owner.getZ() + (ant.getRandom().nextDouble() - 0.5) * 1.5);
		ant.getNavigation().stop();
	}
}
