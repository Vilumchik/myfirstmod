package vilum.firstmod.colony;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class ColonyManager extends SavedData {
	private static final String SAVE_NAME = "insects_ant_colonies";
	private static final Factory<ColonyManager> FACTORY = new Factory<>(
			ColonyManager::new,
			ColonyManager::load,
			DataFixTypes.LEVEL
	);

	private final Map<UUID, ColonyData> colonies = new HashMap<>();

	public ColonyManager() {
	}

	public static ColonyManager get(ServerLevel level) {
		return level.getDataStorage().computeIfAbsent(FACTORY, SAVE_NAME);
	}

	public ColonyData createColony(AntSpecies species, ColonyLoyalty loyalty, @Nullable UUID ownerUuid, BlockPos homePos, boolean formicarium) {
		UUID id = UUID.randomUUID();
		ColonyData data = new ColonyData(id, species, loyalty, ownerUuid, homePos, formicarium);
		this.colonies.put(id, data);
		setDirty();
		return data;
	}

	@Nullable
	public ColonyData getColony(@Nullable UUID id) {
		return id == null ? null : this.colonies.get(id);
	}

	@Nullable
	public ColonyData getColonyAt(BlockPos homePos) {
		for (ColonyData data : this.colonies.values()) {
			if (data.getHomePos().equals(homePos)) {
				return data;
			}
		}
		return null;
	}

	public Collection<ColonyData> getAllColonies() {
		return this.colonies.values();
	}

	public void removeColony(@Nullable UUID id) {
		if (id != null && this.colonies.remove(id) != null) {
			// Clear any war declarations targeting this removed colony
			for (ColonyData other : this.colonies.values()) {
				if (id.equals(other.getWarTargetColonyId())) {
					other.setWarTargetColonyId(null);
				}
			}
			setDirty();
		}
	}

	public void markPlayerHostile(@Nullable UUID colonyId, UUID playerUuid, long currentTick, long durationTicks) {
		ColonyData colony = getColony(colonyId);
		if (colony != null && colony.getLoyalty() != ColonyLoyalty.FORMICARIUM) {
			colony.markPlayerHostile(playerUuid, currentTick + durationTicks);
			setDirty();
		}
	}

	public boolean isPlayerHostile(@Nullable UUID colonyId, UUID playerUuid, long currentTick) {
		ColonyData colony = getColony(colonyId);
		return colony != null && colony.isPlayerHostile(playerUuid, currentTick);
	}

	@Override
	public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
		ListTag list = new ListTag();
		for (ColonyData colony : this.colonies.values()) {
			list.add(colony.save());
		}
		tag.put("Colonies", list);
		return tag;
	}

	public static ColonyManager load(CompoundTag tag, HolderLookup.Provider registries) {
		ColonyManager manager = new ColonyManager();
		ListTag list = tag.getList("Colonies", Tag.TAG_COMPOUND);
		for (int i = 0; i < list.size(); i++) {
			ColonyData data = ColonyData.load(list.getCompound(i));
			manager.colonies.put(data.getId(), data);
		}
		return manager;
	}
}
