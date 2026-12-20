package vilum.firstmod.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;
import vilum.firstmod.block.entity.ImperialLarvaBlockEntity;
import vilum.firstmod.colony.AntSpecies;
import vilum.firstmod.registry.ModBlocks;
import vilum.firstmod.registry.ModDataComponents;

import java.util.List;

/**
 * BlockItem for the Imperial Larva (Імператорська личинка).
 * Stores its AntSpecies (derived from the 3 identical Queens used to craft it) and optional saved growth progress.
 */
public class ImperialLarvaBlockItem extends BlockItem {

	public ImperialLarvaBlockItem(Block block, Properties properties) {
		super(block, properties.stacksTo(1).rarity(Rarity.RARE));
	}

	public static ItemStack createForSpecies(AntSpecies species) {
		return createForSpecies(species, 0);
	}

	public static ItemStack createForSpecies(AntSpecies species, int growthTicks) {
		ItemStack stack = new ItemStack(ModBlocks.IMPERIAL_LARVA);
		stack.set(ModDataComponents.QUEEN_SPECIES, species.id());
		if (growthTicks > 0) {
			stack.set(ModDataComponents.LARVA_GROWTH, growthTicks);
		}
		return stack;
	}

	public static AntSpecies getSpecies(ItemStack stack) {
		String id = stack.get(ModDataComponents.QUEEN_SPECIES);
		return id == null ? AntSpecies.HARVESTER : AntSpecies.byId(id);
	}

	public static int getSavedGrowth(ItemStack stack) {
		Integer val = stack.get(ModDataComponents.LARVA_GROWTH);
		return val == null ? 0 : Math.max(0, Math.min(ImperialLarvaBlockEntity.TOTAL_GROWTH_TICKS - 20, val));
	}

	@Override
	public Component getName(ItemStack stack) {
		AntSpecies species = getSpecies(stack);
		return Component.translatable("block.insects.imperial_larva.named",
				Component.translatable(species.translationKey()));
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
		AntSpecies species = getSpecies(stack);
		tooltip.add(Component.translatable("tooltip.insects.imperial_larva_species",
				Component.translatable(species.translationKey())).withStyle(ChatFormatting.GOLD));
		int growth = getSavedGrowth(stack);
		if (growth > 0) {
			int pct = Math.min(99, (int) Math.round((growth * 100.0) / ImperialLarvaBlockEntity.TOTAL_GROWTH_TICKS));
			tooltip.add(Component.translatable("tooltip.insects.imperial_larva_progress", pct)
					.withStyle(ChatFormatting.AQUA));
		}
		TooltipHelper.addShiftDescription(tooltip, "tooltip.insects.imperial_larva");
	}
}
