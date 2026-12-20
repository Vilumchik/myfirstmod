package vilum.firstmod.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import vilum.firstmod.Mymod;
import vilum.firstmod.colony.ColonyLoyalty;
import vilum.firstmod.entity.AntEntity;
import vilum.firstmod.registry.ModArmorMaterials;
import vilum.firstmod.registry.ModItems;
import vilum.firstmod.registry.ModParticles;

import java.util.List;

/**
 * Crown of the Ant Empress (Корона Імператриці):
 * Drops with an EMPTY central gem socket (because the Royal Jelly gem drops separately!).
 * - Diamond-tier helmet protection (3 armor, 2 toughness, 385 durability)
 * - Wild ants recognize royal authority and become completely peaceful toward the wearer
 * - Passively empowers the wearer's own Formicarium ant squads within 24 blocks via clean attribute modifiers
 *   (no ugly vanilla potion swirls!).
 */
public class EmpressCrownItem extends ArmorItem {
	public static final ResourceLocation CROWN_SPEED_MOD_ID = Mymod.id("empress_crown_speed");
	public static final ResourceLocation CROWN_DAMAGE_MOD_ID = Mymod.id("empress_crown_damage");

	public EmpressCrownItem(Properties properties) {
		super(ModArmorMaterials.EMPRESS_CROWN, Type.HELMET,
				properties.durability(385).rarity(Rarity.EPIC));
	}

	public static boolean isWearingEmpressCrown(LivingEntity entity) {
		return entity != null && entity.getItemBySlot(EquipmentSlot.HEAD).is(ModItems.EMPRESS_CROWN);
	}

	public static void applyCrownAuraToAnt(AntEntity ant, boolean active) {
		AttributeInstance speed = ant.getAttribute(Attributes.MOVEMENT_SPEED);
		if (speed != null) {
			if (active && !speed.hasModifier(CROWN_SPEED_MOD_ID)) {
				speed.addTransientModifier(new AttributeModifier(
						CROWN_SPEED_MOD_ID, 0.25, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
			} else if (!active && speed.hasModifier(CROWN_SPEED_MOD_ID)) {
				speed.removeModifier(CROWN_SPEED_MOD_ID);
			}
		}
		AttributeInstance dmg = ant.getAttribute(Attributes.ATTACK_DAMAGE);
		if (dmg != null) {
			if (active && !dmg.hasModifier(CROWN_DAMAGE_MOD_ID)) {
				dmg.addTransientModifier(new AttributeModifier(
						CROWN_DAMAGE_MOD_ID, 1.0, AttributeModifier.Operation.ADD_VALUE));
			} else if (!active && dmg.hasModifier(CROWN_DAMAGE_MOD_ID)) {
				dmg.removeModifier(CROWN_DAMAGE_MOD_ID);
			}
		}
	}

	@Override
	public void inventoryTick(ItemStack stack, Level level, Entity entity, int slotId, boolean isSelected) {
		if (level.isClientSide || !(entity instanceof Player player) || !(level instanceof ServerLevel serverLevel)) {
			return;
		}
		if (player.getItemBySlot(EquipmentSlot.HEAD) != stack) {
			return;
		}
		if (player.tickCount % 30 != 0) {
			return;
		}

		List<AntEntity> myAnts = serverLevel.getEntitiesOfClass(
				AntEntity.class,
				player.getBoundingBox().inflate(24.0),
				ant -> ant.isAlive()
						&& ant.getLoyalty() == ColonyLoyalty.FORMICARIUM
						&& player.getUUID().equals(ant.getOwnerUuid())
		);
		for (AntEntity ant : myAnts) {
			applyCrownAuraToAnt(ant, true);
			if (serverLevel.random.nextFloat() < 0.25f) {
				serverLevel.sendParticles(ModParticles.ROYAL_SPORE,
						ant.getX(), ant.getY() + 0.32, ant.getZ(),
						1, 0.08, 0.05, 0.08, 0.01);
			}
		}
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
		tooltip.add(Component.translatable("tooltip.insects.empress_crown_empty_socket")
				.withStyle(ChatFormatting.GOLD));
		TooltipHelper.addShiftDescription(tooltip, "tooltip.insects.empress_crown");
	}
}
