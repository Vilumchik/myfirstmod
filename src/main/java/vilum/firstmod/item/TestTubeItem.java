package vilum.firstmod.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import org.jetbrains.annotations.Nullable;
import vilum.firstmod.colony.AntCaste;
import vilum.firstmod.colony.AntSpecies;
import vilum.firstmod.entity.AntEntity;
import vilum.firstmod.registry.ModDataComponents;
import vilum.firstmod.registry.ModItems;

import java.util.List;

/**
 * Myrmecology Test Tube Incubator (Пробірка-інкубатор):
 * 1. Right-click a wild wingless fertilized Queen after nuptial flight to catch her (works in BOTH Survival & Creative!).
 * 2. Right-click an empty Formicarium to settle her with maximum (FORMICARIUM) loyalty.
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
