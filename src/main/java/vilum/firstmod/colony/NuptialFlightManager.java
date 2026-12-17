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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Manages realistic ant nuptial flights (сезон льоту) in STAGGERED WAVES:
 * - Winged princesses & males emerge gradually (1-2 every 4-6 seconds over ~1 minute)
 *   so the player sees a lively continuous swarm in the sky instead of all mating in 2 seconds!
 * - Survival Trigger #1 (non-dry biomes): ONLY right after rain clears during warm daytime (dayTime 1000..11500).
 * - Survival Trigger #2 (dry biomes without precipitation, e.g. desert/badlands/savanna):
 *   ONLY once every 4 in-game days (96000 ticks) during warm daytime.
 * - Manual Trigger (/antflight): Immediately starts staggered nuptial flights at all wild anthills within 128 blocks.
 * Mated wild queens NEVER auto-spawn new anthills without player intervention.
 */
public class NuptialFlightManager {
	private static final long RAIN_FLIGHT_GLOBAL_COOLDOWN = 6000L;
	private static final long RAIN_FLIGHT_COLONY_COOLDOWN = 12000L;
	private static final long DRY_BIOME_FLIGHT_INTERVAL = 96000L; // 4 in-game days (4 * 24000 ticks)

	private enum FlightTrigger {
		AFTER_RAIN,
		DRY_BIOME_CYCLE,
		FORCED
	}

	public record FlightResult(int coloniesTriggered, int totalScheduledAlates) {
	}

	private static class ActiveColonyFlight {
		final UUID colonyId;
		int remainingPrincesses;
		int remainingMales;
		int nextWaveTicks;

		ActiveColonyFlight(UUID colonyId, int princesses, int males) {
			this.colonyId = colonyId;
			this.remainingPrincesses = princesses;
			this.remainingMales = males;
			this.nextWaveTicks = 0; // First wave spawns right away!
		}
	}

	private static class LevelWeatherState {
		boolean wasRaining = false;
		long ticksSinceLastRainFlight = RAIN_FLIGHT_GLOBAL_COOLDOWN;
		long ticksSinceLastDryFlight = 0L;
		int dryCheckThrottle = 0;
		final List<ActiveColonyFlight> activeFlights = new ArrayList<>();
	}

	private static final Map<ResourceKey<Level>, LevelWeatherState> STATES = new HashMap<>();

	public static void tickLevel(ServerLevel level) {
		if (!level.dimensionType().natural()) {
			return;
		}
		LevelWeatherState state = STATES.computeIfAbsent(level.dimension(), k -> new LevelWeatherState());
		boolean rainingNow = level.isRaining();
		long dayTime = level.getDayTime() % 24000L;
		boolean warmDaytime = dayTime >= 1000L && dayTime <= 11500L;

		state.ticksSinceLastRainFlight++;
		state.ticksSinceLastDryFlight++;

		// Survival trigger #1 (all non-dry biomes): ONLY right after rain stops during warm daytime!
		if (state.wasRaining && !rainingNow && warmDaytime && state.ticksSinceLastRainFlight >= RAIN_FLIGHT_GLOBAL_COOLDOWN) {
			FlightResult res = scheduleFlights(level, state, FlightTrigger.AFTER_RAIN);
			if (res.coloniesTriggered() > 0) {
				state.ticksSinceLastRainFlight = 0L;
			}
		}

		// Survival trigger #2 (dry biomes only, e.g. desert/badlands/savanna): once every 4 in-game days!
		if (!rainingNow && warmDaytime && state.ticksSinceLastDryFlight >= DRY_BIOME_FLIGHT_INTERVAL) {
			if (state.dryCheckThrottle <= 0) {
				state.dryCheckThrottle = 100;
				FlightResult res = scheduleFlights(level, state, FlightTrigger.DRY_BIOME_CYCLE);
				if (res.coloniesTriggered() > 0) {
					state.ticksSinceLastDryFlight = 0L;
				}
			} else {
				state.dryCheckThrottle--;
			}
		}
		state.wasRaining = rainingNow;

		// Process staggered emergence waves!
		if (!state.activeFlights.isEmpty()) {
			tickActiveWaves(level, state);
		}
	}

	public static FlightResult startNuptialFlightForced(ServerLevel level) {
		LevelWeatherState state = STATES.computeIfAbsent(level.dimension(), k -> new LevelWeatherState());
		return scheduleFlights(level, state, FlightTrigger.FORCED);
	}

