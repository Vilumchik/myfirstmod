package vilum.firstmod.block.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;
import vilum.firstmod.block.AntBroodBlock;
import vilum.firstmod.block.AntMoundBlock;
import vilum.firstmod.colony.AntCaste;
import vilum.firstmod.colony.AntSpecies;
import vilum.firstmod.colony.ColonyData;
import vilum.firstmod.colony.ColonyLoyalty;
import vilum.firstmod.colony.ColonyManager;
import vilum.firstmod.entity.AntEntity;
import vilum.firstmod.registry.ModBlockEntities;
import vilum.firstmod.registry.ModBlocks;
import vilum.firstmod.registry.ModEntities;
import vilum.firstmod.worldgen.AntHillSize;

import java.util.List;
import java.util.UUID;

/**
 * Anchors a wild or player-founded outdoor anthill colony:
 * - Stores exact chamber coordinates & size (SMALL / MEDIUM / LARGE) from AntHillStructureBuilder
 * - Lazy-initializes ColonyData & initial ants on first server tick (safe for worldgen!)
 * - Runs realistic colony life cycle (eggs -> larvae -> pupae -> hatching workers/soldiers)
 * - Enforces the 1-block proximity defense rule for WILD colonies
 */
public class AntMoundBlockEntity extends BlockEntity {
	@Nullable
	private UUID colonyId;
	private ColonyLoyalty pendingLoyalty = ColonyLoyalty.WILD;
	@Nullable
	private UUID pendingOwner;
	private AntHillSize hillSize = AntHillSize.MEDIUM;
	private int roomCount = 6;
	@Nullable
	private BlockPos savedQueenChamber;
	@Nullable
	private BlockPos savedNurseryChamber;
	@Nullable
	private BlockPos savedFoodChamber;
	@Nullable
	private BlockPos savedTrashChamber;

	private boolean initialized = false;
	private int tickCounter = 0;

	public AntMoundBlockEntity(BlockPos pos, BlockState state) {
		super(ModBlockEntities.ANT_MOUND, pos, state);
	}

	public void configureStructure(ColonyLoyalty loyalty, @Nullable UUID ownerUuid, AntHillSize size, int roomCount,
								   BlockPos queenChamber, BlockPos nurseryChamber,
								   BlockPos foodChamber, BlockPos trashChamber) {
		this.pendingLoyalty = loyalty;
		this.pendingOwner = ownerUuid;
		this.hillSize = size;
		this.roomCount = roomCount;
		this.savedQueenChamber = queenChamber;
		this.savedNurseryChamber = nurseryChamber;
		this.savedFoodChamber = foodChamber;
		this.savedTrashChamber = trashChamber;
		this.initialized = false;
		setChanged();
	}

	public int getRoomCount() {
		return this.roomCount;
	}

	public AntHillSize getHillSize() {
		return this.hillSize;
	}

	@Nullable
	public UUID getColonyId() {
		return this.colonyId;
	}

	@Nullable
	public ColonyData getOrCreateColony(ServerLevel level) {
		ColonyManager manager = ColonyManager.get(level);
		if (this.colonyId != null) {
			ColonyData existing = manager.getColony(this.colonyId);
			if (existing != null) {
				return existing;
			}
		}
		AntSpecies species = getBlockState().getBlock() instanceof AntMoundBlock mound ? mound.getSpecies() : AntSpecies.HARVESTER;
		ColonyData created = manager.createColony(species, this.pendingLoyalty, this.pendingOwner, this.worldPosition, false);
		created.setQueenChamber(this.savedQueenChamber != null ? this.savedQueenChamber : this.worldPosition.offset(0, -5, -4));
		created.setNurseryChamber(this.savedNurseryChamber != null ? this.savedNurseryChamber : this.worldPosition.offset(4, -4, 0));
		created.setFoodChamber(this.savedFoodChamber != null ? this.savedFoodChamber : this.worldPosition.offset(-4, -4, 0));
		created.setTrashChamber(this.savedTrashChamber != null ? this.savedTrashChamber : this.worldPosition.offset(0, -4, 4));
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

		// 1. First tick after chunk load / worldgen: register colony & spawn initial population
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

		// 2. Wild proximity defense: player within 1 block of mound triggers wild colony defense!
		if (colony.getLoyalty() == ColonyLoyalty.WILD) {
			AABB dangerZone = new AABB(pos).inflate(1.1);
			List<Player> intruders = serverLevel.getEntitiesOfClass(Player.class, dangerZone,
					p -> !p.isCreative() && !p.isSpectator() && p.isAlive());
			if (!intruders.isEmpty()) {
				Player intruder = intruders.get(0);
				ColonyManager.get(serverLevel).markPlayerHostile(colony.getId(), intruder.getUUID(), serverLevel.getGameTime(), 1200L);
				List<AntEntity> defenders = serverLevel.getEntitiesOfClass(AntEntity.class, new AABB(pos).inflate(16.0),
						a -> colony.getId().equals(a.getColonyId()) && a.getCaste() != AntCaste.ALATE_MALE);
				for (AntEntity defender : defenders) {
					defender.setTarget(intruder);
				}
			}
		}

		// 3. Life cycle tick every 10 seconds (200 ticks)
		if (be.tickCounter % 200 == 0) {
			be.tickColonyLifecycle(serverLevel, colony);
		}
	}

