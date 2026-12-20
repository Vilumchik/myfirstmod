package vilum.firstmod;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.Heightmap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import vilum.firstmod.block.entity.ImperialLarvaBlockEntity;
import vilum.firstmod.colony.AntSpecies;
import vilum.firstmod.colony.ColonyLoyalty;
import vilum.firstmod.colony.NuptialFlightManager;
import vilum.firstmod.colony.SquadMode;
import vilum.firstmod.entity.AntEmpressEntity;
import vilum.firstmod.entity.AntEntity;
import vilum.firstmod.network.FormicariumActionPayload;
import vilum.firstmod.registry.ModArmorMaterials;
import vilum.firstmod.registry.ModBlockEntities;
import vilum.firstmod.registry.ModBlocks;
import vilum.firstmod.registry.ModDataComponents;
import vilum.firstmod.registry.ModEffects;
import vilum.firstmod.registry.ModEntities;
import vilum.firstmod.registry.ModItems;
import vilum.firstmod.registry.ModMenus;
import vilum.firstmod.registry.ModParticles;
import vilum.firstmod.registry.ModRecipes;
import vilum.firstmod.registry.ModSounds;
import vilum.firstmod.worldgen.AntHillSize;
import vilum.firstmod.worldgen.AntHillStructureBuilder;
import vilum.firstmod.worldgen.ModWorldGen;

import java.util.List;

public class Mymod implements ModInitializer {
	public static final String MOD_ID = "insects";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		ModDataComponents.register();
		ModArmorMaterials.register();
		ModEffects.register();
		ModParticles.register();
		ModBlocks.register();
		ModBlockEntities.register();
		ModEntities.register();
		ModItems.register();
		ModRecipes.register();
		ModMenus.register();
		ModSounds.register();
		ModWorldGen.register();
		FormicariumActionPayload.registerServer();

		// Realistic staggered-wave nuptial flight lifecycle manager
		ServerTickEvents.END_WORLD_TICK.register(NuptialFlightManager::tickLevel);

		// Instant Combat Squad response: whenever a player hits ANY mob (no wand needed!),
		// all nearby Formicarium Combat Soldiers immediately rush to attack that mob!
		AttackEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
			if (!world.isClientSide && world instanceof ServerLevel serverLevel
					&& entity instanceof LivingEntity target
					&& !(target instanceof Player)) {
				if (target instanceof AntEntity targetAnt && player.getUUID().equals(targetAnt.getOwnerUuid())) {
					return InteractionResult.PASS;
				}
				List<AntEntity> combatSquad = serverLevel.getEntitiesOfClass(
						AntEntity.class,
						player.getBoundingBox().inflate(32.0),
						a -> a.isAlive()
								&& a.getLoyalty() == ColonyLoyalty.FORMICARIUM
								&& a.getSquadMode() == SquadMode.COMBAT
								&& player.getUUID().equals(a.getOwnerUuid())
				);
				for (AntEntity soldier : combatSquad) {
					soldier.setTarget(target);
				}
			}
			return InteractionResult.PASS;
		});

		// Commands:
		// 1) /antflight -> force-starts staggered nuptial flights at all nearby wild anthills (within 128 blocks)
		// 2) /anthill <harvester|pharaoh|leafcutter> <small|medium|large> -> spawns a wild anthill right next to you
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
			dispatcher.register(Commands.literal("antflight")
					.requires(src -> src.hasPermission(2))
					.executes(ctx -> {
						NuptialFlightManager.FlightResult res = NuptialFlightManager.startNuptialFlightForced(ctx.getSource().getLevel());
						if (res.coloniesTriggered() > 0) {
							ctx.getSource().sendSuccess(() -> Component.translatable(
									"message.insects.antflight_command_ok",
									res.totalScheduledAlates(), res.coloniesTriggered()), true);
						} else {
							ctx.getSource().sendFailure(Component.translatable("message.insects.antflight_no_colonies"));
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
										int surfaceY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ());
										BlockPos surfacePos = new BlockPos(pos.getX(), surfaceY, pos.getZ());
										boolean ok = AntHillStructureBuilder.buildAnthill(level, surfacePos, sp, ColonyLoyalty.WILD, null, sz, level.random);
										if (ok) {
											ctx.getSource().sendSuccess(() -> Component.translatable(
													"message.insects.anthill_spawned",
													Component.translatable(sp.translationKey()),
													Component.translatable(sz.translationKey()),
													surfacePos.getX(), surfacePos.getY(), surfacePos.getZ()), true);
										}
										return ok ? 1 : 0;
									}))));

			dispatcher.register(Commands.literal("antempress")
					.requires(src -> src.hasPermission(2))
					.then(Commands.argument("species", StringArgumentType.word())
							.executes(ctx -> {
								ServerLevel level = ctx.getSource().getLevel();
								AntSpecies sp = AntSpecies.byId(StringArgumentType.getString(ctx, "species"));
								var srcPos = ctx.getSource().getPosition();
								AntEmpressEntity empress = ModEntities.ANT_EMPRESS.create(level);
								if (empress != null) {
									empress.moveTo(srcPos.x + 3.0, srcPos.y, srcPos.z, 0.0f, 0.0f);
									empress.setSpecies(sp);
									level.addFreshEntity(empress);
									ctx.getSource().sendSuccess(() -> Component.translatable(
											"message.insects.empress_awakened",
											Component.translatable(sp.translationKey())), true);
									return 1;
								}
								return 0;
							})));

			dispatcher.register(Commands.literal("larvaboost")
					.requires(src -> src.hasPermission(2))
					.executes(ctx -> {
						ServerLevel level = ctx.getSource().getLevel();
						BlockPos origin = BlockPos.containing(ctx.getSource().getPosition());
						ImperialLarvaBlockEntity nearest = null;
						double bestDist = Double.MAX_VALUE;
						int minCx = (origin.getX() - 24) >> 4;
						int maxCx = (origin.getX() + 24) >> 4;
						int minCz = (origin.getZ() - 24) >> 4;
						int maxCz = (origin.getZ() + 24) >> 4;
						for (int cx = minCx; cx <= maxCx; cx++) {
							for (int cz = minCz; cz <= maxCz; cz++) {
								if (!level.hasChunk(cx, cz)) continue;
								for (var be : level.getChunk(cx, cz).getBlockEntities().values()) {
									if (be instanceof ImperialLarvaBlockEntity larva) {
										double d = larva.getBlockPos().distSqr(origin);
										if (d < bestDist && d <= 24.0 * 24.0) {
											bestDist = d;
											nearest = larva;
										}
									}
								}
							}
						}
						if (nearest != null) {
							nearest.boostToAlarmWindow(level);
							ctx.getSource().sendSuccess(() -> Component.translatable("message.insects.larva_boosted"), true);
							return 1;
						}
						ctx.getSource().sendFailure(Component.translatable("message.insects.larva_not_found"));
						return 0;
					}));
		});

		LOGGER.info("Insects mod initialized successfully!");
	}

	public static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
	}
}
