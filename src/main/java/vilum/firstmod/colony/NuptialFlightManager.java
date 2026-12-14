package vilum.firstmod.colony;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import vilum.firstmod.entity.AntEntity;
import vilum.firstmod.registry.ModEntities;

import java.util.HashMap;
import java.util.Map;

/**
 * Manages realistic ant nuptial flights (сезон льоту):
 * - Survival Trigger #1: Right after rain clears during warm daytime (dayTime 1000..11500).
 * - Survival Trigger #2: Periodic warm-weather cycle every ~2 in-game days (48000 ticks) for dry biomes (Desert/Savanna).
 * - Manual Trigger (/antflight): Immediately launches winged Princesses & Males from all wild anthills within 128 blocks.
 * Mated wild queens NEVER auto-spawn new anthills without player intervention.
 */
public class NuptialFlightManager {
	public record FlightResult(int coloniesTriggered, int princessesSpawned, int malesSpawned) {
	}

	private static final Map<ResourceKey<Level>, LevelWeatherState> STATES = new HashMap<>();

	private static class LevelWeatherState {
		boolean wasRaining = false;
		int ticksSinceLastFlight = 0;
		int activeFlightTicks = 0;
	}

	public static void tickLevel(ServerLevel level) {
		if (!level.dimensionType().natural()) {
			return;
		}
		LevelWeatherState state = STATES.computeIfAbsent(level.dimension(), k -> new LevelWeatherState());
		boolean rainingNow = level.isRaining();
		long dayTime = level.getDayTime() % 24000L;
		boolean warmDaytime = dayTime >= 1000L && dayTime <= 11500L;

		// Survival trigger #1: right after rain stops during warm daytime!
		if (state.wasRaining && !rainingNow && warmDaytime && state.activeFlightTicks <= 0 && state.ticksSinceLastFlight > 6000) {
			startNuptialFlight(level, state, false);
		}

		// Survival trigger #2: periodic seasonal flight in dry biomes every ~2 in-game days
		state.ticksSinceLastFlight++;
		if (!rainingNow && warmDaytime && state.activeFlightTicks <= 0 && state.ticksSinceLastFlight >= 48000) {
			startNuptialFlight(level, state, false);
		}
		state.wasRaining = rainingNow;

		if (state.activeFlightTicks > 0) {
			state.activeFlightTicks--;
			if (state.activeFlightTicks % 120 == 0) {
				spawnAlatesFromMatureColonies(level, false);
			}
		}
	}

	public static FlightResult startNuptialFlightForced(ServerLevel level) {
		LevelWeatherState state = STATES.computeIfAbsent(level.dimension(), k -> new LevelWeatherState());
		return startNuptialFlight(level, state, true);
	}

	private static FlightResult startNuptialFlight(ServerLevel level, LevelWeatherState state, boolean forced) {
		state.activeFlightTicks = 3600; // 3 minutes of nuptial flight activity
		state.ticksSinceLastFlight = 0;
		return spawnAlatesFromMatureColonies(level, forced);
	}

	private static FlightResult spawnAlatesFromMatureColonies(ServerLevel level, boolean forced) {
		ColonyManager manager = ColonyManager.get(level);
		long gameTime = level.getGameTime();
		int coloniesTriggered = 0;
		int princessesSpawned = 0;
		int malesSpawned = 0;
		boolean notifiedAny = false;

		double searchRadiusSq = forced ? (128.0 * 128.0) : (96.0 * 96.0);

		for (ColonyData colony : manager.getAllColonies()) {
			if (colony.isFormicarium() || colony.getLoyalty() != ColonyLoyalty.WILD) {
				continue;
			}
			if (!forced && (colony.getQueenCount() <= 0 || colony.getFoodStored() < 30)) {
				continue;
			}
			if (!forced && colony.getLastNuptialFlightTick() >= 0L && (gameTime - colony.getLastNuptialFlightTick()) < 12000L) {
				continue;
			}
			BlockPos home = colony.getHomePos();
			if (!level.isLoaded(home)) {
				continue;
			}
			ServerPlayer nearbyPlayer = null;
			for (ServerPlayer player : level.players()) {
				if (player.blockPosition().distSqr(home) <= searchRadiusSq) {
					nearbyPlayer = player;
					break;
				}
			}
			if (nearbyPlayer == null) {
				continue;
			}

			colony.setLastNuptialFlightTick(gameTime);
			if (!forced) {
				colony.addFood(-20);
			}
			manager.setDirty();
			coloniesTriggered++;

			int princessCount = forced ? 3 : 2;
			int maleCount = forced ? 4 : 3;

			for (int i = 0; i < princessCount; i++) {
				spawnAlate(level, colony, AntCaste.ALATE_PRINCESS, home);
				princessesSpawned++;
			}
			for (int i = 0; i < maleCount; i++) {
				spawnAlate(level, colony, AntCaste.ALATE_MALE, home);
				malesSpawned++;
			}

			// Visual burst above the anthill so the player immediately sees the nuptial flight launch!
			level.sendParticles(ParticleTypes.CLOUD,
					home.getX() + 0.5, home.getY() + 1.3, home.getZ() + 0.5,
					12, 0.5, 0.4, 0.5, 0.04);

			if (!forced && !notifiedAny) {
				nearbyPlayer.displayClientMessage(Component.translatable("message.mymod.nuptial_flight_started"), true);
				notifiedAny = true;
			}
		}

		return new FlightResult(coloniesTriggered, princessesSpawned, malesSpawned);
	}

	private static void spawnAlate(ServerLevel level, ColonyData colony, AntCaste caste, BlockPos home) {
		AntEntity alate = ModEntities.ANT.create(level);
		if (alate == null) {
			return;
		}
		double ox = (level.random.nextDouble() - 0.5) * 1.4;
		double oz = (level.random.nextDouble() - 0.5) * 1.4;
		alate.moveTo(home.getX() + 0.5 + ox, home.getY() + 1.2, home.getZ() + 0.5 + oz, level.random.nextFloat() * 360f, 0f);
		alate.configure(colony.getSpecies(), caste, ColonyLoyalty.WILD, colony.getId(), null, home);
		level.addFreshEntity(alate);
	}
}
