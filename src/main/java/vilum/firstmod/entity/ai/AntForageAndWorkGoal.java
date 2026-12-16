package vilum.firstmod.entity.ai;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import vilum.firstmod.colony.AntCaste;
import vilum.firstmod.colony.AntSpecies;
import vilum.firstmod.colony.ColonyData;
import vilum.firstmod.colony.ColonyLoyalty;
import vilum.firstmod.colony.ColonyManager;
import vilum.firstmod.entity.AntEntity;
import vilum.firstmod.block.AntBroodBlock;
import vilum.firstmod.block.AntEntranceBlock;
import vilum.firstmod.block.entity.AntMoundBlockEntity;
import vilum.firstmod.registry.ModBlocks;

import java.util.EnumSet;
import java.util.List;

/**
 * Natural worker & soldier colony behavior for wild and player-founded anthills:
 * - Foragers gather species-preferred food (Harvesters -> seeds, Leafcutters -> leaves for fungus gardens, Pharaohs -> meat/sugar/berries)
 * - Nurses tend AntBroodBlock in the Nursery chamber
 * - Cleaners visit the Trash chamber
 */
public class AntForageAndWorkGoal extends Goal {
	private final AntEntity ant;
	private BlockPos targetBlock;
	private ItemEntity targetItem;
	private int cooldown = 0;

	public AntForageAndWorkGoal(AntEntity ant) {
		this.ant = ant;
		this.setFlags(EnumSet.of(Goal.Flag.MOVE));
	}

	@Override
	public boolean canUse() {
		if (ant.getLoyalty() == ColonyLoyalty.FORMICARIUM) {
			return false;
		}
		if (ant.getCaste() != AntCaste.WORKER || ant.getTarget() != null) {
			return false;
		}
		if (this.cooldown > 0) {
			this.cooldown--;
			return false;
		}
		return ant.getHomePos() != null;
	}

	@Override
	public boolean canContinueToUse() {
		return ant.getLoyalty() != ColonyLoyalty.FORMICARIUM && ant.getCaste() == AntCaste.WORKER && ant.getTarget() == null;
	}

	@Override
	public void tick() {
		if (!(ant.level() instanceof ServerLevel serverLevel)) {
			return;
		}
		ColonyData colony = ant.getColony(serverLevel);
		BlockPos home = colony != null ? colony.getHomePos() : ant.getHomePos();
		if (home == null) {
			return;
		}

		// 1. If carrying food, bring it back to the Food / Fungus chamber!
		if (!ant.getCarryingItem().isEmpty()) {
			BlockPos dropoff = (colony != null && colony.getFoodChamber() != null) ? colony.getFoodChamber() : home;
			if (ant.blockPosition().distSqr(dropoff) <= 4.0) {
				ItemStack stack = ant.getCarryingItem();
				if (colony != null) {
					int foodVal = Math.max(10, ant.getSpecies().getFoodValue(stack));
					colony.addFood(foodVal);
					if (ant.getSpecies() == AntSpecies.LEAFCUTTER) {
						colony.addFungus(foodVal);
						serverLevel.sendParticles(ParticleTypes.HAPPY_VILLAGER,
								dropoff.getX() + 0.5, dropoff.getY() + 0.5, dropoff.getZ() + 0.5, 2, 0.2, 0.2, 0.2, 0.01);
					}
					ColonyManager.get(serverLevel).setDirty();
				}
				ant.setCarryingItem(ItemStack.EMPTY);
				this.cooldown = 40;
			} else if (ant.getNavigation().isDone()) {
				moveToWithEntranceFallback(serverLevel, home, dropoff.getX() + 0.5, dropoff.getY() + 0.5, dropoff.getZ() + 0.5, 1.0);
			}
			return;
		}

		// 2. Role-specific behavior
		int role = ant.getRole();
		if (role == AntEntity.ROLE_NURSE && colony != null && colony.getNurseryChamber() != null) {
			tickNurse(serverLevel, colony, colony.getNurseryChamber());
			return;
		}
		if (role == AntEntity.ROLE_CLEANER && colony != null && colony.getTrashChamber() != null) {
			tickCleaner(serverLevel, colony, colony.getTrashChamber());
			return;
		}

		// 3. Forager behavior
		tickForager(serverLevel, home);
	}

