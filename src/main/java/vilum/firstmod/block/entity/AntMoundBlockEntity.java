package vilum.firstmod.block.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;
import vilum.firstmod.block.AntBroodBlock;
import vilum.firstmod.block.AntEntranceBlock;
import vilum.firstmod.block.AntMoundBlock;
import vilum.firstmod.colony.AntCaste;
import vilum.firstmod.colony.AntSpecies;
import vilum.firstmod.colony.ColonyData;
import vilum.firstmod.colony.ColonyLoyalty;
import vilum.firstmod.colony.ColonyManager;
import vilum.firstmod.colony.ColonyWarManager;
import vilum.firstmod.entity.AntEntity;
import vilum.firstmod.registry.ModBlockEntities;
import vilum.firstmod.registry.ModBlocks;
import vilum.firstmod.registry.ModEntities;
import vilum.firstmod.worldgen.AntHillSize;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Anchors a wild or player-founded outdoor anthill colony:
 * - Stores exact chamber coordinates (Queen, Nursery, Food/Fungus, Cemetery, Solarium, Wintering) & burrow entrances
 * - Microclimate control: opens AntEntranceBlock doors during daytime and closes them at dusk to retain warmth!
 * - Lazy-initializes ColonyData & initial ants across all zones on first server tick (safe for worldgen!)
 * - Runs realistic colony life cycle & 1-block proximity defense for WILD colonies
 */
public class AntMoundBlockEntity extends BlockEntity {
	@Nullable
	private UUID colonyId;
	private ColonyLoyalty pendingLoyalty = ColonyLoyalty.WILD;
	@Nullable
	private UUID pendingOwner;
	private AntHillSize hillSize = AntHillSize.MEDIUM;
	private int roomCount = 10;
	@Nullable
	private BlockPos savedQueenChamber;
	@Nullable
	private BlockPos savedNurseryChamber;
	@Nullable
	private BlockPos savedFoodChamber;
	@Nullable
	private BlockPos savedTrashChamber;
	@Nullable
	private BlockPos savedSolariumChamber;
	@Nullable
	private BlockPos savedWinteringChamber;
	private final List<BlockPos> entrancePositions = new ArrayList<>();

	private boolean initialized = false;
	private int tickCounter = 0;

	public AntMoundBlockEntity(BlockPos pos, BlockState state) {
		super(ModBlockEntities.ANT_MOUND, pos, state);
	}

	public void configureStructure(ColonyLoyalty loyalty, @Nullable UUID ownerUuid, AntHillSize size, int roomCount,
								   BlockPos queenChamber, BlockPos nurseryChamber,
								   BlockPos foodChamber, BlockPos trashChamber,
								   BlockPos solariumChamber, BlockPos winteringChamber,
								   List<BlockPos> entrances) {
		this.pendingLoyalty = loyalty;
		this.pendingOwner = ownerUuid;
		this.hillSize = size;
		this.roomCount = roomCount;
		this.savedQueenChamber = queenChamber;
		this.savedNurseryChamber = nurseryChamber;
		this.savedFoodChamber = foodChamber;
		this.savedTrashChamber = trashChamber;
		this.savedSolariumChamber = solariumChamber;
		this.savedWinteringChamber = winteringChamber;
		this.entrancePositions.clear();
		this.entrancePositions.addAll(entrances);
		this.initialized = false;
		setChanged();
	}

	public AntHillSize getHillSize() {
		return this.hillSize;
	}

	public int getRoomCount() {
		return this.roomCount;
	}

	@Nullable
	public UUID getColonyId() {
		return this.colonyId;
	}

	public List<BlockPos> getEntrancePositions() {
		return List.copyOf(this.entrancePositions);
	}

	@Nullable
	public BlockPos getSolariumChamber() {
		return this.savedSolariumChamber;
	}

