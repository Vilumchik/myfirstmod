package vilum.firstmod.menu;

import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import vilum.firstmod.block.entity.FormicariumBlockEntity;
import vilum.firstmod.colony.AntSpecies;
import vilum.firstmod.colony.SquadMode;
import vilum.firstmod.registry.ModMenus;

public class FormicariumMenu extends AbstractContainerMenu {
	private final Container container;
	private final ContainerData data;
	private final BlockPos blockPos;

	// Client constructor (ExtendedScreenHandlerType)
	public FormicariumMenu(int syncId, Inventory playerInventory, BlockPos pos) {
		this(syncId, playerInventory, new SimpleContainer(FormicariumBlockEntity.CONTAINER_SIZE),
				new SimpleContainerData(FormicariumBlockEntity.DATA_COUNT), pos);
	}

	// Server constructor
	public FormicariumMenu(int syncId, Inventory playerInventory, Container container, ContainerData data, BlockPos pos) {
		super(ModMenus.FORMICARIUM, syncId);
		checkContainerSize(container, FormicariumBlockEntity.CONTAINER_SIZE);
		checkContainerDataCount(data, FormicariumBlockEntity.DATA_COUNT);
		this.container = container;
		this.data = data;
		this.blockPos = pos;

		// Slot 0: Food Input (inside gypsum right bay)
		this.addSlot(new Slot(container, FormicariumBlockEntity.SLOT_FOOD, 122, 36));

		// Slot 1: Resource Gather Filter (1 item sample)
		this.addSlot(new Slot(container, FormicariumBlockEntity.SLOT_FILTER, 145, 36) {
			@Override
			public int getMaxStackSize() {
				return 1;
			}
		});

		// Player Inventory (3x9)
		for (int row = 0; row < 3; row++) {
			for (int col = 0; col < 9; col++) {
				this.addSlot(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, 132 + row * 18));
			}
		}

		// Player Hotbar (1x9)
		for (int col = 0; col < 9; col++) {
			this.addSlot(new Slot(playerInventory, col, 8 + col * 18, 190));
		}

		addDataSlots(data);
	}

	public BlockPos getBlockPos() { return this.blockPos; }
	public boolean hasColony() { return this.data.get(0) != 0; }
	public AntSpecies getSpecies() { return AntSpecies.byOrdinal(this.data.get(1)); }
	public int getQueenCount() { return this.data.get(2); }
	public int getWorkerCount() { return this.data.get(3); }
	public int getSoldierCount() { return this.data.get(4); }
	public int getEggs() { return this.data.get(5); }
	public int getLarvae() { return this.data.get(6); }
	public int getPupae() { return this.data.get(7); }
	public int getFoodStored() { return this.data.get(8); }
	public int getFungusLevel() { return this.data.get(9); }
	public int getAntibioticCharge() { return this.data.get(10); }
	public boolean isGatherActive() { return (this.data.get(11) & 1) != 0; }
	public boolean isCombatActive() { return (this.data.get(11) & 2) != 0; }
	public SquadMode getSquadMode() {
		if (isCombatActive()) return SquadMode.COMBAT;
		if (isGatherActive()) return SquadMode.GATHER;
		return SquadMode.IDLE;
	}
	public boolean hasWorkZone() { return this.data.get(12) != 0; }
	public int getWorkZoneSizeX() { return this.data.get(13); }
	public int getWorkZoneSizeZ() { return this.data.get(14); }
	public boolean hasStorageChest() { return this.data.get(15) != 0; }
	public int getStorageChestDist() { return this.data.get(16); }

	public boolean isFoodSlotEmpty() {
		return this.slots.get(FormicariumBlockEntity.SLOT_FOOD).getItem().isEmpty();
	}

	public boolean isFilterSlotEmpty() {
		return this.slots.get(FormicariumBlockEntity.SLOT_FILTER).getItem().isEmpty();
	}

	@Override
	public boolean stillValid(Player player) {
		return this.container.stillValid(player);
	}

	@Override
	public ItemStack quickMoveStack(Player player, int index) {
		ItemStack result = ItemStack.EMPTY;
		Slot slot = this.slots.get(index);
		if (slot.hasItem()) {
			ItemStack stack = slot.getItem();
			result = stack.copy();
			if (index < FormicariumBlockEntity.CONTAINER_SIZE) {
				if (!this.moveItemStackTo(stack, FormicariumBlockEntity.CONTAINER_SIZE, this.slots.size(), true)) {
					return ItemStack.EMPTY;
				}
			} else {
				// Shift-clicking from player inventory puts into Food slot first, then Filter slot
				if (!this.moveItemStackTo(stack, FormicariumBlockEntity.SLOT_FOOD, FormicariumBlockEntity.SLOT_FOOD + 1, false)) {
					if (!this.moveItemStackTo(stack, FormicariumBlockEntity.SLOT_FILTER, FormicariumBlockEntity.SLOT_FILTER + 1, false)) {
						return ItemStack.EMPTY;
					}
				}
			}
			if (stack.isEmpty()) {
				slot.setByPlayer(ItemStack.EMPTY);
			} else {
				slot.setChanged();
			}
		}
		return result;
	}
}
