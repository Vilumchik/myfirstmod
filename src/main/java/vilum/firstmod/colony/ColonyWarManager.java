package vilum.firstmod.colony;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import vilum.firstmod.block.AntDomeLayerBlock;
import vilum.firstmod.block.AntEntranceBlock;
import vilum.firstmod.block.AntMoundBlock;
import vilum.firstmod.entity.AntEntity;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Coordinates invisible anthill territory defense, inter-colony war declarations
 * when two anthills' territories overlap, balanced mound siege damage, and
 * full anthill collapse when a losing colony's mound integrity hits 0.
 */
public final class ColonyWarManager {
	private ColonyWarManager() {
	}

	/**
	 * Checks whether an ant is considered a foreign territorial intruder to {@code colony}.
	 */
	public static boolean isForeignIntruder(ColonyData colony, AntEntity candidate) {
		if (candidate == null || !candidate.isAlive()) {
			return false;
		}
		if (candidate.getCaste() == AntCaste.ALATE_MALE || candidate.getCaste() == AntCaste.ALATE_PRINCESS) {
			return false;
		}
		if (colony.getId().equals(candidate.getColonyId())) {
			return false;
		}
		// Ants owned by the same player (e.g., player's formicarium squad & player's outdoor anthill) stay allied
		if (colony.getOwnerUuid() != null && colony.getOwnerUuid().equals(candidate.getOwnerUuid())) {
			return false;
		}
		return true;
	}

	/**
	 * Runs every ~2 seconds from an outdoor AntMoundBlockEntity:
	 * 1. Validates active war target (clears war if rival mound was destroyed/removed).
	 * 2. Detects overlapping invisible territories with another outdoor anthill -> starts a mutual war!
	 * 3. Alerts idle defenders when foreign ants step onto this colony's invisible territory.
	 */
	public static void tickTerritoryAndWar(ServerLevel level, ColonyData colony) {
		if (colony == null || colony.isFormicarium()) {
			return;
		}
		ColonyManager manager = ColonyManager.get(level);

		// 1. Validate existing war state
		if (colony.isAtWar()) {
			UUID targetId = colony.getWarTargetColonyId();
			ColonyData rival = manager.getColony(targetId);
			if (rival == null || !colony.overlapsTerritory(rival)) {
				colony.setWarTargetColonyId(null);
				manager.setDirty();
			} else if (level.isLoaded(rival.getHomePos())
					&& !(level.getBlockState(rival.getHomePos()).getBlock() instanceof AntMoundBlock)) {
				// Rival mound was already broken
				manager.removeColony(rival.getId());
			} else {
				// Subtle wartime pheromone cue right on the mound apex (territory itself remains invisible!)
				BlockPos home = colony.getHomePos();
				level.sendParticles(ParticleTypes.ANGRY_VILLAGER,
						home.getX() + 0.5, home.getY() + 0.85, home.getZ() + 0.5,
						1, 0.25, 0.15, 0.25, 0.0);
			}
		}

		// 2. If currently at peace, check whether any rival outdoor colony's territory overlaps ours
		if (!colony.isAtWar()) {
			ColonyData nearestRival = findNearestOverlappingRival(level, manager, colony);
			if (nearestRival != null) {
				colony.setWarTargetColonyId(nearestRival.getId());
				if (!nearestRival.isAtWar()) {
					nearestRival.setWarTargetColonyId(colony.getId());
				}
				manager.setDirty();
				broadcastWarStarted(level, colony, nearestRival);
			}
		}

		// 3. Territorial defense patrol: rally up to 3 idle defenders against foreign ants inside our territory
		int radius = colony.getTerritoryRadius();
		if (radius <= 0) {
			return;
		}
		BlockPos home = colony.getHomePos();
		AABB territoryBox = new AABB(home).inflate(radius, 18.0, radius);
		List<AntEntity> intruders = level.getEntitiesOfClass(AntEntity.class, territoryBox,
				other -> isForeignIntruder(colony, other) && colony.isInsideTerritory(other.blockPosition()));
		if (intruders.isEmpty()) {
			return;
		}
		intruders.sort(Comparator.comparingDouble(a -> a.blockPosition().distSqr(home)));
		AntEntity closestIntruder = intruders.get(0);

		List<AntEntity> idleDefenders = level.getEntitiesOfClass(AntEntity.class, territoryBox,
				mate -> mate.isAlive()
						&& colony.getId().equals(mate.getColonyId())
						&& mate.getTarget() == null
						&& (mate.getCaste() == AntCaste.SOLDIER
							|| (mate.getCaste() == AntCaste.WORKER && mate.getRole() != AntEntity.ROLE_NURSE)));
		// Prefer soldiers first, then nearest defenders
		idleDefenders.sort(Comparator
				.comparingInt((AntEntity a) -> a.getCaste() == AntCaste.SOLDIER ? 0 : 1)
				.thenComparingDouble(a -> a.distanceToSqr(closestIntruder)));

		int dispatched = 0;
		for (AntEntity defender : idleDefenders) {
			if (dispatched >= 3) {
				break;
			}
			if (defender.hasLineOfSight(closestIntruder)) {
				defender.setTarget(closestIntruder);
				dispatched++;
			} else {
				Path p = defender.getNavigation().createPath(closestIntruder, 1);
				if (p != null && p.canReach()) {
					defender.setTarget(closestIntruder);
					dispatched++;
				}
			}
		}
	}

