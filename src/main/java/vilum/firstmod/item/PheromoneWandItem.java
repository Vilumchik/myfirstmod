package vilum.firstmod.item;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import vilum.firstmod.block.entity.FormicariumBlockEntity;
import vilum.firstmod.colony.ColonyLoyalty;
import vilum.firstmod.colony.SquadMode;
import vilum.firstmod.entity.AntEntity;
import vilum.firstmod.registry.ModDataComponents;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Pheromone Wand (Феромонна паличка):
 * 1. Right-click a Formicarium -> bind wand to that Formicarium.
 * 2. Right-click 2 blocks on the ground -> set the rectangular Work Zone for Gather Workers!
 * 3. Right-click a mob -> direct Combat Soldiers onto that mob (bonus; they also auto-attack whatever you hit!).
 * 4. Shift + Right-click in air -> recall your deployed Formicarium squads back home.
 */
public class PheromoneWandItem extends Item {

	public PheromoneWandItem(Properties properties) {
		super(properties);
	}

	public static void bindToFormicarium(ItemStack stack, BlockPos pos) {
		stack.set(ModDataComponents.BOUND_FORMICARIUM, pos);
		stack.remove(ModDataComponents.ZONE_CORNER_1);
	}

	@Override
	public boolean isFoil(ItemStack stack) {
		return stack.has(ModDataComponents.BOUND_FORMICARIUM);
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		Level level = context.getLevel();
		Player player = context.getPlayer();
		ItemStack stack = context.getItemInHand();
		BlockPos clickedPos = context.getClickedPos();
		if (player == null) {
			return InteractionResult.PASS;
		}

		// Binding to Formicarium is handled in FormicariumBlock.useItemOn so GUI doesn't open
		if (level.getBlockEntity(clickedPos) instanceof FormicariumBlockEntity) {
			return InteractionResult.PASS;
		}

		BlockPos boundPos = stack.get(ModDataComponents.BOUND_FORMICARIUM);
		if (boundPos == null) {
			if (!level.isClientSide) {
				player.displayClientMessage(Component.translatable("message.insects.wand_not_bound"), true);
			}
			return InteractionResult.sidedSuccess(level.isClientSide);
		}

		if (!level.isClientSide && level instanceof ServerLevel serverLevel) {
			if (!(serverLevel.getBlockEntity(boundPos) instanceof FormicariumBlockEntity formicarium)) {
				stack.remove(ModDataComponents.BOUND_FORMICARIUM);
				stack.remove(ModDataComponents.ZONE_CORNER_1);
				player.displayClientMessage(Component.translatable("message.insects.wand_formicarium_missing"), true);
				return InteractionResult.FAIL;
			}
			if (!formicarium.hasColony()) {
				player.displayClientMessage(Component.translatable("message.insects.formicarium_empty"), true);
				return InteractionResult.FAIL;
			}

			// Clicking a chest/barrel/container binds it as the Formicarium's drop-off storage chest (max 16 blocks)!
			if (FormicariumBlockEntity.resolveExternalContainer(serverLevel, clickedPos) != null) {
				if (formicarium.setStorageChest(serverLevel, clickedPos, player)) {
					serverLevel.playSound(null, clickedPos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.8f, 1.6f);
				} else {
					serverLevel.playSound(null, clickedPos, SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 0.7f, 1.0f);
				}
				return InteractionResult.SUCCESS;
			}

			BlockPos corner1 = stack.get(ModDataComponents.ZONE_CORNER_1);
			if (corner1 == null) {
				stack.set(ModDataComponents.ZONE_CORNER_1, clickedPos);
				serverLevel.sendParticles(ParticleTypes.HAPPY_VILLAGER,
						clickedPos.getX() + 0.5, clickedPos.getY() + 1.2, clickedPos.getZ() + 0.5,
						10, 0.25, 0.4, 0.25, 0.02);
				serverLevel.playSound(null, clickedPos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.8f, 1.2f);
				player.displayClientMessage(Component.translatable("message.insects.zone_corner1_set",
						clickedPos.getX(), clickedPos.getY(), clickedPos.getZ()), true);
			} else {
				formicarium.setWorkZone(serverLevel, corner1, clickedPos, player);
				stack.remove(ModDataComponents.ZONE_CORNER_1);
				serverLevel.playSound(null, clickedPos, SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6f, 1.5f);
			}
		}
		return InteractionResult.sidedSuccess(level.isClientSide);
	}

	@Override
	public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
		if (target instanceof Player) {
			return InteractionResult.PASS;
		}
		if (!player.level().isClientSide && player.level() instanceof ServerLevel serverLevel) {
			List<AntEntity> myAnts = serverLevel.getEntitiesOfClass(AntEntity.class, player.getBoundingBox().inflate(32.0),
					a -> a.isAlive() && a.getLoyalty() == ColonyLoyalty.FORMICARIUM
							&& player.getUUID().equals(a.getOwnerUuid())
							&& a.getSquadMode() == SquadMode.COMBAT);
			for (AntEntity ant : myAnts) {
				ant.setTarget(target);
			}
			if (!myAnts.isEmpty()) {
				serverLevel.playSound(null, player.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.6f, 1.6f);
				player.displayClientMessage(Component.translatable("message.insects.squad_target_set", myAnts.size()), true);
				return InteractionResult.SUCCESS;
			}
		}
		return InteractionResult.PASS;
	}

	@Override
	public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (player.isShiftKeyDown() && !level.isClientSide && level instanceof ServerLevel serverLevel) {
			List<AntEntity> myAnts = serverLevel.getEntitiesOfClass(AntEntity.class, player.getBoundingBox().inflate(48.0),
					a -> a.isAlive() && a.getLoyalty() == ColonyLoyalty.FORMICARIUM
							&& player.getUUID().equals(a.getOwnerUuid()));
			Set<BlockPos> homes = new HashSet<>();
			for (AntEntity ant : myAnts) {
				if (ant.getHomePos() != null) {
					homes.add(ant.getHomePos());
				}
			}
			int recalledFormicariums = 0;
			for (BlockPos home : homes) {
				if (serverLevel.getBlockEntity(home) instanceof FormicariumBlockEntity formicarium) {
					formicarium.recallSquad(serverLevel, player);
					recalledFormicariums++;
				}
			}
			if (recalledFormicariums > 0) {
				serverLevel.playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.PLAYERS, 0.7f, 1.4f);
				return InteractionResultHolder.success(stack);
			}
		}
		return InteractionResultHolder.pass(stack);
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
		BlockPos bound = stack.get(ModDataComponents.BOUND_FORMICARIUM);
		if (bound != null) {
			tooltip.add(Component.translatable("tooltip.insects.wand_bound", bound.getX(), bound.getY(), bound.getZ())
					.withStyle(ChatFormatting.GREEN));
			BlockPos c1 = stack.get(ModDataComponents.ZONE_CORNER_1);
			if (c1 != null) {
				tooltip.add(Component.translatable("tooltip.insects.wand_corner1", c1.getX(), c1.getY(), c1.getZ())
						.withStyle(ChatFormatting.YELLOW));
			}
		}
		tooltip.add(Component.translatable("tooltip.insects.pheromone_wand").withStyle(ChatFormatting.GRAY));
	}
}
