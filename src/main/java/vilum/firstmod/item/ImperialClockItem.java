package vilum.firstmod.item;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import vilum.firstmod.block.ImperialLarvaBlock;
import vilum.firstmod.block.entity.ImperialLarvaBlockEntity;
import vilum.firstmod.entity.AntEmpressEntity;
import vilum.firstmod.registry.ModDataComponents;
import vilum.firstmod.registry.ModItems;
import vilum.firstmod.registry.ModSounds;

import java.util.List;

/**
 * Ant-styled Alarm Clock (Мурашиний годинник-таймер):
 * Created by right-clicking an Imperial Larva block with a vanilla Clock.
 * Switches its texture to an urgent ant-alarm face and notifies the player with sound & message
 * exactly 1 minute (1200 ticks) before the Ant Empress awakens!
 * Converts cleanly back into a vanilla Clock once the Empress hatches or the larva is removed.
 */
public class ImperialClockItem extends Item {

	public ImperialClockItem(Properties properties) {
		super(properties.stacksTo(1).rarity(Rarity.UNCOMMON));
	}

	public static ItemStack createLinked(BlockPos larvaPos, ResourceLocation dimId, boolean alarmActive) {
		ItemStack stack = new ItemStack(ModItems.IMPERIAL_CLOCK);
		stack.set(ModDataComponents.LINKED_LARVA_POS, larvaPos);
		stack.set(ModDataComponents.LINKED_LARVA_DIM, dimId);
		stack.set(ModDataComponents.ALARM_ACTIVE, alarmActive);
		return stack;
	}

	public static boolean isAlarmActive(ItemStack stack) {
		Boolean active = stack.get(ModDataComponents.ALARM_ACTIVE);
		return Boolean.TRUE.equals(active);
	}

	@Override
	public boolean isFoil(ItemStack stack) {
		return isAlarmActive(stack);
	}

	@Override
	public void inventoryTick(ItemStack stack, Level level, Entity entity, int slotId, boolean isSelected) {
		if (level.isClientSide || !(entity instanceof Player player) || !(level instanceof ServerLevel currentLevel)) {
			return;
		}
		if (entity.tickCount % 20 != 0) {
			return;
		}

		BlockPos targetPos = stack.get(ModDataComponents.LINKED_LARVA_POS);
		ResourceLocation dimId = stack.get(ModDataComponents.LINKED_LARVA_DIM);
		if (targetPos == null || dimId == null) {
			return;
		}

		MinecraftServer server = currentLevel.getServer();
		ServerLevel targetLevel = server.getLevel(ResourceKey.create(Registries.DIMENSION, dimId));
		if (targetLevel == null || !targetLevel.isLoaded(targetPos)) {
			return;
		}

		if (targetLevel.getBlockEntity(targetPos) instanceof ImperialLarvaBlockEntity larvaBe) {
			boolean nowAlarm = larvaBe.isAlarmWindow();
			boolean wasAlarm = isAlarmActive(stack);
			if (nowAlarm && !wasAlarm) {
				stack.set(ModDataComponents.ALARM_ACTIVE, true);
				currentLevel.playSound(null, player.blockPosition(), SoundEvents.BELL_BLOCK, SoundSource.PLAYERS, 1.0f, 1.25f);
				currentLevel.playSound(null, player.blockPosition(), ModSounds.ANT_HURT, SoundSource.PLAYERS, 0.7f, 0.62f);
				Component alert = Component.translatable("message.insects.clock_alarm_one_minute")
						.withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
				player.displayClientMessage(alert, false);
				player.displayClientMessage(alert, true);
			} else if (!nowAlarm && wasAlarm) {
				stack.set(ModDataComponents.ALARM_ACTIVE, false);
			}
			return;
		}

		// Larva block is gone (either hatched or broken): revert cleanly back to a vanilla Clock!
		boolean empressNearby = !targetLevel.getEntitiesOfClass(
				AntEmpressEntity.class, new AABB(targetPos).inflate(24.0)).isEmpty();
		if (empressNearby) {
			player.displayClientMessage(Component.translatable("message.insects.clock_empress_hatched")
					.withStyle(ChatFormatting.RED, ChatFormatting.BOLD), true);
		}
		ItemStack vanillaClock = new ItemStack(Items.CLOCK);
		if (slotId >= 0 && slotId < player.getInventory().getContainerSize()
				&& player.getInventory().getItem(slotId) == stack) {
			player.getInventory().setItem(slotId, vanillaClock);
		} else if (player.getOffhandItem() == stack) {
			player.setItemInHand(InteractionHand.OFF_HAND, vanillaClock);
		}
	}

	@Override
	public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (!level.isClientSide && level instanceof ServerLevel currentLevel) {
			BlockPos targetPos = stack.get(ModDataComponents.LINKED_LARVA_POS);
			ResourceLocation dimId = stack.get(ModDataComponents.LINKED_LARVA_DIM);
			if (targetPos == null || dimId == null) {
				player.displayClientMessage(Component.translatable("message.insects.clock_unlinked"), true);
				return InteractionResultHolder.sidedSuccess(stack, false);
			}
			ServerLevel targetLevel = currentLevel.getServer().getLevel(ResourceKey.create(Registries.DIMENSION, dimId));
			if (targetLevel == null || !targetLevel.isLoaded(targetPos)) {
				player.displayClientMessage(Component.translatable("message.insects.clock_chunk_unloaded",
						targetPos.getX(), targetPos.getY(), targetPos.getZ()).withStyle(ChatFormatting.GRAY), true);
				return InteractionResultHolder.sidedSuccess(stack, false);
			}
			if (targetLevel.getBlockEntity(targetPos) instanceof ImperialLarvaBlockEntity larvaBe) {
				larvaBe.sendStatusToPlayer(player);
			} else if (!(targetLevel.getBlockState(targetPos).getBlock() instanceof ImperialLarvaBlock)) {
				player.displayClientMessage(Component.translatable("message.insects.clock_larva_missing"), true);
			}
		}
		return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
		BlockPos targetPos = stack.get(ModDataComponents.LINKED_LARVA_POS);
		if (isAlarmActive(stack)) {
			tooltip.add(Component.translatable("tooltip.insects.imperial_clock_alarm")
					.withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
		} else if (targetPos != null) {
			tooltip.add(Component.translatable("tooltip.insects.imperial_clock_linked",
					targetPos.getX(), targetPos.getY(), targetPos.getZ()).withStyle(ChatFormatting.GOLD));
		}
		TooltipHelper.addShiftDescription(tooltip, "tooltip.insects.imperial_clock");
	}
}
