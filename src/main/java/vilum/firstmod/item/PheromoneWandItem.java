package vilum.firstmod.item;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.level.Level;
import vilum.firstmod.block.entity.FormicariumBlockEntity;
import vilum.firstmod.colony.ColonyLoyalty;
import vilum.firstmod.colony.SquadMode;
import vilum.firstmod.entity.AntEntity;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Pheromone Wand (Феромонна паличка):
 * - Right-click a mob to command your Formicarium Combat Squad to attack it!
 * - Shift + Right-click to recall your deployed Formicarium squads back home!
 */
public class PheromoneWandItem extends Item {

	public PheromoneWandItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
		if (target instanceof Player) {
			return InteractionResult.PASS;
		}
		if (!player.level().isClientSide && player.level() instanceof ServerLevel serverLevel) {
			List<AntEntity> myAnts = serverLevel.getEntitiesOfClass(AntEntity.class, player.getBoundingBox().inflate(24.0),
					a -> a.isAlive() && a.getLoyalty() == ColonyLoyalty.FORMICARIUM
							&& player.getUUID().equals(a.getOwnerUuid())
							&& a.getSquadMode() == SquadMode.COMBAT);
			for (AntEntity ant : myAnts) {
				ant.setTarget(target);
			}
			if (!myAnts.isEmpty()) {
				serverLevel.playSound(null, player.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.6f, 1.6f);
				player.displayClientMessage(Component.translatable("message.mymod.squad_target_set", myAnts.size()), true);
				return InteractionResult.SUCCESS;
			}
		}
		return InteractionResult.PASS;
	}

	@Override
	public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (player.isShiftKeyDown() && !level.isClientSide && level instanceof ServerLevel serverLevel) {
			List<AntEntity> myAnts = serverLevel.getEntitiesOfClass(AntEntity.class, player.getBoundingBox().inflate(40.0),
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
		tooltip.add(Component.translatable("tooltip.mymod.pheromone_wand").withStyle(ChatFormatting.GRAY));
	}
}
