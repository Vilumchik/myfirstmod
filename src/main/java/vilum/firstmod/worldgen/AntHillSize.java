package vilum.firstmod.worldgen;

import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;

import java.util.Locale;

public enum AntHillSize implements StringRepresentable {
	SMALL("small", 1, 6, 2),
	MEDIUM("medium", 2, 10, 4),
	LARGE("large", 3, 15, 6);

	private final String id;
	private final int tiers;
	private final int initialWorkers;
	private final int initialSoldiers;

	AntHillSize(String id, int tiers, int initialWorkers, int initialSoldiers) {
		this.id = id;
		this.tiers = tiers;
		this.initialWorkers = initialWorkers;
		this.initialSoldiers = initialSoldiers;
	}

	@Override
	public String getSerializedName() {
		return this.id;
	}

	public String id() {
		return this.id;
	}

	public int tiers() {
		return this.tiers;
	}

	public int initialWorkers() {
		return this.initialWorkers;
	}

	public int initialSoldiers() {
		return this.initialSoldiers;
	}

	public String translationKey() {
		return "ant_hill_size.insects." + this.id;
	}

	public static AntHillSize pickRandom(RandomSource random) {
		int roll = random.nextInt(100);
		if (roll < 35) {
			return SMALL;
		} else if (roll < 75) {
			return MEDIUM;
		}
		return LARGE;
	}

	public static AntHillSize byId(String name) {
		if (name == null) {
			return MEDIUM;
		}
		String lower = name.toLowerCase(Locale.ROOT);
		for (AntHillSize size : values()) {
			if (size.id.equals(lower)) {
				return size;
			}
		}
		return MEDIUM;
	}
}
