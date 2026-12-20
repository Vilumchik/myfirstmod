package vilum.firstmod.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import vilum.firstmod.Mymod;

/**
 * Custom Formic Acid Burn status effect (Опік мурашиною кислотою):
 * Replaces vanilla Poison + Slowness on the Ant Empress's acid attacks!
 * - Category HARMFUL so AntAntibioticBottleItem automatically cures it.
 * - Deals light non-lethal corrosive sting damage every 25 ticks (stops at 1 HP) + slows movement by 15%.
 */
public class FormicAcidEffect extends MobEffect {
	public FormicAcidEffect() {
		super(MobEffectCategory.HARMFUL, 0x6EC42D);
		this.addAttributeModifier(
				Attributes.MOVEMENT_SPEED,
				Mymod.id("effect.formic_acid_slow"),
				-0.15,
				AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL
		);
	}

	@Override
	public boolean applyEffectTick(LivingEntity entity, int amplifier) {
		if (entity.getHealth() > 1.0f) {
			entity.hurt(entity.damageSources().magic(), 1.0f);
		}
		return true;
	}

	@Override
	public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
		int interval = Math.max(12, 25 >> amplifier);
		return duration % interval == 0;
	}
}
