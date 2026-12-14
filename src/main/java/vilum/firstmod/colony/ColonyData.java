package vilum.firstmod.colony;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

public class ColonyData {
	private final UUID id;
	private AntSpecies species;
	private ColonyLoyalty loyalty;
	@Nullable
	private UUID ownerUuid;
	private BlockPos homePos;
	private boolean formicarium;

	private int queenCount;
	private int workerCount;
	private int soldierCount;
	private int eggs;
	private int larvae;
	private int pupae;

	private int foodStored;
	private int fungusLevel;
	private int trashLevel;
	private int antibioticCharge;
	private long lastNuptialFlightTick = -1L;
	private int ageTicks;

	private SquadMode squadMode = SquadMode.IDLE;
	@Nullable
	private ResourceLocation gatherTargetItem;

	@Nullable
	private BlockPos queenChamber;
	@Nullable
	private BlockPos nurseryChamber;
	@Nullable
	private BlockPos foodChamber;
	@Nullable
	private BlockPos trashChamber;

	private final Map<UUID, Long> hostilePlayers = new HashMap<>();

	public ColonyData(UUID id, AntSpecies species, ColonyLoyalty loyalty, @Nullable UUID ownerUuid, BlockPos homePos, boolean formicarium) {
		this.id = id;
		this.species = species;
		this.loyalty = loyalty;
		this.ownerUuid = ownerUuid;
		this.homePos = homePos;
		this.formicarium = formicarium;
		this.queenCount = 1;
		this.foodStored = formicarium ? 80 : 160;
		this.fungusLevel = species == AntSpecies.LEAFCUTTER ? 60 : 0;
	}

	public UUID getId() {
		return id;
	}

	public AntSpecies getSpecies() {
		return species;
	}

	public void setSpecies(AntSpecies species) {
		this.species = species;
	}

	public ColonyLoyalty getLoyalty() {
		return loyalty;
	}

	public void setLoyalty(ColonyLoyalty loyalty) {
		this.loyalty = loyalty;
	}

	@Nullable
	public UUID getOwnerUuid() {
		return ownerUuid;
	}

	public void setOwnerUuid(@Nullable UUID ownerUuid) {
		this.ownerUuid = ownerUuid;
	}

	public BlockPos getHomePos() {
		return homePos;
	}

	public void setHomePos(BlockPos homePos) {
		this.homePos = homePos;
	}

	public boolean isFormicarium() {
		return formicarium;
	}

	public int getQueenCount() {
		return queenCount;
	}

	public void setQueenCount(int queenCount) {
		this.queenCount = Math.max(0, Math.min(species.maxQueens(), queenCount));
	}

	public int getWorkerCount() {
		return workerCount;
	}

	public void setWorkerCount(int workerCount) {
		this.workerCount = Math.max(0, workerCount);
	}

	public int getSoldierCount() {
		return soldierCount;
	}

	public void setSoldierCount(int soldierCount) {
		this.soldierCount = Math.max(0, soldierCount);
	}

	public int getTotalPopulation() {
		return queenCount + workerCount + soldierCount;
	}

	public int getEggs() {
		return eggs;
	}

	public void setEggs(int eggs) {
		this.eggs = Math.max(0, Math.min(64, eggs));
	}

	public int getLarvae() {
		return larvae;
	}

	public void setLarvae(int larvae) {
		this.larvae = Math.max(0, Math.min(64, larvae));
	}

	public int getPupae() {
		return pupae;
	}

	public void setPupae(int pupae) {
		this.pupae = Math.max(0, Math.min(64, pupae));
	}

	public int getFoodStored() {
		return foodStored;
	}

	public void setFoodStored(int foodStored) {
		this.foodStored = Math.max(0, Math.min(1000, foodStored));
	}

	public void addFood(int amount) {
		setFoodStored(this.foodStored + amount);
	}

	public int getFungusLevel() {
		return fungusLevel;
	}

