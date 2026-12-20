package vilum.firstmod.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import vilum.firstmod.colony.AntCaste;
import vilum.firstmod.colony.AntSpecies;
import vilum.firstmod.colony.ColonyData;
import vilum.firstmod.colony.ColonyLoyalty;
import vilum.firstmod.colony.ColonyManager;
import vilum.firstmod.colony.SquadMode;
import vilum.firstmod.entity.ai.AntColonyDefenseGoal;
import vilum.firstmod.entity.ai.AntColonyWarGoal;
import vilum.firstmod.entity.ai.AntForageAndWorkGoal;
import vilum.firstmod.entity.ai.AntNuptialFlightGoal;
import vilum.firstmod.entity.ai.AntSpeciesCompetitionGoal;
import vilum.firstmod.entity.ai.AntSquadCombatGoal;
import vilum.firstmod.entity.ai.AntSquadCombatTargetGoal;
import vilum.firstmod.entity.ai.AntSquadGatherGoal;
import vilum.firstmod.entity.ai.AntStrollGoal;
import vilum.firstmod.entity.ai.navigation.AntClimbHelper;
import vilum.firstmod.entity.ai.navigation.AntClimberPathNavigation;
import vilum.firstmod.entity.ai.navigation.AntMoveControl;
import vilum.firstmod.registry.ModItems;
import vilum.firstmod.registry.ModSounds;

import java.util.List;
import java.util.UUID;

public class AntEntity extends PathfinderMob {
	public static final int ROLE_FORAGER = 0;
	public static final int ROLE_NURSE = 1;
	public static final int ROLE_CLEANER = 2;

