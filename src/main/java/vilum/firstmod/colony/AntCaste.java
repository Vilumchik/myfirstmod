package vilum.firstmod.colony;

import net.minecraft.util.StringRepresentable;

import java.util.Locale;

public enum AntCaste implements StringRepresentable {
	WORKER("worker", 0.34f, 0.24f, 3.0, 0.75, 0.28, 0.02f, false),
	SOLDIER("soldier", 0.46f, 0.32f, 6.0, 1.5, 0.25, 0.06f, false),
	QUEEN("queen", 0.56f, 0.36f, 10.0, 1.0, 0.17, 0.375f, false),
	ALATE_PRINCESS("alate_princess", 0.50f, 0.34f, 6.0, 0.5, 0.24, 0.125f, true),
	ALATE_MALE("alate_male", 0.34f, 0.26f, 2.0, 0.5, 0.27, 0.01f, true);

	private final String id;
	private final float width;
	private final float height;
	private final double maxHealth;
	private final double attackDamage;
	private final double movementSpeed;
	private final float chitinDropChance;
	private final boolean wingedByDefault;

	AntCaste(String id, float width, float height, double maxHealth, double attackDamage,
			 double movementSpeed, float chitinDropChance, boolean wingedByDefault) {
		this.id = id;
		this.width = width;
		this.height = height;
		this.maxHealth = maxHealth;
		this.attackDamage = attackDamage;
		this.movementSpeed = movementSpeed;
		this.chitinDropChance = chitinDropChance;
		this.wingedByDefault = wingedByDefault;
	}

	@Override
	public String getSerializedName() {
		return this.id;
	}

	public String id() {
		return this.id;
	}

	public float width() {
		return this.width;
	}

	public float height() {
		return this.height;
	}

	public double maxHealth() {
		return this.maxHealth;
	}

	public double attackDamage() {
		return this.attackDamage;
	}

	public double movementSpeed() {
		return this.movementSpeed;
	}

	public float chitinDropChance() {
		return this.chitinDropChance;
	}

	public boolean wingedByDefault() {
		return this.wingedByDefault;
	}

	public String translationKey() {
		return "ant_caste.insects." + this.id;
	}

	public static AntCaste byId(String name) {
		if (name == null) {
			return WORKER;
		}
		String lower = name.toLowerCase(Locale.ROOT);
		for (AntCaste caste : values()) {
			if (caste.id.equals(lower)) {
				return caste;
			}
		}
		return WORKER;
	}

	public static AntCaste byOrdinal(int ordinal) {
		AntCaste[] vals = values();
		return vals[Math.floorMod(ordinal, vals.length)];
	}
}
