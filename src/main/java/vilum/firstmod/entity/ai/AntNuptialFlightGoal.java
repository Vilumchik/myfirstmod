package vilum.firstmod.entity.ai;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;
import vilum.firstmod.colony.AntCaste;
import vilum.firstmod.entity.AntEntity;

import java.util.EnumSet;
import java.util.List;

/**
 * Handles realistic nuptial flight (сезон льоту) for winged Princesses and Males:
 * They fly upward, pair up in mid-air, males die after mating, and fertilized princesses
 * descend to the ground and shed their wings so the player can catch them in a Test Tube.
 */
public class AntNuptialFlightGoal extends Goal {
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

		// Visual shimmer so flying alates are easy to spot in the sky during nuptial flight
		if (this.flightTicks % 15 == 0) {
			serverLevel.sendParticles(ParticleTypes.END_ROD, ant.getX(), ant.getY() + 0.15, ant.getZ(), 1, 0.05, 0.05, 0.05, 0.0);
		}

		// If fertilized princess is descending to land and shed wings
		if (this.descending) {
			ant.setNoGravity(false);
			ant.setDeltaMovement(ant.getDeltaMovement().x * 0.85, -0.14, ant.getDeltaMovement().z * 0.85);
			if (ant.onGround() || this.flightTicks > 900) {
				ant.shedWingsAndFertilize();
			}
			return;
		}

		// Look for opposite-caste mate of same species
		if (this.mateTarget == null || !this.mateTarget.isAlive() || !this.mateTarget.hasWings()) {
			AntCaste wanted = ant.getCaste() == AntCaste.ALATE_PRINCESS ? AntCaste.ALATE_MALE : AntCaste.ALATE_PRINCESS;
			List<AntEntity> candidates = serverLevel.getEntitiesOfClass(
					AntEntity.class,
					ant.getBoundingBox().inflate(24.0),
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
				// Mating succeeded!
				serverLevel.sendParticles(ParticleTypes.HEART, ant.getX(), ant.getY() + 0.3, ant.getZ(), 4, 0.2, 0.2, 0.2, 0.01);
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
			Vec3 vel = toMate.normalize().scale(0.18);
			ant.setDeltaMovement(vel);
			ant.getLookControl().setLookAt(this.mateTarget);
		} else {
			// Spiral upward and hover 4-10 blocks above terrain
			int surfaceY = serverLevel.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
					ant.blockPosition().getX(), ant.blockPosition().getZ());
			double targetY = surfaceY + 5.5 + Math.sin(this.flightTicks * 0.08) * 1.5;
			double dy = Math.max(-0.12, Math.min(0.15, (targetY - ant.getY()) * 0.1));
			double angle = (this.flightTicks * 0.07) + (ant.getId() * 0.7);
			ant.setDeltaMovement(Math.cos(angle) * 0.13, dy, Math.sin(angle) * 0.13);
		}

		// After ~20 seconds airborne, princess naturally mates/descends so players can catch her smoothly
		if (ant.getCaste() == AntCaste.ALATE_PRINCESS && this.flightTicks > 400) {
			this.descending = true;
		}
	}
}