	@Nullable
	public ColonyData getOrCreateColony(ServerLevel level) {
		ColonyManager manager = ColonyManager.get(level);
		if (this.colonyId != null) {
			ColonyData existing = manager.getColony(this.colonyId);
			if (existing != null) {
				if (existing.getHillSize() != this.hillSize) {
					existing.setHillSize(this.hillSize);
				}
				return existing;
			}
		}
		AntSpecies species = getBlockState().getBlock() instanceof AntMoundBlock mound ? mound.getSpecies() : AntSpecies.HARVESTER;
		ColonyData created = manager.createColony(species, this.pendingLoyalty, this.pendingOwner, this.worldPosition, false);
		created.initializeHillSize(this.hillSize);
		created.setQueenChamber(this.savedQueenChamber != null ? this.savedQueenChamber : this.worldPosition.offset(0, -12, 0));
		created.setNurseryChamber(this.savedNurseryChamber != null ? this.savedNurseryChamber : this.worldPosition.offset(2, -4, 0));
		created.setFoodChamber(this.savedFoodChamber != null ? this.savedFoodChamber : this.worldPosition.offset(-2, -4, 0));
		created.setTrashChamber(this.savedTrashChamber != null ? this.savedTrashChamber : this.worldPosition.offset(0, -4, 2));
		created.setEggs(3 * this.hillSize.tiers());
		created.setLarvae(2 * this.hillSize.tiers());
		created.setPupae(this.hillSize.tiers());
		this.colonyId = created.getId();
		manager.setDirty();
		setChanged();
		return created;
	}

	public static void serverTick(Level level, BlockPos pos, BlockState state, AntMoundBlockEntity be) {
		if (!(level instanceof ServerLevel serverLevel)) {
			return;
		}
		be.tickCounter++;

		if (!be.initialized) {
			be.initialized = true;
			ColonyData colony = be.getOrCreateColony(serverLevel);
			if (colony != null) {
				be.spawnInitialColonyAnts(serverLevel, colony);
			}
			be.setChanged();
			return;
		}

		if (be.tickCounter % 20 != 0) {
			return;
		}

		ColonyData colony = be.getOrCreateColony(serverLevel);
		if (colony == null) {
			return;
		}
		colony.incrementAge(20);

		// 1. Microclimate day/night entrance ventilation (open during day OR active colony war; sealed at calm night!)
		if (be.tickCounter % 40 == 0 && !be.entrancePositions.isEmpty()) {
			long dayTime = serverLevel.getDayTime() % 24000L;
			boolean shouldBeOpen = colony.isAtWar() || dayTime < 12600L || dayTime >= 23400L;
			for (BlockPos entPos : be.entrancePositions) {
				BlockState entState = serverLevel.getBlockState(entPos);
				if (entState.is(ModBlocks.ANT_ENTRANCE) && entState.getValue(AntEntranceBlock.OPEN) != shouldBeOpen) {
					serverLevel.setBlock(entPos, entState.setValue(AntEntranceBlock.OPEN, shouldBeOpen), Block.UPDATE_ALL);
				}
			}
		}

		// 1b. Invisible territory patrol & overlapping-territory colony war manager (every 2 seconds)
		if (be.tickCounter % 40 == 0) {
			ColonyWarManager.tickTerritoryAndWar(serverLevel, colony);
		}

		// 1c. During war, rally up to 2 underground soldiers up to an open surface burrow entrance every 8 seconds
		if (be.tickCounter % 160 == 0 && colony.isAtWar()) {
			be.rallyUndergroundWarriorsToSurface(serverLevel, colony);
		}

		// 2. Wild proximity defense: player within 1 block of dome or any entrance triggers colony defense!
		if (colony.getLoyalty() == ColonyLoyalty.WILD) {
			Player intruder = be.findIntruderNearDome(serverLevel, pos);
			if (intruder != null) {
				ColonyManager.get(serverLevel).markPlayerHostile(colony.getId(), intruder.getUUID(), serverLevel.getGameTime(), 1200L);
				List<AntEntity> defenders = serverLevel.getEntitiesOfClass(AntEntity.class, new AABB(pos).inflate(18.0),
						a -> colony.getId().equals(a.getColonyId()) && a.getCaste() != AntCaste.ALATE_MALE);
				for (AntEntity defender : defenders) {
					defender.setTarget(intruder);
				}
			}
		}

		// 3. Life cycle tick every 10 seconds
		if (be.tickCounter % 200 == 0) {
			be.tickColonyLifecycle(serverLevel, colony);
		}
	}

