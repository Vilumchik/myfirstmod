package vilum.firstmod.item;

import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import vilum.firstmod.colony.ColonyLoyalty;
import vilum.firstmod.entity.AntEntity;
import vilum.firstmod.registry.ModArmorMaterials;
import vilum.firstmod.registry.ModItems;

import java.util.List;

/**
 * Crown of the Ant Empress (Корона Імператриці):
 * Drops with an EMPTY central gem socket (because the Royal Jelly gem drops separately!).
 * - Diamond-tier helmet protection (3 armor, 2 toughness, 385 durability)
 * - Wild ants recognize royal authority and become completely peaceful toward the wearer
 * - Passively empowers the wearer's own Formicarium ant squads within 24 blocks (Speed + Strength)
 */
public class EmpressCrownItem extends ArmorItem {

	public EmpressCrownItem(Properties properties) {
		super(ModArmorMaterials.EMPRESS_CROWN, Type.HELMET,
				properties.durability(385).rarity(Rarity.EPIC));
	}

	public static boolean isWearingEmpressCrown(LivingEntity entity) {
		return entity != null && entity.getItemBySlot(EquipmentSlot.HEAD).is(ModItems.EMPRESS_CROWN);
	}

	@Override
	public void inventoryTick(ItemStack stack, Level level, Entity entity, int slotId, boolean isSelected) {
		if (level.isClientSide || !(entity instanceof Player player) || !(level instanceof ServerLevel serverLevel)) {
			return;
		}
		if (player.getItemBySlot(EquipmentSlot.HEAD) != stack) {
			return;
		}
		if (player.tickCount % 40 != 0) {
			return;
		}

		// Passive Royal Aura: strengthen player's own deployed Formicarium ants within 24 blocks!
		List<AntEntity> myAnts = serverLevel.getEntitiesOfClass(
				AntEntity.class,
				player.getBoundingBox().inflate(24.0),
				ant -> ant.isAlive()
						&& ant.getLoyalty() == ColonyLoyalty.FORMICARIUM
						&& player.getUUID().equals(ant.getOwnerUuid())
		);
		for (AntEntity ant : myAnts) {
			ant.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 60, 0, true, false));
			ant.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 60, 0, true, false));
			if (serverLevel.random.nextFloat() < 0.35f) {
				serverLevel.sendParticles(ParticleTypes.WAX_ON,
						ant.getX(), ant.getY() + 0.35, ant.getZ(),
						1, 0.1, 0.08, 0.1, 0.01);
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
