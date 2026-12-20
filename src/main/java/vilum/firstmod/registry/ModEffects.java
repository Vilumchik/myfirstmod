package vilum.firstmod.registry;

import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.effect.MobEffect;
import vilum.firstmod.Mymod;
import vilum.firstmod.effect.FormicAcidEffect;

public class ModEffects {
	public static final Holder<MobEffect> FORMIC_ACID = Registry.registerForHolder(
			BuiltInRegistries.MOB_EFFECT,
			Mymod.id("formic_acid"),
			new FormicAcidEffect()
	);

	public static void register() {
		// Triggers static class initialization
	}
}