	private static final EntityDataAccessor<Integer> DATA_SPECIES =
			SynchedEntityData.defineId(AntEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_CASTE =
			SynchedEntityData.defineId(AntEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_LOYALTY =
			SynchedEntityData.defineId(AntEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> DATA_HAS_WINGS =
			SynchedEntityData.defineId(AntEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> DATA_FERTILIZED =
			SynchedEntityData.defineId(AntEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<ItemStack> DATA_CARRYING_ITEM =
			SynchedEntityData.defineId(AntEntity.class, EntityDataSerializers.ITEM_STACK);
	private static final EntityDataAccessor<Integer> DATA_SQUAD_MODE =
			SynchedEntityData.defineId(AntEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_ROLE =
			SynchedEntityData.defineId(AntEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Direction> DATA_CLIMB_FACE =
			SynchedEntityData.defineId(AntEntity.class, EntityDataSerializers.DIRECTION);

	@Nullable
	private UUID colonyId;
	@Nullable
	private UUID ownerUuid;
	@Nullable
	private BlockPos homePos;
	private int fertilizedDespawnTicks = -1;
	private int maleLifespanTicks = -1;
	private int attackCooldownTicks = 0;
	private boolean carryingLarvaFood = false;
	private boolean empressGuard = false;
	@Nullable
	private UUID empressOwnerUuid;

	// Server-side wall & ceiling climbing state (with broken-block detachment & lockout protection)
	@Nullable
	private BlockPos attachedBlockPos;
	private int climbLockoutTicks = 0;
	private int idleCeilingTicks = 0;
	private int idleWallTicks = 0;
	private int wallStallTicks = 0;
	private Vec3 lastWallCheckPos = Vec3.ZERO;
	private int unreachableTargetChecks = 0;
	private Vec3 pendingClimbVelocity = Vec3.ZERO;

	// Client-side smooth 3D orientation interpolation (144fps-smooth floor <-> wall <-> ceiling rotations)
	private Vec3 clientUpVec = new Vec3(0.0, 1.0, 0.0);
	private Vec3 prevClientUpVec = new Vec3(0.0, 1.0, 0.0);
	private Vec3 clientForwardVec = new Vec3(0.0, 0.0, 1.0);
	private Vec3 prevClientForwardVec = new Vec3(0.0, 0.0, 1.0);
	private Vec3 clientWallForward = new Vec3(0.0, 1.0, 0.0);

	public AntEntity(EntityType<? extends PathfinderMob> type, Level level) {
		super(type, level);
		this.xpReward = 1;
		this.moveControl = new AntMoveControl(this);
	}

	@Override
	protected PathNavigation createNavigation(Level level) {
		return new AntClimberPathNavigation(this, level);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Mob.createMobAttributes()
				.add(Attributes.MAX_HEALTH, 3.0)
				.add(Attributes.MOVEMENT_SPEED, 0.28)
				.add(Attributes.ATTACK_DAMAGE, 0.75)
				.add(Attributes.FOLLOW_RANGE, 48.0)
				.add(Attributes.ARMOR, 0.0);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_SPECIES, AntSpecies.HARVESTER.ordinal());
		builder.define(DATA_CASTE, AntCaste.WORKER.ordinal());
		builder.define(DATA_LOYALTY, ColonyLoyalty.WILD.ordinal());
		builder.define(DATA_HAS_WINGS, false);
		builder.define(DATA_FERTILIZED, false);
		builder.define(DATA_CARRYING_ITEM, ItemStack.EMPTY);
		builder.define(DATA_SQUAD_MODE, SquadMode.IDLE.ordinal());
		builder.define(DATA_ROLE, ROLE_FORAGER);
		builder.define(DATA_CLIMB_FACE, Direction.DOWN);
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(1, new AntNuptialFlightGoal(this));
		this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.25, true));
		this.goalSelector.addGoal(3, new AntColonyWarGoal(this));
		this.goalSelector.addGoal(4, new AntSquadCombatGoal(this));
		this.goalSelector.addGoal(5, new AntSquadGatherGoal(this));
		this.goalSelector.addGoal(6, new AntForageAndWorkGoal(this));
		this.goalSelector.addGoal(7, new AntStrollGoal(this, 0.85));
		this.goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 6.0f));
		this.goalSelector.addGoal(9, new RandomLookAroundGoal(this));

		this.targetSelector.addGoal(1, new AntSquadCombatTargetGoal(this));
		this.targetSelector.addGoal(2, new AntColonyDefenseGoal(this));
		this.targetSelector.addGoal(3, new AntSpeciesCompetitionGoal(this));
	}

	@Override
	public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
										MobSpawnType spawnType, @Nullable SpawnGroupData spawnData) {
		SpawnGroupData result = super.finalizeSpawn(level, difficulty, spawnType, spawnData);
		applyCasteAndSpeciesAttributes();
		return result;
	}

	public void configure(AntSpecies species, AntCaste caste, ColonyLoyalty loyalty,
						  @Nullable UUID colonyId, @Nullable UUID ownerUuid, @Nullable BlockPos homePos) {
		setSpecies(species);
		setCaste(caste);
		setLoyalty(loyalty);
		this.colonyId = colonyId;
		this.ownerUuid = ownerUuid;
		this.homePos = homePos;
		setHasWings(caste.wingedByDefault());
		if (caste == AntCaste.WORKER) {
			int r = this.random.nextInt(10);
			setRole(r < 6 ? ROLE_FORAGER : (r < 8 ? ROLE_NURSE : ROLE_CLEANER));
		}
		if (caste == AntCaste.ALATE_MALE) {
			this.maleLifespanTicks = 2400;
		}
		applyCasteAndSpeciesAttributes();
		this.setHealth(this.getMaxHealth());
	}

	public void applyCasteAndSpeciesAttributes() {
		AntSpecies species = getSpecies();
		AntCaste caste = getCaste();

		double speedMult = species == AntSpecies.PHARAOH ? 1.18 : (species == AntSpecies.LEAFCUTTER ? 1.04 : 1.0);
		double hpMult = species == AntSpecies.PHARAOH ? 0.85 : (species == AntSpecies.LEAFCUTTER ? 1.15 : 1.0);
		double dmgMult = species == AntSpecies.LEAFCUTTER ? 1.15 : (species == AntSpecies.PHARAOH ? 0.85 : 1.0);

		AttributeInstance maxHp = getAttribute(Attributes.MAX_HEALTH);
		if (maxHp != null) {
			double scaledHp = Math.round(caste.maxHealth() * hpMult * 2.0) / 2.0;
			maxHp.setBaseValue(Math.max(2.0, scaledHp));
		}
		AttributeInstance dmg = getAttribute(Attributes.ATTACK_DAMAGE);
		if (dmg != null) {
			dmg.setBaseValue(Math.max(0.5, caste.attackDamage() * dmgMult));
		}
		AttributeInstance speed = getAttribute(Attributes.MOVEMENT_SPEED);
		if (speed != null) {
			speed.setBaseValue(caste.movementSpeed() * speedMult);
		}
		AttributeInstance armor = getAttribute(Attributes.ARMOR);
		if (armor != null) {
			armor.setBaseValue(caste == AntCaste.SOLDIER ? 2.0 : (caste == AntCaste.QUEEN ? 1.0 : 0.0));
		}
		AttributeInstance followRange = getAttribute(Attributes.FOLLOW_RANGE);
		if (followRange != null && followRange.getBaseValue() < 48.0) {
			followRange.setBaseValue(48.0);
		}
		refreshDimensions();
	}

	@Override
	protected EntityDimensions getDefaultDimensions(Pose pose) {
		AntSpecies species = getSpecies();
		AntCaste caste = getCaste();
		float scale = species.sizeScale();
		return EntityDimensions.scalable(caste.width() * scale, caste.height() * scale);
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
		super.onSyncedDataUpdated(key);
		if (DATA_SPECIES.equals(key) || DATA_CASTE.equals(key)) {
			refreshDimensions();
		}
	}

	@Override
	public void tick() {
		super.tick();
		if (this.attackCooldownTicks > 0) {
			this.attackCooldownTicks--;
		}
		if (this.level().isClientSide) {
			tickClientClimbAnimation();
			return;
		}
		if (this.maleLifespanTicks > 0) {
			this.maleLifespanTicks--;
			if (this.maleLifespanTicks == 0) {
				this.hurt(this.damageSources().starve(), 100.0f);
			}
		}
		// Fertilized wild wandering queens despawn cleanly without spawning wild anthills!
		if (isFertilized() && this.colonyId == null) {
			if (this.fertilizedDespawnTicks < 0) {
				this.fertilizedDespawnTicks = 6000;
			}
			// Subtle periodic glint so tiny wingless queens are visible on grass for Test Tube capture
			if (this.tickCount % 18 == 0 && this.level() instanceof ServerLevel sl) {
				sl.sendParticles(ParticleTypes.WAX_ON, getX(), getY() + 0.25, getZ(), 1, 0.1, 0.08, 0.1, 0.0);
			}
			this.fertilizedDespawnTicks--;
			if (this.fertilizedDespawnTicks == 0) {
				this.discard();
			}
		}
		// Enforce Formicarium absolute loyalty: never target any player
		if (getLoyalty() == ColonyLoyalty.FORMICARIUM && getTarget() instanceof Player) {
			setTarget(null);
		}
		// Keep Empress Crown attribute aura cleanly synced (removes buff if owner unequips crown or moves >24 blocks away)
		if (getLoyalty() == ColonyLoyalty.FORMICARIUM && this.tickCount % 40 == 0 && this.level() instanceof ServerLevel sl) {
			Player owner = getOwner(sl);
			boolean crownActive = owner != null && owner.isAlive()
					&& vilum.firstmod.item.EmpressCrownItem.isWearingEmpressCrown(owner)
					&& this.distanceToSqr(owner) <= 25.0 * 25.0;
			vilum.firstmod.item.EmpressCrownItem.applyCrownAuraToAnt(this, crownActive);
		}
		// Royal Guard soldiers summoned by the Ant Empress vanish cleanly if their Empress is defeated
		if (this.empressGuard && this.tickCount % 20 == 0 && this.level() instanceof ServerLevel guardLevel) {
			Entity boss = this.empressOwnerUuid != null ? guardLevel.getEntity(this.empressOwnerUuid) : null;
			if (!(boss instanceof AntEmpressEntity empress) || !empress.isAlive()) {
				guardLevel.sendParticles(vilum.firstmod.registry.ModParticles.ROYAL_SPORE, getX(), getY() + 0.2, getZ(), 5, 0.15, 0.15, 0.15, 0.02);
				this.discard();
				return;
			}
		}
		// Universal unreachable-target watchdog: if a combat target is sealed behind solid walls with no path
		// (e.g., an enemy ant trapped in a closed pocket), disengage after 2 checks (~3.5s) instead of staring at a wall!
		LivingEntity currentTarget = getTarget();
		if (currentTarget == null || !currentTarget.isAlive()) {
			this.unreachableTargetChecks = 0;
		} else if (this.tickCount % 35 == 0) {
			if (this.distanceToSqr(currentTarget) <= 4.5 || this.hasLineOfSight(currentTarget)) {
				this.unreachableTargetChecks = 0;
			} else {
				var checkPath = this.getNavigation().createPath(currentTarget, 1);
				if (checkPath != null && checkPath.canReach()) {
					this.unreachableTargetChecks = 0;
				} else {
					this.unreachableTargetChecks++;
					if (this.unreachableTargetChecks >= 2) {
						this.setTarget(null);
						this.getNavigation().stop();
						this.unreachableTargetChecks = 0;
					}
				}
			}
		}
	}

	@Override
	protected void customServerAiStep() {
		super.customServerAiStep();
		tickClimbingState();
	}

	@Override
	protected void doPush(Entity entity) {
		// Nestmates slip smoothly past each other in narrow 1x1 anthill tunnels instead of body-blocking!
		if (entity instanceof AntEntity other && this.isSameColony(other)) {
			return;
		}
		super.doPush(entity);
	}

	@Override
	public void travel(Vec3 travelVector) {
		if (isClimbingSurface() && isAlive() && !isInWaterOrBubble() && !isInLava() && !isNuptialFlying() && !isPassenger()) {
			if (this.isEffectiveAi()) {
				Direction face = getClimbFace();
				// Gentle adhesion vector into the attached wall/ceiling keeps AABB flush against the surface
				double adhesion = 0.06;
				Vec3 motion = new Vec3(
						this.pendingClimbVelocity.x + face.getStepX() * adhesion,
						this.pendingClimbVelocity.y + face.getStepY() * adhesion,
						this.pendingClimbVelocity.z + face.getStepZ() * adhesion
				);
				this.setDeltaMovement(this.pendingClimbVelocity);
				this.move(MoverType.SELF, motion);
				this.resetFallDistance();
			}
			// Pass includeY = true so all 6 legs scurry naturally when climbing straight up/down walls!
			this.calculateEntityAnimation(true);
			return;
		}
		super.travel(travelVector);
	}

	private void tickClimbingState() {
		if (this.climbLockoutTicks > 0) {
			this.climbLockoutTicks--;
		}

		// Disqualifiers: dead, swimming, flying (nuptial flight), passenger
		if (!this.isAlive() || this.isInWaterOrBubble() || this.isInLava()
				|| this.isNuptialFlying() || this.isPassenger()) {
			if (getClimbFace() != Direction.DOWN) {
				setClimbFace(Direction.DOWN);
			}
			this.attachedBlockPos = null;
			this.idleCeilingTicks = 0;
			this.pendingClimbVelocity = Vec3.ZERO;
			return;
		}

		Direction face = getClimbFace();

		// CRITICAL BUG-PREVENTION: Detect if the block currently supporting this ant was BROKEN / REMOVED!
		// If a player breaks the floor under an ant, or breaks the wall/ceiling block it clings to,
		// the ant immediately detaches with a brief lockout and falls naturally (NEVER snaps to ceiling or wall!).
		if (this.attachedBlockPos != null && !AntClimbHelper.isClimbableBlock(this.level(), this.attachedBlockPos, this)) {
			BlockPos sameFaceFallback = AntClimbHelper.findContactBlockPos(this.level(), this, face, 0.08);
			if (sameFaceFallback != null) {
				this.attachedBlockPos = sameFaceFallback;
			} else {
				detachAndFall(12);
				return;
			}
		}

		boolean hasWanted = false;
		Vec3 toTarget = Vec3.ZERO;
		Direction preferredFace = null;
		if (this.moveControl instanceof AntMoveControl amc) {
			hasWanted = amc.hasWanted();
			if (hasWanted) {
				toTarget = new Vec3(
						amc.getWantedX() - this.getX(),
						amc.getWantedY() - this.getY(),
						amc.getWantedZ() - this.getZ()
				);
			}
			preferredFace = amc.getPreferredFace();
		}

		// STATE 1: NORMAL FLOOR (Direction.DOWN)
		if (face == Direction.DOWN) {
			this.idleCeilingTicks = 0;
			this.idleWallTicks = 0;
			this.wallStallTicks = 0;
			BlockPos floorBlock = AntClimbHelper.findContactBlockPos(this.level(), this, Direction.DOWN, 0.09);
			if (floorBlock != null) {
				this.attachedBlockPos = floorBlock;
			} else if (this.onGround()) {
				this.attachedBlockPos = this.blockPosition().below();
			}

			if (this.climbLockoutTicks > 0) {
				return;
			}

			// If falling through air, do NOT randomly grab walls mid-fall!
			// Exception: intentionally wrapping DOWN over an INTACT edge when our path leads down that wall.
			if (!this.onGround() && floorBlock == null && this.getDeltaMovement().y < -0.14) {
				if (hasWanted && preferredFace != null && preferredFace.getAxis().isHorizontal()
						&& this.attachedBlockPos != null
						&& AntClimbHelper.isClimbableBlock(this.level(), this.attachedBlockPos, this)) {
					BlockPos wallContact = AntClimbHelper.findContactBlockPos(this.level(), this, preferredFace, 0.14);
					if (wallContact != null) {
						attachTo(preferredFace, wallContact);
					}
				}
				return;
			}

			if (!hasWanted) {
				return;
			}

			Direction bestWall = findWallToAttachFromFloor(toTarget, preferredFace);
			if (bestWall != null) {
				BlockPos wallBlock = AntClimbHelper.findContactBlockPos(this.level(), this, bestWall, 0.09);
				if (wallBlock != null) {
					attachTo(bestWall, wallBlock);
				}
			}
			return;
		}

		// STATE 2: CLINGING TO A VERTICAL WALL (NORTH / SOUTH / EAST / WEST)
		if (face.getAxis().isHorizontal()) {
			this.idleCeilingTicks = 0;
			BlockPos wallBlock = AntClimbHelper.findContactBlockPos(this.level(), this, face, 0.12);

			if (wallBlock != null) {
				this.attachedBlockPos = wallBlock;

				// Track idle & stall timers on walls so an ant can NEVER spin or freeze forever on a wall
				if (!hasWanted) {
					this.wallStallTicks = 0;
					this.idleWallTicks++;
					if (this.idleWallTicks > 80 && isSafeToDropBelow()) {
						detachAndFall(8);
						return;
					}
				} else {
					this.idleWallTicks = 0;
					if (this.position().distanceToSqr(this.lastWallCheckPos) < 0.025 * 0.025) {
						this.wallStallTicks++;
					} else {
						this.wallStallTicks = 0;
						this.lastWallCheckPos = this.position();
					}
					if (this.wallStallTicks > 24 && isSafeToDropBelow()) {
						detachAndFall(10);
						this.getNavigation().stop();
						return;
					}
				}

				// 2a. Concave Wall -> Floor: return to floor when touching ground and not actively climbing up
				BlockPos floorBlock = AntClimbHelper.findContactBlockPos(this.level(), this, Direction.DOWN, 0.08);
				if (floorBlock != null) {
					boolean wantsUp = hasWanted && toTarget.y > 0.12;
					if (!hasWanted || !wantsUp) {
						setClimbFace(Direction.DOWN);
						this.attachedBlockPos = floorBlock;
						this.pendingClimbVelocity = Vec3.ZERO;
						this.wallStallTicks = 0;
						this.idleWallTicks = 0;
						return;
					}
				}

				// 2b. Concave Wall -> Ceiling: climbed up to a solid ceiling and path/target continues horizontally along it
				BlockPos ceilBlock = AntClimbHelper.findContactBlockPos(this.level(), this, Direction.UP, 0.08);
				if (ceilBlock != null && hasWanted) {
					double intoWall = toTarget.x * face.getStepX() + toTarget.z * face.getStepZ();
					double horizSq = toTarget.x * toTarget.x + toTarget.z * toTarget.z;
					boolean pathWantsCeiling = preferredFace == Direction.UP;
					boolean blockedByCeiling = toTarget.y >= -0.20 && intoWall <= 0.08 && horizSq > 0.05;
					if (pathWantsCeiling || blockedByCeiling) {
						attachTo(Direction.UP, ceilBlock);
						return;
					}
				}

				// 2c. Concave Wall -> Adjacent Wall (90-degree inner corner inside a 1x1 spiral tunnel)
				if (hasWanted) {
					for (Direction adj : Direction.Plane.HORIZONTAL) {
						if (adj == face) {
							continue;
						}
						double intoAdj = toTarget.x * adj.getStepX() + toTarget.z * adj.getStepZ();
						if (preferredFace == adj || intoAdj > 0.10) {
							BlockPos adjBlock = AntClimbHelper.findContactBlockPos(this.level(), this, adj, 0.08);
							if (adjBlock != null) {
								attachTo(adj, adjBlock);
								return;
							}
						}
					}

					// 2c-bis. Push-off onto an opposite floor/shelf when target is directly AWAY from this wall!
					// (Prevents getting stuck projecting a perpendicular vector onto the wall plane with zero tangent!)
					double intoWall = toTarget.x * face.getStepX() + toTarget.z * face.getStepZ();
					if (intoWall < -0.35
							&& (preferredFace == Direction.DOWN || preferredFace == face.getOpposite())
							&& toTarget.y <= 0.35
							&& isSafeToDropBelow()) {
						double horizLen = Math.sqrt(toTarget.x * toTarget.x + toTarget.z * toTarget.z);
						detachAndFall(8);
						if (horizLen > 0.05) {
							double push = toTarget.y >= -0.35 ? 0.16 : 0.10;
							double hopY = (toTarget.y >= -0.35 && horizLen < 1.8) ? 0.16 : 0.0;
							this.setDeltaMovement((toTarget.x / horizLen) * push, hopY, (toTarget.z / horizLen) * push);
						}
						return;
					}
				}
				return;
			}

			// Wall contact ended (supporting block was still intact, so we reached an outer edge!)
			// 2d. Outer convex CREST UP over top lip of wall onto floor above (eliminates lip yo-yo loop!)
			if (hasWanted && toTarget.y > -0.25) {
				double intoWall = toTarget.x * face.getStepX() + toTarget.z * face.getStepZ();
				if (intoWall > 0.02 || preferredFace == Direction.DOWN) {
					BlockPos ledgeFloorPos = BlockPos.containing(
							this.getX() + face.getStepX() * (this.getBbWidth() * 0.5 + 0.16),
							this.getY() - 0.15,
							this.getZ() + face.getStepZ() * (this.getBbWidth() * 0.5 + 0.16)
					);
					if (AntClimbHelper.isClimbableBlock(this.level(), ledgeFloorPos, this)) {
						// Lift cleanly above edge first, then step onto top surface
						this.move(MoverType.SELF, new Vec3(0.0, 0.12, 0.0));
						this.move(MoverType.SELF, new Vec3(face.getStepX() * 0.18, 0.0, face.getStepZ() * 0.18));
						setClimbFace(Direction.DOWN);
						this.attachedBlockPos = ledgeFloorPos;
						this.pendingClimbVelocity = Vec3.ZERO;
						this.setDeltaMovement(face.getStepX() * 0.06, 0.0, face.getStepZ() * 0.06);
						return;
					}
				}
			}

			// 2e. Outer convex WRAP AROUND vertical pillar corner (wall -> perpendicular wall)
			if (hasWanted) {
				Direction[] sides = {face.getCounterClockWise(), face.getClockWise()};
				double intoWall = toTarget.x * face.getStepX() + toTarget.z * face.getStepZ();
				if (intoWall > 0.02) {
					for (Direction side : sides) {
						double alongSide = toTarget.x * side.getStepX() + toTarget.z * side.getStepZ();
						if (preferredFace == side.getOpposite() || alongSide > -0.10) {
							double stepX = face.getStepX() * 0.14;
							double stepZ = face.getStepZ() * 0.14;
							BlockPos pivotPos = BlockPos.containing(
									this.getX() + stepX + side.getOpposite().getStepX() * (this.getBbWidth() * 0.5 + 0.14),
									this.getY() + this.getBbHeight() * 0.5,
									this.getZ() + stepZ + side.getOpposite().getStepZ() * (this.getBbWidth() * 0.5 + 0.14)
							);
							if (AntClimbHelper.isClimbableBlock(this.level(), pivotPos, this)) {
								this.move(MoverType.SELF, new Vec3(stepX, 0.0, stepZ));
								attachTo(side.getOpposite(), pivotPos);
								return;
							}
						}
					}
				}
			}

			// 2f. Outer convex WRAP DOWN under an overhanging wall onto its ceiling
			if (hasWanted && preferredFace == Direction.UP) {
				BlockPos overhangPos = BlockPos.containing(
						this.getX() + face.getStepX() * (this.getBbWidth() * 0.5 + 0.16),
						this.getY() + this.getBbHeight() + 0.15,
						this.getZ() + face.getStepZ() * (this.getBbWidth() * 0.5 + 0.16)
				);
				if (AntClimbHelper.isClimbableBlock(this.level(), overhangPos, this)) {
					this.move(MoverType.SELF, new Vec3(face.getStepX() * 0.14, 0.08, face.getStepZ() * 0.14));
					attachTo(Direction.UP, overhangPos);
					return;
				}
			}

			detachAndFall(6);
			return;
		}

		// STATE 3: HANGING UPSIDE-DOWN ON CEILING (Direction.UP)
		BlockPos ceilBlock = AntClimbHelper.findContactBlockPos(this.level(), this, Direction.UP, 0.12);
		if (ceilBlock != null) {
			this.attachedBlockPos = ceilBlock;

			// Prevent ants permanently camping idle on ceilings
			if (!hasWanted) {
				this.idleCeilingTicks++;
				if (this.idleCeilingTicks > 35 && isSafeToDropBelow()) {
					detachAndFall(8);
				}
				return;
			}
			this.idleCeilingTicks = 0;

			// Target directly below us on the floor -> drop cleanly (ants take zero fall damage)
			double horizSq = toTarget.x * toTarget.x + toTarget.z * toTarget.z;
			if (preferredFace == Direction.DOWN && toTarget.y < -0.55 && horizSq < 0.64 && isSafeToDropBelow()) {
				detachAndFall(8);
				return;
			}

			// Concave Ceiling -> Wall transition
			for (Direction h : Direction.Plane.HORIZONTAL) {
				double intoH = toTarget.x * h.getStepX() + toTarget.z * h.getStepZ();
				if (preferredFace == h || (intoH > 0.05 && toTarget.y < -0.15) || intoH > 0.18) {
					BlockPos wallBlock = AntClimbHelper.findContactBlockPos(this.level(), this, h, 0.09);
					if (wallBlock != null) {
						attachTo(h, wallBlock);
						return;
					}
				}
			}
			return;
		}

		// Ceiling contact ended (supporting block was intact -> reached edge of overhang!)
		// Outer convex wrap UP around ceiling lip onto vertical wall above
		if (hasWanted && toTarget.y > 0.10) {
			for (Direction h : Direction.Plane.HORIZONTAL) {
				double awayFromH = -(toTarget.x * h.getStepX() + toTarget.z * h.getStepZ());
				if (preferredFace == h || awayFromH > 0.02) {
					BlockPos upperWallPos = BlockPos.containing(
							this.getX() + h.getStepX() * (this.getBbWidth() * 0.5 + 0.16),
							this.getY() + this.getBbHeight() + 0.18,
							this.getZ() + h.getStepZ() * (this.getBbWidth() * 0.5 + 0.16)
					);
					if (AntClimbHelper.isClimbableBlock(this.level(), upperWallPos, this)) {
						this.move(MoverType.SELF, new Vec3(0.0, 0.18, 0.0));
						this.move(MoverType.SELF, new Vec3(h.getStepX() * 0.10, 0.0, h.getStepZ() * 0.10));
						attachTo(h, upperWallPos);
						return;
					}
				}
			}
		}

		detachAndFall(6);
	}

	@Nullable
	private Direction findWallToAttachFromFloor(Vec3 toTarget, @Nullable Direction preferredFace) {
		if (preferredFace != null && preferredFace.getAxis().isHorizontal()) {
			if (AntClimbHelper.hasSolidContact(this.level(), this, preferredFace, 0.09)) {
				return preferredFace;
			}
		}

		double bestScore = 0.0;
		Direction bestDir = null;
		boolean climbingUpIntent = toTarget.y > 0.40;
		for (Direction dir : Direction.Plane.HORIZONTAL) {
			double intoDir = toTarget.x * dir.getStepX() + toTarget.z * dir.getStepZ();
			if (intoDir <= 0.02 && !climbingUpIntent) {
				continue;
			}
			if (!AntClimbHelper.hasSolidContact(this.level(), this, dir, 0.08)) {
				continue;
			}
			// Do not trigger wall-climbing on gentle low dome layers (<= 0.58 blocks) that normal walking steps over
			if (!climbingUpIntent && !AntClimbHelper.hasTallWallContact(this.level(), this, dir, 0.10, 0.58)) {
				continue;
			}
			// On flat ground (preferredFace == DOWN and not climbing up), ONLY climb if actively pushing head-on into a blocking wall
			if (climbingUpIntent || (this.horizontalCollision && intoDir > 0.22)) {
				double score = intoDir + (climbingUpIntent ? 0.30 : 0.0);
				if (score > bestScore) {
					bestScore = score;
					bestDir = dir;
				}
			}
		}
		return bestDir;
	}

	private void attachTo(Direction face, BlockPos blockPos) {
		setClimbFace(face);
		this.attachedBlockPos = blockPos;
		this.idleCeilingTicks = 0;
		this.idleWallTicks = 0;
		this.wallStallTicks = 0;
		this.lastWallCheckPos = this.position();
		this.resetFallDistance();
	}

	private void detachAndFall(int lockoutTicks) {
		setClimbFace(Direction.DOWN);
		this.attachedBlockPos = null;
		this.idleCeilingTicks = 0;
		this.idleWallTicks = 0;
		this.wallStallTicks = 0;
		this.climbLockoutTicks = Math.max(this.climbLockoutTicks, lockoutTicks);
		this.pendingClimbVelocity = Vec3.ZERO;
		Vec3 dm = this.getDeltaMovement();
		if (dm.y > 0.0) {
			this.setDeltaMovement(dm.x * 0.5, 0.0, dm.z * 0.5);
		}
	}

	private boolean isSafeToDropBelow() {
		BlockPos.MutableBlockPos cursor = this.blockPosition().mutable();
		for (int dy = 1; dy <= 6; dy++) {
			cursor.setY(this.blockPosition().getY() - dy);
			BlockState state = this.level().getBlockState(cursor);
			if (AntClimbHelper.isHazardous(state)) {
				return false;
			}
			if (AntClimbHelper.isClimbableBlock(this.level(), cursor, this)) {
				return true;
			}
		}
		return true;
	}

	private void tickClientClimbAnimation() {
		this.prevClientUpVec = this.clientUpVec;
		this.prevClientForwardVec = this.clientForwardVec;

		Direction face = getClimbFace();
		Direction normalDir = face.getOpposite();
		Vec3 targetUp = new Vec3(normalDir.getStepX(), normalDir.getStepY(), normalDir.getStepZ());

		// Smoothly interpolate surface UP vector (avoiding 180-degree antipodal zero-vector singularity)
		Vec3 blendedUp = this.clientUpVec.scale(0.62).add(targetUp.scale(0.38));
		if (blendedUp.lengthSqr() < 1.0E-4) {
			blendedUp = this.clientUpVec.scale(0.5).add(this.clientForwardVec.scale(0.35)).add(targetUp.scale(0.5));
		}
		this.clientUpVec = blendedUp.normalize();

		// Determine desired head-forward direction tangent to the current surface
		Vec3 targetForward;
		if (face.getAxis().isHorizontal()) {
			Vec3 moveDelta = new Vec3(this.getX() - this.xo, this.getY() - this.yo, this.getZ() - this.zo);
			double nDot = moveDelta.dot(targetUp);
			Vec3 tangentMove = moveDelta.subtract(targetUp.scale(nDot));
			// Ignore tiny sub-centimeter micro-jitter so a stationary ant on a wall never spins in place!
			if (tangentMove.lengthSqr() > 0.016 * 0.016) {
				Vec3 desiredWallFwd = tangentMove.normalize();
				Vec3 smoothed = this.clientWallForward.scale(0.65).add(desiredWallFwd.scale(0.35));
				this.clientWallForward = smoothed.lengthSqr() > 1.0E-4 ? smoothed.normalize() : desiredWallFwd;
			} else {
				// Keep previous wall forward projected onto current wall plane (default pointing UP)
				Vec3 proj = this.clientWallForward.subtract(targetUp.scale(this.clientWallForward.dot(targetUp)));
				this.clientWallForward = proj.lengthSqr() > 1.0E-4 ? proj.normalize() : new Vec3(0.0, 1.0, 0.0);
			}
			targetForward = this.clientWallForward;
		} else {
			float rad = this.yBodyRot * Mth.DEG_TO_RAD;
			targetForward = new Vec3(-Mth.sin(rad), 0.0, Mth.cos(rad));
			this.clientWallForward = new Vec3(0.0, 1.0, 0.0);
		}

		// Orthogonalize targetForward against interpolated clientUpVec
		Vec3 orthoTarget = targetForward.subtract(this.clientUpVec.scale(targetForward.dot(this.clientUpVec)));
		if (orthoTarget.lengthSqr() < 1.0E-4) {
			orthoTarget = this.clientForwardVec.subtract(this.clientUpVec.scale(this.clientForwardVec.dot(this.clientUpVec)));
			if (orthoTarget.lengthSqr() < 1.0E-4) {
				orthoTarget = Math.abs(this.clientUpVec.y) < 0.9 ? new Vec3(0.0, 1.0, 0.0) : new Vec3(0.0, 0.0, 1.0);
				orthoTarget = orthoTarget.subtract(this.clientUpVec.scale(orthoTarget.dot(this.clientUpVec)));
			}
		}
		orthoTarget = orthoTarget.normalize();

		Vec3 blendedFwd = this.clientForwardVec.scale(0.55).add(orthoTarget.scale(0.45));
		if (blendedFwd.lengthSqr() < 1.0E-4) {
			Vec3 side = this.clientUpVec.cross(this.clientForwardVec);
			blendedFwd = this.clientForwardVec.scale(0.5).add(side.scale(0.35)).add(orthoTarget.scale(0.5));
		}
		Vec3 finalFwd = blendedFwd.subtract(this.clientUpVec.scale(blendedFwd.dot(this.clientUpVec)));
		this.clientForwardVec = finalFwd.lengthSqr() > 1.0E-5 ? finalFwd.normalize() : orthoTarget;
	}

	public Vec3 getInterpolatedUp(float partialTicks) {
		Vec3 v = this.prevClientUpVec.lerp(this.clientUpVec, partialTicks);
		return v.lengthSqr() > 1.0E-5 ? v.normalize() : this.clientUpVec;
	}

	public Vec3 getInterpolatedForward(float partialTicks) {
		Vec3 up = getInterpolatedUp(partialTicks);
		Vec3 fwd = this.prevClientForwardVec.lerp(this.clientForwardVec, partialTicks);
		fwd = fwd.subtract(up.scale(fwd.dot(up)));
		if (fwd.lengthSqr() > 1.0E-5) {
			return fwd.normalize();
		}
		Vec3 fallback = this.clientForwardVec.subtract(up.scale(this.clientForwardVec.dot(up)));
		return fallback.lengthSqr() > 1.0E-5 ? fallback.normalize() : new Vec3(0.0, 0.0, 1.0);
	}

	public Direction getClimbFace() {
		return this.entityData.get(DATA_CLIMB_FACE);
	}

	public void setClimbFace(Direction face) {
		this.entityData.set(DATA_CLIMB_FACE, face == null ? Direction.DOWN : face);
	}

	public boolean isClimbingSurface() {
		return getClimbFace() != Direction.DOWN;
	}

	public boolean isNuptialFlying() {
		return hasWings() && (getCaste() == AntCaste.ALATE_PRINCESS || getCaste() == AntCaste.ALATE_MALE);
	}

	public void setPendingClimbVelocity(Vec3 velocity) {
		this.pendingClimbVelocity = velocity == null ? Vec3.ZERO : velocity;
	}

	@Override
	public boolean hurt(DamageSource source, float amount) {
		boolean damaged = super.hurt(source, amount);
		if (damaged && !this.level().isClientSide && this.level() instanceof ServerLevel serverLevel) {
			// Taking damage knocks an ant off walls/ceilings naturally so knockback physics work cleanly
			if (isClimbingSurface()) {
				detachAndFall(12);
			}
			Entity attacker = source.getEntity();
			if (attacker instanceof Player player && !player.isCreative() && !player.isSpectator()) {
				ColonyLoyalty loyalty = getLoyalty();
				if (loyalty == ColonyLoyalty.WILD) {
					// Wild colonies immediately aggro when ANY ant is hit
					alertColonyAgainst(serverLevel, player, 2400L);
				} else if (loyalty == ColonyLoyalty.FORMICARIUM) {
					// Formicarium ants NEVER attack the player
					setTarget(null);
				}
			} else if (attacker instanceof LivingEntity living && !(attacker instanceof Player)) {
				if (getLoyalty() != ColonyLoyalty.FORMICARIUM || living != getOwner(serverLevel)) {
					if (getCaste() != AntCaste.ALATE_MALE && getCaste() != AntCaste.ALATE_PRINCESS) {
						setTarget(living);
					}
				}
			}
		}
		return damaged;
	}

	@Override
	public void die(DamageSource damageSource) {
		if (!this.level().isClientSide) {
			setClimbFace(Direction.DOWN);
			this.attachedBlockPos = null;
			this.pendingClimbVelocity = Vec3.ZERO;
		}
		super.die(damageSource);
		if (!this.level().isClientSide && this.level() instanceof ServerLevel serverLevel) {
			Entity killer = damageSource.getEntity();
			if (killer instanceof Player player && !player.isCreative() && !player.isSpectator()) {
				ColonyLoyalty loyalty = getLoyalty();
				if (loyalty == ColonyLoyalty.WILD) {
					// Killing a wild ant turns the outdoor colony hostile!
					alertColonyAgainst(serverLevel, player, 3600L);
				}
			}
			// Drop carried item if any (skip temporary larva-care visual food sample)
			ItemStack carried = getCarryingItem();
			if (!carried.isEmpty() && !this.carryingLarvaFood) {
				spawnAtLocation(carried.copy());
				setCarryingItem(ItemStack.EMPTY);
			}
		}
	}

	@Override
	protected void dropCustomDeathLoot(ServerLevel level, DamageSource damageSource, boolean recentlyHit) {
		super.dropCustomDeathLoot(level, damageSource, recentlyHit);
		float chance = getCaste().chitinDropChance();
		int lootingLevel = 0;
		if (damageSource.getEntity() instanceof LivingEntity attacker) {
			ItemStack weapon = attacker.getMainHandItem();
			var enchantRegistry = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT);
			var lootingHolder = enchantRegistry.get(Enchantments.LOOTING);
			if (lootingHolder.isPresent()) {
				lootingLevel = EnchantmentHelper.getItemEnchantmentLevel(lootingHolder.get(), weapon);
			}
		}
		float finalChance = Math.min(1.0f, chance + lootingLevel * 0.015f);
		if (this.random.nextFloat() < finalChance) {
			int count = (getCaste() == AntCaste.QUEEN && this.random.nextFloat() < 0.35f) ? 2 : 1;
			spawnAtLocation(new ItemStack(ModItems.CHITIN, count));
		}
	}

