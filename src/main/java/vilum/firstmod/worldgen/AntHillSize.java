package vilum.firstmod.worldgen;

import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;

import java.util.Locale;

public enum AntHillSize implements StringRepresentable {
	SMALL("small", 1, 6, 2, 14, 60),
	MEDIUM("medium", 2, 10, 4, 22, 110),
	LARGE("large", 3, 15, 6, 32, 170);

	private final String id;
	private final int tiers;
	private final int initialWorkers;
	private final int initialSoldiers;
	private final int territoryRadius;
	private final int maxMoundHealth;

	AntHillSize(String id, int tiers, int initialWorkers, int initialSoldiers,
				int territoryRadius, int maxMoundHealth) {
		this.id = id;
		this.tiers = tiers;
		this.initialWorkers = initialWorkers;
		this.initialSoldiers = initialSoldiers;
		this.territoryRadius = territoryRadius;
		this.maxMoundHealth = maxMoundHealth;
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

	public int territoryRadius() {
		return this.territoryRadius;
	}

	public int maxMoundHealth() {
		return this.maxMoundHealth;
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
