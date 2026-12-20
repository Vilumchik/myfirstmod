package vilum.firstmod.registry;

import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import vilum.firstmod.Mymod;
import vilum.firstmod.colony.AntSpecies;
import vilum.firstmod.item.AntAntibioticBottleItem;
import vilum.firstmod.item.AntClawsItem;
import vilum.firstmod.item.AntSpeciesSpawnEggItem;
import vilum.firstmod.item.EmpressCrownItem;
import vilum.firstmod.item.ImperialClockItem;
import vilum.firstmod.item.ImperialLarvaBlockItem;
import vilum.firstmod.item.PheromoneWandItem;
import vilum.firstmod.item.RoyalJellyItem;
import vilum.firstmod.item.TestTubeItem;

public class ModItems {
	public static final Item CHITIN = register("chitin", new Item(new Item.Properties()));

	public static final Item ANT_CLAWS = register("ant_claws",
			new AntClawsItem(new Item.Properties().stacksTo(1)));

	public static final Item TEST_TUBE = register("test_tube",
			new TestTubeItem(new Item.Properties().stacksTo(16)));

	public static final Item ANT_ANTIBIOTIC_BOTTLE = register("ant_antibiotic_bottle",
			new AntAntibioticBottleItem(new Item.Properties().stacksTo(16)));

	public static final Item PHEROMONE_WAND = register("pheromone_wand",
			new PheromoneWandItem(new Item.Properties().stacksTo(1)));

	public static final Item HARVESTER_ANT_SPAWN_EGG = register("harvester_ant_spawn_egg",
			new AntSpeciesSpawnEggItem(AntSpecies.HARVESTER, new Item.Properties()));

	public static final Item PHARAOH_ANT_SPAWN_EGG = register("pharaoh_ant_spawn_egg",
			new AntSpeciesSpawnEggItem(AntSpecies.PHARAOH, new Item.Properties()));

	public static final Item LEAFCUTTER_ANT_SPAWN_EGG = register("leafcutter_ant_spawn_egg",
			new AntSpeciesSpawnEggItem(AntSpecies.LEAFCUTTER, new Item.Properties()));

	public static final Item EMPRESS_CROWN = register("empress_crown",
			new EmpressCrownItem(new Item.Properties()));

	public static final Item ROYAL_JELLY = register("royal_jelly",
			new RoyalJellyItem(new Item.Properties()));

	public static final Item IMPERIAL_CLOCK = register("imperial_clock",
			new ImperialClockItem(new Item.Properties()));

	public static final CreativeModeTab ANTS_TAB = Registry.register(
			BuiltInRegistries.CREATIVE_MODE_TAB,
			Mymod.id("ants"),
			FabricItemGroup.builder()
					.title(Component.translatable("itemGroup.insects.ants"))
					.icon(() -> new ItemStack(ModBlocks.FORMICARIUM))
					.displayItems((params, output) -> {
						output.accept(ModBlocks.FORMICARIUM);
						output.accept(TEST_TUBE);
						output.accept(TestTubeItem.createFilled(AntSpecies.HARVESTER));
						output.accept(TestTubeItem.createFilled(AntSpecies.PHARAOH));
						output.accept(TestTubeItem.createFilled(AntSpecies.LEAFCUTTER));
						output.accept(CHITIN);
						output.accept(ANT_CLAWS);
						output.accept(ANT_ANTIBIOTIC_BOTTLE);
						output.accept(PHEROMONE_WAND);
						output.accept(ImperialLarvaBlockItem.createForSpecies(AntSpecies.HARVESTER));
						output.accept(ImperialLarvaBlockItem.createForSpecies(AntSpecies.PHARAOH));
						output.accept(ImperialLarvaBlockItem.createForSpecies(AntSpecies.LEAFCUTTER));
						output.accept(EMPRESS_CROWN);
						output.accept(ROYAL_JELLY);
						output.accept(IMPERIAL_CLOCK);
						output.accept(HARVESTER_ANT_SPAWN_EGG);
						output.accept(PHARAOH_ANT_SPAWN_EGG);
						output.accept(LEAFCUTTER_ANT_SPAWN_EGG);
						output.accept(ModBlocks.HARVESTER_MOUND);
						output.accept(ModBlocks.PHARAOH_MOUND);
						output.accept(ModBlocks.LEAFCUTTER_MOUND);
						output.accept(ModBlocks.HARVESTER_DOME);
						output.accept(ModBlocks.PHARAOH_DOME);
						output.accept(ModBlocks.LEAFCUTTER_DOME);
						output.accept(ModBlocks.ANT_ENTRANCE);
						output.accept(ModBlocks.ANT_SOIL);
						output.accept(ModBlocks.ANT_BROOD);
						output.accept(ModBlocks.ANT_FOOD_STORAGE);
						output.accept(ModBlocks.ANT_FUNGUS);
						output.accept(ModBlocks.ANT_TRASH);
					})
					.build()
	);

	private static Item register(String name, Item item) {
		return Registry.register(BuiltInRegistries.ITEM, Mymod.id(name), item);
	}

	public static void register() {
		// Triggers static class initialization
	}
}
