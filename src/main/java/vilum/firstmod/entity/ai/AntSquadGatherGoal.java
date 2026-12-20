package vilum.firstmod.entity.ai;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;
import vilum.firstmod.block.entity.FormicariumBlockEntity;
import vilum.firstmod.block.entity.ImperialLarvaBlockEntity;
import vilum.firstmod.colony.AntSpecies;
import vilum.firstmod.colony.ColonyData;
import vilum.firstmod.colony.ColonyLoyalty;
import vilum.firstmod.colony.ColonyManager;
import vilum.firstmod.colony.SquadMode;
import vilum.firstmod.entity.AntEntity;

import java.util.EnumSet;
import java.util.List;

/**
 * Formicarium Gather Squad AI (Workers only!):
 * - If the player designated a Work Zone via the Pheromone Wand, workers travel to that zone and
 *   collect dropped items + harvest mature crops, flowers, berries, mushrooms, seeds, and leaves STRICTLY inside it!
 * - Otherwise operates within a 16-block radius around the Formicarium.
 */
public class AntSquadGatherGoal extends Goal {
	private final AntEntity ant;
	private ItemEntity targetItem;
	private BlockPos targetHarvestPos;
	private BlockPos targetLarvaPos;
	private int larvaSearchCooldown = 0;
	private int searchCooldown = 0;
	private int depositCooldown = 0;

	public AntSquadGatherGoal(AntEntity ant) {
		this.ant = ant;
		this.setFlags(EnumSet.of(Goal.Flag.MOVE));
	}

	@Override
	public boolean canUse() {
		return ant.getLoyalty() == ColonyLoyalty.FORMICARIUM
				&& ant.getSquadMode() == SquadMode.GATHER
				&& ant.getHomePos() != null;
	}

	@Override
	public boolean canContinueToUse() {
		return canUse();
	}

