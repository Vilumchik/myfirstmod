package vilum.firstmod.registry;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import vilum.firstmod.Mymod;
import vilum.firstmod.block.entity.AntMoundBlockEntity;
import vilum.firstmod.block.entity.FormicariumBlockEntity;
import vilum.firstmod.block.entity.ImperialLarvaBlockEntity;

public class ModBlockEntities {
	public static final BlockEntityType<AntMoundBlockEntity> ANT_MOUND = Registry.register(
			BuiltInRegistries.BLOCK_ENTITY_TYPE,
			Mymod.id("ant_mound"),
			BlockEntityType.Builder.of(
					AntMoundBlockEntity::new,
					ModBlocks.HARVESTER_MOUND,
					ModBlocks.PHARAOH_MOUND,
					ModBlocks.LEAFCUTTER_MOUND
			).build(null)
	);

	public static final BlockEntityType<FormicariumBlockEntity> FORMICARIUM = Registry.register(
			BuiltInRegistries.BLOCK_ENTITY_TYPE,
			Mymod.id("formicarium"),
			BlockEntityType.Builder.of(FormicariumBlockEntity::new, ModBlocks.FORMICARIUM).build(null)
	);

	public static final BlockEntityType<ImperialLarvaBlockEntity> IMPERIAL_LARVA = Registry.register(
			BuiltInRegistries.BLOCK_ENTITY_TYPE,
			Mymod.id("imperial_larva"),
			BlockEntityType.Builder.of(ImperialLarvaBlockEntity::new, ModBlocks.IMPERIAL_LARVA).build(null)
	);

	public static void register() {
		// Triggers static class initialization
	}
}
