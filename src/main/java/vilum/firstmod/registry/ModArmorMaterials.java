package vilum.firstmod.registry;

import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import vilum.firstmod.Mymod;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public class ModArmorMaterials {
	public static final Holder<ArmorMaterial> EMPRESS_CROWN = registerEmpressCrown();

	private static Holder<ArmorMaterial> registerEmpressCrown() {
		Map<ArmorItem.Type, Integer> defense = new EnumMap<>(ArmorItem.Type.class);
		defense.put(ArmorItem.Type.HELMET, 3); // Diamond-tier helmet protection
		defense.put(ArmorItem.Type.CHESTPLATE, 8);
		defense.put(ArmorItem.Type.LEGGINGS, 6);
		defense.put(ArmorItem.Type.BOOTS, 3);
		defense.put(ArmorItem.Type.BODY, 6);

		ArmorMaterial material = new ArmorMaterial(
				defense,
				18,
				SoundEvents.ARMOR_EQUIP_GOLD,
				() -> Ingredient.of(Items.GOLD_INGOT, ModItems.CHITIN),
				List.of(new ArmorMaterial.Layer(Mymod.id("empress_crown"))),
				2.0f,
				0.05f
		);
		return Registry.registerForHolder(BuiltInRegistries.ARMOR_MATERIAL, Mymod.id("empress_crown"), material);
	}

	public static void register() {
		// Triggers static class initialization
	}
}
