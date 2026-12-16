package vilum.firstmod.item;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import vilum.firstmod.colony.AntCaste;
import vilum.firstmod.colony.AntSpecies;
import vilum.firstmod.colony.ColonyLoyalty;
import vilum.firstmod.entity.AntEntity;
import vilum.firstmod.registry.ModDataComponents;
import vilum.firstmod.registry.ModItems;
import vilum.firstmod.worldgen.AntHillStructureBuilder;

import java.util.List;

/**
 * Myrmecology Test Tube Incubator (Пробірка-інкубатор):
 * 1. Right-click a wild wingless fertilized Queen after nuptial flight to catch her (works in BOTH Survival & Creative!).
 * 2. Right-click an empty Formicarium to settle her with maximum (FORMICARIUM) loyalty.
 * 3. Shift + Right-click on soil/sand outdoors to found a player-created anthill (PLAYER_ANTHILL loyalty).
 */
public class TestTubeItem extends Item {

	public TestTubeItem(Properties properties) {
		super(properties);
	}

	public static boolean hasQueen(ItemStack stack) {
		return stack.has(ModDataComponents.QUEEN_SPECIES);
	}

	@Nullable
	public static AntSpecies getQueenSpecies(ItemStack stack) {
		String id = stack.get(ModDataComponents.QUEEN_SPECIES);
		return id == null ? null : AntSpecies.byId(id);
	}

	public static void setQueen(ItemStack stack, AntSpecies species) {
		stack.set(ModDataComponents.QUEEN_SPECIES, species.id());
	}

	public static void clearQueen(ItemStack stack) {
		stack.remove(ModDataComponents.QUEEN_SPECIES);
	}

	public static ItemStack createFilled(AntSpecies species) {
		ItemStack stack = new ItemStack(ModItems.TEST_TUBE);
		setQueen(stack, species);
		return stack;
	}

	@Override
	public boolean isFoil(ItemStack stack) {
		return false; // Dedicated vanilla pixel-art filled texture clearly shows the queen inside!
	}

	@Override
	public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
		if (!(target instanceof AntEntity ant)) {
			return InteractionResult.PASS;
		}
		ItemStack realStack = player.getItemInHand(hand);
		if (hasQueen(realStack)) {
			if (!player.level().isClientSide) {
				player.displayClientMessage(Component.translatable("message.insects.tube_already_full"), true);
			}
			return InteractionResult.FAIL;
		}
		if (ant.canBeCaughtInTestTube()) {
			if (!player.level().isClientSide) {
				ItemStack filled = createFilled(ant.getSpecies());
				if (realStack.getCount() == 1) {
					// Directly replace the real hand stack so it works in BOTH Creative and Survival!
					player.setItemInHand(hand, filled);
				} else {
					if (!player.isCreative()) {
						realStack.shrink(1);
					}
					if (!player.getInventory().add(filled)) {
						player.drop(filled, false);
					}
				}
				player.inventoryMenu.broadcastChanges();
				ant.discard();
				player.level().playSound(null, player.blockPosition(), SoundEvents.BOTTLE_FILL_DRAGONBREATH, SoundSource.PLAYERS, 0.7f, 1.4f);
				player.displayClientMessage(Component.translatable("message.insects.queen_caught",
						Component.translatable(ant.getSpecies().translationKey())), true);
			}
			return InteractionResult.sidedSuccess(player.level().isClientSide);
		}
		if (!player.level().isClientSide) {
			if (ant.getCaste() == AntCaste.ALATE_PRINCESS && ant.hasWings()) {
				player.displayClientMessage(Component.translatable("message.insects.wait_for_wing_shed"), true);
			} else {
				player.displayClientMessage(Component.translatable("message.insects.only_fertilized_queen"), true);
			}
		}
		return InteractionResult.FAIL;
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		ItemStack stack = context.getItemInHand();
		Player player = context.getPlayer();
		Level level = context.getLevel();
		if (player == null || !hasQueen(stack) || !player.isShiftKeyDown()) {
			return InteractionResult.PASS;
		}

		BlockPos clickedPos = context.getClickedPos();
		BlockState ground = level.getBlockState(clickedPos);
		BlockPos moundPos = clickedPos.above();

		if (!(ground.is(BlockTags.DIRT) || ground.is(BlockTags.SAND) || ground.is(BlockTags.TERRACOTTA))) {
			return InteractionResult.PASS;
		}
		if (!level.getBlockState(moundPos).canBeReplaced()) {
			return InteractionResult.PASS;
		}

		AntSpecies species = getQueenSpecies(stack);
		if (species == null) {
			return InteractionResult.PASS;
		}

		if (!level.isClientSide && level instanceof ServerLevel serverLevel) {
			AntHillStructureBuilder.buildAnthill(serverLevel, moundPos, species, ColonyLoyalty.PLAYER_ANTHILL, player.getUUID(), serverLevel.random);
			if (!player.isCreative()) {
				clearQueen(stack);
			}
			serverLevel.playSound(null, moundPos, SoundEvents.GRAVEL_PLACE, SoundSource.BLOCKS, 1.0f, 1.0f);
			player.displayClientMessage(Component.translatable("message.insects.player_anthill_founded",
					Component.translatable(species.translationKey())), true);
		}
		return InteractionResult.sidedSuccess(level.isClientSide);
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
		AntSpecies species = getQueenSpecies(stack);
		if (species != null) {
			tooltip.add(Component.translatable("tooltip.insects.test_tube_filled",
					Component.translatable(species.translationKey())).withStyle(ChatFormatting.GOLD));
			tooltip.add(Component.translatable("tooltip.insects.test_tube_use").withStyle(ChatFormatting.GRAY));
		} else {
			tooltip.add(Component.translatable("tooltip.insects.test_tube_empty").withStyle(ChatFormatting.GRAY));
		}
	}
}
