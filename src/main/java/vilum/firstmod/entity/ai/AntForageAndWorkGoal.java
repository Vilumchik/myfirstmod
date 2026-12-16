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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import org.jetbrains.annotations.Nullable;
import vilum.firstmod.block.AntBroodBlock;
import vilum.firstmod.block.AntEntranceBlock;
import vilum.firstmod.block.entity.AntMoundBlockEntity;
import vilum.firstmod.colony.AntCaste;
import vilum.firstmod.colony.AntSpecies;
import vilum.firstmod.colony.ColonyData;
import vilum.firstmod.colony.ColonyLoyalty;
import vilum.firstmod.colony.ColonyManager;
import vilum.firstmod.entity.AntEntity;
import vilum.firstmod.registry.ModBlocks;

import java.util.EnumSet;
import java.util.List;

/**
 * Natural worker colony behavior for wild and player-founded anthills:
 * - Foragers gather species-preferred food (Harvesters -> seeds, Leafcutters -> leaves for fungus gardens,
 *   Pharaohs -> berries/sugar/flowers/meat).
 * - Nurses tend AntBroodBlock in the Nursery chamber.
 * - Cleaners visit the Trash chamber.
 * - Strictly checks {@code path.canReach()} and uses multi-stage hub routing (solarium <-> open entrance)
 *   so workers NEVER follow unreachable partial paths into chamber corners!
 */
public class AntForageAndWorkGoal extends Goal {
	private static final int MAX_TASK_TICKS = 240;

