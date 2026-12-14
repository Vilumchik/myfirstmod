package vilum.firstmod;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import vilum.firstmod.colony.AntSpecies;
import vilum.firstmod.colony.ColonyLoyalty;
import vilum.firstmod.colony.NuptialFlightManager;
import vilum.firstmod.network.FormicariumActionPayload;
import vilum.firstmod.registry.ModBlockEntities;
import vilum.firstmod.registry.ModBlocks;
import vilum.firstmod.registry.ModDataComponents;
import vilum.firstmod.registry.ModEntities;
import vilum.firstmod.registry.ModItems;
import vilum.firstmod.registry.ModMenus;
import vilum.firstmod.worldgen.AntHillSize;
import vilum.firstmod.worldgen.AntHillStructureBuilder;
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

		// Commands:
		// 1) /antflight -> force-starts a nuptial flight at all nearby wild anthills (within 128 blocks)
		// 2) /anthill <harvester|pharaoh|leafcutter> <small|medium|large> -> spawns a wild anthill right next to you for testing!
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
			dispatcher.register(Commands.literal("antflight")
					.requires(src -> src.hasPermission(2))
					.executes(ctx -> {
						NuptialFlightManager.FlightResult res = NuptialFlightManager.startNuptialFlightForced(ctx.getSource().getLevel());
						if (res.coloniesTriggered() > 0) {
							ctx.getSource().sendSuccess(() -> Component.translatable(
									"message.mymod.antflight_command_ok",
									res.princessesSpawned(), res.malesSpawned(), res.coloniesTriggered()), true);
						} else {
							ctx.getSource().sendFailure(Component.translatable("message.mymod.antflight_no_colonies"));
						}
						return res.coloniesTriggered();
					}));

			dispatcher.register(Commands.literal("anthill")
					.requires(src -> src.hasPermission(2))
					.then(Commands.argument("species", StringArgumentType.word())
							.then(Commands.argument("size", StringArgumentType.word())
									.executes(ctx -> {
										ServerLevel level = ctx.getSource().getLevel();
										AntSpecies sp = AntSpecies.byId(StringArgumentType.getString(ctx, "species"));
										AntHillSize sz = AntHillSize.byId(StringArgumentType.getString(ctx, "size"));
										BlockPos pos = BlockPos.containing(ctx.getSource().getPosition()).offset(4, 0, 0);
										// Snap to surface
										int surfaceY = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ());
										BlockPos surfacePos = new BlockPos(pos.getX(), surfaceY, pos.getZ());
										AntHillStructureBuilder.buildAnthill(level, surfacePos, sp, ColonyLoyalty.WILD, null, sz, level.random);
										ctx.getSource().sendSuccess(() -> Component.translatable(
												"message.mymod.anthill_spawned",
												Component.translatable(sp.translationKey()),
												Component.translatable(sz.translationKey()),
												surfacePos.getX(), surfacePos.getY(), surfacePos.getZ()), true);
										return 1;
									}))));
		});

		LOGGER.info("MyMod Ants initialized successfully!");
	}

	public static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
	}
}
