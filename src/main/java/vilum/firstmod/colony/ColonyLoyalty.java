package vilum.firstmod.colony;

import net.minecraft.util.StringRepresentable;

import java.util.Locale;

public enum ColonyLoyalty implements StringRepresentable {
	/**
	 * Wild colony: attacks player if within 1 block of anthill OR if player hits any ant.
	 */
	WILD("wild"),
	/**
	 * Player-founded outdoor anthill: tolerates 1 non-lethal hit, aggros whole colony if player kills an ant.
	 */
	PLAYER_ANTHILL("player_anthill"),
	/**
	 * Formicarium colony: maximum loyalty, NEVER attacks the player.
	 */
	FORMICARIUM("formicarium");

	private final String id;

	ColonyLoyalty(String id) {
		this.id = id;
	}

	@Override
	public String getSerializedName() {
		return this.id;
	}

	public String id() {
		return this.id;
	}

	public String translationKey() {
		return "ant_loyalty.insects." + this.id;
	}

	public static ColonyLoyalty byId(String name) {
		if (name == null) {
			return WILD;
		}
		String lower = name.toLowerCase(Locale.ROOT);
		for (ColonyLoyalty loyalty : values()) {
			if (loyalty.id.equals(lower)) {
				return loyalty;
			}
		}
		return WILD;
	}

	public static ColonyLoyalty byOrdinal(int ordinal) {
		ColonyLoyalty[] vals = values();
		return vals[Math.floorMod(ordinal, vals.length)];
	}
}
