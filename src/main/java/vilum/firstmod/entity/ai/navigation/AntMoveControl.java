package vilum.firstmod.entity.ai.navigation;

import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import vilum.firstmod.entity.AntEntity;

/**
 * Custom 3D MoveControl for {@link AntEntity}:
 * - On normal ground (climbFace == DOWN): walks naturally, suppressing counterproductive
 *   ceiling-banging jumps inside 1-block tunnels so wall climbing takes over smoothly.
 * - On walls and ceilings: projects the wanted 3D direction cleanly onto the attached surface's
 *   tangent plane and includes gentle micro-corner-slide recovery so tiny ants never snag in 1x1 tunnels.
 */
public class AntMoveControl extends MoveControl {
	private final AntEntity ant;
	@Nullable
	private Direction preferredFace;
	private Vec3 lastTickPos = Vec3.ZERO;
	private int cornerStuckTicks = 0;

	public AntMoveControl(AntEntity ant) {
		super(ant);
		this.ant = ant;
	}

	public void setWantedPosition(double x, double y, double z, double speed, @Nullable Direction preferredFace) {
		super.setWantedPosition(x, y, z, speed);
		this.preferredFace = preferredFace;
	}

	@Override
	public void setWantedPosition(double x, double y, double z, double speed) {
		super.setWantedPosition(x, y, z, speed);
		this.preferredFace = null;
	}

	@Nullable
	public Direction getPreferredFace() {
		return this.preferredFace;
	}

	@Override
	public void tick() {
		if (this.ant.isNuptialFlying()) {
			this.operation = Operation.WAIT;
			this.ant.setPendingClimbVelocity(Vec3.ZERO);
			return;
		}

		// Track micro-stall for gentle corner-centering in tight 1x1 tunnels
		Vec3 curPos = this.ant.position();
		if (this.operation == Operation.MOVE_TO) {
			if (curPos.distanceToSqr(this.lastTickPos) < 0.012 * 0.012) {
				this.cornerStuckTicks++;
			} else {
				this.cornerStuckTicks = 0;
			}
		} else {
			this.cornerStuckTicks = 0;
		}
		this.lastTickPos = curPos;

		if (this.ant.isClimbingSurface()) {
			tickSurfaceMove();
			return;
		}

		// Normal ground movement (climbFace == DOWN)
		this.ant.setPendingClimbVelocity(Vec3.ZERO);
		tickGroundMove();
	}