	public void alertColonyAgainst(ServerLevel level, Player player, long durationTicks) {
		if (getLoyalty() == ColonyLoyalty.FORMICARIUM) {
			return;
		}
		// Wild colonies respect the Empress Crown and remain peaceful (Royal Guards summoned during boss fight stay loyal to boss)
		if (!this.empressGuard && vilum.firstmod.item.EmpressCrownItem.isWearingEmpressCrown(player)) {
			return;
		}
		if (this.colonyId != null) {
			ColonyManager.get(level).markPlayerHostile(this.colonyId, player.getUUID(), level.getGameTime(), durationTicks);
		}
		List<AntEntity> nearby = level.getEntitiesOfClass(AntEntity.class, this.getBoundingBox().inflate(14.0));
		for (AntEntity mate : nearby) {
			if (mate.isSameColony(this) && mate.getLoyalty() != ColonyLoyalty.FORMICARIUM
					&& mate.getCaste() != AntCaste.ALATE_MALE && mate.getCaste() != AntCaste.ALATE_PRINCESS) {
				mate.setTarget(player);
			}
		}
	}

	public boolean isSameColony(AntEntity other) {
		if (this.colonyId != null && other.colonyId != null) {
			return this.colonyId.equals(other.colonyId);
		}
		return this.colonyId == null && other.colonyId == null
				&& this.getSpecies() == other.getSpecies()
				&& this.getLoyalty() == other.getLoyalty();
	}

