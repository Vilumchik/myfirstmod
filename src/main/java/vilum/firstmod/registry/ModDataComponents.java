package vilum.firstmod.registry;

import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.ByteBufCodecs;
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

	public static void register() {
		// Triggers static class initialization
	}
}