	public void setFungusLevel(int fungusLevel) {
		this.fungusLevel = Math.max(0, Math.min(500, fungusLevel));
	}

	public void addFungus(int amount) {
		setFungusLevel(this.fungusLevel + amount);
	}

	public int getTrashLevel() {
		return trashLevel;
	}

	public void setTrashLevel(int trashLevel) {
		this.trashLevel = Math.max(0, Math.min(200, trashLevel));
	}

	public int getAntibioticCharge() {
		return antibioticCharge;
	}

	public void setAntibioticCharge(int antibioticCharge) {
		this.antibioticCharge = Math.max(0, Math.min(100, antibioticCharge));
	}

	public long getLastNuptialFlightTick() {
		return lastNuptialFlightTick;
	}

	public void setLastNuptialFlightTick(long lastNuptialFlightTick) {
		this.lastNuptialFlightTick = lastNuptialFlightTick;
	}

	public int getAgeTicks() {
		return ageTicks;
	}

	public void incrementAge(int delta) {
		this.ageTicks += delta;
	}

	public SquadMode getSquadMode() {
		return squadMode;
	}

	public void setSquadMode(SquadMode squadMode) {
		this.squadMode = squadMode;
	}

	@Nullable
	public ResourceLocation getGatherTargetItem() {
		return gatherTargetItem;
	}

	public void setGatherTargetItem(@Nullable ResourceLocation gatherTargetItem) {
		this.gatherTargetItem = gatherTargetItem;
	}

	@Nullable
	public BlockPos getQueenChamber() {
		return queenChamber;
	}

	public void setQueenChamber(@Nullable BlockPos queenChamber) {
		this.queenChamber = queenChamber;
	}

	@Nullable
	public BlockPos getNurseryChamber() {
		return nurseryChamber;
	}

	public void setNurseryChamber(@Nullable BlockPos nurseryChamber) {
		this.nurseryChamber = nurseryChamber;
	}

	@Nullable
	public BlockPos getFoodChamber() {
		return foodChamber;
	}

	public void setFoodChamber(@Nullable BlockPos foodChamber) {
		this.foodChamber = foodChamber;
	}

	@Nullable
	public BlockPos getTrashChamber() {
		return trashChamber;
	}

	public void setTrashChamber(@Nullable BlockPos trashChamber) {
		this.trashChamber = trashChamber;
	}

	public void markPlayerHostile(UUID playerUuid, long expiryTick) {
		if (this.loyalty == ColonyLoyalty.FORMICARIUM) {
			return;
		}
		this.hostilePlayers.put(playerUuid, expiryTick);
	}

	public boolean isPlayerHostile(UUID playerUuid, long currentTick) {
		if (this.loyalty == ColonyLoyalty.FORMICARIUM) {
			return false;
		}
		Long expiry = this.hostilePlayers.get(playerUuid);
		if (expiry == null) {
			return false;
		}
		if (currentTick > expiry) {
			this.hostilePlayers.remove(playerUuid);
			return false;
		}
		return true;
	}

	public void pruneExpiredHostility(long currentTick) {
		Iterator<Map.Entry<UUID, Long>> it = this.hostilePlayers.entrySet().iterator();
		while (it.hasNext()) {
			if (currentTick > it.next().getValue()) {
				it.remove();
			}
		}
	}

