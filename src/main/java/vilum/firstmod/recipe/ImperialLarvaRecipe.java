package vilum.firstmod.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.recipe.v1.ingredient.DefaultCustomIngredients;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;
import vilum.firstmod.colony.AntSpecies;
import vilum.firstmod.item.ImperialLarvaBlockItem;
import vilum.firstmod.registry.ModDataComponents;
import vilum.firstmod.registry.ModItems;
import vilum.firstmod.registry.ModRecipes;

import java.util.List;
import java.util.Map;

/**
 * Custom 3x3 ShapedRecipe for crafting a species-specific Imperial Larva:
 *   C Q C
 *   A G A
 *   Q C Q
 * - Q: 3 identical fertilized Queens of the chosen species in Test Tubes (returns empty Test Tubes!)
 * - A: 2 Bottles of Ant Antibiotics (returns empty Glass Bottles!)
 * - C: 3 Chitin
 * - G: 1 Gold Ingot
 * Extends ShapedRecipe so JEI displays all 3 species recipes natively with filled queen test tubes!
 */
public class ImperialLarvaRecipe extends ShapedRecipe {
	private final AntSpecies species;

	public ImperialLarvaRecipe(String group, CraftingBookCategory category, AntSpecies species) {
		super(group, category, buildPattern(species), ImperialLarvaBlockItem.createForSpecies(species), true);
		this.species = species;
	}

	private static ShapedRecipePattern buildPattern(AntSpecies species) {
		Ingredient queenTube = DefaultCustomIngredients.components(
				Ingredient.of(ModItems.TEST_TUBE),
				DataComponentPatch.builder()
						.set(ModDataComponents.QUEEN_SPECIES, species.id())
						.build()
		);
		Map<Character, Ingredient> key = Map.of(
				'C', Ingredient.of(ModItems.CHITIN),
				'Q', queenTube,
				'A', Ingredient.of(ModItems.ANT_ANTIBIOTIC_BOTTLE),
				'G', Ingredient.of(Items.GOLD_INGOT)
		);
		return ShapedRecipePattern.of(key, List.of("CQC", "AGA", "QCQ"));
	}

	public AntSpecies getSpecies() {
		return this.species;
	}

	@Override
	public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
		NonNullList<ItemStack> remaining = NonNullList.withSize(input.size(), ItemStack.EMPTY);
		for (int i = 0; i < input.size(); i++) {
			ItemStack stack = input.getItem(i);
			if (stack.is(ModItems.TEST_TUBE)) {
				// Return empty test tube when queen is used
				remaining.set(i, new ItemStack(ModItems.TEST_TUBE));
			} else if (stack.is(ModItems.ANT_ANTIBIOTIC_BOTTLE)) {
				// Return empty glass bottle when antibiotic is used
				remaining.set(i, new ItemStack(Items.GLASS_BOTTLE));
			}
		}
		return remaining;
	}

	@Override
	public RecipeSerializer<?> getSerializer() {
		return ModRecipes.IMPERIAL_LARVA_SERIALIZER;
	}

	public static class Serializer implements RecipeSerializer<ImperialLarvaRecipe> {
		public static final MapCodec<ImperialLarvaRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
				Codec.STRING.optionalFieldOf("group", "imperial_larva").forGetter(ShapedRecipe::getGroup),
				CraftingBookCategory.CODEC.optionalFieldOf("category", CraftingBookCategory.MISC).forGetter(ShapedRecipe::category),
				AntSpecies.CODEC.fieldOf("species").forGetter(ImperialLarvaRecipe::getSpecies)
		).apply(instance, ImperialLarvaRecipe::new));

		public static final StreamCodec<RegistryFriendlyByteBuf, ImperialLarvaRecipe> STREAM_CODEC = StreamCodec.composite(
				ByteBufCodecs.STRING_UTF8, ShapedRecipe::getGroup,
				CraftingBookCategory.STREAM_CODEC, ShapedRecipe::category,
				ByteBufCodecs.STRING_UTF8.map(AntSpecies::byId, AntSpecies::id), ImperialLarvaRecipe::getSpecies,
				ImperialLarvaRecipe::new
		);

		@Override
		public MapCodec<ImperialLarvaRecipe> codec() {
			return CODEC;
		}

		@Override
		public StreamCodec<RegistryFriendlyByteBuf, ImperialLarvaRecipe> streamCodec() {
			return STREAM_CODEC;
		}
	}
}