	private static FlightResult scheduleFlights(ServerLevel level, LevelWeatherState state, FlightTrigger trigger) {
		boolean forced = (trigger == FlightTrigger.FORCED);
		ColonyManager manager = ColonyManager.get(level);
		long gameTime = level.getGameTime();
		int coloniesTriggered = 0;
		int totalScheduled = 0;
		boolean notifiedAny = false;
		double searchRadiusSq = forced ? (128.0 * 128.0) : (96.0 * 96.0);

		for (ColonyData colony : manager.getAllColonies()) {
			if (colony.isFormicarium() || colony.getLoyalty() != ColonyLoyalty.WILD) {
				continue;
			}
			if (!forced && (colony.getQueenCount() <= 0 || colony.getFoodStored() < 30)) {
				continue;
			}
			BlockPos home = colony.getHomePos();
			if (!level.isLoaded(home)) {
				continue;
			}

			// Enforce strict biome separation for natural triggers:
			// - Dry biomes (no precipitation: desert, badlands, savanna) -> ONLY 4-day dry cycle
			// - All other biomes (precipitation exists) -> ONLY after rain
			if (!forced) {
				boolean isDryBiome = !level.getBiome(home).value().hasPrecipitation();
				if (trigger == FlightTrigger.AFTER_RAIN && isDryBiome) {
					continue;
				}
				if (trigger == FlightTrigger.DRY_BIOME_CYCLE && !isDryBiome) {
					continue;
				}
				long requiredCooldown = (trigger == FlightTrigger.DRY_BIOME_CYCLE)
						? DRY_BIOME_FLIGHT_INTERVAL
						: RAIN_FLIGHT_COLONY_COOLDOWN;
				if (colony.getLastNuptialFlightTick() >= 0L && (gameTime - colony.getLastNuptialFlightTick()) < requiredCooldown) {
					continue;
				}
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

			// Avoid duplicating an already active flight for the same colony
			boolean alreadyActive = state.activeFlights.stream().anyMatch(f -> f.colonyId.equals(colony.getId()));
			if (alreadyActive) {
				continue;
			}

			colony.setLastNuptialFlightTick(gameTime);
			if (!forced) {
				colony.addFood(-20);
			}
			manager.setDirty();

			int princesses = forced ? 5 : 4;
			int males = forced ? 7 : 5;
			state.activeFlights.add(new ActiveColonyFlight(colony.getId(), princesses, males));
			coloniesTriggered++;
			totalScheduled += princesses + males;

			level.sendParticles(ParticleTypes.CLOUD,
					home.getX() + 0.5, home.getY() + 1.3, home.getZ() + 0.5,
					10, 0.5, 0.4, 0.5, 0.03);

			if (!forced && !notifiedAny) {
				nearbyPlayer.displayClientMessage(Component.translatable("message.insects.nuptial_flight_started"), true);
				notifiedAny = true;
			}
		}

		if (coloniesTriggered > 0) {
			// Immediately spawn wave 1 so the player sees ants lifting off right away!
			tickActiveWaves(level, state);
		}
		return new FlightResult(coloniesTriggered, totalScheduled);
	}

	private static void tickActiveWaves(ServerLevel level, LevelWeatherState state) {
		ColonyManager manager = ColonyManager.get(level);
		Iterator<ActiveColonyFlight> it = state.activeFlights.iterator();
		while (it.hasNext()) {
			ActiveColonyFlight flight = it.next();
			if (flight.nextWaveTicks > 0) {
				flight.nextWaveTicks--;
				continue;
			}
			ColonyData colony = manager.getColony(flight.colonyId);
			if (colony == null || !level.isLoaded(colony.getHomePos())) {
				it.remove();
				continue;
			}

			// Release 1 princess and/or 1 male in this staggered wave!
			BlockPos home = colony.getHomePos();
			if (flight.remainingMales > 0) {
				spawnAlate(level, colony, AntCaste.ALATE_MALE, home);
				flight.remainingMales--;
			}
			if (flight.remainingPrincesses > 0 && (flight.remainingMales <= flight.remainingPrincesses || level.random.nextBoolean())) {
				spawnAlate(level, colony, AntCaste.ALATE_PRINCESS, home);
				flight.remainingPrincesses--;
			}

			level.sendParticles(ParticleTypes.CLOUD,
					home.getX() + 0.5, home.getY() + 1.15, home.getZ() + 0.5,
					4, 0.3, 0.25, 0.3, 0.02);

			if (flight.remainingPrincesses <= 0 && flight.remainingMales <= 0) {
				it.remove();
			} else {
				// Next wave in 4 to 6 seconds (80..120 ticks)
				flight.nextWaveTicks = 80 + level.random.nextInt(41);
			}
		}
	}

	private static void spawnAlate(ServerLevel level, ColonyData colony, AntCaste caste, BlockPos home) {
		AntEntity alate = ModEntities.ANT.create(level);
		if (alate == null) {
			return;
		}
		double ox = (level.random.nextDouble() - 0.5) * 1.8;
		double oz = (level.random.nextDouble() - 0.5) * 1.8;
		alate.moveTo(home.getX() + 0.5 + ox, home.getY() + 1.25, home.getZ() + 0.5 + oz, level.random.nextFloat() * 360f, 0f);
		alate.configure(colony.getSpecies(), caste, ColonyLoyalty.WILD, colony.getId(), null, home);
		level.addFreshEntity(alate);
	}
}
