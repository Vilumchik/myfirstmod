package vilum.firstmod.block.entity;

import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerFactory;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import vilum.firstmod.colony.AntCaste;
import vilum.firstmod.colony.AntSpecies;
import vilum.firstmod.colony.ColonyData;
import vilum.firstmod.colony.ColonyLoyalty;
import vilum.firstmod.colony.ColonyManager;
import vilum.firstmod.colony.SquadMode;
import vilum.firstmod.entity.AntEntity;
import vilum.firstmod.item.TestTubeItem;
import vilum.firstmod.menu.FormicariumMenu;
import vilum.firstmod.registry.ModBlockEntities;
import vilum.firstmod.registry.ModEntities;
import vilum.firstmod.registry.ModItems;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/**
 * Formicarium BlockEntity:
 * - Slot 0: Food input (feeds colony automatically)
 * - Slot 1: Resource filter (tells Gather Squad what item/plant to collect)
 * - Slots 2..10: Collected resources + occasional shed Chitin from mini-trash
 * - Generates Ant Antibiotics (ONLY from fed Formicariums!)
 * - Dispatches and recalls Gather & Combat Ant Squads with FORMICARIUM loyalty
 */
public class FormicariumBlockEntity extends BlockEntity implements Container, ExtendedScreenHandlerFactory<BlockPos> {
	public static final int SLOT_FOOD = 0;
	public static final int SLOT_FILTER = 1;
	public static final int CONTAINER_SIZE = 2; // 1 food + 1 filter (gathered items go into linked external chest!)
	public static final int MAX_CHEST_RADIUS = 16;

	public static final int DATA_COUNT = 17;

	private final NonNullList<ItemStack> items = NonNullList.withSize(CONTAINER_SIZE, ItemStack.EMPTY);

	@Nullable
	private UUID colonyId;
	@Nullable
	private UUID ownerUuid;
	private boolean hasColony = false;
	private AntSpecies species = AntSpecies.HARVESTER;
	private int queenCount = 0;
	private int workerCount = 0;
	private int soldierCount = 0;
	private int eggs = 0;
	private int larvae = 0;
	private int pupae = 0;
	private int foodStored = 0;
	private int fungusLevel = 0;
	private int antibioticCharge = 0;
	private SquadMode squadMode = SquadMode.IDLE;
	private boolean gatherActive = false;
	private boolean combatActive = false;
	@Nullable
	private UUID combatDispatcherUuid;
	private boolean hasWorkZone = false;
	private int workZoneSizeX = 0;
	private int workZoneSizeZ = 0;
	private boolean hasStorageChest = false;
	private int storageChestDist = 0;

	private final List<UUID> deployedAnts = new ArrayList<>();
	private int tickCounter = 0;

	public final ContainerData dataAccess = new ContainerData() {
		@Override
		public int get(int index) {
			return switch (index) {
				case 0 -> hasColony ? 1 : 0;
				case 1 -> species.ordinal();
				case 2 -> queenCount;
				case 3 -> workerCount;
				case 4 -> soldierCount;
				case 5 -> eggs;
				case 6 -> larvae;
				case 7 -> pupae;
				case 8 -> foodStored;
				case 9 -> fungusLevel;
				case 10 -> antibioticCharge;
				case 11 -> (gatherActive ? 1 : 0) | (combatActive ? 2 : 0);
				case 12 -> hasWorkZone ? 1 : 0;
				case 13 -> workZoneSizeX;
				case 14 -> workZoneSizeZ;
				case 15 -> hasStorageChest ? 1 : 0;
				case 16 -> storageChestDist;
				default -> 0;
			};
		}

		@Override
		public void set(int index, int value) {
			switch (index) {
				case 0 -> hasColony = value != 0;
				case 1 -> species = AntSpecies.byOrdinal(value);
				case 2 -> queenCount = value;
				case 3 -> workerCount = value;
				case 4 -> soldierCount = value;
				case 5 -> eggs = value;
				case 6 -> larvae = value;
				case 7 -> pupae = value;
				case 8 -> foodStored = value;
				case 9 -> fungusLevel = value;
				case 10 -> antibioticCharge = value;
				case 11 -> {
					gatherActive = (value & 1) != 0;
					combatActive = (value & 2) != 0;
				}
				case 12 -> hasWorkZone = value != 0;
				case 13 -> workZoneSizeX = value;
				case 14 -> workZoneSizeZ = value;
				case 15 -> hasStorageChest = value != 0;
				case 16 -> storageChestDist = value;
				default -> { }
			}
		}

		@Override
		public int getCount() {
			return DATA_COUNT;
		}
	};

	public FormicariumBlockEntity(BlockPos pos, BlockState state) {
		super(ModBlockEntities.FORMICARIUM, pos, state);
	}