	private void spawnInitialColonyAnts(ServerLevel level, ColonyData colony) {
		BlockPos queenPos = colony.getQueenChamber() != null ? colony.getQueenChamber() : this.worldPosition.below(4);
		int queens = colony.getSpecies() == AntSpecies.PHARAOH
				? Math.min(3, Math.max(1, this.hillSize.tiers()))
				: 1;
		colony.setQueenCount(queens);

		for (int i = 0; i < queens; i++) {
			spawnAnt(level, colony, AntCaste.QUEEN, queenPos);
		}

		int initialWorkers = colony.getLoyalty() == ColonyLoyalty.PLAYER_ANTHILL ? 4 : this.hillSize.initialWorkers();
		int initialSoldiers = colony.getLoyalty() == ColonyLoyalty.PLAYER_ANTHILL ? 1 : this.hillSize.initialSoldiers();

		for (int i = 0; i < initialWorkers; i++) {
			BlockPos spawnPos = switch (i % 3) {
				case 0 -> this.worldPosition.above();
				case 1 -> colony.getNurseryChamber() != null ? colony.getNurseryChamber() : this.worldPosition.above();
				default -> colony.getFoodChamber() != null ? colony.getFoodChamber() : this.worldPosition.above();
			};
			spawnAnt(level, colony, AntCaste.WORKER, spawnPos);
		}
		for (int i = 0; i < initialSoldiers; i++) {
			BlockPos spawnPos = (i % 2 == 0) ? this.worldPosition.above() : queenPos;
			spawnAnt(level, colony, AntCaste.SOLDIER, spawnPos);
		}
	}

	private void tickColonyLifecycle(ServerLevel level, ColonyData colony) {
		List<AntEntity> livingAnts = level.getEntitiesOfClass(AntEntity.class, new AABB(this.worldPosition).inflate(32.0),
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

		int maxCap = (colony.getSpecies() == AntSpecies.PHARAOH ? 12 : 9) + this.hillSize.tiers() * 5;
		if (colony.getPupae() > 0 && (workers + soldiers) < maxCap && level.random.nextFloat() < 0.5f) {
			colony.setPupae(colony.getPupae() - 1);
			AntCaste hatchCaste = (level.random.nextFloat() < 0.28f) ? AntCaste.SOLDIER : AntCaste.WORKER;
			BlockPos nursery = colony.getNurseryChamber() != null ? colony.getNurseryChamber() : this.worldPosition.above();
			spawnAnt(level, colony, hatchCaste, nursery);
			colony.setTrashLevel(colony.getTrashLevel() + 1);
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

	private void spawnAnt(ServerLevel level, ColonyData colony, AntCaste caste, BlockPos pos) {
		AntEntity ant = ModEntities.ANT.create(level);
		if (ant == null) {
			return;
		}
		double ox = (level.random.nextDouble() - 0.5) * 0.6;
		double oz = (level.random.nextDouble() - 0.5) * 0.6;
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
		tag.putBoolean("Initialized", this.initialized);
	}

	@Override
	protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.loadAdditional(tag, registries);
		this.colonyId = tag.hasUUID("ColonyId") ? tag.getUUID("ColonyId") : null;
		this.pendingLoyalty = ColonyLoyalty.byId(tag.getString("PendingLoyalty"));
		this.pendingOwner = tag.hasUUID("PendingOwner") ? tag.getUUID("PendingOwner") : null;
		this.hillSize = AntHillSize.byId(tag.getString("HillSize"));
		this.roomCount = tag.contains("RoomCount") ? tag.getInt("RoomCount") : 6;
		if (tag.contains("QueenChamber")) this.savedQueenChamber = BlockPos.of(tag.getLong("QueenChamber"));
		if (tag.contains("NurseryChamber")) this.savedNurseryChamber = BlockPos.of(tag.getLong("NurseryChamber"));
		if (tag.contains("FoodChamber")) this.savedFoodChamber = BlockPos.of(tag.getLong("FoodChamber"));
		if (tag.contains("TrashChamber")) this.savedTrashChamber = BlockPos.of(tag.getLong("TrashChamber"));
		this.initialized = tag.getBoolean("Initialized");
	}
}
