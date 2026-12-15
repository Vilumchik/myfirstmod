package vilum.firstmod.registry;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import vilum.firstmod.Mymod;

public class ModSounds {
	public static final SoundEvent ANT_HURT = register("entity.ant.hurt");
	public static final SoundEvent ANT_DEATH = register("entity.ant.death");

	private static SoundEvent register(String path) {
		ResourceLocation id = Mymod.id(path);
		return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
	}

	public static void register() {
		// Triggers static registration of all SoundEvents
	}
}
