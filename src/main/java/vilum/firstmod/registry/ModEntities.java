package vilum.firstmod.registry;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import vilum.firstmod.Mymod;
import vilum.firstmod.entity.AntEmpressEntity;
import vilum.firstmod.entity.AntEntity;
import vilum.firstmod.entity.EmpressVfxEntity;
import vilum.firstmod.entity.FormicAcidPoolEntity;
import vilum.firstmod.entity.FormicAcidProjectile;

public class ModEntities {
	public static final EntityType<AntEntity> ANT = Registry.register(
			BuiltInRegistries.ENTITY_TYPE,
			Mymod.id("ant"),
			EntityType.Builder.<AntEntity>of(AntEntity::new, MobCategory.CREATURE)
					.sized(0.35f, 0.25f)
					.clientTrackingRange(8)
					.build()
	);

	public static final EntityType<AntEmpressEntity> ANT_EMPRESS = Registry.register(
			BuiltInRegistries.ENTITY_TYPE,
			Mymod.id("ant_empress"),
			EntityType.Builder.<AntEmpressEntity>of(AntEmpressEntity::new, MobCategory.MONSTER)
					.sized(1.45f, 1.0f)
					.clientTrackingRange(10)
					.build()
	);

	public static final EntityType<FormicAcidProjectile> FORMIC_ACID_PROJECTILE = Registry.register(
			BuiltInRegistries.ENTITY_TYPE,
			Mymod.id("formic_acid_projectile"),
			EntityType.Builder.<FormicAcidProjectile>of(FormicAcidProjectile::new, MobCategory.MISC)
					.sized(0.45f, 0.45f)
					.clientTrackingRange(6)
					.updateInterval(10)
					.build()
	);

	public static final EntityType<FormicAcidPoolEntity> FORMIC_ACID_POOL = Registry.register(
			BuiltInRegistries.ENTITY_TYPE,
			Mymod.id("formic_acid_pool"),
			EntityType.Builder.<FormicAcidPoolEntity>of(FormicAcidPoolEntity::new, MobCategory.MISC)
					.sized(2.4f, 0.25f)
					.clientTrackingRange(8)
					.updateInterval(10)
					.build()
	);

	public static final EntityType<EmpressVfxEntity> EMPRESS_VFX = Registry.register(
			BuiltInRegistries.ENTITY_TYPE,
			Mymod.id("empress_vfx"),
			EntityType.Builder.<EmpressVfxEntity>of(EmpressVfxEntity::new, MobCategory.MISC)
					.sized(1.0f, 0.25f)
					.clientTrackingRange(10)
					.updateInterval(10)
					.build()
	);

	public static void register() {
		FabricDefaultAttributeRegistry.register(ANT, AntEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(ANT_EMPRESS, AntEmpressEntity.createAttributes());
	}
}
