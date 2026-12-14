package vilum.firstmod;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import vilum.firstmod.colony.NuptialFlightManager;
import vilum.firstmod.network.FormicariumActionPayload;
import vilum.firstmod.registry.ModBlockEntities;
import vilum.firstmod.registry.ModBlocks;
import vilum.firstmod.registry.ModDataComponents;
import vilum.firstmod.registry.ModEntities;
import vilum.firstmod.registry.ModItems;
import vilum.firstmod.registry.ModMenus;
import vilum.firstmod.worldgen.ModWorldGen;

public class Mymod implements ModInitializer {
	public static final String MOD_ID = "mymod";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		ModDataComponents.register();
		ModBlocks.register();
		ModBlockEntities.register();
		ModEntities.register();
		ModItems.register();
		ModMenus.register();
		ModWorldGen.register();
		FormicariumActionPayload.registerServer();

		// Realistic nuptial flight lifecycle manager
		ServerTickEvents.END_WORLD_TICK.register(NuptialFlightManager::tickLevel);

		// Convenience command (/antflight) for testing nuptial flights on demand
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
				dispatcher.register(Commands.literal("antflight")
						.requires(src -> src.hasPermission(2))
						.executes(ctx -> {
							NuptialFlightManager.startNuptialFlight(ctx.getSource().getLevel());
							ctx.getSource().sendSuccess(() -> Component.translatable("message.mymod.nuptial_flight_started"), true);
							return 1;
						}))
		);

		LOGGER.info("MyMod Ants initialized successfully!");
	}

	public static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
	}
}
