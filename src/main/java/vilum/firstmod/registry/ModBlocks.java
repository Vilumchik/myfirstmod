package vilum.firstmod.registry;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import vilum.firstmod.Mymod;
import vilum.firstmod.block.AntBroodBlock;
import vilum.firstmod.block.AntChamberFeatureBlock;
import vilum.firstmod.block.AntDomeLayerBlock;
import vilum.firstmod.block.AntEntranceBlock;
import vilum.firstmod.block.AntMoundBlock;
import vilum.firstmod.block.FormicariumBlock;
import vilum.firstmod.block.ImperialLarvaBlock;
import vilum.firstmod.colony.AntSpecies;
import vilum.firstmod.item.ImperialLarvaBlockItem;

public class ModBlocks {
	public static final TagKey<Block> ANT_MOUND_BLOCKS_TAG = TagKey.create(Registries.BLOCK, Mymod.id("ant_mounds"));

	public static final Block HARVESTER_MOUND = register("harvester_mound",
			new AntMoundBlock(AntSpecies.HARVESTER, BlockBehaviour.Properties.of()
					.mapColor(MapColor.DIRT).strength(0.8f).sound(SoundType.GRAVEL).noOcclusion()));

	public static final Block PHARAOH_MOUND = register("pharaoh_mound",
			new AntMoundBlock(AntSpecies.PHARAOH, BlockBehaviour.Properties.of()
					.mapColor(MapColor.SAND).strength(0.7f).sound(SoundType.SAND).noOcclusion()));

	public static final Block LEAFCUTTER_MOUND = register("leafcutter_mound",
			new AntMoundBlock(AntSpecies.LEAFCUTTER, BlockBehaviour.Properties.of()
					.mapColor(MapColor.PODZOL).strength(0.9f).sound(SoundType.ROOTED_DIRT).noOcclusion()));

	public static final Block HARVESTER_DOME = register("harvester_dome",
			new AntDomeLayerBlock(BlockBehaviour.Properties.of()
					.mapColor(MapColor.DIRT).strength(0.6f).sound(SoundType.GRAVEL).noOcclusion()));

	public static final Block PHARAOH_DOME = register("pharaoh_dome",
			new AntDomeLayerBlock(BlockBehaviour.Properties.of()
					.mapColor(MapColor.SAND).strength(0.55f).sound(SoundType.SAND).noOcclusion()));

	public static final Block LEAFCUTTER_DOME = register("leafcutter_dome",
			new AntDomeLayerBlock(BlockBehaviour.Properties.of()
					.mapColor(MapColor.PODZOL).strength(0.65f).sound(SoundType.ROOTED_DIRT).noOcclusion()));

	public static final Block ANT_ENTRANCE = register("ant_entrance",
			new AntEntranceBlock(BlockBehaviour.Properties.of()
					.mapColor(MapColor.DIRT).strength(0.5f).sound(SoundType.GRAVEL).noOcclusion()));

	public static final Block ANT_SOIL = register("ant_soil",
			new Block(BlockBehaviour.Properties.of()
					.mapColor(MapColor.DIRT).strength(0.65f).sound(SoundType.ROOTED_DIRT)));

	public static final Block ANT_BROOD = register("ant_brood",
			new AntBroodBlock(BlockBehaviour.Properties.of()
					.mapColor(MapColor.QUARTZ).strength(0.25f).sound(SoundType.SLIME_BLOCK).noOcclusion()));

	public static final Block ANT_TRASH = register("ant_trash",
			new AntChamberFeatureBlock(BlockBehaviour.Properties.of()
					.mapColor(MapColor.COLOR_BROWN).strength(0.4f).sound(SoundType.GRAVEL).noOcclusion(), 5.0));

	public static final Block ANT_FOOD_STORAGE = register("ant_food_storage",
			new AntChamberFeatureBlock(BlockBehaviour.Properties.of()
					.mapColor(MapColor.COLOR_YELLOW).strength(0.4f).sound(SoundType.GRASS).noOcclusion(), 6.0));

	public static final Block ANT_FUNGUS = register("ant_fungus",
			new AntChamberFeatureBlock(BlockBehaviour.Properties.of()
					.mapColor(MapColor.WOOL).strength(0.35f).sound(SoundType.FUNGUS).noOcclusion(), 10.0));

	public static final Block FORMICARIUM = register("formicarium",
			new FormicariumBlock(BlockBehaviour.Properties.of()
					.mapColor(MapColor.NONE).strength(1.2f).sound(SoundType.GLASS).noOcclusion()));

	public static final Block IMPERIAL_LARVA = registerWithCustomItem("imperial_larva",
			new ImperialLarvaBlock(BlockBehaviour.Properties.of()
					.mapColor(MapColor.GOLD).strength(0.6f).sound(SoundType.SLIME_BLOCK).noOcclusion()));

	private static Block register(String name, Block block) {
		Block registered = Registry.register(BuiltInRegistries.BLOCK, Mymod.id(name), block);
		Registry.register(BuiltInRegistries.ITEM, Mymod.id(name), new BlockItem(registered, new Item.Properties()));
		return registered;
	}

	private static Block registerWithCustomItem(String name, Block block) {
		Block registered = Registry.register(BuiltInRegistries.BLOCK, Mymod.id(name), block);
		Registry.register(BuiltInRegistries.ITEM, Mymod.id(name), new ImperialLarvaBlockItem(registered, new Item.Properties()));
		return registered;
	}

	public static void register() {
		// Triggers static class initialization
	}
}