	public void shedWingsAndFertilize() {
		setHasWings(false);
		setFertilized(true);
		setCaste(AntCaste.QUEEN);
		setNoGravity(false);
		this.colonyId = null; // Independent mated queen ready for Test Tube capture
		this.fertilizedDespawnTicks = 6000;
		applyCasteAndSpeciesAttributes();
		if (this.level() instanceof ServerLevel serverLevel) {
			serverLevel.sendParticles(ParticleTypes.CLOUD, getX(), getY() + 0.2, getZ(), 6, 0.15, 0.1, 0.15, 0.02);
		}
		playSound(SoundEvents.BEE_POLLINATE, 0.5f, 1.5f);
	}

	public boolean canBeCaughtInTestTube() {
		return isFertilized() && !hasWings() && getCaste() == AntCaste.QUEEN && getLoyalty() == ColonyLoyalty.WILD;
	}

	@Override
	public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
		// Ants are tiny and survive falls (just like real ants!)
		return false;
	}

	@Override
	public boolean removeWhenFarAway(double distanceToClosestPlayer) {
		// Colony ants and formicarium squads persist; wandering unowned alates can despawn far away
		return this.colonyId == null && getLoyalty() == ColonyLoyalty.WILD && !isFertilized();
	}

	@Nullable
	public Player getOwner(ServerLevel level) {
		if (this.ownerUuid == null) {
			return null;
		}
		return level.getPlayerByUUID(this.ownerUuid);
	}

	@Nullable
	public ColonyData getColony(ServerLevel level) {
		if (this.colonyId == null) {
			return null;
		}
		return ColonyManager.get(level).getColony(this.colonyId);
	}

	// Getters and setters
	public AntSpecies getSpecies() {
		return AntSpecies.byOrdinal(this.entityData.get(DATA_SPECIES));
	}

	public void setSpecies(AntSpecies species) {
		this.entityData.set(DATA_SPECIES, species.ordinal());
	}

	public AntCaste getCaste() {
		return AntCaste.byOrdinal(this.entityData.get(DATA_CASTE));
	}

	public void setCaste(AntCaste caste) {
		this.entityData.set(DATA_CASTE, caste.ordinal());
	}

	public ColonyLoyalty getLoyalty() {
		return ColonyLoyalty.byOrdinal(this.entityData.get(DATA_LOYALTY));
	}

	public void setLoyalty(ColonyLoyalty loyalty) {
		this.entityData.set(DATA_LOYALTY, loyalty.ordinal());
	}

	public boolean hasWings() {
		return this.entityData.get(DATA_HAS_WINGS);
	}

	public void setHasWings(boolean hasWings) {
		this.entityData.set(DATA_HAS_WINGS, hasWings);
	}

	public boolean isFertilized() {
		return this.entityData.get(DATA_FERTILIZED);
	}

	public void setFertilized(boolean fertilized) {
		this.entityData.set(DATA_FERTILIZED, fertilized);
	}

	public ItemStack getCarryingItem() {
		return this.entityData.get(DATA_CARRYING_ITEM);
	}

	public void setCarryingItem(ItemStack stack) {
		this.entityData.set(DATA_CARRYING_ITEM, stack == null ? ItemStack.EMPTY : stack);
	}

	public SquadMode getSquadMode() {
		return SquadMode.byOrdinal(this.entityData.get(DATA_SQUAD_MODE));
	}

	public void setSquadMode(SquadMode mode) {
		this.entityData.set(DATA_SQUAD_MODE, mode.ordinal());
	}

	public int getRole() {
		return this.entityData.get(DATA_ROLE);
	}

	public void setRole(int role) {
		this.entityData.set(DATA_ROLE, role);
	}

	@Nullable
	public UUID getColonyId() {
		return this.colonyId;
	}

	public void setColonyId(@Nullable UUID colonyId) {
		this.colonyId = colonyId;
	}

	@Nullable
	public UUID getOwnerUuid() {
		return this.ownerUuid;
	}

	public void setOwnerUuid(@Nullable UUID ownerUuid) {
		this.ownerUuid = ownerUuid;
	}

	@Nullable
	public BlockPos getHomePos() {
		return this.homePos;
	}

	public void setHomePos(@Nullable BlockPos homePos) {
		this.homePos = homePos;
	}

	public void scheduleMaleDeathAfterMating() {
		this.maleLifespanTicks = 60;
	}

	public boolean isCarryingLarvaFood() {
		return this.carryingLarvaFood;
	}

	public void setCarryingLarvaFood(boolean carryingLarvaFood) {
		this.carryingLarvaFood = carryingLarvaFood;
	}

	public boolean isEmpressGuard() {
		return this.empressGuard;
	}

	public void configureAsEmpressGuard(AntSpecies species, UUID empressUuid) {
		configure(species, AntCaste.SOLDIER, ColonyLoyalty.WILD, null, null, null);
		this.empressGuard = true;
		this.empressOwnerUuid = empressUuid;
		AttributeInstance maxHp = getAttribute(Attributes.MAX_HEALTH);
		if (maxHp != null) {
			maxHp.setBaseValue(10.0);
		}
		AttributeInstance dmg = getAttribute(Attributes.ATTACK_DAMAGE);
		if (dmg != null) {
			dmg.setBaseValue(2.0);
		}
		AttributeInstance speed = getAttribute(Attributes.MOVEMENT_SPEED);
		if (speed != null) {
			speed.setBaseValue(0.30);
		}
		this.setHealth(this.getMaxHealth());
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return null;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource damageSource) {
		return ModSounds.ANT_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return ModSounds.ANT_DEATH;
	}

	@Override
	public float getVoicePitch() {
		float base = switch (getCaste()) {
			case QUEEN -> 0.88f;
			case SOLDIER -> 0.96f;
			default -> 1.06f;
		};
		return (this.random.nextFloat() - this.random.nextFloat()) * 0.14f + base;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
		this.playSound(SoundEvents.SILVERFISH_STEP, 0.08f, 1.8f);
	}

	@Override
	public void addAdditionalSaveData(CompoundTag tag) {
		super.addAdditionalSaveData(tag);
		tag.putString("Species", getSpecies().id());
		tag.putString("Caste", getCaste().id());
		tag.putString("Loyalty", getLoyalty().id());
		tag.putBoolean("HasWings", hasWings());
		tag.putBoolean("Fertilized", isFertilized());
		tag.putString("SquadMode", getSquadMode().id());
		tag.putInt("Role", getRole());
		if (!getCarryingItem().isEmpty()) {
			tag.put("CarryingItem", getCarryingItem().save(this.registryAccess()));
		}
		if (this.colonyId != null) {
			tag.putUUID("ColonyId", this.colonyId);
		}
		if (this.ownerUuid != null) {
			tag.putUUID("OwnerUuid", this.ownerUuid);
		}
		if (this.homePos != null) {
			tag.putLong("HomePos", this.homePos.asLong());
		}
		tag.putInt("FertilizedDespawn", this.fertilizedDespawnTicks);
		tag.putInt("MaleLifespan", this.maleLifespanTicks);
		tag.putBoolean("CarryingLarvaFood", this.carryingLarvaFood);
		tag.putBoolean("EmpressGuard", this.empressGuard);
		if (this.empressOwnerUuid != null) {
			tag.putUUID("EmpressOwnerUuid", this.empressOwnerUuid);
		}
	}

	@Override
	public void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		setSpecies(AntSpecies.byId(tag.getString("Species")));
		setCaste(AntCaste.byId(tag.getString("Caste")));
		setLoyalty(ColonyLoyalty.byId(tag.getString("Loyalty")));
		setHasWings(tag.getBoolean("HasWings"));
		setFertilized(tag.getBoolean("Fertilized"));
		setSquadMode(SquadMode.byId(tag.getString("SquadMode")));
		setRole(tag.getInt("Role"));
		if (tag.contains("CarryingItem")) {
			setCarryingItem(ItemStack.parseOptional(this.registryAccess(), tag.getCompound("CarryingItem")));
		} else {
			setCarryingItem(ItemStack.EMPTY);
		}
		this.colonyId = tag.hasUUID("ColonyId") ? tag.getUUID("ColonyId") : null;
		this.ownerUuid = tag.hasUUID("OwnerUuid") ? tag.getUUID("OwnerUuid") : null;
		this.homePos = tag.contains("HomePos") ? BlockPos.of(tag.getLong("HomePos")) : null;
		this.fertilizedDespawnTicks = tag.getInt("FertilizedDespawn");
		this.maleLifespanTicks = tag.getInt("MaleLifespan");
		this.carryingLarvaFood = tag.getBoolean("CarryingLarvaFood");
		this.empressGuard = tag.getBoolean("EmpressGuard");
		this.empressOwnerUuid = tag.hasUUID("EmpressOwnerUuid") ? tag.getUUID("EmpressOwnerUuid") : null;
		// Always reset climb state on reload so ants never float if blocks changed while unloaded
		setClimbFace(Direction.DOWN);
		this.attachedBlockPos = null;
		this.pendingClimbVelocity = Vec3.ZERO;
		applyCasteAndSpeciesAttributes();
	}
}