	@Override
	public void tick() {
		if (!(ant.level() instanceof ServerLevel serverLevel)) {
			return;
		}
		BlockPos home = ant.getHomePos();
		if (home == null) {
			return;
		}

		ColonyData colony = ant.getColony(serverLevel);
		boolean hasZone = colony != null && colony.hasWorkZone();

		// 0. Priority: Tend any Imperial Larva placed inside our Work Zone (or within 16 blocks if no zone is set)!
		if (this.targetLarvaPos != null) {
			if (!(serverLevel.getBlockEntity(this.targetLarvaPos) instanceof ImperialLarvaBlockEntity larvaBe)
					|| !larvaBe.needsCare()
					|| (hasZone && !colony.isInsideWorkZone(this.targetLarvaPos))) {
				this.targetLarvaPos = null;
			}
		}
		if (this.targetLarvaPos == null && this.larvaSearchCooldown <= 0) {
			this.larvaSearchCooldown = 25;
			this.targetLarvaPos = hasZone
					? findImperialLarvaInZone(serverLevel, colony.getWorkZoneMin(), colony.getWorkZoneMax())
					: findImperialLarvaAroundHome(serverLevel, home);
		} else if (this.larvaSearchCooldown > 0) {
			this.larvaSearchCooldown--;
		}

		// If worker is carrying food specifically for the Imperial Larva, deliver it directly!
		if (ant.isCarryingLarvaFood()) {
			if (this.targetLarvaPos != null
					&& serverLevel.getBlockEntity(this.targetLarvaPos) instanceof ImperialLarvaBlockEntity larvaBe
					&& !larvaBe.isHatching()) {
				if (ant.blockPosition().distSqr(this.targetLarvaPos) <= 4.5) {
					larvaBe.receiveWorkerCare(serverLevel, home);
					ant.setCarryingItem(ItemStack.EMPTY);
					ant.setCarryingLarvaFood(false);
					this.targetLarvaPos = null;
				} else if (ant.getNavigation().isDone()) {
					ant.getNavigation().moveTo(
							this.targetLarvaPos.getX() + 0.5, this.targetLarvaPos.getY() + 0.25, this.targetLarvaPos.getZ() + 0.5, 1.25);
				}
				return;
			} else {
				// Larva finished or removed mid-trip -> refund food to colony and clear sample
				if (colony != null) {
					colony.addFood(6);
					ColonyManager.get(serverLevel).setDirty();
				}
				ant.setCarryingItem(ItemStack.EMPTY);
				ant.setCarryingLarvaFood(false);
			}
		}

		// If an Imperial Larva needs care and worker is empty-handed, go fetch colony food from the Formicarium!
		if (this.targetLarvaPos != null && ant.getCarryingItem().isEmpty() && colony != null && colony.getFoodStored() >= 10) {
			if (ant.blockPosition().distSqr(home) <= 4.5) {
				colony.addFood(-6);
				ColonyManager.get(serverLevel).setDirty();
				ant.setCarryingItem(colony.getSpecies().createLarvaCareFoodSample());
				ant.setCarryingLarvaFood(true);
				ant.playSound(SoundEvents.ITEM_PICKUP, 0.25f, 1.4f);
				ant.getNavigation().moveTo(
						this.targetLarvaPos.getX() + 0.5, this.targetLarvaPos.getY() + 0.25, this.targetLarvaPos.getZ() + 0.5, 1.25);
			} else if (ant.getNavigation().isDone()) {
				ant.getNavigation().moveTo(home.getX() + 0.5, home.getY() + 0.5, home.getZ() + 0.5, 1.25);
			}
			return;
		}

		// 1. Return carried item to linked storage chest (within 16 blocks of Formicarium)
		if (!ant.getCarryingItem().isEmpty()) {
			if (!(serverLevel.getBlockEntity(home) instanceof FormicariumBlockEntity formicarium)) {
				ant.spawnAtLocation(ant.getCarryingItem());
				ant.setCarryingItem(ItemStack.EMPTY);
				return;
			}
			BlockPos chestPos = formicarium.getValidStorageChestPos(serverLevel);
			if (chestPos != null) {
				if (ant.blockPosition().distSqr(chestPos) <= 4.5) {
					if (this.depositCooldown > 0) {
						this.depositCooldown--;
						return;
					}
					int beforeCount = ant.getCarryingItem().getCount();
					ItemStack remainder = formicarium.depositGatheredItem(serverLevel, ant.getCarryingItem());
					if (remainder.getCount() < beforeCount) {
						ant.setCarryingItem(remainder);
						ant.playSound(SoundEvents.ITEM_PICKUP, 0.25f, 1.5f);
					} else {
						// Chest is full — wait briefly before retrying
						this.depositCooldown = 40;
					}
				} else if (ant.getNavigation().isDone()) {
					ant.getNavigation().moveTo(chestPos.getX() + 0.5, chestPos.getY() + 0.5, chestPos.getZ() + 0.5, 1.25);
				}
			} else {
				// No storage chest bound yet — wait near the Formicarium until player links one
				if (ant.blockPosition().distSqr(home) > 6.25 && ant.getNavigation().isDone()) {
					ant.getNavigation().moveTo(home.getX() + 0.5, home.getY() + 0.5, home.getZ() + 0.5, 1.15);
				}
			}
			return;
		}

		Item filterItem = resolveFilterItem(colony);

		// 2. Search for matching dropped items (strictly inside Work Zone if set!)
		if (this.targetItem == null || !this.targetItem.isAlive()
				|| (hasZone && !colony.isInsideWorkZone(this.targetItem.blockPosition()))) {
			AABB searchBox = hasZone
					? new AABB(colony.getWorkZoneMin().getX(), colony.getWorkZoneMin().getY(), colony.getWorkZoneMin().getZ(),
					colony.getWorkZoneMax().getX() + 1, colony.getWorkZoneMax().getY() + 1, colony.getWorkZoneMax().getZ() + 1)
					: ant.getBoundingBox().inflate(20.0);
			List<ItemEntity> drops = serverLevel.getEntitiesOfClass(
					ItemEntity.class,
					searchBox,
					e -> e.isAlive() && !e.getItem().isEmpty() && matchesFilter(e.getItem(), filterItem)
			);
			this.targetItem = drops.isEmpty() ? null : drops.get(0);
		}
		if (this.targetItem != null) {
			if (ant.distanceToSqr(this.targetItem) <= 2.5) {
				ItemStack taken = this.targetItem.getItem().split(Math.min(4, this.targetItem.getItem().getCount()));
				if (this.targetItem.getItem().isEmpty()) {
					this.targetItem.discard();
				}
				ant.setCarryingItem(taken);
				this.targetItem = null;
				return;
			}
			if (ant.getNavigation().isDone()) {
				ant.getNavigation().moveTo(this.targetItem, 1.2);
			}
			return;
		}

		// 3. Search for harvestable plants/crops/berries/mushrooms/flowers/leaves (strictly inside Work Zone if set!)
		if (this.targetHarvestPos != null) {
			if (!isHarvestable(serverLevel.getBlockState(this.targetHarvestPos), filterItem)
					|| (hasZone && !colony.isInsideWorkZone(this.targetHarvestPos))) {
				this.targetHarvestPos = null;
			}
		}
		if (this.targetHarvestPos == null && this.searchCooldown <= 0) {
			this.searchCooldown = 20;
			this.targetHarvestPos = hasZone
					? findHarvestableInZone(serverLevel, colony.getWorkZoneMin(), colony.getWorkZoneMax(), filterItem)
					: findHarvestableAroundHome(serverLevel, home, filterItem);
		} else if (this.searchCooldown > 0) {
			this.searchCooldown--;
		}

		if (this.targetHarvestPos != null) {
			if (ant.blockPosition().distSqr(this.targetHarvestPos) <= 4.5) {
				ItemStack harvested = performHarvest(serverLevel, this.targetHarvestPos, filterItem);
				if (!harvested.isEmpty()) {
					ant.setCarryingItem(harvested);
				}
				this.targetHarvestPos = null;
			} else if (ant.getNavigation().isDone()) {
				ant.getNavigation().moveTo(this.targetHarvestPos.getX() + 0.5, this.targetHarvestPos.getY(), this.targetHarvestPos.getZ() + 0.5, 1.2);
			}
			return;
		}

		// 4. If a Work Zone is set and worker is outside it, walk straight to the Work Zone!
		if (hasZone && !colony.isInsideWorkZone(ant.blockPosition())) {
			BlockPos zoneCenter = colony.getWorkZoneCenter();
			if (zoneCenter != null && ant.getNavigation().isDone()) {
				ant.getNavigation().moveTo(zoneCenter.getX() + 0.5, zoneCenter.getY(), zoneCenter.getZ() + 0.5, 1.15);
			}
		} else if (!hasZone && ant.blockPosition().distSqr(home) > 256.0 && ant.getNavigation().isDone()) {
			ant.getNavigation().moveTo(home.getX() + 0.5, home.getY() + 0.5, home.getZ() + 0.5, 1.0);
		}
	}