	private final AntEntity ant;
	@Nullable
	private BlockPos targetBlock;
	@Nullable
	private ItemEntity targetItem;
	private int cooldown = 0;
	private int taskTicks = 0;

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
		return this.cooldown <= 0
				&& ant.getLoyalty() != ColonyLoyalty.FORMICARIUM
				&& ant.getCaste() == AntCaste.WORKER
				&& ant.getTarget() == null;
	}

	@Override
	public void start() {
		this.taskTicks = 0;
	}

	@Override
	public void stop() {
		this.targetBlock = null;
		this.targetItem = null;
		this.taskTicks = 0;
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
			if (ant.blockPosition().distSqr(dropoff) <= 4.5) {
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
				this.taskTicks = 0;
				this.cooldown = 50 + ant.getRandom().nextInt(30);
			} else if (ant.getNavigation().isDone()) {
				if (!moveToReachableOrViaHub(serverLevel, home, dropoff, 1.0, false)) {
					// If entrance is closed at night while outside or chamber blocked, rest briefly without corner-stalling
					this.cooldown = 50;
				}
			}
			return;
		}

		// 2. Role-specific behavior
		int role = ant.getRole();
		if (role == AntEntity.ROLE_NURSE && colony != null && colony.getNurseryChamber() != null) {
			tickNurse(serverLevel, home, colony, colony.getNurseryChamber());
			return;
		}
		if (role == AntEntity.ROLE_CLEANER && colony != null && colony.getTrashChamber() != null) {
			tickCleaner(serverLevel, home, colony, colony.getTrashChamber());
			return;
		}

		// 3. Forager behavior
		tickForager(serverLevel, home);
	}

	private void tickNurse(ServerLevel level, BlockPos home, ColonyData colony, BlockPos nursery) {
		if (ant.blockPosition().distSqr(nursery) > 4.5) {
			if (ant.getNavigation().isDone()) {
				if (!moveToReachableOrViaHub(level, home, nursery, 0.9, false)) {
					this.cooldown = 60;
				}
			}
			return;
		}
		for (BlockPos pos : BlockPos.betweenClosed(nursery.offset(-1, -1, -1), nursery.offset(1, 1, 1))) {
			BlockState state = level.getBlockState(pos);
			if (state.is(ModBlocks.ANT_BROOD) && colony.getFoodStored() >= 10) {
				int stage = state.getValue(AntBroodBlock.STAGE);
				if (stage < 2 && level.random.nextInt(40) == 0) {
					level.setBlock(pos, state.setValue(AntBroodBlock.STAGE, stage + 1), Block.UPDATE_ALL);
					colony.addFood(-5);
					ColonyManager.get(level).setDirty();
					level.sendParticles(ParticleTypes.HAPPY_VILLAGER, pos.getX() + 0.5, pos.getY() + 0.3, pos.getZ() + 0.5, 2, 0.15, 0.1, 0.15, 0.01);
				}
				break;
			}
		}
		// Release MOVE flag briefly so nurses naturally shift around the chamber instead of piling on one pixel
		this.cooldown = 60 + ant.getRandom().nextInt(40);
	}

	private void tickCleaner(ServerLevel level, BlockPos home, ColonyData colony, BlockPos trashPos) {
		if (ant.blockPosition().distSqr(trashPos) > 4.5) {
			if (ant.getNavigation().isDone()) {
				if (!moveToReachableOrViaHub(level, home, trashPos, 0.9, false)) {
					this.cooldown = 60;
				}
			}
			return;
		}
		if (colony.getTrashLevel() > 0 && level.random.nextInt(25) == 0) {
			colony.setTrashLevel(colony.getTrashLevel() - 1);
			ColonyManager.get(level).setDirty();
		}
		this.cooldown = 80 + ant.getRandom().nextInt(40);
	}

	private void tickForager(ServerLevel level, BlockPos home) {
		// Timeout stale/unreachable foraging targets so workers never loop forever
		if (this.targetItem != null || this.targetBlock != null) {
			this.taskTicks++;
			if (this.taskTicks > MAX_TASK_TICKS) {
				this.targetItem = null;
				this.targetBlock = null;
				this.taskTicks = 0;
				ant.getNavigation().stop();
				this.cooldown = 40 + ant.getRandom().nextInt(30);
				return;
			}
		}

		// If underground and all burrow entrances are closed (nighttime!), stay calm indoors instead of pushing against walls!
		boolean underground = !level.canSeeSky(ant.blockPosition()) && ant.getY() < home.getY() - 1.5;
		if (underground && !hasAnyOpenEntrance(level, home)) {
			this.targetItem = null;
			this.targetBlock = null;
			this.cooldown = 60 + ant.getRandom().nextInt(40);
			return;
		}

		// 1. Look for dropped food item nearby
		if (this.targetItem == null || !this.targetItem.isAlive()) {
			List<ItemEntity> items = level.getEntitiesOfClass(
					ItemEntity.class,
					ant.getBoundingBox().inflate(10.0),
					e -> e.isAlive() && ant.getSpecies().isPreferredFood(e.getItem())
			);
			this.targetItem = items.isEmpty() ? null : items.get(0);
			if (this.targetItem != null) {
				this.taskTicks = 0;
			}
		}
		if (this.targetItem != null) {
			if (ant.distanceToSqr(this.targetItem) <= 2.25) {
				ItemStack one = this.targetItem.getItem().split(1);
				if (this.targetItem.getItem().isEmpty()) {
					this.targetItem.discard();
				}
				ant.setCarryingItem(one);
				this.targetItem = null;
				this.taskTicks = 0;
				return;
			}
			if (ant.getNavigation().isDone()) {
				if (!moveToReachableOrViaHub(level, home, this.targetItem.blockPosition(), 1.05, true)) {
					this.targetItem = null;
					this.cooldown = 40;
				}
			}
			return;
		}

		// 2. Species-specific outdoor foraging targets
		AntSpecies species = ant.getSpecies();
		if (species == AntSpecies.LEAFCUTTER) {
			if (this.targetBlock == null || !level.getBlockState(this.targetBlock).is(BlockTags.LEAVES)) {
				this.targetBlock = findNearbyBlock(level, home, 12, state -> state.is(BlockTags.LEAVES));
				this.taskTicks = 0;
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
					if (level.random.nextInt(8) == 0) {
						level.destroyBlock(this.targetBlock, false);
					}
					this.targetBlock = null;
					this.taskTicks = 0;
				} else if (ant.getNavigation().isDone()) {
					if (!moveToReachableOrViaHub(level, home, this.targetBlock, 1.0, true)) {
						this.targetBlock = null;
						this.cooldown = 50;
					}
				}
				return;
			}
		} else if (species == AntSpecies.HARVESTER) {
			if (this.targetBlock == null) {
				this.targetBlock = findNearbyBlock(level, home, 12,
						state -> state.is(Blocks.SHORT_GRASS) || state.is(Blocks.TALL_GRASS) || state.is(BlockTags.FLOWERS));
				this.taskTicks = 0;
			}
			if (this.targetBlock != null) {
				if (ant.blockPosition().distSqr(this.targetBlock) <= 4.0) {
					ant.setCarryingItem(new ItemStack(Items.WHEAT_SEEDS));
					this.targetBlock = null;
					this.taskTicks = 0;
				} else if (ant.getNavigation().isDone()) {
					if (!moveToReachableOrViaHub(level, home, this.targetBlock, 1.0, true)) {
						this.targetBlock = null;
						this.cooldown = 50;
					}
				}
				return;
			}
		} else if (species == AntSpecies.PHARAOH) {
			if (this.targetBlock == null) {
				this.targetBlock = findNearbyBlock(level, home, 12,
						state -> state.is(Blocks.SWEET_BERRY_BUSH) || state.is(BlockTags.FLOWERS) || state.is(Blocks.SHORT_GRASS));
				this.taskTicks = 0;
			}
			if (this.targetBlock != null) {
				if (ant.blockPosition().distSqr(this.targetBlock) <= 4.0) {
					ant.setCarryingItem(new ItemStack(Items.SWEET_BERRIES));
					this.targetBlock = null;
					this.taskTicks = 0;
				} else if (ant.getNavigation().isDone()) {
					if (!moveToReachableOrViaHub(level, home, this.targetBlock, 1.05, true)) {
						this.targetBlock = null;
						this.cooldown = 50;
					}
				}
				return;
			}
		}

		// 3. Otherwise patrol home if far outside, or release control to AntStrollGoal
		if (ant.blockPosition().distSqr(home) > 256.0 && ant.getNavigation().isDone()) {
			moveToReachableOrViaHub(level, home, home, 1.0, false);
		}
		this.cooldown = 45 + ant.getRandom().nextInt(35);
	}

	/**
	 * Attempts a direct REACHABLE path to {@code target}. If the direct path fails or is only a partial path
	 * (which would otherwise drive the ant into a dead-end chamber corner!), routes cleanly via intermediate
	 * anthill hubs (open entrance / solarium). Returns {@code false} if no reachable route exists right now.
	 */
	private boolean moveToReachableOrViaHub(ServerLevel level, BlockPos home, BlockPos target, double speed, boolean goingOutside) {
		Path direct = ant.getNavigation().createPath(target, 1);
		if (direct != null && direct.canReach()) {
			return ant.getNavigation().moveTo(direct, speed);
		}

		if (!(level.getBlockEntity(home) instanceof AntMoundBlockEntity moundBe)) {
			return false;
		}

		// Stage 1: Try routing strictly INSIDE the nearest reachable open burrow entrance (accuracy=0 prevents stopping on its roof!)
		BlockPos bestEntrance = null;
		Path bestEntPath = null;
		double bestDist = Double.MAX_VALUE;
		for (BlockPos ent : moundBe.getEntrancePositions()) {
			BlockState state = level.getBlockState(ent);
			if (!state.is(ModBlocks.ANT_ENTRANCE) || !state.getValue(AntEntranceBlock.OPEN)) {
				continue;
			}
			// Only skip if ant is actually inside the doorway at the same elevation, NOT perched on its roof!
			boolean alreadyInDoorway = Math.abs(ant.getY() - ent.getY()) < 0.65 && ant.blockPosition().distSqr(ent) <= 1.5;
			if (alreadyInDoorway) {
				continue;
			}
			double d = ant.blockPosition().distSqr(ent);
			if (d < bestDist) {
				Path p = ant.getNavigation().createPath(ent, 0);
				if (p != null && p.canReach()) {
					bestDist = d;
					bestEntrance = ent;
					bestEntPath = p;
				}
			}
		}
		if (bestEntPath != null && bestEntrance != null) {
			return ant.getNavigation().moveTo(bestEntPath, speed);
		}

		// Stage 2: Try routing via the Solarium hub directly beneath the dome
		BlockPos solarium = moundBe.getSolariumChamber();
		if (solarium != null && ant.blockPosition().distSqr(solarium) > 3.0) {
			Path solPath = ant.getNavigation().createPath(solarium, 1);
			if (solPath != null && solPath.canReach()) {
				return ant.getNavigation().moveTo(solPath, speed);
			}
		}

		// Stage 3: If heading indoors and already near surface, do NOT trap in a corner — wait for open entrance
		if (goingOutside) {
			ant.getNavigation().stop();
		}
		return false;
	}

	private boolean hasAnyOpenEntrance(ServerLevel level, BlockPos home) {
		if (!(level.getBlockEntity(home) instanceof AntMoundBlockEntity moundBe)) {
			return true;
		}
		List<BlockPos> entrances = moundBe.getEntrancePositions();
		if (entrances.isEmpty()) {
			return true;
		}
		for (BlockPos ent : entrances) {
			BlockState state = level.getBlockState(ent);
			if (state.is(ModBlocks.ANT_ENTRANCE) && state.getValue(AntEntranceBlock.OPEN)) {
				return true;
			}
		}
		return false;
	}

	@Nullable
	private BlockPos findNearbyBlock(ServerLevel level, BlockPos center, int radius, java.util.function.Predicate<BlockState> predicate) {
		for (int attempt = 0; attempt < 28; attempt++) {
			int dx = level.random.nextInt(radius * 2 + 1) - radius;
			int dy = level.random.nextInt(7) - 3;
			int dz = level.random.nextInt(radius * 2 + 1) - radius;
			BlockPos pos = center.offset(dx, dy, dz);
			if (predicate.test(level.getBlockState(pos))) {
				return pos;
			}
		}
		return null;
	}
}