	private static ColonyData findNearestOverlappingRival(ServerLevel level, ColonyManager manager, ColonyData self) {
		ColonyData best = null;
		double bestDistSq = Double.MAX_VALUE;
		for (ColonyData candidate : manager.getAllColonies()) {
			if (!self.overlapsTerritory(candidate)) {
				continue;
			}
			// If candidate's chunk is loaded, ensure its mound block actually exists
			if (level.isLoaded(candidate.getHomePos())
					&& !(level.getBlockState(candidate.getHomePos()).getBlock() instanceof AntMoundBlock)) {
				continue;
			}
			double distSq = self.getHomePos().distSqr(candidate.getHomePos());
			if (distSq < bestDistSq) {
				bestDistSq = distSq;
				best = candidate;
			}
		}
		return best;
	}

	/**
	 * Performs a siege bite on an enemy anthill mound by a raiding ant.
	 * Blocked if living enemy defenders are still guarding right next to the mound.
	 */
	public static void applySiegeBite(ServerLevel level, AntEntity attacker, ColonyData attackerColony, ColonyData defenderColony) {
		BlockPos enemyHome = defenderColony.getHomePos();
		if (!level.isLoaded(enemyHome)) {
			return;
		}
		BlockState moundState = level.getBlockState(enemyHome);
		if (!(moundState.getBlock() instanceof AntMoundBlock)) {
			ColonyManager.get(level).removeColony(defenderColony.getId());
			return;
		}

		// Local enemy guards block siege bites until defeated
		List<AntEntity> localGuards = level.getEntitiesOfClass(AntEntity.class, new AABB(enemyHome).inflate(4.2),
				guard -> guard.isAlive()
						&& defenderColony.getId().equals(guard.getColonyId())
						&& guard.getCaste() != AntCaste.ALATE_MALE
						&& guard.getCaste() != AntCaste.ALATE_PRINCESS);
		if (!localGuards.isEmpty()) {
			localGuards.sort(Comparator.comparingDouble(attacker::distanceToSqr));
			attacker.setTarget(localGuards.get(0));
			return;
		}

		int dmg = attacker.getCaste() == AntCaste.SOLDIER ? 3 : 1;
		int prevPct = defenderColony.getMoundHealthPercent();
		boolean collapsed = defenderColony.damageMound(dmg);
		int newPct = defenderColony.getMoundHealthPercent();

		// Audio + digging crack particles on the enemy mound
		level.playSound(null, enemyHome, SoundEvents.ROOTED_DIRT_HIT, SoundSource.BLOCKS,
				0.42f, 1.15f + level.random.nextFloat() * 0.3f);
		level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, moundState),
				enemyHome.getX() + 0.5, enemyHome.getY() + 0.5, enemyHome.getZ() + 0.5,
				5, 0.35, 0.25, 0.35, 0.04);

		int breakerId = Math.abs(defenderColony.getId().hashCode()) | 0x40000000;
		if (collapsed) {
			level.destroyBlockProgress(breakerId, enemyHome, -1);
			collapseDefeatedAnthill(level, attackerColony, defenderColony);
			return;
		}

		// Visual crack stage (0..9) on the rival mound block
		int stage = Math.min(9, Math.max(0, (int) Math.floor((100 - newPct) / 10.0)));
		level.destroyBlockProgress(breakerId, enemyHome, stage);

		// Visibly chip outer dome layers as integrity crosses 75%, 50%, 25%
		if ((prevPct > 75 && newPct <= 75) || (prevPct > 50 && newPct <= 50) || (prevPct > 25 && newPct <= 25)) {
			erodeDomeRing(level, enemyHome, 1);
		}
		ColonyManager.get(level).setDirty();
	}

	private static void erodeDomeRing(ServerLevel level, BlockPos center, int count) {
		int eroded = 0;
		for (int attempt = 0; attempt < 16 && eroded < count; attempt++) {
			int dx = level.random.nextInt(5) - 2;
			int dy = level.random.nextInt(3) - 1;
			int dz = level.random.nextInt(5) - 2;
			if (dx == 0 && dy == 0 && dz == 0) {
				continue;
			}
			BlockPos p = center.offset(dx, dy, dz);
			BlockState st = level.getBlockState(p);
			if (st.getBlock() instanceof AntDomeLayerBlock) {
				int layers = st.getValue(AntDomeLayerBlock.LAYERS);
				if (layers > 2) {
					level.setBlock(p, st.setValue(AntDomeLayerBlock.LAYERS, layers - 2), Block.UPDATE_ALL);
				} else {
					level.destroyBlock(p, false);
				}
				level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, st),
						p.getX() + 0.5, p.getY() + 0.4, p.getZ() + 0.5, 6, 0.25, 0.2, 0.25, 0.04);
				eroded++;
			}
		}
	}

	private static void collapseDefeatedAnthill(ServerLevel level, ColonyData winner, ColonyData loser) {
		BlockPos enemyHome = loser.getHomePos();
		UUID loserId = loser.getId();
		AntSpecies winnerSpecies = winner.getSpecies();
		AntSpecies loserSpecies = loser.getSpecies();

		// Crumble sound + dust burst
		BlockState moundState = level.getBlockState(enemyHome);
		level.playSound(null, enemyHome, SoundEvents.ROOTED_DIRT_BREAK, SoundSource.BLOCKS, 1.0f, 0.8f);
		level.playSound(null, enemyHome, SoundEvents.GRAVEL_BREAK, SoundSource.BLOCKS, 0.9f, 0.75f);
		level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, moundState),
				enemyHome.getX() + 0.5, enemyHome.getY() + 0.5, enemyHome.getZ() + 0.5,
				26, 0.9, 0.5, 0.9, 0.08);
		level.sendParticles(ParticleTypes.CLOUD,
				enemyHome.getX() + 0.5, enemyHome.getY() + 0.7, enemyHome.getZ() + 0.5,
				12, 0.8, 0.4, 0.8, 0.03);

		// Break the core AntMoundBlock (triggers AntMoundBlock.onRemove -> ColonyManager.removeColony)
		level.destroyBlock(enemyHome, false);
		// Ensure removal even if block was already replaced
		ColonyManager manager = ColonyManager.get(level);
		manager.removeColony(loserId);

		// Visibly cave in the top dome crest and burrow mouths so the destroyed anthill looks ruined
		for (BlockPos p : BlockPos.betweenClosed(enemyHome.offset(-2, -1, -2), enemyHome.offset(2, 1, 2))) {
			BlockState st = level.getBlockState(p);
			if (st.getBlock() instanceof AntEntranceBlock) {
				level.destroyBlock(p, false);
			} else if (st.getBlock() instanceof AntDomeLayerBlock) {
				int distSq = (p.getX() - enemyHome.getX()) * (p.getX() - enemyHome.getX())
						+ (p.getZ() - enemyHome.getZ()) * (p.getZ() - enemyHome.getZ());
				if (distSq <= 2 || level.random.nextFloat() < 0.55f) {
					int layers = st.getValue(AntDomeLayerBlock.LAYERS);
					if (layers <= 3 || distSq <= 1) {
						level.destroyBlock(p, false);
					} else {
						level.setBlock(p, st.setValue(AntDomeLayerBlock.LAYERS, Math.max(1, layers - 3)), Block.UPDATE_ALL);
					}
				}
			}
		}

		// Disperse surviving defeated ants so they no longer anchor to a dead colony
		List<AntEntity> defeatedAnts = level.getEntitiesOfClass(AntEntity.class, new AABB(enemyHome).inflate(40.0),
				a -> a.isAlive() && loserId.equals(a.getColonyId()));
		for (AntEntity orphan : defeatedAnts) {
			orphan.setColonyId(null);
			orphan.setHomePos(null);
			orphan.setTarget(null);
		}

		// Reward winning colony with scavenged food & conclude the war
		winner.addFood(45);
		winner.setWarTargetColonyId(null);
		manager.setDirty();

		// Broadcast victory to nearby players
		broadcastWarWon(level, winner, winnerSpecies, loserSpecies, enemyHome);
	}

	private static void broadcastWarStarted(ServerLevel level, ColonyData a, ColonyData b) {
		double midX = (a.getHomePos().getX() + b.getHomePos().getX()) * 0.5;
		double midY = (a.getHomePos().getY() + b.getHomePos().getY()) * 0.5;
		double midZ = (a.getHomePos().getZ() + b.getHomePos().getZ()) * 0.5;
		Component msg = Component.translatable("message.insects.colony_war_started",
				Component.translatable(a.getSpecies().translationKey()),
				Component.translatable(b.getSpecies().translationKey()));
		for (ServerPlayer player : level.players()) {
			if (player.distanceToSqr(midX, midY, midZ) <= 56.0 * 56.0) {
				player.displayClientMessage(msg, false);
			}
		}
	}

	private static void broadcastWarWon(ServerLevel level, ColonyData winner, AntSpecies winnerSpecies,
										AntSpecies loserSpecies, BlockPos destroyedPos) {
		Component msg = Component.translatable("message.insects.colony_war_won",
				Component.translatable(winnerSpecies.translationKey()),
				Component.translatable(loserSpecies.translationKey()));
		for (ServerPlayer player : level.players()) {
			if (player.distanceToSqr(destroyedPos.getX() + 0.5, destroyedPos.getY() + 0.5, destroyedPos.getZ() + 0.5) <= 64.0 * 64.0
					|| player.distanceToSqr(winner.getHomePos().getX() + 0.5, winner.getHomePos().getY() + 0.5, winner.getHomePos().getZ() + 0.5) <= 64.0 * 64.0) {
				player.displayClientMessage(msg, false);
			}
		}
	}
}