	@Nullable
	private Player findIntruderNearDome(ServerLevel level, BlockPos apexPos) {
		AABB crestZone = new AABB(apexPos).inflate(1.2);
		List<Player> list = level.getEntitiesOfClass(Player.class, crestZone,
				p -> !p.isCreative() && !p.isSpectator() && p.isAlive());
		if (!list.isEmpty()) {
			return list.get(0);
		}
		for (BlockPos ent : this.entrancePositions) {
			List<Player> nearEnt = level.getEntitiesOfClass(Player.class, new AABB(ent).inflate(1.1),
					p -> !p.isCreative() && !p.isSpectator() && p.isAlive());
			if (!nearEnt.isEmpty()) {
				return nearEnt.get(0);
			}
		}
		return null;
	}

	private void spawnInitialColonyAnts(ServerLevel level, ColonyData colony) {
		BlockPos queenPos = colony.getQueenChamber() != null ? colony.getQueenChamber() : this.worldPosition.below(10);
		int queens = colony.getSpecies() == AntSpecies.PHARAOH
				? Math.min(3, Math.max(1, this.hillSize.tiers()))
				: 1;
		colony.setQueenCount(queens);

		for (int i = 0; i < queens; i++) {
			spawnAnt(level, colony, AntCaste.QUEEN, queenPos);
		}

		int initialWorkers = colony.getLoyalty() == ColonyLoyalty.PLAYER_ANTHILL ? 5 : this.hillSize.initialWorkers();
		int initialSoldiers = colony.getLoyalty() == ColonyLoyalty.PLAYER_ANTHILL ? 2 : this.hillSize.initialSoldiers();

		for (int i = 0; i < initialWorkers; i++) {
			BlockPos spawnPos = pickWorkerSpawnPos(colony, i);
			spawnAnt(level, colony, AntCaste.WORKER, spawnPos);
		}
		for (int i = 0; i < initialSoldiers; i++) {
			BlockPos spawnPos;
			if (!this.entrancePositions.isEmpty() && i % 2 == 0) {
				spawnPos = this.entrancePositions.get(i % this.entrancePositions.size());
			} else {
				spawnPos = queenPos;
			}
			spawnAnt(level, colony, AntCaste.SOLDIER, spawnPos);
		}
	}

	private BlockPos pickWorkerSpawnPos(ColonyData colony, int idx) {
		return switch (idx % 5) {
			case 0 -> !this.entrancePositions.isEmpty()
					? this.entrancePositions.get(idx % this.entrancePositions.size())
					: this.worldPosition.above();
			case 1 -> this.savedSolariumChamber != null ? this.savedSolariumChamber : this.worldPosition.above();
			case 2 -> colony.getNurseryChamber() != null ? colony.getNurseryChamber() : this.worldPosition.above();
			case 3 -> colony.getFoodChamber() != null ? colony.getFoodChamber() : this.worldPosition.above();
			default -> this.savedWinteringChamber != null ? this.savedWinteringChamber : this.worldPosition.above();
		};
	}