	private void tickNurse(ServerLevel level, ColonyData colony, BlockPos nursery) {
		if (ant.blockPosition().distSqr(nursery) > 4.0) {
			if (ant.getNavigation().isDone()) {
				ant.getNavigation().moveTo(nursery.getX() + 0.5, nursery.getY() + 0.5, nursery.getZ() + 0.5, 0.9);
			}
			return;
		}
		// Tend nearby brood block
		for (BlockPos pos : BlockPos.betweenClosed(nursery.offset(-1, -1, -1), nursery.offset(1, 1, 1))) {
			BlockState state = level.getBlockState(pos);
			if (state.is(ModBlocks.ANT_BROOD) && colony.getFoodStored() >= 10) {
				int stage = state.getValue(AntBroodBlock.STAGE);
				if (stage < 2 && level.random.nextInt(80) == 0) {
					level.setBlock(pos, state.setValue(AntBroodBlock.STAGE, stage + 1), Block.UPDATE_ALL);
					colony.addFood(-5);
					ColonyManager.get(level).setDirty();
					level.sendParticles(ParticleTypes.HAPPY_VILLAGER, pos.getX() + 0.5, pos.getY() + 0.3, pos.getZ() + 0.5, 2, 0.15, 0.1, 0.15, 0.01);
				}
				break;
			}
		}
		this.cooldown = 60;
	}

	private void tickCleaner(ServerLevel level, ColonyData colony, BlockPos trashPos) {
		if (ant.blockPosition().distSqr(trashPos) > 4.0) {
			if (ant.getNavigation().isDone()) {
				ant.getNavigation().moveTo(trashPos.getX() + 0.5, trashPos.getY() + 0.5, trashPos.getZ() + 0.5, 0.9);
			}
			return;
		}
		if (colony.getTrashLevel() > 0 && level.random.nextInt(40) == 0) {
			colony.setTrashLevel(colony.getTrashLevel() - 1);
			ColonyManager.get(level).setDirty();
		}
		this.cooldown = 80;
	}

