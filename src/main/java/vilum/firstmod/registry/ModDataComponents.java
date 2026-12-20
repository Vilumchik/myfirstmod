package vilum.firstmod.registry;

import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import vilum.firstmod.Mymod;

public class ModDataComponents {
	public static final DataComponentType<String> QUEEN_SPECIES = Registry.register(
			BuiltInRegistries.DATA_COMPONENT_TYPE,
			Mymod.id("queen_species"),
			DataComponentType.<String>builder()
					.persistent(Codec.STRING)
					.networkSynchronized(ByteBufCodecs.STRING_UTF8)
					.build()
	);

	public static final DataComponentType<BlockPos> BOUND_FORMICARIUM = Registry.register(
			BuiltInRegistries.DATA_COMPONENT_TYPE,
			Mymod.id("bound_formicarium"),
			DataComponentType.<BlockPos>builder()
					.persistent(BlockPos.CODEC)
					.networkSynchronized(BlockPos.STREAM_CODEC)
					.build()
	);

	public static final DataComponentType<BlockPos> ZONE_CORNER_1 = Registry.register(
			BuiltInRegistries.DATA_COMPONENT_TYPE,
			Mymod.id("zone_corner_1"),
			DataComponentType.<BlockPos>builder()
					.persistent(BlockPos.CODEC)
					.networkSynchronized(BlockPos.STREAM_CODEC)
					.build()
	);

	public static final DataComponentType<Integer> LARVA_GROWTH = Registry.register(
			BuiltInRegistries.DATA_COMPONENT_TYPE,
			Mymod.id("larva_growth"),
			DataComponentType.<Integer>builder()
					.persistent(Codec.INT)
					.networkSynchronized(ByteBufCodecs.VAR_INT)
					.build()
	);

	public static final DataComponentType<BlockPos> LINKED_LARVA_POS = Registry.register(
			BuiltInRegistries.DATA_COMPONENT_TYPE,
			Mymod.id("linked_larva_pos"),
			DataComponentType.<BlockPos>builder()
					.persistent(BlockPos.CODEC)
					.networkSynchronized(BlockPos.STREAM_CODEC)
					.build()
	);

	public static final DataComponentType<ResourceLocation> LINKED_LARVA_DIM = Registry.register(
			BuiltInRegistries.DATA_COMPONENT_TYPE,
			Mymod.id("linked_larva_dim"),
			DataComponentType.<ResourceLocation>builder()
					.persistent(ResourceLocation.CODEC)
					.networkSynchronized(ResourceLocation.STREAM_CODEC)
					.build()
	);

	public static final DataComponentType<Boolean> ALARM_ACTIVE = Registry.register(
			BuiltInRegistries.DATA_COMPONENT_TYPE,
			Mymod.id("alarm_active"),
			DataComponentType.<Boolean>builder()
					.persistent(Codec.BOOL)
					.networkSynchronized(ByteBufCodecs.BOOL)
					.build()
	);

	public static void register() {
		// Triggers static class initialization
	}
}
