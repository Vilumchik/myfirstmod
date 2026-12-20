package vilum.firstmod.colony;

import com.mojang.serialization.Codec;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Locale;

public enum AntSpecies implements StringRepresentable {
	HARVESTER("harvester", 0x5A351E, 0xC48A3A, 1.0f, 1),
	PHARAOH("pharaoh", 0xC65B1A, 0xF2B149, 0.76f, 3),
	LEAFCUTTER("leafcutter", 0x7A2715, 0x3A8A36, 1.08f, 1);

	public static final Codec<AntSpecies> CODEC = StringRepresentable.fromEnum(AntSpecies::values);

	private final String id;
	private final int primaryColor;
	private final int secondaryColor;
	private final float sizeScale;
	private final int maxQueens;

	AntSpecies(String id, int primaryColor, int secondaryColor, float sizeScale, int maxQueens) {
		this.id = id;
		this.primaryColor = primaryColor;
		this.secondaryColor = secondaryColor;
		this.sizeScale = sizeScale;
		this.maxQueens = maxQueens;
	}

	@Override
	public String getSerializedName() {
		return this.id;
	}

	public String id() {
		return this.id;
	}

	public int primaryColor() {
		return this.primaryColor;
	}

	public int secondaryColor() {
		return this.secondaryColor;
	}

	public float sizeScale() {
		return this.sizeScale;
	}

	public int maxQueens() {
		return this.maxQueens;
	}

	public String translationKey() {
		return "ant_species.insects." + this.id;
	}

	public ItemStack createLarvaCareFoodSample() {
		return switch (this) {
			case HARVESTER -> new ItemStack(Items.WHEAT);
			case PHARAOH -> new ItemStack(Items.SUGAR);
			case LEAFCUTTER -> new ItemStack(Items.OAK_LEAVES);
		};
	}

	public boolean isPreferredFood(ItemStack stack) {
		if (stack.isEmpty()) {
			return false;
		}
		Item item = stack.getItem();
		return switch (this) {
			case HARVESTER -> item == Items.WHEAT_SEEDS
					|| item == Items.BEETROOT_SEEDS
					|| item == Items.MELON_SEEDS
					|| item == Items.PUMPKIN_SEEDS
					|| item == Items.TORCHFLOWER_SEEDS
					|| item == Items.PITCHER_POD
					|| item == Items.WHEAT
					|| item == Items.BREAD
					|| item == Items.CARROT
					|| item == Items.POTATO
					|| item == Items.BEETROOT;
			case PHARAOH -> item == Items.SUGAR
					|| item == Items.SWEET_BERRIES
					|| item == Items.GLOW_BERRIES
					|| item == Items.HONEY_BOTTLE
					|| item == Items.APPLE
					|| item == Items.MELON_SLICE
					|| item == Items.COOKIE
					|| item == Items.ROTTEN_FLESH
					|| item == Items.BEEF
					|| item == Items.PORKCHOP
					|| item == Items.CHICKEN
					|| item == Items.MUTTON
					|| item == Items.SPIDER_EYE;
			case LEAFCUTTER -> stack.is(ItemTags.LEAVES)
					|| stack.is(ItemTags.SAPLINGS)
					|| stack.is(ItemTags.FLOWERS)
					|| item == Items.SHORT_GRASS
					|| item == Items.TALL_GRASS
					|| item == Items.FERN
					|| item == Items.MOSS_BLOCK
					|| item == Items.MOSS_CARPET
					|| item == Items.VINE
					|| item == Items.BROWN_MUSHROOM
					|| item == Items.RED_MUSHROOM;
		};
	}

	public int getFoodValue(ItemStack stack) {
		if (!isPreferredFood(stack)) {
			return 0;
		}
		Item item = stack.getItem();
		if (item == Items.BREAD || item == Items.HONEY_BOTTLE || item == Items.COOKIE || item == Items.BEEF || item == Items.PORKCHOP) {
			return 35;
		}
		if (item == Items.WHEAT || item == Items.APPLE || item == Items.ROTTEN_FLESH || item == Items.MOSS_BLOCK) {
			return 20;
		}
		return 12;
	}

	public static AntSpecies byId(String name) {
		if (name == null) {
			return HARVESTER;
		}
		String lower = name.toLowerCase(Locale.ROOT);
		for (AntSpecies species : values()) {
			if (species.id.equals(lower)) {
				return species;
			}
		}
		return HARVESTER;
	}

	public static AntSpecies byOrdinal(int ordinal) {
		AntSpecies[] vals = values();
		return vals[Math.floorMod(ordinal, vals.length)];
	}
}