	private void tickForager(ServerLevel level, BlockPos home) {
		// Look for dropped food item first
		if (this.targetItem == null || !this.targetItem.isAlive()) {
			List<ItemEntity> items = level.getEntitiesOfClass(
					ItemEntity.class,
					ant.getBoundingBox().inflate(10.0),
					e -> e.isAlive() && ant.getSpecies().isPreferredFood(e.getItem())
			);
			this.targetItem = items.isEmpty() ? null : items.get(0);
		}
		if (this.targetItem != null) {
			if (ant.distanceToSqr(this.targetItem) <= 2.25) {
				ItemStack one = this.targetItem.getItem().split(1);
				if (this.targetItem.getItem().isEmpty()) {
					this.targetItem.discard();
				}
				ant.setCarryingItem(one);
				this.targetItem = null;
				return;
			}
			if (ant.getNavigation().isDone()) {
				if (!ant.getNavigation().moveTo(this.targetItem, 1.05)) {
					routeViaOpenEntrance(level, home, 1.05);
				}
			}
			return;
		}

		// Leafcutters snip leaf blocks in the jungle!
		if (ant.getSpecies() == AntSpecies.LEAFCUTTER) {
			if (this.targetBlock == null || !level.getBlockState(this.targetBlock).is(BlockTags.LEAVES)) {
				this.targetBlock = findNearbyBlock(level, home, 12, state -> state.is(BlockTags.LEAVES));
			}
			if (this.targetBlock != null) {
				if (ant.blockPosition().distSqr(this.targetBlock) <= 5.0) {
					BlockState leafState = level.getBlockState(this.targetBlock);
					ItemStack leafStack = new ItemStack(leafState.getBlock().asItem());
					if (leafStack.isEmpty()) {
						leafStack = new ItemStack(Items.JUNGLE_LEAVES);
					}
					ant.setCarryingItem(leafStack);
					ant.playSound(SoundEvents.SHEEP_SHEAR, 0.25f, 1.6f);
					// Occasionally actually trim 1 leaf block so leafcutters visibly cut foliage without deforestation
					if (level.random.nextInt(8) == 0) {
						level.destroyBlock(this.targetBlock, false);
					}
					this.targetBlock = null;
				} else if (ant.getNavigation().isDone()) {
					moveToWithEntranceFallback(level, home, this.targetBlock.getX() + 0.5, this.targetBlock.getY(), this.targetBlock.getZ() + 0.5, 1.0);
				}
				return;
			}
		}

		// Harvesters gather seeds from short grass / flowers occasionally
		if (ant.getSpecies() == AntSpecies.HARVESTER) {
			if (this.targetBlock == null) {
				this.targetBlock = findNearbyBlock(level, home, 10,
						state -> state.is(net.minecraft.world.level.block.Blocks.SHORT_GRASS)
								|| state.is(net.minecraft.world.level.block.Blocks.TALL_GRASS));
			}
			if (this.targetBlock != null) {
				if (ant.blockPosition().distSqr(this.targetBlock) <= 4.0) {
					ant.setCarryingItem(new ItemStack(Items.WHEAT_SEEDS));
					this.targetBlock = null;
				} else if (ant.getNavigation().isDone()) {
					moveToWithEntranceFallback(level, home, this.targetBlock.getX() + 0.5, this.targetBlock.getY(), this.targetBlock.getZ() + 0.5, 1.0);
				}
				return;
			}
		}

		// Otherwise patrol near home
		if (ant.blockPosition().distSqr(home) > 256.0 && ant.getNavigation().isDone()) {
			ant.getNavigation().moveTo(home.getX() + 0.5, home.getY() + 0.5, home.getZ() + 0.5, 1.0);
		}
		this.cooldown = 40;
	}

	private void moveToWithEntranceFallback(ServerLevel level, BlockPos home, double x, double y, double z, double speed) {
		if (!ant.getNavigation().moveTo(x, y, z, speed)) {
			routeViaOpenEntrance(level, home, speed);
		}
	}

	private void routeViaOpenEntrance(ServerLevel level, BlockPos home, double speed) {
		if (!(level.getBlockEntity(home) instanceof AntMoundBlockEntity moundBe)) {
			return;
		}
		List<BlockPos> entrances = moundBe.getEntrancePositions();
		BlockPos best = null;
		double bestDist = Double.MAX_VALUE;
		for (BlockPos ent : entrances) {
			BlockState state = level.getBlockState(ent);
			if (state.is(ModBlocks.ANT_ENTRANCE) && state.getValue(AntEntranceBlock.OPEN)) {
				double d = ant.blockPosition().distSqr(ent);
				if (d > 2.25 && d < bestDist) {
					bestDist = d;
					best = ent;
				}
			}
		}
		if (best != null) {
			ant.getNavigation().moveTo(best.getX() + 0.5, best.getY() + 0.1, best.getZ() + 0.5, speed);
		}
	}

	private BlockPos findNearbyBlock(ServerLevel level, BlockPos center, int radius, java.util.function.Predicate<BlockState> predicate) {
		for (int attempt = 0; attempt < 24; attempt++) {
			int dx = level.random.nextInt(radius * 2 + 1) - radius;
			int dy = level.random.nextInt(7) - 2;
			int dz = level.random.nextInt(radius * 2 + 1) - radius;
			BlockPos pos = center.offset(dx, dy, dz);
			if (predicate.test(level.getBlockState(pos))) {
				return pos;
			}
		}
		return null;
	}
}
