package vilum.firstmod.entity.ai;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.player.Player;
import vilum.firstmod.colony.AntCaste;
import vilum.firstmod.colony.ColonyData;
import vilum.firstmod.colony.ColonyLoyalty;
import vilum.firstmod.colony.ColonyManager;
import vilum.firstmod.entity.AntEntity;

import java.util.List;

/**
 * Enforces exact colony loyalty rules:
 * - WILD: attacks players within 1 block of the anthill OR players hostile to the colony.
 * - PLAYER_ANTHILL: ONLY attacks players marked hostile (which only happens if the player KILLS an ant).
 * - FORMICARIUM: NEVER attacks players.
 */
public class AntColonyDefenseGoal extends TargetGoal {
	private final AntEntity ant;
	private Player targetPlayer;

	public AntColonyDefenseGoal(AntEntity ant) {
		super(ant, false, false);
		this.ant = ant;
	}

	@Override
	public boolean canUse() {
		if (ant.getLoyalty() == ColonyLoyalty.FORMICARIUM) {
			return false;
		}
		if (ant.getCaste() == AntCaste.ALATE_MALE || ant.getCaste() == AntCaste.ALATE_PRINCESS || ant.isFertilized()) {
			return false;
		}
		if (!(ant.level() instanceof ServerLevel serverLevel)) {
			return false;
		}
		long gameTime = serverLevel.getGameTime();
		ColonyManager manager = ColonyManager.get(serverLevel);
		ColonyData colony = ant.getColony(serverLevel);
		BlockPos home = colony != null ? colony.getHomePos() : ant.getHomePos();

		List<Player> players = serverLevel.getEntitiesOfClass(Player.class, ant.getBoundingBox().inflate(12.0));
		for (Player player : players) {
			if (player.isCreative() || player.isSpectator() || !player.isAlive()) {
				continue;
			}
			// 1. Check colony hostility memory (Wild hit/kill, Player-anthill kill)
			if (ant.getColonyId() != null && manager.isPlayerHostile(ant.getColonyId(), player.getUUID(), gameTime)) {
				this.targetPlayer = player;
				return true;
			}
			// 2. Wild proximity rule: player within 1 block of the anthill triggers attack!
			if (ant.getLoyalty() == ColonyLoyalty.WILD && home != null) {
				double distSq = player.distanceToSqr(home.getX() + 0.5, home.getY() + 0.5, home.getZ() + 0.5);
				if (distSq <= 2.25) { // ~1.5 blocks from block center = within 1 block radius of anthill
					if (ant.getColonyId() != null) {
						manager.markPlayerHostile(ant.getColonyId(), player.getUUID(), gameTime, 1200L);
					}
					this.targetPlayer = player;
					return true;
				}
			}
		}
		return false;
	}

	@Override
	public void start() {
		this.ant.setTarget(this.targetPlayer);
		super.start();
	}

	@Override
	public boolean canContinueToUse() {
		if (ant.getLoyalty() == ColonyLoyalty.FORMICARIUM) {
			return false;
		}
		if (this.targetPlayer == null || !this.targetPlayer.isAlive() || this.targetPlayer.isCreative()) {
			return false;
		}
		return ant.distanceToSqr(this.targetPlayer) < 256.0;
	}
}