	private void tickColonyLifecycle(ServerLevel level, ColonyData colony) {
		double censusRadius = colony.isAtWar() ? 72.0 : Math.max(36.0, colony.getTerritoryRadius() + 12.0);
		List<AntEntity> livingAnts = level.getEntitiesOfClass(AntEntity.class, new AABB(this.worldPosition).inflate(censusRadius),
				a -> colony.getId().equals(a.getColonyId()) && a.isAlive());

		int workers = 0;
		int soldiers = 0;
		int queens = 0;
		for (AntEntity a : livingAnts) {
			if (a.getCaste() == AntCaste.WORKER) workers++;
			else if (a.getCaste() == AntCaste.SOLDIER) soldiers++;
			else if (a.getCaste() == AntCaste.QUEEN) queens++;
		}
		colony.setWorkerCount(workers);
		colony.setSoldierCount(soldiers);
		colony.setQueenCount(queens);

		if (queens <= 0) {
			ColonyManager.get(level).setDirty();
			return;
		}

		if (colony.getFoodStored() >= 15 && colony.getEggs() < 16) {
			colony.setEggs(colony.getEggs() + 1);
			colony.addFood(-5);
		}
		if (colony.getEggs() > 0 && level.random.nextFloat() < 0.45f) {
			colony.setEggs(colony.getEggs() - 1);
			colony.setLarvae(colony.getLarvae() + 1);
		}
		if (colony.getLarvae() > 0 && colony.getFoodStored() >= 10 && level.random.nextFloat() < 0.4f) {
			colony.setLarvae(colony.getLarvae() - 1);
			colony.setPupae(colony.getPupae() + 1);
			colony.addFood(-4);
		}

		int maxCap = (colony.getSpecies() == AntSpecies.PHARAOH ? 14 : 10) + this.hillSize.tiers() * 5;
		boolean atWar = colony.isAtWar();
		if (colony.getPupae() > 0 && (workers + soldiers) < maxCap && level.random.nextFloat() < (atWar ? 0.7f : 0.5f)) {
			colony.setPupae(colony.getPupae() - 1);
			float soldierChance = atWar ? 0.58f : 0.28f;
			AntCaste hatchCaste = (level.random.nextFloat() < soldierChance) ? AntCaste.SOLDIER : AntCaste.WORKER;
			BlockPos spawnPos = atWar && !this.entrancePositions.isEmpty()
					? this.entrancePositions.get(level.random.nextInt(this.entrancePositions.size()))
					: (colony.getNurseryChamber() != null ? colony.getNurseryChamber() : this.worldPosition.above());
			spawnAnt(level, colony, hatchCaste, spawnPos);
			colony.setTrashLevel(colony.getTrashLevel() + 1);
		} else if (atWar && colony.getFoodStored() >= 14 && (workers + soldiers) < maxCap && soldiers < (maxCap / 2) + 2) {
			// Wartime mobilization: spend stored food to reinforce surface soldiers until food runs low
			colony.addFood(-12);
			BlockPos spawnPos = !this.entrancePositions.isEmpty()
					? this.entrancePositions.get(level.random.nextInt(this.entrancePositions.size()))
					: this.worldPosition.above();
			spawnAnt(level, colony, AntCaste.SOLDIER, spawnPos);
		}

		// Slowly repair damaged mound during peacetime if workers & food are present
		if (!atWar && colony.getMoundHealth() < colony.getMaxMoundHealth() && workers > 0 && colony.getFoodStored() >= 6) {
			colony.repairMound(4);
			colony.addFood(-2);
			if (colony.getMoundHealth() >= colony.getMaxMoundHealth()) {
				int breakerId = Math.abs(colony.getId().hashCode()) | 0x40000000;
				level.destroyBlockProgress(breakerId, this.worldPosition, -1);
			}
		}

		if (colony.getNurseryChamber() != null) {
			BlockPos nurseryPos = colony.getNurseryChamber();
			BlockState state = level.getBlockState(nurseryPos);
			if (state.is(ModBlocks.ANT_BROOD)) {
				int targetStage = colony.getPupae() > 0 ? 2 : (colony.getLarvae() > 0 ? 1 : 0);
				if (state.getValue(AntBroodBlock.STAGE) != targetStage) {
					level.setBlock(nurseryPos, state.setValue(AntBroodBlock.STAGE, targetStage), Block.UPDATE_ALL);
				}
			}
		}

		colony.pruneExpiredHostility(level.getGameTime());
		ColonyManager.get(level).setDirty();
	}

	private void rallyUndergroundWarriorsToSurface(ServerLevel level, ColonyData colony) {
		List<AntEntity> underground = level.getEntitiesOfClass(AntEntity.class, new AABB(this.worldPosition).inflate(24.0, 28.0, 24.0),
				a -> a.isAlive()
						&& colony.getId().equals(a.getColonyId())
						&& a.getTarget() == null
						&& a.getY() < this.worldPosition.getY() - 2.5
						&& (a.getCaste() == AntCaste.SOLDIER
							|| (a.getCaste() == AntCaste.WORKER && a.getRole() == AntEntity.ROLE_FORAGER)));
		int rallied = 0;
		for (AntEntity fighter : underground) {
			if (rallied >= 2) {
				break;
			}
			BlockPos exit = !this.entrancePositions.isEmpty()
					? this.entrancePositions.get(level.random.nextInt(this.entrancePositions.size()))
					: this.worldPosition.above();
			fighter.moveTo(exit.getX() + 0.5, exit.getY() + 0.15, exit.getZ() + 0.5, level.random.nextFloat() * 360f, 0f);
			rallied++;
		}
	}