	public boolean trySettleQueenFromTube(ServerLevel level, Player player, ItemStack tubeStack) {
		AntSpecies tubeSpecies = TestTubeItem.getQueenSpecies(tubeStack);
		if (tubeSpecies == null) {
			return false;
		}

		if (!this.hasColony) {
			ColonyData colony = ColonyManager.get(level).createColony(
					tubeSpecies, ColonyLoyalty.FORMICARIUM, player.getUUID(), this.worldPosition, true);
			colony.setQueenCount(1);
			colony.setWorkerCount(4); // Founding workers!
			colony.setSoldierCount(2); // Initial guards so combat squad works immediately!
			colony.setEggs(3);
			colony.setLarvae(2);
			colony.setFoodStored(60);
			if (tubeSpecies == AntSpecies.LEAFCUTTER) {
				colony.setFungusLevel(50);
			}
			ColonyManager.get(level).setDirty();

			this.colonyId = colony.getId();
			this.ownerUuid = player.getUUID();
			this.hasColony = true;
			syncFromColony(colony);

			if (!player.isCreative()) {
				TestTubeItem.clearQueen(tubeStack);
			}
			syncToClients();
			player.displayClientMessage(Component.translatable("message.insects.queen_settled_formicarium",
					Component.translatable(tubeSpecies.translationKey())), true);
			return true;
		}

		// Polygyny support for Pharaoh ants (up to 3 queens in one colony!)
		if (this.species == AntSpecies.PHARAOH && tubeSpecies == AntSpecies.PHARAOH && this.queenCount < this.species.maxQueens()) {
			ColonyData colony = getColony(level);
			if (colony != null) {
				colony.setQueenCount(colony.getQueenCount() + 1);
				ColonyManager.get(level).setDirty();
				syncFromColony(colony);
				TestTubeItem.clearQueen(tubeStack);
				syncToClients();
				player.displayClientMessage(Component.translatable("message.insects.extra_queen_added", this.queenCount), true);
				return true;
			}
		}

		player.displayClientMessage(Component.translatable("message.insects.formicarium_occupied"), true);
		return false;
	}

	public boolean tryExtractAntibiotic(ServerLevel level, Player player, ItemStack bottleStack) {
		if (!this.hasColony) {
			player.displayClientMessage(Component.translatable("message.insects.formicarium_empty"), true);
			return false;
		}
		if (this.antibioticCharge < 25) {
			player.displayClientMessage(Component.translatable("message.insects.antibiotic_not_ready", this.antibioticCharge), true);
			return false;
		}

		ColonyData colony = getColony(level);
		if (colony != null) {
			colony.setAntibioticCharge(colony.getAntibioticCharge() - 25);
			ColonyManager.get(level).setDirty();
			this.antibioticCharge = colony.getAntibioticCharge();
		} else {
			this.antibioticCharge -= 25;
		}

		if (!player.isCreative()) {
			bottleStack.shrink(1);
		}
		ItemStack antibiotic = new ItemStack(ModItems.ANT_ANTIBIOTIC_BOTTLE);
		if (!player.getInventory().add(antibiotic)) {
			player.drop(antibiotic, false);
		}
		syncToClients();
		player.displayClientMessage(Component.translatable("message.insects.antibiotic_collected"), true);
		return true;
	}

	public void setWorkZone(ServerLevel level, BlockPos corner1, BlockPos corner2, Player player) {
		ColonyData colony = getColony(level);
		if (colony == null) {
			return;
		}
		colony.setWorkZone(corner1, corner2);
		ColonyManager.get(level).setDirty();
		syncFromColony(colony);
		syncToClients();
		highlightWorkZone(level);
		player.displayClientMessage(Component.translatable("message.insects.zone_set",
				colony.getWorkZoneSizeX(), colony.getWorkZoneSizeZ()), true);
	}

	public void clearWorkZone(ServerLevel level, @Nullable Player player) {
		ColonyData colony = getColony(level);
		if (colony == null) {
			return;
		}
		colony.clearWorkZone();
		ColonyManager.get(level).setDirty();
		syncFromColony(colony);
		syncToClients();
		if (player != null) {
			player.displayClientMessage(Component.translatable("message.insects.zone_cleared"), true);
		}
	}

