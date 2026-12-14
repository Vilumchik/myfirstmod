package vilum.firstmod.colony;

import net.minecraft.core.BlockPos;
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
 * Triggered when rain clears during warm daytime (or periodically after dry stretches),
 * causing mature wild colonies to release winged Princesses & Males into the sky.
 * Mated wild queens NEVER auto-spawn new anthills without player intervention.
 */
public class NuptialFlightManager {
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

		// Realistic trigger #1: right after rain stops on a warm sunny day!
		if (state.wasRaining && !rainingNow && warmDaytime && state.activeFlightTicks <= 0 && state.ticksSinceLastFlight > 6000) {
			startNuptialFlight(level, state);
		}

		// Realistic trigger #2: periodic seasonal flight in dry biomes (e.g. Desert/Savanna) every ~2 in-game days
		state.ticksSinceLastFlight++;
		if (!rainingNow && warmDaytime && state.activeFlightTicks <= 0 && state.ticksSinceLastFlight >= 36000) {
			startNuptialFlight(level, state);
		}
		state.wasRaining = rainingNow;

		if (state.activeFlightTicks > 0) {
			state.activeFlightTicks--;
			if (state.activeFlightTicks % 120 == 0) {
				spawnAlatesFromMatureColonies(level);
			}
		}
	}

	public static void startNuptialFlight(ServerLevel level) {
		LevelWeatherState state = STATES.computeIfAbsent(level.dimension(), k -> new LevelWeatherState());
		startNuptialFlight(level, state);
	}

	private static void startNuptialFlight(ServerLevel level, LevelWeatherState state) {
		state.activeFlightTicks = 3600; // 3 minutes of nuptial flight activity
		state.ticksSinceLastFlight = 0;
		spawnAlatesFromMatureColonies(level);
	}

	private static void spawnAlatesFromMatureColonies(ServerLevel level) {
		ColonyManager manager = ColonyManager.get(level);
		long gameTime = level.getGameTime();
		boolean notifiedAny = false;

		for (ColonyData colony : manager.getAllColonies()) {
			if (colony.isFormicarium() || colony.getLoyalty() != ColonyLoyalty.WILD) {
				continue;
			}
			if (colony.getQueenCount() <= 0 || colony.getFoodStored() < 30) {
				continue;
			}
			if (gameTime - colony.getLastNuptialFlightTick() < 12000L) {
				continue;
			}
			BlockPos home = colony.getHomePos();
			if (!level.isLoaded(home)) {
				continue;
			}
			// Check if any player is nearby so we don't spawn alates in empty chunks
			ServerPlayer nearbyPlayer = null;
			for (ServerPlayer player : level.players()) {
				if (player.blockPosition().distSqr(home) <= 64.0 * 64.0) {
					nearbyPlayer = player;
					break;
				}
			}
			if (nearbyPlayer == null) {
				continue;
			}

			colony.setLastNuptialFlightTick(gameTime);
			colony.addFood(-20);
			manager.setDirty();

			// Spawn 2 winged princesses + 3 winged males above the mound
			for (int i = 0; i < 2; i++) {
				spawnAlate(level, colony, AntCaste.ALATE_PRINCESS, home);
			}
			for (int i = 0; i < 3; i++) {
				spawnAlate(level, colony, AntCaste.ALATE_MALE, home);
			}

			if (!notifiedAny) {
				nearbyPlayer.displayClientMessage(Component.translatable("message.mymod.nuptial_flight_started"), true);
				notifiedAny = true;
			}
		}
	}

	private static void spawnAlate(ServerLevel level, ColonyData colony, AntCaste caste, BlockPos home) {
		AntEntity alate = ModEntities.ANT.create(level);
		if (alate == null) {
			return;
		}
		double ox = (level.random.nextDouble() - 0.5) * 1.5;
		double oz = (level.random.nextDouble() - 0.5) * 1.5;
		alate.moveTo(home.getX() + 0.5 + ox, home.getY() + 1.1, home.getZ() + 0.5 + oz, level.random.nextFloat() * 360f, 0f);
		alate.configure(colony.getSpecies(), caste, ColonyLoyalty.WILD, colony.getId(), null, home);
		level.addFreshEntity(alate);
	}
}
