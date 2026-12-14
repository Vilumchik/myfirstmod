package vilum.firstmod.entity.ai;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import vilum.firstmod.colony.AntCaste;
import vilum.firstmod.entity.AntEntity;

import java.util.EnumSet;
import java.util.List;

/**
 * Handles realistic nuptial flight (сезон льоту) for winged Princesses and Males:
 * 1. First ascends and circles visibly in the sky for at least ~16 seconds (MIN_FLIGHT_BEFORE_MATING)
 *    so winged ants don't instantly mate & vanish upon spawning.
 * 2. Pairs up in mid-air with hearts, males die naturally shortly after, and fertilized princesses
 *    descend to the ground and shed their wings so the player can catch them in a Test Tube.
 */
public class AntNuptialFlightGoal extends Goal {
	private static final int MIN_FLIGHT_BEFORE_MATING = 320; // ~16 seconds of visible swarming before pairing
	private static final int MAX_SOLO_FLIGHT_TICKS = 1100;   // ~55 seconds max flight before princess descends

	private final AntEntity ant;
	private int flightTicks = 0;
	private boolean descending = false;
	private AntEntity mateTarget;

	public AntNuptialFlightGoal(AntEntity ant) {
		this.ant = ant;
		this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.JUMP));
	}

	@Override
	public boolean canUse() {
		return ant.hasWings() && (ant.getCaste() == AntCaste.ALATE_PRINCESS || ant.getCaste() == AntCaste.ALATE_MALE);
	}

	@Override
	public boolean canContinueToUse() {
		return canUse();
	}

	@Override
	public void start() {
		ant.setNoGravity(true);
		this.flightTicks = 0;
		this.descending = false;
	}

	@Override
	public void stop() {
		ant.setNoGravity(false);
		this.mateTarget = null;
	}

	@Override
	public void tick() {
		this.flightTicks++;
		if (!(ant.level() instanceof ServerLevel serverLevel)) {
			return;
		}

		// Visible shimmer so winged ants are easy to spot circling above the anthill
		if (this.flightTicks % 14 == 0) {
			serverLevel.sendParticles(ParticleTypes.END_ROD, ant.getX(), ant.getY() + 0.15, ant.getZ(), 1, 0.05, 0.05, 0.05, 0.0);
		}

		// If fertilized princess is descending to land and shed wings
		if (this.descending) {
			ant.setNoGravity(false);
			ant.setDeltaMovement(ant.getDeltaMovement().x * 0.85, -0.12, ant.getDeltaMovement().z * 0.85);
			if (ant.onGround() || this.flightTicks > MAX_SOLO_FLIGHT_TICKS + 300) {
				ant.shedWingsAndFertilize();
			}
			return;
		}

		// Phase 1: Ascend & swarm visibly in the sky before mating starts!
		if (this.flightTicks < MIN_FLIGHT_BEFORE_MATING) {
			circleInAir(serverLevel);
			return;
		}

		// Phase 2: Seek opposite-caste mate of same species
		if (this.mateTarget == null || !this.mateTarget.isAlive() || !this.mateTarget.hasWings()) {
			AntCaste wanted = ant.getCaste() == AntCaste.ALATE_PRINCESS ? AntCaste.ALATE_MALE : AntCaste.ALATE_PRINCESS;
			List<AntEntity> candidates = serverLevel.getEntitiesOfClass(
					AntEntity.class,
					ant.getBoundingBox().inflate(28.0),
					e -> e != ant && e.isAlive() && e.hasWings()
							&& e.getSpecies() == ant.getSpecies()
							&& e.getCaste() == wanted
			);
			this.mateTarget = candidates.isEmpty() ? null : candidates.get(0);
		}

		if (this.mateTarget != null) {
			Vec3 toMate = this.mateTarget.position().subtract(ant.position());
			double dist = toMate.length();
			if (dist < 1.35) {
				serverLevel.sendParticles(ParticleTypes.HEART, ant.getX(), ant.getY() + 0.3, ant.getZ(), 5, 0.25, 0.2, 0.25, 0.01);
				if (ant.getCaste() == AntCaste.ALATE_PRINCESS) {
					this.descending = true;
					this.mateTarget.scheduleMaleDeathAfterMating();
					this.mateTarget.setHasWings(false);
					this.mateTarget.setNoGravity(false);
				} else {
					ant.scheduleMaleDeathAfterMating();
					ant.setHasWings(false);
					ant.setNoGravity(false);
				}
				return;
			}
			Vec3 vel = toMate.normalize().scale(0.14);
			ant.setDeltaMovement(vel);
			ant.getLookControl().setLookAt(this.mateTarget);
		} else {
			circleInAir(serverLevel);
		}

		// Finish flight naturally after ~55 seconds so princess lands and sheds wings
		if (ant.getCaste() == AntCaste.ALATE_PRINCESS && this.flightTicks > MAX_SOLO_FLIGHT_TICKS) {
			this.descending = true;
		}
	}

	private void circleInAir(ServerLevel serverLevel) {
		int surfaceY = serverLevel.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
				ant.blockPosition().getX(), ant.blockPosition().getZ());
		double preferredHeight = 4.5 + (Math.abs(ant.getId()) % 5) * 1.1;
		double targetY = surfaceY + preferredHeight + Math.sin(this.flightTicks * 0.06 + ant.getId()) * 1.2;
		double dy = Math.max(-0.10, Math.min(0.14, (targetY - ant.getY()) * 0.1));
		double angle = (this.flightTicks * 0.055) + (ant.getId() * 1.3);
		double speed = 0.11;
		ant.setDeltaMovement(Math.cos(angle) * speed, dy, Math.sin(angle) * speed);
	}
}