	public CompoundTag save() {
		CompoundTag tag = new CompoundTag();
		tag.putUUID("Id", this.id);
		tag.putString("Species", this.species.id());
		tag.putString("Loyalty", this.loyalty.id());
		if (this.ownerUuid != null) {
			tag.putUUID("Owner", this.ownerUuid);
		}
		tag.putLong("HomePos", this.homePos.asLong());
		tag.putBoolean("Formicarium", this.formicarium);
		tag.putInt("QueenCount", this.queenCount);
		tag.putInt("WorkerCount", this.workerCount);
		tag.putInt("SoldierCount", this.soldierCount);
		tag.putInt("Eggs", this.eggs);
		tag.putInt("Larvae", this.larvae);
		tag.putInt("Pupae", this.pupae);
		tag.putInt("FoodStored", this.foodStored);
		tag.putInt("FungusLevel", this.fungusLevel);
		tag.putInt("TrashLevel", this.trashLevel);
		tag.putInt("AntibioticCharge", this.antibioticCharge);
		tag.putLong("LastNuptialFlightTick", this.lastNuptialFlightTick);
		tag.putInt("AgeTicks", this.ageTicks);
		tag.putString("SquadMode", this.squadMode.id());
		if (this.gatherTargetItem != null) {
			tag.putString("GatherTargetItem", this.gatherTargetItem.toString());
		}
		if (this.queenChamber != null) tag.putLong("QueenChamber", this.queenChamber.asLong());
		if (this.nurseryChamber != null) tag.putLong("NurseryChamber", this.nurseryChamber.asLong());
		if (this.foodChamber != null) tag.putLong("FoodChamber", this.foodChamber.asLong());
		if (this.trashChamber != null) tag.putLong("TrashChamber", this.trashChamber.asLong());

		ListTag hostileList = new ListTag();
		for (Map.Entry<UUID, Long> entry : this.hostilePlayers.entrySet()) {
			CompoundTag h = new CompoundTag();
			h.putUUID("Player", entry.getKey());
			h.putLong("Expiry", entry.getValue());
			hostileList.add(h);
		}
		tag.put("HostilePlayers", hostileList);
		return tag;
	}

	public static ColonyData load(CompoundTag tag) {
		UUID id = tag.getUUID("Id");
		AntSpecies species = AntSpecies.byId(tag.getString("Species"));
		ColonyLoyalty loyalty = ColonyLoyalty.byId(tag.getString("Loyalty"));
		UUID owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
		BlockPos homePos = BlockPos.of(tag.getLong("HomePos"));
		boolean formicarium = tag.getBoolean("Formicarium");

		ColonyData data = new ColonyData(id, species, loyalty, owner, homePos, formicarium);
		data.queenCount = tag.getInt("QueenCount");
		data.workerCount = tag.getInt("WorkerCount");
		data.soldierCount = tag.getInt("SoldierCount");
		data.eggs = tag.getInt("Eggs");
		data.larvae = tag.getInt("Larvae");
		data.pupae = tag.getInt("Pupae");
		data.foodStored = tag.getInt("FoodStored");
		data.fungusLevel = tag.getInt("FungusLevel");
		data.trashLevel = tag.getInt("TrashLevel");
		data.antibioticCharge = tag.getInt("AntibioticCharge");
		data.lastNuptialFlightTick = tag.contains("LastNuptialFlightTick") ? tag.getLong("LastNuptialFlightTick") : -1L;
		data.ageTicks = tag.getInt("AgeTicks");
		data.squadMode = SquadMode.byId(tag.getString("SquadMode"));
		if (tag.contains("GatherTargetItem", Tag.TAG_STRING)) {
			data.gatherTargetItem = ResourceLocation.tryParse(tag.getString("GatherTargetItem"));
		}
		if (tag.contains("QueenChamber")) data.queenChamber = BlockPos.of(tag.getLong("QueenChamber"));
		if (tag.contains("NurseryChamber")) data.nurseryChamber = BlockPos.of(tag.getLong("NurseryChamber"));
		if (tag.contains("FoodChamber")) data.foodChamber = BlockPos.of(tag.getLong("FoodChamber"));
		if (tag.contains("TrashChamber")) data.trashChamber = BlockPos.of(tag.getLong("TrashChamber"));

		ListTag hostileList = tag.getList("HostilePlayers", Tag.TAG_COMPOUND);
		for (int i = 0; i < hostileList.size(); i++) {
			CompoundTag h = hostileList.getCompound(i);
			if (h.hasUUID("Player")) {
				data.hostilePlayers.put(h.getUUID("Player"), h.getLong("Expiry"));
			}
		}
		return data;
	}
}