	private void tickSurfaceMove() {
		if (this.operation != Operation.MOVE_TO) {
			this.ant.setPendingClimbVelocity(Vec3.ZERO);
			this.ant.setZza(0.0f);
			return;
		}
		this.operation = Operation.WAIT;

		double dx = this.wantedX - this.ant.getX();
		double dy = this.wantedY - this.ant.getY();
		double dz = this.wantedZ - this.ant.getZ();
		double distSq = dx * dx + dy * dy + dz * dz;
		if (distSq < 1.0E-5) {
			this.ant.setPendingClimbVelocity(Vec3.ZERO);
			return;
		}

		Direction face = this.ant.getClimbFace();
		double nx = -face.getStepX();
		double ny = -face.getStepY();
		double nz = -face.getStepZ();

		// Project desired 3D delta onto the surface tangent plane
		double dot = dx * nx + dy * ny + dz * nz;
		double tx = dx - nx * dot;
		double ty = dy - ny * dot;
		double tz = dz - nz * dot;

		// When climbing a vertical wall to crest over its top lip onto a floor waypoint on the other side,
		// or when sliding sideways along a wall into an adjacent step-up ledge, keep climbing upward cleanly!
		if (face.getAxis().isHorizontal() && this.preferredFace == Direction.DOWN) {
			double intoWall = dx * face.getStepX() + dz * face.getStepZ();
			if ((intoWall > 0.05 || this.ant.horizontalCollision) && dy > -0.18) {
				ty = Math.max(ty, 0.35);
			}
		}

		// If slightly stalled against a tight 1x1 tunnel corner, blend a gentle centering slide along the tangent plane
		if (this.cornerStuckTicks >= 5) {
			double cx = (Math.floor(this.ant.getX()) + 0.5) - this.ant.getX();
			double cy = (Math.floor(this.ant.getY() + this.ant.getBbHeight() * 0.5) + 0.5) - (this.ant.getY() + this.ant.getBbHeight() * 0.5);
			double cz = (Math.floor(this.ant.getZ()) + 0.5) - this.ant.getZ();
			double cDot = cx * nx + cy * ny + cz * nz;
			tx += (cx - nx * cDot) * 0.35;
			ty += (cy - ny * cDot) * 0.35;
			tz += (cz - nz * cDot) * 0.35;
		}

		double tangentLenSq = tx * tx + ty * ty + tz * tz;
		if (tangentLenSq < 1.0E-6) {
			this.ant.setPendingClimbVelocity(Vec3.ZERO);
			return;
		}

		double tangentLen = Math.sqrt(tangentLenSq);
		double baseSpeed = this.ant.getAttributeValue(Attributes.MOVEMENT_SPEED) * this.speedModifier * 0.68;
		double climbSpeed = Mth.clamp(baseSpeed, 0.065, 0.24);
		double stepScale = Math.min(climbSpeed, Math.sqrt(distSq)) / tangentLen;

		Vec3 climbVel = new Vec3(tx * stepScale, ty * stepScale, tz * stepScale);
		this.ant.setPendingClimbVelocity(climbVel);

		// Keep yaw smoothly aligned for horizontal/ceiling movement and look direction
		double horizSq = tx * tx + tz * tz;
		if (horizSq > 1.0E-4) {
			float targetYaw = (float) (Mth.atan2(tz, tx) * (180.0 / Math.PI)) - 90.0f;
			this.ant.setYRot(this.rotlerp(this.ant.getYRot(), targetYaw, 35.0f));
			this.ant.yBodyRot = this.ant.getYRot();
		}
	}

	private void tickGroundMove() {
		if (this.operation == Operation.STRAFE) {
			super.tick();
			return;
		}
		if (this.operation == Operation.MOVE_TO) {
			this.operation = Operation.WAIT;
			double dx = this.wantedX - this.ant.getX();
			double dz = this.wantedZ - this.ant.getZ();
			double dy = this.wantedY - this.ant.getY();
			double distSq = dx * dx + dy * dy + dz * dz;
			if (distSq < 2.5E-7) {
				this.ant.setZza(0.0f);
				return;
			}

			float targetYaw = (float) (Mth.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0f;
			this.ant.setYRot(this.rotlerp(this.ant.getYRot(), targetYaw, 90.0f));
			this.ant.setSpeed((float) (this.speedModifier * this.ant.getAttributeValue(Attributes.MOVEMENT_SPEED)));

			// Only use vanilla jump for low outdoor 1-block steps with open headroom and no wall-climb waypoint.
			// Inside 1-block anthill tunnels or against 2+ block walls, let wall climbing take over cleanly!
			double horizSq = dx * dx + dz * dz;
			boolean wantsClimb = this.preferredFace != null && this.preferredFace != Direction.DOWN;
			if (!wantsClimb
					&& dy > this.ant.maxUpStep()
					&& dy <= 1.15
					&& horizSq < Math.max(1.0, this.ant.getBbWidth() * 2.5)
					&& !AntClimbHelper.hasSolidContact(this.ant.level(), this.ant, Direction.UP, 0.85)) {
				this.ant.getJumpControl().jump();
				this.operation = Operation.JUMPING;
			}
		} else if (this.operation == Operation.JUMPING) {
			this.ant.setSpeed((float) (this.speedModifier * this.ant.getAttributeValue(Attributes.MOVEMENT_SPEED)));
			if (this.ant.onGround()) {
				this.operation = Operation.WAIT;
			}
		} else {
			this.ant.setZza(0.0f);
		}
	}
}
