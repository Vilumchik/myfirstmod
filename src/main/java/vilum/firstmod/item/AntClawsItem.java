package vilum.firstmod.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import vilum.firstmod.registry.ModItems;

import java.util.List;

/**
 * Ant Claws (Мурашині лапки): crafted from Chitin.
 * When held in either Mainhand or Offhand, allows the player to climb vertical walls!
 */
public class AntClawsItem extends Item {

	public AntClawsItem(Properties properties) {
		super(properties);
	}

	public static boolean isHoldingAntClaws(LivingEntity entity) {
		return entity.getMainHandItem().is(ModItems.ANT_CLAWS)
				|| entity.getOffhandItem().is(ModItems.ANT_CLAWS);
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
		tooltip.add(Component.translatable("tooltip.insects.ant_claws").withStyle(ChatFormatting.GRAY));
	}
}
