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

import java.util.List;
import java.util.UUID;

/**
 * Anchors a wild or player-founded outdoor anthill colony:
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
	private boolean initialized = false;
	private int tickCounter = 0;

	public AntMoundBlockEntity(BlockPos pos, BlockState state) {
		super(ModBlockEntities.ANT_MOUND, pos, state);
	}

	public void configureFounding(ColonyLoyalty loyalty, @Nullable UUID ownerUuid, @Nullable UUID existingColonyId) {
		this.pendingLoyalty = loyalty;
		this.pendingOwner = ownerUuid;
		this.colonyId = existingColonyId;
		this.initialized = existingColonyId != null;
		setChanged();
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
		// Map underground chamber positions relative to mound (matches AntHillStructureBuilder layout)
		created.setQueenChamber(this.worldPosition.offset(0, -4, 0));
		created.setNurseryChamber(this.worldPosition.offset(3, -3, 0));
		created.setFoodChamber(this.worldPosition.offset(-3, -3, 0));
		created.setTrashChamber(this.worldPosition.offset(0, -3, 3));
		created.setEggs(3);
		created.setLarvae(2);
		created.setPupae(1);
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
				List<AntEntity> defenders = serverLevel.getEntitiesOfClass(AntEntity.class, new AABB(pos).inflate(14.0),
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
		BlockPos queenPos = colony.getQueenChamber() != null ? colony.getQueenChamber() : this.worldPosition.below(3);
		int queens = colony.getSpecies() == AntSpecies.PHARAOH ? 2 : 1;
		colony.setQueenCount(queens);

		for (int i = 0; i < queens; i++) {
			spawnAnt(level, colony, AntCaste.QUEEN, queenPos);
		}

		int initialWorkers = colony.getLoyalty() == ColonyLoyalty.PLAYER_ANTHILL ? 4 : (colony.getSpecies() == AntSpecies.PHARAOH ? 9 : 6);
		int initialSoldiers = colony.getLoyalty() == ColonyLoyalty.PLAYER_ANTHILL ? 1 : 3;

		for (int i = 0; i < initialWorkers; i++) {
			BlockPos spawnPos = (i % 2 == 0) ? this.worldPosition.above() : (colony.getNurseryChamber() != null ? colony.getNurseryChamber() : this.worldPosition.above());
			spawnAnt(level, colony, AntCaste.WORKER, spawnPos);
		}
		for (int i = 0; i < initialSoldiers; i++) {
			spawnAnt(level, colony, AntCaste.SOLDIER, this.worldPosition.above());
		}
	}

	private void tickColonyLifecycle(ServerLevel level, ColonyData colony) {
		List<AntEntity> livingAnts = level.getEntitiesOfClass(AntEntity.class, new AABB(this.worldPosition).inflate(28.0),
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

		// Queen lays eggs when food is available
		if (colony.getFoodStored() >= 15 && colony.getEggs() < 12) {
			colony.setEggs(colony.getEggs() + 1);
			colony.addFood(-5);
		}
		// Advance brood stages
		if (colony.getEggs() > 0 && level.random.nextFloat() < 0.45f) {
			colony.setEggs(colony.getEggs() - 1);
			colony.setLarvae(colony.getLarvae() + 1);
		}
		if (colony.getLarvae() > 0 && colony.getFoodStored() >= 10 && level.random.nextFloat() < 0.4f) {
			colony.setLarvae(colony.getLarvae() - 1);
			colony.setPupae(colony.getPupae() + 1);
			colony.addFood(-4);
		}

		int maxCap = colony.getSpecies() == AntSpecies.PHARAOH ? 20 : 14;
		if (colony.getPupae() > 0 && (workers + soldiers) < maxCap && level.random.nextFloat() < 0.5f) {
			colony.setPupae(colony.getPupae() - 1);
			AntCaste hatchCaste = (level.random.nextFloat() < 0.25f) ? AntCaste.SOLDIER : AntCaste.WORKER;
			BlockPos nursery = colony.getNurseryChamber() != null ? colony.getNurseryChamber() : this.worldPosition.above();
			spawnAnt(level, colony, hatchCaste, nursery);
			colony.setTrashLevel(colony.getTrashLevel() + 1);
		}

		// Sync visible brood block in nursery chamber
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
		if (this.colonyId != null) {
			tag.putUUID("ColonyId", this.colonyId);
		}
		tag.putString("PendingLoyalty", this.pendingLoyalty.id());
		if (this.pendingOwner != null) {
			tag.putUUID("PendingOwner", this.pendingOwner);
		}
		tag.putBoolean("Initialized", this.initialized);
	}

	@Override
	protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.loadAdditional(tag, registries);
		this.colonyId = tag.hasUUID("ColonyId") ? tag.getUUID("ColonyId") : null;
		this.pendingLoyalty = ColonyLoyalty.byId(tag.getString("PendingLoyalty"));
		this.pendingOwner = tag.hasUUID("PendingOwner") ? tag.getUUID("PendingOwner") : null;
		this.initialized = tag.getBoolean("Initialized");
	}
}
