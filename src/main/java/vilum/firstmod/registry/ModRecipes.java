package vilum.firstmod.registry;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.crafting.RecipeSerializer;
import vilum.firstmod.Mymod;
import vilum.firstmod.recipe.ImperialLarvaRecipe;

public class ModRecipes {
	public static final RecipeSerializer<ImperialLarvaRecipe> IMPERIAL_LARVA_SERIALIZER = Registry.register(
			BuiltInRegistries.RECIPE_SERIALIZER,
			Mymod.id("imperial_larva_crafting"),
			new ImperialLarvaRecipe.Serializer()
	);

	public static void register() {
		// Triggers static class initialization
	}
}