	public boolean setStorageChest(ServerLevel level, BlockPos chestPos, Player player) {
		ColonyData colony = getColony(level);
		if (colony == null) {
			return false;
		}
		double distSq = this.worldPosition.distSqr(chestPos);
		if (distSq > (double) (MAX_CHEST_RADIUS * MAX_CHEST_RADIUS)) {
			player.displayClientMessage(Component.translatable("message.insects.chest_too_far", MAX_CHEST_RADIUS), true);
			return false;
		}
		colony.setStorageChestPos(chestPos);
		ColonyManager.get(level).setDirty();
		syncFromColony(colony);
		syncToClients();
		level.sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER,
				chestPos.getX() + 0.5, chestPos.getY() + 1.0, chestPos.getZ() + 0.5,
				12, 0.35, 0.3, 0.35, 0.02);
		player.displayClientMessage(Component.translatable("message.insects.chest_bound",
				chestPos.getX(), chestPos.getY(), chestPos.getZ(), (int) Math.round(Math.sqrt(distSq))), true);
		return true;
	}

	@Nullable
	public BlockPos getValidStorageChestPos(ServerLevel level) {
		ColonyData colony = getColony(level);
		if (colony == null || !colony.hasStorageChest()) {
			return null;
		}
		BlockPos chestPos = colony.getStorageChestPos();
		if (chestPos == null) {
			return null;
		}
		if (this.worldPosition.distSqr(chestPos) > (double) (MAX_CHEST_RADIUS * MAX_CHEST_RADIUS)) {
			colony.setStorageChestPos(null);
			ColonyManager.get(level).setDirty();
			syncFromColony(colony);
			syncToClients();
			return null;
		}
		if (resolveExternalContainer(level, chestPos) == null) {
			colony.setStorageChestPos(null);
			ColonyManager.get(level).setDirty();
			syncFromColony(colony);
			syncToClients();
			return null;
		}
		return chestPos;
	}

	@Nullable
	public static Container resolveExternalContainer(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		if (state.getBlock() instanceof net.minecraft.world.level.block.ChestBlock chestBlock) {
			return net.minecraft.world.level.block.ChestBlock.getContainer(chestBlock, state, level, pos, true);
		}
		BlockEntity be = level.getBlockEntity(pos);
		if (be instanceof Container c && !(be instanceof FormicariumBlockEntity)) {
			return c;
		}
		return null;
	}

	public void highlightWorkZone(ServerLevel level) {
		ColonyData colony = getColony(level);
		if (colony == null || !colony.hasWorkZone()) {
			return;
		}
		BlockPos min = colony.getWorkZoneMin();
		BlockPos max = colony.getWorkZoneMax();
		if (min == null || max == null) {
			return;
		}
		int y = min.getY() + 3;
		for (int x = min.getX(); x <= max.getX(); x += 2) {
			level.sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER, x + 0.5, y, min.getZ() + 0.5, 1, 0, 0.2, 0, 0);
			level.sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER, x + 0.5, y, max.getZ() + 0.5, 1, 0, 0.2, 0, 0);
		}
		for (int z = min.getZ(); z <= max.getZ(); z += 2) {
			level.sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER, min.getX() + 0.5, y, z + 0.5, 1, 0, 0.2, 0, 0);
			level.sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER, max.getX() + 0.5, y, z + 0.5, 1, 0, 0.2, 0, 0);
		}
	}

	public void addFoodDirect(ServerLevel level, int amount) {
		ColonyData colony = getColony(level);
		if (colony != null) {
			colony.addFood(amount);
			if (colony.getSpecies() == AntSpecies.LEAFCUTTER) {
				colony.addFungus(amount);
			}
			ColonyManager.get(level).setDirty();
			syncFromColony(colony);
			syncToClients();
		}
	}

	public void toggleSquad(ServerLevel level, Player player, SquadMode mode) {
		if (!this.hasColony) {
			player.displayClientMessage(Component.translatable("message.insects.formicarium_empty"), true);
			return;
		}
		boolean currentlyActive = (mode == SquadMode.GATHER) ? this.gatherActive : this.combatActive;
		if (currentlyActive) {
			recallSquadByMode(level, player, mode);
			return;
		}
		dispatchSquad(level, player, mode);
	}

	public boolean isCombatActive() {
		return this.combatActive;
	}

	public boolean isCombatDispatchedBy(UUID playerUuid) {
		if (!this.combatActive) {
			return false;
		}
		if (this.combatDispatcherUuid != null) {
			return this.combatDispatcherUuid.equals(playerUuid);
		}
		return this.ownerUuid != null && this.ownerUuid.equals(playerUuid);
	}

	private boolean hasOtherActiveCombatSquad(ServerLevel level, Player player, ColonyData selfColony) {
		UUID playerUuid = player.getUUID();

		// 1. Check all live deployed combat ants owned by this player from any OTHER formicarium colony
		List<? extends AntEntity> liveOtherCombat = level.getEntities(ModEntities.ANT,
				a -> a.isAlive()
						&& a.getLoyalty() == ColonyLoyalty.FORMICARIUM
						&& a.getSquadMode() == SquadMode.COMBAT
						&& playerUuid.equals(a.getOwnerUuid())
						&& (a.getColonyId() == null || !a.getColonyId().equals(selfColony.getId())));
		if (!liveOtherCombat.isEmpty()) {
			return true;
		}

		// 2. Also check all other formicarium colonies (covers unloaded chunks!)
		for (ColonyData other : ColonyManager.get(level).getAllColonies()) {
			if (!other.isFormicarium() || other.getId().equals(selfColony.getId())) {
				continue;
			}
			BlockPos otherPos = other.getHomePos();
			if (otherPos != null && level.isLoaded(otherPos)
					&& level.getBlockEntity(otherPos) instanceof FormicariumBlockEntity otherBe) {
				if (otherBe.isCombatDispatchedBy(playerUuid)) {
					return true;
				}
			} else if (other.getSquadMode() == SquadMode.COMBAT
					&& other.getOwnerUuid() != null && other.getOwnerUuid().equals(playerUuid)) {
				return true;
			}
		}
		return false;
	}

	public void dispatchSquad(ServerLevel level, Player player, SquadMode mode) {
		if (!this.hasColony) {
			player.displayClientMessage(Component.translatable("message.insects.formicarium_empty"), true);
			return;
		}
		ColonyData colony = getColony(level);
		if (colony == null) {
			return;
		}

		// Prevent one player from dispatching combat ants from multiple Formicariums simultaneously
		if (mode == SquadMode.COMBAT && hasOtherActiveCombatSquad(level, player, colony)) {
			player.displayClientMessage(Component.translatable("message.insects.combat_already_active"), true);
			return;
		}

		// Only recall existing ants of this specific mode so Gather and Combat squads can run simultaneously!
		recallSquadByMode(level, null, mode);

		updateFilterOnColony(colony);

		int workersAvailable = colony.getWorkerCount();
		int soldiersAvailable = colony.getSoldierCount();

		int deployWorkers;
		int deploySoldiers;
		if (mode == SquadMode.GATHER) {
			// Gather squad: STRICTLY Workers only (max 5)!
			deployWorkers = Math.min(5, workersAvailable);
			deploySoldiers = 0;
			if (deployWorkers <= 0) {
				player.displayClientMessage(Component.translatable("message.insects.no_workers_to_dispatch"), true);
				return;
			}
			this.gatherActive = true;
		} else {
			// Combat squad: STRICTLY Soldiers only (max 3)!
			deploySoldiers = Math.min(3, soldiersAvailable);
			deployWorkers = 0;
			if (deploySoldiers <= 0) {
				player.displayClientMessage(Component.translatable("message.insects.no_soldiers_to_dispatch"), true);
				return;
			}
			this.combatActive = true;
			this.combatDispatcherUuid = player.getUUID();
		}

		this.squadMode = this.combatActive ? SquadMode.COMBAT : (this.gatherActive ? SquadMode.GATHER : SquadMode.IDLE);
		colony.setSquadMode(this.squadMode);

		colony.setWorkerCount(workersAvailable - deployWorkers);
		colony.setSoldierCount(soldiersAvailable - deploySoldiers);

		for (int i = 0; i < deployWorkers; i++) {
			spawnSquadAnt(level, colony, AntCaste.WORKER, mode, player.getUUID());
		}
		for (int i = 0; i < deploySoldiers; i++) {
			spawnSquadAnt(level, colony, AntCaste.SOLDIER, mode, player.getUUID());
		}

		ColonyManager.get(level).setDirty();
		syncFromColony(colony);
		syncToClients();
		player.displayClientMessage(Component.translatable("message.insects.squad_dispatched",
				deployWorkers + deploySoldiers, Component.translatable(mode.translationKey())), true);
	}

	public void recallSquadByMode(ServerLevel level, @Nullable Player player, SquadMode targetMode) {
		ColonyData colony = getColony(level);
		int returned = 0;
		Iterator<UUID> it = this.deployedAnts.iterator();
		while (it.hasNext()) {
			UUID uuid = it.next();
			Entity entity = level.getEntity(uuid);
			if (entity instanceof AntEntity ant && ant.isAlive()) {
				if (ant.getSquadMode() != targetMode) {
					continue;
				}
				// Rescue any item the ant was carrying into linked chest (or refund colony food if carrying larva food)
				if (!ant.getCarryingItem().isEmpty()) {
					if (ant.isCarryingLarvaFood()) {
						if (colony != null) {
							colony.addFood(6);
						}
						ant.setCarryingLarvaFood(false);
					} else {
						ItemStack rem = depositGatheredItem(level, ant.getCarryingItem());
						if (!rem.isEmpty()) {
							ant.spawnAtLocation(rem);
						}
					}
					ant.setCarryingItem(ItemStack.EMPTY);
				}
				if (colony != null) {
					if (ant.getCaste() == AntCaste.SOLDIER) {
						colony.setSoldierCount(colony.getSoldierCount() + 1);
					} else {
						colony.setWorkerCount(colony.getWorkerCount() + 1);
					}
				}
				ant.discard();
				returned++;
				it.remove();
			} else if (entity != null && !entity.isAlive()) {
				it.remove();
			}
		}

		if (targetMode == SquadMode.GATHER) {
			this.gatherActive = false;
		} else if (targetMode == SquadMode.COMBAT) {
			this.combatActive = false;
			this.combatDispatcherUuid = null;
		}
		this.squadMode = this.combatActive ? SquadMode.COMBAT : (this.gatherActive ? SquadMode.GATHER : SquadMode.IDLE);
		if (colony != null) {
			colony.setSquadMode(this.squadMode);
			ColonyManager.get(level).setDirty();
			syncFromColony(colony);
		}
		syncToClients();
		if (player != null) {
			player.displayClientMessage(Component.translatable("message.insects.squad_recalled", returned), true);
		}
	}

	public void recallSquad(ServerLevel level, @Nullable Player player) {
		ColonyData colony = getColony(level);
		int returned = 0;
		Iterator<UUID> it = this.deployedAnts.iterator();
		while (it.hasNext()) {
			UUID uuid = it.next();
			Entity entity = level.getEntity(uuid);
			if (entity instanceof AntEntity ant && ant.isAlive()) {
				// Rescue any item the ant was carrying into linked chest (or refund colony food if carrying larva food)
				if (!ant.getCarryingItem().isEmpty()) {
					if (ant.isCarryingLarvaFood()) {
						if (colony != null) {
							colony.addFood(6);
						}
						ant.setCarryingLarvaFood(false);
					} else {
						ItemStack rem = depositGatheredItem(level, ant.getCarryingItem());
						if (!rem.isEmpty()) {
							ant.spawnAtLocation(rem);
						}
					}
					ant.setCarryingItem(ItemStack.EMPTY);
				}
				if (colony != null) {
					if (ant.getCaste() == AntCaste.SOLDIER) {
						colony.setSoldierCount(colony.getSoldierCount() + 1);
					} else {
						colony.setWorkerCount(colony.getWorkerCount() + 1);
					}
				}
				ant.discard();
				returned++;
			}
			it.remove();
		}

		this.gatherActive = false;
		this.combatActive = false;
		this.combatDispatcherUuid = null;
		this.squadMode = SquadMode.IDLE;
		if (colony != null) {
			colony.setSquadMode(SquadMode.IDLE);
			ColonyManager.get(level).setDirty();
			syncFromColony(colony);
		}
		syncToClients();
		if (player != null) {
			player.displayClientMessage(Component.translatable("message.insects.squad_recalled", returned), true);
		}
	}

	private void spawnSquadAnt(ServerLevel level, ColonyData colony, AntCaste caste, SquadMode mode, UUID owner) {
		AntEntity ant = ModEntities.ANT.create(level);
		if (ant == null) {
			return;
		}
		double ox = (level.random.nextDouble() - 0.5) * 0.8;
		double oz = (level.random.nextDouble() - 0.5) * 0.8;
		ant.moveTo(this.worldPosition.getX() + 0.5 + ox, this.worldPosition.getY() + 1.0, this.worldPosition.getZ() + 0.5 + oz,
				level.random.nextFloat() * 360f, 0f);
		ant.configure(colony.getSpecies(), caste, ColonyLoyalty.FORMICARIUM, colony.getId(), owner, this.worldPosition);
		ant.setSquadMode(mode);
		level.addFreshEntity(ant);
		this.deployedAnts.add(ant.getUUID());
	}

	public ItemStack depositGatheredItem(ServerLevel level, ItemStack incoming) {
		if (incoming.isEmpty()) {
			return ItemStack.EMPTY;
		}
		BlockPos chestPos = getValidStorageChestPos(level);
		if (chestPos == null) {
			return incoming;
		}
		Container target = resolveExternalContainer(level, chestPos);
		if (target == null) {
			return incoming;
		}
		ItemStack remaining = incoming.copy();
		int size = target.getContainerSize();
		// First try stacking with existing items
		for (int slot = 0; slot < size; slot++) {
			ItemStack existing = target.getItem(slot);
			if (!existing.isEmpty() && ItemStack.isSameItemSameComponents(existing, remaining)
					&& target.canPlaceItem(slot, remaining)) {
				int max = Math.min(target.getMaxStackSize(), existing.getMaxStackSize());
				int canAdd = Math.min(remaining.getCount(), max - existing.getCount());
				if (canAdd > 0) {
					existing.grow(canAdd);
					remaining.shrink(canAdd);
					target.setChanged();
					if (remaining.isEmpty()) {
						return ItemStack.EMPTY;
					}
				}
			}
		}
		// Next try empty slots
		for (int slot = 0; slot < size; slot++) {
			if (target.getItem(slot).isEmpty() && target.canPlaceItem(slot, remaining)) {
				target.setItem(slot, remaining.copy());
				target.setChanged();
				return ItemStack.EMPTY;
			}
		}
		return remaining;
	}

	public static void serverTick(Level level, BlockPos pos, BlockState state, FormicariumBlockEntity be) {
		if (!(level instanceof ServerLevel serverLevel) || !be.hasColony) {
			return;
		}
		be.tickCounter++;

		ColonyData colony = be.getColony(serverLevel);
		if (colony == null) {
			return;
		}

		// Sync filter slot into colony data
		if (be.tickCounter % 20 == 0) {
			be.updateFilterOnColony(colony);
			// Consume food from Slot 0 automatically
			ItemStack foodStack = be.items.get(SLOT_FOOD);
			if (!foodStack.isEmpty() && colony.getFoodStored() < 900 && colony.getSpecies().isPreferredFood(foodStack)) {
				int val = colony.getSpecies().getFoodValue(foodStack);
				colony.addFood(val);
				if (colony.getSpecies() == AntSpecies.LEAFCUTTER) {
					colony.addFungus(val);
				}
				foodStack.shrink(1);
				be.setChanged();
			}
		}

		// Clean dead/missing deployed ants from tracker & verify linked storage chest still exists
		if (be.tickCounter % 40 == 0) {
			if (!be.deployedAnts.isEmpty()) {
				boolean anyGather = false;
				boolean anyCombat = false;
				Iterator<UUID> it = be.deployedAnts.iterator();
				while (it.hasNext()) {
					Entity e = serverLevel.getEntity(it.next());
					if (e != null && !e.isAlive()) {
						it.remove();
					} else if (e instanceof AntEntity ant) {
						if (ant.getSquadMode() == SquadMode.GATHER) anyGather = true;
						if (ant.getSquadMode() == SquadMode.COMBAT) anyCombat = true;
					} else {
						// Entity is in unloaded chunk — preserve current flags
						anyGather = anyGather || be.gatherActive;
						anyCombat = anyCombat || be.combatActive;
					}
				}
				if (be.gatherActive != anyGather || be.combatActive != anyCombat) {
					be.gatherActive = anyGather;
					be.combatActive = anyCombat;
					if (!anyCombat) be.combatDispatcherUuid = null;
					be.syncToClients();
				}
			} else if (be.gatherActive || be.combatActive) {
				be.gatherActive = false;
				be.combatActive = false;
				be.combatDispatcherUuid = null;
				be.syncToClients();
			}
			be.getValidStorageChestPos(serverLevel);
		}

		// Life cycle & antibiotic generation every 100 ticks (5 seconds); queen lays eggs every 1200 ticks (1 minute)
		if (be.tickCounter % 100 == 0) {
			boolean fed = colony.getFoodStored() >= 15;
			if (be.tickCounter % 1200 == 0 && colony.getQueenCount() > 0 && fed) {
				int layCount = colony.getQueenCount();
				if (colony.getEggs() < 16) {
					colony.setEggs(colony.getEggs() + layCount);
					colony.addFood(-4 * layCount);
				}
			}
			if (colony.getEggs() > 0 && serverLevel.random.nextFloat() < 0.55f) {
				colony.setEggs(colony.getEggs() - 1);
				colony.setLarvae(colony.getLarvae() + 1);
			}
			if (colony.getLarvae() > 0 && colony.getFoodStored() >= 10 && serverLevel.random.nextFloat() < 0.5f) {
				colony.setLarvae(colony.getLarvae() - 1);
				colony.setPupae(colony.getPupae() + 1);
				colony.addFood(-5);
			}
			if (colony.getPupae() > 0 && serverLevel.random.nextFloat() < 0.55f) {
				int totalIndoor = colony.getWorkerCount() + colony.getSoldierCount();
				if (totalIndoor < 34) {
					colony.setPupae(colony.getPupae() - 1);
					if (serverLevel.random.nextFloat() < 0.30f && colony.getSoldierCount() < 12) {
						colony.setSoldierCount(colony.getSoldierCount() + 1);
					} else {
						colony.setWorkerCount(colony.getWorkerCount() + 1);
					}
					// Occasional shed exoskeleton (Chitin) goes into linked storage chest if available!
					if (serverLevel.random.nextFloat() < 0.08f) {
						be.depositGatheredItem(serverLevel, new ItemStack(ModItems.CHITIN, 1));
					}
				}
			}

			// Antibiotic production ONLY in fed, healthy Formicariums!
			if (colony.getFoodStored() >= 20 && (colony.getWorkerCount() + be.deployedAnts.size()) >= 2) {
				if (colony.getAntibioticCharge() < 100) {
					colony.setAntibioticCharge(colony.getAntibioticCharge() + 5);
					colony.addFood(-3);
				}
			}

			ColonyManager.get(serverLevel).setDirty();
			be.syncFromColony(colony);
			be.syncToClients();
		}
	}

	private void updateFilterOnColony(ColonyData colony) {
		ItemStack filter = this.items.get(SLOT_FILTER);
		if (filter.isEmpty()) {
			colony.setGatherTargetItem(null);
		} else {
			ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(filter.getItem());
			colony.setGatherTargetItem(itemId);
		}
	}

	private void syncFromColony(ColonyData colony) {
		this.species = colony.getSpecies();
		this.queenCount = colony.getQueenCount();
		this.workerCount = colony.getWorkerCount();
		this.soldierCount = colony.getSoldierCount();
		this.eggs = colony.getEggs();
		this.larvae = colony.getLarvae();
		this.pupae = colony.getPupae();
		this.foodStored = colony.getFoodStored();
		this.fungusLevel = colony.getFungusLevel();
		this.antibioticCharge = colony.getAntibioticCharge();
		this.squadMode = colony.getSquadMode();
		this.hasWorkZone = colony.hasWorkZone();
		this.workZoneSizeX = colony.getWorkZoneSizeX();
		this.workZoneSizeZ = colony.getWorkZoneSizeZ();
		BlockPos chest = colony.getStorageChestPos();
		this.hasStorageChest = chest != null;
		this.storageChestDist = chest != null ? (int) Math.round(Math.sqrt(this.worldPosition.distSqr(chest))) : 0;
		setChanged();
	}

	private void syncToClients() {
		setChanged();
		if (this.level != null && !this.level.isClientSide) {
			this.level.sendBlockUpdated(this.worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
		}
	}

	@Nullable
	public ColonyData getColony(ServerLevel level) {
		if (this.colonyId == null) {
			return null;
		}
		return ColonyManager.get(level).getColony(this.colonyId);
	}

	public void onBroken(ServerLevel level) {
		recallSquad(level, null);
		if (this.colonyId != null) {
			ColonyManager.get(level).removeColony(this.colonyId);
		}
	}

	// Client-visible getters for BlockEntityRenderer
	public boolean hasColony() { return this.hasColony; }
	public AntSpecies getSpecies() { return this.species; }
	public int getQueenCount() { return this.queenCount; }
	public int getWorkerCount() { return this.workerCount; }
	public int getSoldierCount() { return this.soldierCount; }
	public int getEggs() { return this.eggs; }
	public int getLarvae() { return this.larvae; }
	public int getPupae() { return this.pupae; }
	public int getFoodStored() { return this.foodStored; }
	public int getFungusLevel() { return this.fungusLevel; }
	public int getAntibioticCharge() { return this.antibioticCharge; }
	public SquadMode getSquadMode() { return this.squadMode; }

	// ExtendedScreenHandlerFactory
	@Override
	public BlockPos getScreenOpeningData(ServerPlayer player) {
		return this.worldPosition;
	}

	@Override
	public Component getDisplayName() {
		return Component.translatable("block.insects.formicarium");
	}

	@Nullable
	@Override
	public AbstractContainerMenu createMenu(int syncId, Inventory playerInventory, Player player) {
		return new FormicariumMenu(syncId, playerInventory, this, this.dataAccess, this.worldPosition);
	}

	// Container implementation
	@Override
	public int getContainerSize() {
		return CONTAINER_SIZE;
	}

	@Override
	public boolean isEmpty() {
		for (ItemStack stack : this.items) {
			if (!stack.isEmpty()) return false;
		}
		return true;
	}

	@Override
	public ItemStack getItem(int slot) {
		return this.items.get(slot);
	}

	@Override
	public ItemStack removeItem(int slot, int amount) {
		ItemStack result = ContainerHelper.removeItem(this.items, slot, amount);
		if (!result.isEmpty()) {
			setChanged();
		}
		return result;
	}

	@Override
	public ItemStack removeItemNoUpdate(int slot) {
		return ContainerHelper.takeItem(this.items, slot);
	}

	@Override
	public void setItem(int slot, ItemStack stack) {
		this.items.set(slot, stack);
		stack.limitSize(getMaxStackSize(stack));
		setChanged();
	}

	@Override
	public boolean stillValid(Player player) {
		return Container.stillValidBlockEntity(this, player);
	}

	@Override
	public void clearContent() {
		this.items.clear();
	}

	// NBT & Client Sync
	@Override
	protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.saveAdditional(tag, registries);
		ContainerHelper.saveAllItems(tag, this.items, registries);
		if (this.colonyId != null) tag.putUUID("ColonyId", this.colonyId);
		if (this.ownerUuid != null) tag.putUUID("OwnerUuid", this.ownerUuid);
		tag.putBoolean("HasColony", this.hasColony);
		tag.putString("Species", this.species.id());
		tag.putInt("QueenCount", this.queenCount);
		tag.putInt("WorkerCount", this.workerCount);
		tag.putInt("SoldierCount", this.soldierCount);
		tag.putInt("Eggs", this.eggs);
		tag.putInt("Larvae", this.larvae);
		tag.putInt("Pupae", this.pupae);
		tag.putInt("FoodStored", this.foodStored);
		tag.putInt("FungusLevel", this.fungusLevel);
		tag.putInt("AntibioticCharge", this.antibioticCharge);
		tag.putString("SquadMode", this.squadMode.id());
		tag.putBoolean("GatherActive", this.gatherActive);
		tag.putBoolean("CombatActive", this.combatActive);
		if (this.combatDispatcherUuid != null) {
			tag.putUUID("CombatDispatcher", this.combatDispatcherUuid);
		}
		tag.putBoolean("HasWorkZone", this.hasWorkZone);
		tag.putInt("WorkZoneSizeX", this.workZoneSizeX);
		tag.putInt("WorkZoneSizeZ", this.workZoneSizeZ);
		tag.putBoolean("HasStorageChest", this.hasStorageChest);
		tag.putInt("StorageChestDist", this.storageChestDist);

		ListTag deployedList = new ListTag();
		for (UUID uuid : this.deployedAnts) {
			CompoundTag entry = new CompoundTag();
			entry.putUUID("Id", uuid);
			deployedList.add(entry);
		}
		tag.put("DeployedAnts", deployedList);
	}

	@Override
	protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.loadAdditional(tag, registries);
		this.items.clear();
		ContainerHelper.loadAllItems(tag, this.items, registries);
		this.colonyId = tag.hasUUID("ColonyId") ? tag.getUUID("ColonyId") : null;
		this.ownerUuid = tag.hasUUID("OwnerUuid") ? tag.getUUID("OwnerUuid") : null;
		this.hasColony = tag.getBoolean("HasColony");
		this.species = AntSpecies.byId(tag.getString("Species"));
		this.queenCount = tag.getInt("QueenCount");
		this.workerCount = tag.getInt("WorkerCount");
		this.soldierCount = tag.getInt("SoldierCount");
		this.eggs = tag.getInt("Eggs");
		this.larvae = tag.getInt("Larvae");
		this.pupae = tag.getInt("Pupae");
		this.foodStored = tag.getInt("FoodStored");
		this.fungusLevel = tag.getInt("FungusLevel");
		this.antibioticCharge = tag.getInt("AntibioticCharge");
		this.squadMode = SquadMode.byId(tag.getString("SquadMode"));
		this.gatherActive = tag.getBoolean("GatherActive");
		this.combatActive = tag.getBoolean("CombatActive");
		this.combatDispatcherUuid = tag.hasUUID("CombatDispatcher") ? tag.getUUID("CombatDispatcher") : null;
		this.hasWorkZone = tag.getBoolean("HasWorkZone");
		this.workZoneSizeX = tag.getInt("WorkZoneSizeX");
		this.workZoneSizeZ = tag.getInt("WorkZoneSizeZ");
		this.hasStorageChest = tag.getBoolean("HasStorageChest");
		this.storageChestDist = tag.getInt("StorageChestDist");

		this.deployedAnts.clear();
		ListTag deployedList = tag.getList("DeployedAnts", Tag.TAG_COMPOUND);
		for (int i = 0; i < deployedList.size(); i++) {
			CompoundTag entry = deployedList.getCompound(i);
			if (entry.hasUUID("Id")) {
				this.deployedAnts.add(entry.getUUID("Id"));
			}
		}
	}

	@Override
	public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
		CompoundTag tag = new CompoundTag();
		tag.putBoolean("HasColony", this.hasColony);
		tag.putString("Species", this.species.id());
		tag.putInt("QueenCount", this.queenCount);
		tag.putInt("WorkerCount", this.workerCount);
		tag.putInt("SoldierCount", this.soldierCount);
		tag.putInt("Eggs", this.eggs);
		tag.putInt("Larvae", this.larvae);
		tag.putInt("Pupae", this.pupae);
		tag.putInt("FoodStored", this.foodStored);
		tag.putInt("FungusLevel", this.fungusLevel);
		tag.putInt("AntibioticCharge", this.antibioticCharge);
		tag.putString("SquadMode", this.squadMode.id());
		tag.putBoolean("GatherActive", this.gatherActive);
		tag.putBoolean("CombatActive", this.combatActive);
		tag.putBoolean("HasWorkZone", this.hasWorkZone);
		tag.putInt("WorkZoneSizeX", this.workZoneSizeX);
		tag.putInt("WorkZoneSizeZ", this.workZoneSizeZ);
		tag.putBoolean("HasStorageChest", this.hasStorageChest);
		tag.putInt("StorageChestDist", this.storageChestDist);
		return tag;
	}

	@Nullable
	@Override
	public Packet<ClientGamePacketListener> getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}
}