	@Nullable
	private Item resolveFilterItem(@Nullable ColonyData colony) {
		if (colony == null || colony.getGatherTargetItem() == null) {
			return null;
		}
		ResourceLocation id = colony.getGatherTargetItem();
		return BuiltInRegistries.ITEM.containsKey(id) ? BuiltInRegistries.ITEM.get(id) : null;
	}

	private boolean matchesFilter(ItemStack stack, @Nullable Item filterItem) {
		return filterItem == null || stack.is(filterItem);
	}

	private boolean isHarvestable(BlockState state, @Nullable Item filterItem) {
		Block block = state.getBlock();
		if (block instanceof CropBlock crop && crop.isMaxAge(state)) {
			return filterItem == null || blockMatchesExpectedDrop(block, filterItem);
		}
		if (block instanceof SweetBerryBushBlock && state.getValue(SweetBerryBushBlock.AGE) >= 2) {
			return filterItem == null || filterItem == Items.SWEET_BERRIES;
		}
		if (state.is(BlockTags.FLOWERS) || block == Blocks.BROWN_MUSHROOM || block == Blocks.RED_MUSHROOM) {
			return filterItem == null || block.asItem() == filterItem;
		}
		if ((block == Blocks.SHORT_GRASS || block == Blocks.TALL_GRASS) && (filterItem == null || filterItem == Items.WHEAT_SEEDS)) {
			return true;
		}
		if (state.is(BlockTags.LEAVES)) {
			if (filterItem != null) {
				return block.asItem() == filterItem;
			}
			return ant.getSpecies() == AntSpecies.LEAFCUTTER;
		}
		return false;
	}

	private boolean blockMatchesExpectedDrop(Block block, Item filterItem) {
		if (block == Blocks.WHEAT) return filterItem == Items.WHEAT || filterItem == Items.WHEAT_SEEDS;
		if (block == Blocks.CARROTS) return filterItem == Items.CARROT;
		if (block == Blocks.POTATOES) return filterItem == Items.POTATO;
		if (block == Blocks.BEETROOTS) return filterItem == Items.BEETROOT || filterItem == Items.BEETROOT_SEEDS;
		return block.asItem() == filterItem;
	}

	private ItemStack performHarvest(ServerLevel level, BlockPos pos, @Nullable Item filterItem) {
		BlockState state = level.getBlockState(pos);
		Block block = state.getBlock();

		if (block instanceof CropBlock crop && crop.isMaxAge(state)) {
			List<ItemStack> drops = Block.getDrops(state, level, pos, null, ant, ItemStack.EMPTY);
			level.setBlock(pos, crop.getStateForAge(0), Block.UPDATE_ALL);
			ant.playSound(SoundEvents.CROP_BREAK, 0.35f, 1.3f);
			ItemStack carry = ItemStack.EMPTY;
			for (ItemStack drop : drops) {
				if (carry.isEmpty() && matchesFilter(drop, filterItem)) {
					carry = drop.copy();
				} else if (!drop.isEmpty()) {
					Block.popResource(level, pos, drop);
				}
			}
			return carry.isEmpty() && !drops.isEmpty() ? drops.get(0) : carry;
		}

		if (block instanceof SweetBerryBushBlock && state.getValue(SweetBerryBushBlock.AGE) >= 2) {
			int count = state.getValue(SweetBerryBushBlock.AGE) == 3 ? 2 : 1;
			level.setBlock(pos, state.setValue(SweetBerryBushBlock.AGE, 1), Block.UPDATE_ALL);
			ant.playSound(SoundEvents.SWEET_BERRY_BUSH_PICK_BERRIES, 0.4f, 1.2f);
			return new ItemStack(Items.SWEET_BERRIES, count);
		}

		if (state.is(BlockTags.FLOWERS) || block == Blocks.BROWN_MUSHROOM || block == Blocks.RED_MUSHROOM) {
			ItemStack stack = new ItemStack(block.asItem());
			level.destroyBlock(pos, false);
			return stack;
		}

		if (block == Blocks.SHORT_GRASS || block == Blocks.TALL_GRASS) {
			level.destroyBlock(pos, false);
			return new ItemStack(Items.WHEAT_SEEDS);
		}

		if (state.is(BlockTags.LEAVES)) {
			ItemStack stack = new ItemStack(block.asItem());
			level.destroyBlock(pos, false);
			return stack;
		}
		return ItemStack.EMPTY;
	}