	private void spawnAnt(ServerLevel level, ColonyData colony, AntCaste caste, BlockPos pos) {
		AntEntity ant = ModEntities.ANT.create(level);
		if (ant == null) {
			return;
		}
		double ox = (level.random.nextDouble() - 0.5) * 0.5;
		double oz = (level.random.nextDouble() - 0.5) * 0.5;
		ant.moveTo(pos.getX() + 0.5 + ox, pos.getY() + 0.1, pos.getZ() + 0.5 + oz, level.random.nextFloat() * 360f, 0f);
		ant.configure(colony.getSpecies(), caste, colony.getLoyalty(), colony.getId(), colony.getOwnerUuid(), this.worldPosition);
		level.addFreshEntity(ant);
	}

	public void onMoundBroken(ServerLevel level) {
		if (this.colonyId != null) {
			ColonyManager.get(level).removeColony(this.colonyId);
		}
	}

	@Override
	protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.saveAdditional(tag, registries);
		if (this.colonyId != null) tag.putUUID("ColonyId", this.colonyId);
		tag.putString("PendingLoyalty", this.pendingLoyalty.id());
		if (this.pendingOwner != null) tag.putUUID("PendingOwner", this.pendingOwner);
		tag.putString("HillSize", this.hillSize.id());
		tag.putInt("RoomCount", this.roomCount);
		if (this.savedQueenChamber != null) tag.putLong("QueenChamber", this.savedQueenChamber.asLong());
		if (this.savedNurseryChamber != null) tag.putLong("NurseryChamber", this.savedNurseryChamber.asLong());
		if (this.savedFoodChamber != null) tag.putLong("FoodChamber", this.savedFoodChamber.asLong());
		if (this.savedTrashChamber != null) tag.putLong("TrashChamber", this.savedTrashChamber.asLong());
		if (this.savedSolariumChamber != null) tag.putLong("SolariumChamber", this.savedSolariumChamber.asLong());
		if (this.savedWinteringChamber != null) tag.putLong("WinteringChamber", this.savedWinteringChamber.asLong());

		ListTag entList = new ListTag();
		for (BlockPos ep : this.entrancePositions) {
			entList.add(LongTag.valueOf(ep.asLong()));
		}
		tag.put("Entrances", entList);
		tag.putBoolean("Initialized", this.initialized);
	}

	@Override
	protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.loadAdditional(tag, registries);
		this.colonyId = tag.hasUUID("ColonyId") ? tag.getUUID("ColonyId") : null;
		this.pendingLoyalty = ColonyLoyalty.byId(tag.getString("PendingLoyalty"));
		this.pendingOwner = tag.hasUUID("PendingOwner") ? tag.getUUID("PendingOwner") : null;
		this.hillSize = AntHillSize.byId(tag.getString("HillSize"));
		this.roomCount = tag.contains("RoomCount") ? tag.getInt("RoomCount") : 10;
		if (tag.contains("QueenChamber")) this.savedQueenChamber = BlockPos.of(tag.getLong("QueenChamber"));
		if (tag.contains("NurseryChamber")) this.savedNurseryChamber = BlockPos.of(tag.getLong("NurseryChamber"));
		if (tag.contains("FoodChamber")) this.savedFoodChamber = BlockPos.of(tag.getLong("FoodChamber"));
		if (tag.contains("TrashChamber")) this.savedTrashChamber = BlockPos.of(tag.getLong("TrashChamber"));
		if (tag.contains("SolariumChamber")) this.savedSolariumChamber = BlockPos.of(tag.getLong("SolariumChamber"));
		if (tag.contains("WinteringChamber")) this.savedWinteringChamber = BlockPos.of(tag.getLong("WinteringChamber"));

		this.entrancePositions.clear();
		ListTag entList = tag.getList("Entrances", Tag.TAG_LONG);
		for (int i = 0; i < entList.size(); i++) {
			this.entrancePositions.add(BlockPos.of(((LongTag) entList.get(i)).getAsLong()));
		}
		this.initialized = tag.getBoolean("Initialized");
	}
}
