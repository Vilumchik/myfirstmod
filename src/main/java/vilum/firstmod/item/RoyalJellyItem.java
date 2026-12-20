package vilum.firstmod.item;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/**
 * Royal Jelly (Маточне молочко):
 * Precious gem-like drop from the Ant Empress's crown. Currently a treasured crafting/progression item for future updates.
 */
public class RoyalJellyItem extends Item {

	public RoyalJellyItem(Properties properties) {
		super(properties.stacksTo(16).rarity(Rarity.RARE));
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
		TooltipHelper.addShiftDescription(tooltip, "tooltip.insects.royal_jelly");
	}
}
