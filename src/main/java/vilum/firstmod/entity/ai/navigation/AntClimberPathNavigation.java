package vilum.firstmod.entity.ai.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.DebugPackets;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.phys.Vec3;
import vilum.firstmod.entity.AntEntity;

/**
 * Full 3D climbing path navigation for {@link AntEntity}:
 * - Uses {@link AntClimberNodeEvaluator} with generous visited-node budget so deep helical anthills
 *   always resolve complete routes to the surface.
 * - Allows path updates while clinging to walls and ceilings (vanilla GroundPathNavigation blocks them!).
 * - Evaluates 3D waypoint completion accurately (including Y) so vertical wall climbs never skip nodes early.
 * - Feeds surface-hugged 3D coordinates + preferred climb face into {@link AntMoveControl}.
 */
public class AntClimberPathNavigation extends PathNavigation {
	private final AntEntity ant;

	public AntClimberPathNavigation(AntEntity ant, Level level) {
		super(ant, level);
		this.ant = ant;
		this.setMaxVisitedNodesMultiplier(2.0f);
	}

	@Override
	protected PathFinder createPathFinder(int maxVisitedNodes) {
		this.nodeEvaluator = new AntClimberNodeEvaluator();
		this.nodeEvaluator.setCanPassDoors(true);
		this.nodeEvaluator.setCanFloat(true);
		return new PathFinder(this.nodeEvaluator, Math.max(maxVisitedNodes, 2400));
	}

	@Override
	protected Vec3 getTempMobPos() {
		return new Vec3(this.mob.getX(), this.mob.getY() + this.mob.getBbHeight() * 0.5, this.mob.getZ());
	}

	@Override
	protected boolean canUpdatePath() {
		return this.mob.onGround()
				|| this.ant.isClimbingSurface()
				|| this.mob.isInLiquid()
				|| this.mob.isPassenger();
	}

	@Override
	public boolean isStableDestination(BlockPos pos) {
		return AntClimbHelper.isPassableCell(this.level, pos, this.ant)
				&& AntClimbHelper.getSurfaceMask(this.level, pos, this.ant) != 0;
	}

	@Override
	public void tick() {
		this.tick++;
		if (this.hasDelayedRecomputation) {
			this.recomputePath();
		}
		if (this.isDone()) {
			return;
		}
		if (this.canUpdatePath()) {
			this.followThePath();
		} else if (this.path != null && !this.path.isDone()) {
			// While mid-air (e.g. dropping safely down to a lower floor), advance if already aligned vertically
			BlockPos nodePos = this.path.getNextNodePos();
			double dx = Math.abs(this.mob.getX() - (nodePos.getX() + 0.5));
			double dz = Math.abs(this.mob.getZ() - (nodePos.getZ() + 0.5));
			if (dx < 0.45 && dz < 0.45 && this.mob.getY() <= nodePos.getY() + 0.35 && this.mob.getY() >= nodePos.getY() - 0.5) {
				this.path.advance();
			}
		}

		DebugPackets.sendPathFindingPacket(this.level, this.mob, this.path, this.maxDistanceToWaypoint);
		if (this.isDone()) {
			return;
		}

		BlockPos curPos = this.path.getNextNodePos();
		BlockPos nextPos = (this.path.getNextNodeIndex() + 1 < this.path.getNodeCount())
				? this.path.getNodePos(this.path.getNextNodeIndex() + 1)
				: null;
		AntClimbHelper.SurfaceWaypoint wp = AntClimbHelper.computeWaypoint(this.level, curPos, nextPos, this.ant);

		if (this.mob.getMoveControl() instanceof AntMoveControl antMove) {
			antMove.setWantedPosition(wp.pos().x, wp.pos().y, wp.pos().z, this.speedModifier, wp.preferredFace());
		} else {
			this.mob.getMoveControl().setWantedPosition(wp.pos().x, wp.pos().y, wp.pos().z, this.speedModifier);
		}
	}

	@Override
	protected void followThePath() {
		Vec3 mobPos = this.getTempMobPos();
		this.maxDistanceToWaypoint = Math.max(0.38f, Math.min(0.55f, 0.72f - this.mob.getBbWidth() * 0.45f));

		if (this.path == null || this.path.isDone()) {
			return;
		}

		BlockPos curPos = this.path.getNextNodePos();
		BlockPos nextPos = (this.path.getNextNodeIndex() + 1 < this.path.getNodeCount())
				? this.path.getNodePos(this.path.getNextNodeIndex() + 1)
				: null;
		AntClimbHelper.SurfaceWaypoint wp = AntClimbHelper.computeWaypoint(this.level, curPos, nextPos, this.ant);

		double dx = Math.abs(this.mob.getX() - wp.pos().x);
		double dy = Math.abs(this.mob.getY() - wp.pos().y);
		double dz = Math.abs(this.mob.getZ() - wp.pos().z);

		boolean verticalStep = nextPos != null && nextPos.getY() != curPos.getY();
		boolean launchingVerticalWall = nextPos != null && nextPos.getY() > curPos.getY()
				&& wp.preferredFace().getAxis().isHorizontal() && !this.ant.isClimbingSurface();
		double reachXZ = launchingVerticalWall ? 0.22 : this.maxDistanceToWaypoint;
		double reachY = verticalStep ? 0.36 : 0.55;

		boolean reached = dx < reachXZ && dz < reachXZ && dy < reachY;
		if (!reached && nextPos != null) {
			// Allow smooth forward progression if ant is already closer to the next node along the same surface plane
			AntClimbHelper.SurfaceWaypoint nextWp = AntClimbHelper.computeWaypoint(this.level, nextPos, null, this.ant);
			if (wp.preferredFace() == nextWp.preferredFace()) {
				double distToCurSq = this.mob.position().distanceToSqr(wp.pos());
				double distToNextSq = this.mob.position().distanceToSqr(nextWp.pos());
				double segLenSq = wp.pos().distanceToSqr(nextWp.pos());
				if (distToNextSq < segLenSq && distToCurSq < 0.75 * 0.75) {
					reached = true;
				}
			}
		}

		if (reached) {
			this.path.advance();
		}

		this.doStuckDetection(mobPos);
	}
}
