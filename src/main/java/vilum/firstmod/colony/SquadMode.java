package vilum.firstmod.colony;

import net.minecraft.util.StringRepresentable;

import java.util.Locale;

public enum SquadMode implements StringRepresentable {
	IDLE("idle"),
	GATHER("gather"),
	COMBAT("combat");

	private final String id;

	SquadMode(String id) {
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
		return "ant_squad_mode.insects." + this.id;
	}

	public static SquadMode byId(String name) {
		if (name == null) {
			return IDLE;
		}
		String lower = name.toLowerCase(Locale.ROOT);
		for (SquadMode mode : values()) {
			if (mode.id.equals(lower)) {
				return mode;
			}
		}
		return IDLE;
	}

	public static SquadMode byOrdinal(int ordinal) {
		SquadMode[] vals = values();
		return vals[Math.floorMod(ordinal, vals.length)];
	}
}