	@Nullable
	private BlockPos findHarvestableInZone(ServerLevel level, BlockPos min, BlockPos max, @Nullable Item filterItem) {
		BlockPos best = null;
		double bestDist = Double.MAX_VALUE;
		int spanX = max.getX() - min.getX() + 1;
		int spanY = max.getY() - min.getY() + 1;
		int spanZ = max.getZ() - min.getZ() + 1;

		// If zone volume is compact, scan thoroughly; otherwise sample densely across the zone
		if (spanX * spanZ <= 256) {
			for (int x = min.getX(); x <= max.getX(); x++) {
				for (int z = min.getZ(); z <= max.getZ(); z++) {
					for (int y = min.getY(); y <= max.getY(); y++) {
						BlockPos pos = new BlockPos(x, y, z);
						if (isHarvestable(level.getBlockState(pos), filterItem)) {
							double d = ant.blockPosition().distSqr(pos);
							if (d < bestDist) {
								bestDist = d;
								best = pos;
							}
						}
					}
				}
			}
			return best;
		}

		for (int i = 0; i < 80; i++) {
			int x = min.getX() + level.random.nextInt(spanX);
			int y = min.getY() + level.random.nextInt(spanY);
			int z = min.getZ() + level.random.nextInt(spanZ);
			BlockPos pos = new BlockPos(x, y, z);
			if (isHarvestable(level.getBlockState(pos), filterItem)) {
				double d = ant.blockPosition().distSqr(pos);
				if (d < bestDist) {
					bestDist = d;
					best = pos;
				}
			}
		}
		return best;
	}

	@Nullable
	private BlockPos findHarvestableAroundHome(ServerLevel level, BlockPos center, @Nullable Item filterItem) {
		BlockPos best = null;
		double bestDist = Double.MAX_VALUE;
		for (int i = 0; i < 48; i++) {
			int dx = level.random.nextInt(33) - 16;
			int dy = level.random.nextInt(9) - 3;
			int dz = level.random.nextInt(33) - 16;
			BlockPos pos = center.offset(dx, dy, dz);
			if (isHarvestable(level.getBlockState(pos), filterItem)) {
				double d = ant.blockPosition().distSqr(pos);
				if (d < bestDist) {
					bestDist = d;
					best = pos;
				}
			}
		}
		return best;
	}

	@Nullable
	private BlockPos findImperialLarvaInZone(ServerLevel level, BlockPos min, BlockPos max) {
		BlockPos best = null;
		double bestDist = Double.MAX_VALUE;
		int minChunkX = min.getX() >> 4;
		int maxChunkX = max.getX() >> 4;
		int minChunkZ = min.getZ() >> 4;
		int maxChunkZ = max.getZ() >> 4;
		for (int cx = minChunkX; cx <= maxChunkX; cx++) {
			for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
				if (!level.hasChunk(cx, cz)) {
					continue;
				}
				var chunk = level.getChunk(cx, cz);
				for (var be : chunk.getBlockEntities().values()) {
					if (be instanceof ImperialLarvaBlockEntity larvaBe && larvaBe.needsCare()) {
						BlockPos pos = larvaBe.getBlockPos();
						if (pos.getX() >= min.getX() && pos.getX() <= max.getX()
								&& pos.getY() >= min.getY() && pos.getY() <= max.getY()
								&& pos.getZ() >= min.getZ() && pos.getZ() <= max.getZ()) {
							double d = ant.blockPosition().distSqr(pos);
							if (d < bestDist) {
								bestDist = d;
								best = pos;
							}
						}
					}
				}
			}
		}
		return best;
	}

	@Nullable
	private BlockPos findImperialLarvaAroundHome(ServerLevel level, BlockPos center) {
		return findImperialLarvaInZone(level, center.offset(-16, -4, -16), center.offset(16, 6, 16));
	}
}
