package vilum.firstmod.registry;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import vilum.firstmod.Mymod;
import vilum.firstmod.entity.AntEntity;

public class ModEntities {
	public static final EntityType<AntEntity> ANT = Registry.register(
			BuiltInRegistries.ENTITY_TYPE,
			Mymod.id("ant"),
			EntityType.Builder.<AntEntity>of(AntEntity::new, MobCategory.CREATURE)
					.sized(0.35f, 0.25f)
					.clientTrackingRange(8)
					.build()
	);

	public static void register() {
		FabricDefaultAttributeRegistry.register(ANT, AntEntity.createAttributes());
	}
}
