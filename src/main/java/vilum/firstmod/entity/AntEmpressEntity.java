package vilum.firstmod.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.BodyRotationControl;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import vilum.firstmod.colony.AntSpecies;
import vilum.firstmod.registry.ModEffects;
import vilum.firstmod.registry.ModEntities;
import vilum.firstmod.registry.ModParticles;
import vilum.firstmod.registry.ModSounds;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;

/**
 * The Ant Empress Boss (Імператриця мурах):
 * - 1-block-tall royal Queen (38-part 1:1 vanilla-density model, 256x128 species texture, Mowzie-level choreography).
 * - Cohesive insect/chitin soundscape (deep stridulation + chitin snaps + acid hiss + heavy earthy thud).
 * - 100% custom 3D ground VFX & custom pixel-art particles (ZERO ugly vanilla particles, ZERO block destruction!).
 * - Refined midgame balance (fair readable dodge rhythm + anti-10s-burst carapace protection).
 */
public class AntEmpressEntity extends Monster {
	public static final int ATTACK_NONE = 0;
	public static final int ATTACK_DASH = 1;
	public static final int ATTACK_ACID = 2;
	public static final int ATTACK_STOMP = 3;
	public static final int ATTACK_LEAP = 4;
	public static final int ATTACK_ROYAL_CALL = 5;
	public static final int ATTACK_PHASE_SHIFT = 6;
	public static final int ATTACK_BURROW_DOWN = 7;
	public static final int ATTACK_EMERGE_UP = 8;

	private static final double BURROW_TRIGGER_DIST = 28.0;
	private static final double EMERGE_TRIGGER_DIST = 16.0;
	private static final int NO_PLAYER_BURROW_DELAY = 60; // 3 seconds without nearby player -> burrow!

	public static final byte EVENT_SHAKE_MEDIUM = 60;
	public static final byte EVENT_SHAKE_HEAVY = 61;

	/** Client-side hook registered by MymodClient so common code triggers camera shake cleanly without client imports. */
	private static BiConsumer<AntEmpressEntity, Byte> clientCameraShakeHandler = (e, id) -> { };

	public static void setClientCameraShakeHandler(BiConsumer<AntEmpressEntity, Byte> handler) {
		clientCameraShakeHandler = handler != null ? handler : (e, id) -> { };
	}

	private static final float PHASE_2_THRESHOLD = 0.55f;
	private static final float SINGLE_HIT_DAMAGE_CAP = 12.0f;
	private static final float HARDENED_HIT_DAMAGE_CAP = 6.0f;
	private static final float PHASE_SHIFT_HIT_CAP = 2.5f;
	private static final float BURST_HARDEN_THRESHOLD = 30.0f;

	private static final EntityDataAccessor<Integer> DATA_SPECIES =
			SynchedEntityData.defineId(AntEmpressEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_PHASE =
			SynchedEntityData.defineId(AntEmpressEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_ATTACK_TYPE =
			SynchedEntityData.defineId(AntEmpressEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_ATTACK_TICK =
			SynchedEntityData.defineId(AntEmpressEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> DATA_CARAPACE_SHIELD =
			SynchedEntityData.defineId(AntEmpressEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> DATA_BURROWED =
			SynchedEntityData.defineId(AntEmpressEntity.class, EntityDataSerializers.BOOLEAN);

	private final ServerBossEvent bossEvent = new ServerBossEvent(
			Component.translatable("entity.insects.ant_empress"),
			BossEvent.BossBarColor.YELLOW,
			BossEvent.BossBarOverlay.NOTCHED_10
	);

	private float burstDamageAccum = 0.0f;
	private int carapaceHardenTicks = 0;
	private int noPlayerTicks = 0;

	private final List<ShockwaveRing> activeShockwaves = new ArrayList<>();
	private final List<UUID> summonedGuardIds = new ArrayList<>();

	public AntEmpressEntity(EntityType<? extends Monster> type, Level level) {
		super(type, level);
		this.xpReward = 120;
		this.setPersistenceRequired();
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
				.add(Attributes.MAX_HEALTH, 340.0)
				.add(Attributes.MOVEMENT_SPEED, 0.28)
				.add(Attributes.ATTACK_DAMAGE, 5.0)
				.add(Attributes.ARMOR, 8.0)
				.add(Attributes.ARMOR_TOUGHNESS, 2.0)
				.add(Attributes.KNOCKBACK_RESISTANCE, 0.85)
				.add(Attributes.FOLLOW_RANGE, 40.0)
				.add(Attributes.STEP_HEIGHT, 1.6);
	}

	@Override
	protected BodyRotationControl createBodyControl() {
		return new EmpressBodyControl(this);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_SPECIES, AntSpecies.HARVESTER.ordinal());
		builder.define(DATA_PHASE, 1);
		builder.define(DATA_ATTACK_TYPE, ATTACK_NONE);
		builder.define(DATA_ATTACK_TICK, 0);
		builder.define(DATA_CARAPACE_SHIELD, false);
		builder.define(DATA_BURROWED, false);
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(1, new EmpressCombatGoal(this));
		this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.75));
		this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 16.0f));
		this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));

		this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
		this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
	}

	public AntSpecies getSpecies() {
		return AntSpecies.byOrdinal(this.entityData.get(DATA_SPECIES));
	}

	public void setSpecies(AntSpecies species) {
		this.entityData.set(DATA_SPECIES, species.ordinal());
		updateBossBarName();
	}

	public int getPhase() { return this.entityData.get(DATA_PHASE); }

	public void setPhase(int phase) {
		this.entityData.set(DATA_PHASE, phase);
		this.bossEvent.setColor(phase >= 2 ? BossEvent.BossBarColor.RED : BossEvent.BossBarColor.YELLOW);
	}

	public int getAttackType() { return this.entityData.get(DATA_ATTACK_TYPE); }
	public void setAttackType(int attackType) { this.entityData.set(DATA_ATTACK_TYPE, attackType); }

	public int getAttackTick() { return this.entityData.get(DATA_ATTACK_TICK); }
	public void setAttackTick(int attackTick) { this.entityData.set(DATA_ATTACK_TICK, attackTick); }

	public boolean isCarapaceShieldActive() { return this.entityData.get(DATA_CARAPACE_SHIELD); }
	public void setCarapaceShieldActive(boolean active) { this.entityData.set(DATA_CARAPACE_SHIELD, active); }

	public boolean isBurrowed() { return this.entityData.get(DATA_BURROWED); }
	public void setBurrowed(boolean burrowed) {
		this.entityData.set(DATA_BURROWED, burrowed);
		this.bossEvent.setVisible(!burrowed);
	}

	private void updateBossBarName() {
		if (this.hasCustomName()) {
			this.bossEvent.setName(this.getDisplayName());
		} else {
			this.bossEvent.setName(Component.translatable("entity.insects.ant_empress." + getSpecies().id()));
		}
	}

	@Override
	public void setCustomName(@Nullable Component name) {
		super.setCustomName(name);
		updateBossBarName();
	}

	@Override
	public void startSeenByPlayer(ServerPlayer player) {
		super.startSeenByPlayer(player);
		updateBossBarName();
		this.bossEvent.addPlayer(player);
	}

	@Override
	public void stopSeenByPlayer(ServerPlayer player) {
		super.stopSeenByPlayer(player);
		this.bossEvent.removePlayer(player);
	}

	@Override
	public void handleEntityEvent(byte id) {
		if (id == EVENT_SHAKE_MEDIUM || id == EVENT_SHAKE_HEAVY) {
			clientCameraShakeHandler.accept(this, id);
			return;
		}
		super.handleEntityEvent(id);
	}

	@Override
	public void setTarget(@Nullable LivingEntity target) {
		if (target instanceof AntEmpressEntity || (target instanceof AntEntity ant && ant.isEmpressGuard())) {
			return;
		}
		super.setTarget(target);
	}

	@Override
	public boolean hurt(DamageSource source, float amount) {
		if (isBurrowed() && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			return false;
		}
		Entity attacker = source.getEntity();
		if (attacker instanceof AntEmpressEntity || (attacker instanceof AntEntity ant && ant.isEmpressGuard())) {
			return false;
		}
		return super.hurt(source, amount);
	}

	@Override
	public boolean isPushable() {
		return !isBurrowed() && getAttackType() != ATTACK_BURROW_DOWN && getAttackType() != ATTACK_EMERGE_UP && super.isPushable();
	}

	@Override
	public boolean isPickable() {
		return !isBurrowed() && super.isPickable();
	}

	@Override
	public boolean isInWall() {
		return !isBurrowed() && super.isInWall();
	}

	@Override
	public boolean canBeAffected(MobEffectInstance effect) {
		if (effect.getEffect() == MobEffects.POISON || effect.getEffect().equals(ModEffects.FORMIC_ACID)) {
			return false;
		}
		return super.canBeAffected(effect);
	}

	@Override
	public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
		return false;
	}

	@Override
	public boolean removeWhenFarAway(double distanceToClosestPlayer) {
		return false;
	}

	@Override
	protected void actuallyHurt(DamageSource source, float amount) {
		if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			super.actuallyHurt(source, amount);
			return;
		}

		int attackType = getAttackType();
		boolean phaseTransition = (attackType == ATTACK_PHASE_SHIFT);
		boolean guarded = phaseTransition || (attackType == ATTACK_ROYAL_CALL) || (this.carapaceHardenTicks > 0);

		float incoming = guarded ? amount * 0.55f : amount;
		float hpBefore = this.getHealth();
		super.actuallyHurt(source, incoming);
		float actualLoss = hpBefore - this.getHealth();

		if (actualLoss > 0.0f) {
			float cap = phaseTransition
					? PHASE_SHIFT_HIT_CAP
					: (guarded ? HARDENED_HIT_DAMAGE_CAP : SINGLE_HIT_DAMAGE_CAP);
			if (actualLoss > cap) {
				this.setHealth(hpBefore - cap);
				actualLoss = cap;
				if (this.level() instanceof ServerLevel sl) {
					sl.sendParticles(ModParticles.CHITIN_SPARK,
							this.getX(), this.getY() + 0.65, this.getZ(),
							6, 0.55, 0.25, 0.55, 0.06);
				}
			}

			if (!phaseTransition) {
				this.burstDamageAccum += actualLoss;
				if (this.burstDamageAccum >= BURST_HARDEN_THRESHOLD && this.carapaceHardenTicks <= 0) {
					this.burstDamageAccum = 0.0f;
					this.carapaceHardenTicks = 40;
					if (this.level() instanceof ServerLevel sl) {
						sl.sendParticles(ModParticles.CHITIN_SPARK,
								this.getX(), this.getY() + 0.7, this.getZ(),
								12, 0.65, 0.35, 0.65, 0.08);
						// Crisp chitinous carapace click (zero metal/shield clang!)
						sl.playSound(null, this.blockPosition(), SoundEvents.BONE_BLOCK_HIT, SoundSource.HOSTILE, 0.9f, 1.35f);
					}
				}
			}
		}
	}

	@Override
	protected void customServerAiStep() {
		super.customServerAiStep();
		this.bossEvent.setProgress(this.getHealth() / this.getMaxHealth());

		if (this.burstDamageAccum > 0.0f) {
			this.burstDamageAccum = Math.max(0.0f, this.burstDamageAccum - 0.5f);
		}
		if (this.carapaceHardenTicks > 0) {
			this.carapaceHardenTicks--;
		}

		boolean shieldNow = this.carapaceHardenTicks > 0
				|| getAttackType() == ATTACK_ROYAL_CALL
				|| getAttackType() == ATTACK_PHASE_SHIFT;
		if (isCarapaceShieldActive() != shieldNow) {
			setCarapaceShieldActive(shieldNow);
		}

		// Handle burrow-down & emerge-up transitions + underground regeneration when player leaves!
		if (this.level() instanceof ServerLevel sl) {
			if (handleBurrowLifecycle(sl)) {
				return;
			}
		}

		// Tick expanding jumpable shockwave damage rings (visualized by EmpressVfxEntity 3D ring!)
		if (!this.activeShockwaves.isEmpty() && this.level() instanceof ServerLevel sl) {
			Iterator<ShockwaveRing> it = this.activeShockwaves.iterator();
			while (it.hasNext()) {
				if (!it.next().tick(sl, this)) {
					it.remove();
				}
			}
		}
	}

	@Override
	public void die(DamageSource damageSource) {
		super.die(damageSource);
		if (!this.level().isClientSide && this.level() instanceof ServerLevel sl) {
			dismissSummonedGuards(sl);
			EmpressVfxEntity.spawn(sl, EmpressVfxEntity.TYPE_AURA_PULSE,
					this.getX(), this.getY(), this.getZ(), 24, 0.8f, 5.5f, 0.0f, false);
			sl.sendParticles(ModParticles.ROYAL_SPORE,
					this.getX(), this.getY() + 0.6, this.getZ(),
					28, 0.8, 0.45, 0.8, 0.08);
		}
	}

	@Override
	public void remove(RemovalReason reason) {
		if (!this.level().isClientSide && this.level() instanceof ServerLevel sl) {
			dismissSummonedGuards(sl);
		}
		super.remove(reason);
	}

	private void dismissSummonedGuards(ServerLevel level) {
		for (UUID id : this.summonedGuardIds) {
			Entity e = level.getEntity(id);
			if (e instanceof AntEntity ant && ant.isAlive()) {
				level.sendParticles(ModParticles.ROYAL_SPORE, ant.getX(), ant.getY() + 0.25, ant.getZ(), 5, 0.15, 0.12, 0.15, 0.02);
				ant.discard();
			}
		}
		this.summonedGuardIds.clear();
	}

	private int countAliveGuards(ServerLevel level) {
		Iterator<UUID> it = this.summonedGuardIds.iterator();
		int count = 0;
		while (it.hasNext()) {
			Entity e = level.getEntity(it.next());
			if (e instanceof AntEntity ant && ant.isAlive()) {
				count++;
			} else {
				it.remove();
			}
		}
		return count;
	}

	private void spawnShockwaveRing(ServerLevel level, double originX, double originY, double originZ) {
		this.activeShockwaves.add(new ShockwaveRing(originX, originY, originZ));
		// Custom Mowzie-style 3D expanding pixel-art ring wave with raised crest!
		EmpressVfxEntity.spawn(level, EmpressVfxEntity.TYPE_SHOCKWAVE_RING,
				originX, originY, originZ, 17, 1.2f, 8.6f, 0.0f, getPhase() >= 2);
		level.broadcastEntityEvent(this, EVENT_SHAKE_MEDIUM);
	}

	private void summonRoyalGuards(ServerLevel level, @Nullable LivingEntity target) {
		int existing = countAliveGuards(level);
		int toSpawn = Math.min(3 - existing, 2 + this.random.nextInt(2));
		AntSpecies species = getSpecies();
		for (int i = 0; i < toSpawn; i++) {
			AntEntity guard = ModEntities.ANT.create(level);
			if (guard == null) continue;
			double angle = (Math.PI * 2.0 * i) / Math.max(1, toSpawn) + this.random.nextDouble() * 0.5;
			double gx = this.getX() + Math.cos(angle) * 2.0;
			double gz = this.getZ() + Math.sin(angle) * 2.0;
			guard.moveTo(gx, this.getY() + 0.1, gz, this.getYRot(), 0.0f);
			guard.configureAsEmpressGuard(species, this.getUUID());
			if (target != null && target.isAlive()) {
				guard.setTarget(target);
			}
			level.addFreshEntity(guard);
			this.summonedGuardIds.add(guard.getUUID());
			level.sendParticles(ModParticles.ROYAL_SPORE, gx, this.getY() + 0.35, gz, 8, 0.2, 0.2, 0.2, 0.04);
		}
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource damageSource) {
		return ModSounds.EMPRESS_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return ModSounds.EMPRESS_DEATH;
	}

	@Override
	public float getVoicePitch() {
		return 1.0f + (this.random.nextFloat() - 0.5f) * 0.08f;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
		// Deep chitin tapping matching regular ants
		this.playSound(SoundEvents.SILVERFISH_STEP, 0.22f, 0.72f);
	}

	private boolean handleBurrowLifecycle(ServerLevel level) {
		int active = getAttackType();

		// 1. Currently burrowing down (24 ticks)
		if (active == ATTACK_BURROW_DOWN) {
			int t = getAttackTick();
			setAttackTick(t + 1);
			this.getNavigation().stop();
			this.setDeltaMovement(0.0, this.getDeltaMovement().y, 0.0);
			if (t % 5 == 0) {
				level.sendParticles(ModParticles.CHITIN_SPARK,
						this.getX(), this.getY() + 0.15, this.getZ(),
						5, 0.9, 0.1, 0.9, 0.04);
				level.playSound(null, this.blockPosition(), SoundEvents.ROOTED_DIRT_BREAK, SoundSource.HOSTILE, 0.7f, 0.75f);
			}
			if (t >= 24) {
				setAttackType(ATTACK_NONE);
				setAttackTick(0);
				setBurrowed(true);
				setTarget(null);
			}
			return true;
		}

		// 2. Currently emerging back up (22 ticks)
		if (active == ATTACK_EMERGE_UP) {
			int t = getAttackTick();
			setAttackTick(t + 1);
			this.getNavigation().stop();
			this.setDeltaMovement(0.0, this.getDeltaMovement().y, 0.0);
			if (t % 5 == 0) {
				level.sendParticles(ModParticles.CHITIN_SPARK,
						this.getX(), this.getY() + 0.25, this.getZ(),
						6, 1.0, 0.2, 1.0, 0.06);
			}
			if (t >= 22) {
				setAttackType(ATTACK_NONE);
				setAttackTick(0);
			}
			return true;
		}

		// 3. Fully burrowed underground: regenerate health & wait for a player to come within 16 blocks!
		if (isBurrowed()) {
			this.getNavigation().stop();
			this.setDeltaMovement(0.0, 0.0, 0.0);
			this.setTarget(null);

			// Regenerate +2.5 HP every 10 ticks (+5 HP/sec)
			if (this.tickCount % 10 == 0 && this.getHealth() < this.getMaxHealth()) {
				this.heal(2.5f);
			}
			// Subtle royal spore shimmer at burrow location so player can spot where she waits
			if (this.tickCount % 18 == 0) {
				level.sendParticles(ModParticles.ROYAL_SPORE,
						this.getX(), this.getY() + 0.18, this.getZ(),
						3, 0.65, 0.08, 0.65, 0.01);
			}

			// Check if any alive non-spectator player returned within 16 blocks
			if (this.tickCount % 10 == 0) {
				Player returning = findNearestAlivePlayer(level, EMERGE_TRIGGER_DIST);
				if (returning != null) {
					setBurrowed(false);
					this.noPlayerTicks = 0;
					setAttackType(ATTACK_EMERGE_UP);
					setAttackTick(0);
					if (!returning.isCreative()) {
						setTarget(returning);
					}
					level.playSound(null, this.blockPosition(), ModSounds.EMPRESS_ROAR, SoundSource.HOSTILE, 1.4f, 0.95f);
					level.playSound(null, this.blockPosition(), SoundEvents.WARDEN_STEP, SoundSource.HOSTILE, 1.2f, 0.7f);
					EmpressVfxEntity.spawn(level, EmpressVfxEntity.TYPE_AURA_PULSE,
							this.getX(), this.getY(), this.getZ(), 22, 0.8f, 4.8f, 0.0f, getPhase() >= 2);
					level.broadcastEntityEvent(this, EVENT_SHAKE_MEDIUM);
				}
			}
			return true;
		}

		// 4. Above ground & idle/neutral: if no player within 28 blocks for 3 seconds -> burrow underground!
		if (active == ATTACK_NONE && this.onGround()) {
			Player nearby = findNearestAlivePlayer(level, BURROW_TRIGGER_DIST);
			if (nearby == null) {
				this.noPlayerTicks++;
				if (this.noPlayerTicks >= NO_PLAYER_BURROW_DELAY) {
					this.noPlayerTicks = 0;
					setAttackType(ATTACK_BURROW_DOWN);
					setAttackTick(0);
					setTarget(null);
					this.getNavigation().stop();
					level.playSound(null, this.blockPosition(), ModSounds.EMPRESS_CHITTER, SoundSource.HOSTILE, 1.0f, 0.85f);
					return true;
				}
			} else {
				this.noPlayerTicks = 0;
			}
		}
		return false;
	}

	@Nullable
	private Player findNearestAlivePlayer(ServerLevel level, double radius) {
		double bestDistSq = radius * radius;
		Player best = null;
		for (ServerPlayer player : level.players()) {
			if (!player.isAlive() || player.isSpectator()) {
				continue;
			}
			double dSq = player.distanceToSqr(this);
			if (dSq <= bestDistSq) {
				bestDistSq = dSq;
				best = player;
			}
		}
		return best;
	}

	@Override
	public void addAdditionalSaveData(CompoundTag tag) {
		super.addAdditionalSaveData(tag);
		tag.putString("Species", getSpecies().id());
		tag.putInt("Phase", getPhase());
		tag.putBoolean("Burrowed", isBurrowed());
		ListTag guardsTag = new ListTag();
		for (UUID id : this.summonedGuardIds) {
			CompoundTag g = new CompoundTag();
			g.putUUID("Id", id);
			guardsTag.add(g);
		}
		tag.put("SummonedGuards", guardsTag);
	}

	@Override
	public void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		setSpecies(AntSpecies.byId(tag.getString("Species")));
		setPhase(Math.max(1, tag.getInt("Phase")));
		setBurrowed(tag.getBoolean("Burrowed"));
		this.summonedGuardIds.clear();
		ListTag guardsTag = tag.getList("SummonedGuards", Tag.TAG_COMPOUND);
		for (int i = 0; i < guardsTag.size(); i++) {
			CompoundTag g = guardsTag.getCompound(i);
			if (g.hasUUID("Id")) {
				this.summonedGuardIds.add(g.getUUID("Id"));
			}
		}
		updateBossBarName();
	}

	/**
	 * Mowzie-inspired smooth velocity-history BodyRotationControl so the 6-legged Empress turns organically!
	 */
	private static class EmpressBodyControl extends BodyRotationControl {
		private final AntEmpressEntity empress;
		private final double[] histX = new double[8];
		private final double[] histZ = new double[8];
		private int histIdx = 0;

		EmpressBodyControl(AntEmpressEntity empress) {
			super(empress);
			this.empress = empress;
		}

		@Override
		public void clientTick() {
			this.histX[this.histIdx] = this.empress.getX();
			this.histZ[this.histIdx] = this.empress.getZ();
			int oldest = (this.histIdx + 1) % this.histX.length;
			this.histIdx = oldest;

			double dx = this.empress.getX() - this.histX[oldest];
			double dz = this.empress.getZ() - this.histZ[oldest];
			if (dx * dx + dz * dz > 0.015 && this.empress.getAttackType() == ATTACK_NONE) {
				float moveYaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0f;
				this.empress.yBodyRot = Mth.approachDegrees(this.empress.yBodyRot, moveYaw, 10.0f);
			} else {
				this.empress.yBodyRot = Mth.approachDegrees(this.empress.yBodyRot, this.empress.yHeadRot, 7.5f);
			}
		}
	}

	/**
	 * Expanding low-to-the-ground shockwave ring hitbox synchronized with EmpressVfxEntity.TYPE_SHOCKWAVE_RING.
	 * Jumping cleanly clears the wave (dy >= 0.85 blocks above origin Y).
	 */
	private static class ShockwaveRing {
		private final double ox;
		private final double oy;
		private final double oz;
		private double radius = 1.2;
		private final Set<UUID> alreadyHit = new HashSet<>();

		ShockwaveRing(double ox, double oy, double oz) {
			this.ox = ox;
			this.oy = oy;
			this.oz = oz;
		}

		boolean tick(ServerLevel level, AntEmpressEntity empress) {
			this.radius += 0.44;
			if (this.radius > 8.6) {
				return false;
			}

			AABB box = new AABB(
					this.ox - this.radius - 1.0, this.oy - 1.2, this.oz - this.radius - 1.0,
					this.ox + this.radius + 1.0, this.oy + 1.5, this.oz + this.radius + 1.0);
			List<LivingEntity> victims = level.getEntitiesOfClass(LivingEntity.class, box,
					e -> e.isAlive()
							&& !(e instanceof AntEmpressEntity)
							&& !(e instanceof AntEntity ant && ant.isEmpressGuard())
							&& !this.alreadyHit.contains(e.getUUID()));
			for (LivingEntity victim : victims) {
				double dx = victim.getX() - this.ox;
				double dz = victim.getZ() - this.oz;
				double horizDist = Math.sqrt(dx * dx + dz * dz);
				double dy = victim.getY() - this.oy;
				if (Math.abs(horizDist - this.radius) <= 0.72 && dy >= -1.0 && dy < 0.85) {
					this.alreadyHit.add(victim.getUUID());
					victim.hurt(empress.damageSources().mobAttack(empress), 5.5f);
					double inv = horizDist > 0.01 ? 1.0 / horizDist : 0.0;
					victim.push(dx * inv * 0.5, 0.34, dz * inv * 0.5);
					victim.hurtMarked = true;
				}
			}
			return true;
		}
	}

	private static class EmpressCombatGoal extends Goal {
		private final AntEmpressEntity empress;
		private int globalAttackCooldown = 48;
		private int meleeCooldown = 0;
		private int royalCallCooldown = 160;
		private int lastSpecialAttack = ATTACK_NONE;

		private Vec3 dashDir = Vec3.ZERO;
		private float lockedDashYaw = 0.0f;
		private final Set<UUID> dashHitSet = new HashSet<>();
		private Vec3 leapTargetPos = Vec3.ZERO;
		private boolean leapSlammed = false;
		private boolean secondStompDone = false;

		EmpressCombatGoal(AntEmpressEntity empress) {
			this.empress = empress;
			this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			if (this.empress.isBurrowed()
					|| this.empress.getAttackType() == ATTACK_BURROW_DOWN
					|| this.empress.getAttackType() == ATTACK_EMERGE_UP) {
				return false;
			}
			LivingEntity target = this.empress.getTarget();
			return target != null && target.isAlive();
		}

		@Override
		public boolean canContinueToUse() {
			if (this.empress.isBurrowed()
					|| this.empress.getAttackType() == ATTACK_BURROW_DOWN
					|| this.empress.getAttackType() == ATTACK_EMERGE_UP) {
				return false;
			}
			if (this.empress.getAttackType() != ATTACK_NONE) {
				return true;
			}
			LivingEntity target = this.empress.getTarget();
			return target != null && target.isAlive();
		}

		@Override
		public void stop() {
			int cur = this.empress.getAttackType();
			if (cur != ATTACK_BURROW_DOWN && cur != ATTACK_EMERGE_UP) {
				this.empress.setAttackType(ATTACK_NONE);
				this.empress.setAttackTick(0);
			}
			this.empress.getNavigation().stop();
		}

		@Override
		public void tick() {
			if (!(this.empress.level() instanceof ServerLevel sl)) {
				return;
			}
			LivingEntity target = this.empress.getTarget();
			if (this.globalAttackCooldown > 0) this.globalAttackCooldown--;
			if (this.meleeCooldown > 0) this.meleeCooldown--;
			if (this.royalCallCooldown > 0) this.royalCallCooldown--;

			if (this.empress.getPhase() == 1
					&& this.empress.getHealth() <= this.empress.getMaxHealth() * PHASE_2_THRESHOLD
					&& this.empress.getAttackType() != ATTACK_PHASE_SHIFT) {
				startAttack(ATTACK_PHASE_SHIFT);
				sl.playSound(null, this.empress.blockPosition(), ModSounds.EMPRESS_ROAR, SoundSource.HOSTILE, 1.4f, 0.96f);
				EmpressVfxEntity.spawn(sl, EmpressVfxEntity.TYPE_AURA_PULSE,
						this.empress.getX(), this.empress.getY(), this.empress.getZ(), 32, 0.8f, 6.5f, 0.0f, true);
				sl.broadcastEntityEvent(this.empress, EVENT_SHAKE_HEAVY);
			}

			int active = this.empress.getAttackType();
			if (active != ATTACK_NONE) {
				tickActiveAttack(sl, target, active);
				return;
			}

			if (target == null || !target.isAlive()) {
				return;
			}

			this.empress.getLookControl().setLookAt(target, 30.0f, 30.0f);
			double dist = Math.sqrt(this.empress.distanceToSqr(target));

			if (dist > 4.2) {
				this.empress.getNavigation().moveTo(target, this.empress.getPhase() >= 2 ? 1.12 : 0.98);
			} else {
				this.empress.getNavigation().stop();
				if (this.meleeCooldown <= 0 && dist <= 4.1) {
					this.meleeCooldown = 34;
					this.empress.doHurtTarget(target);
					// Crisp chitin mandible snap
					sl.playSound(null, this.empress.blockPosition(), SoundEvents.EVOKER_FANGS_ATTACK, SoundSource.HOSTILE, 0.6f, 1.45f);
				}
			}

			if (this.globalAttackCooldown <= 0) {
				startAttack(chooseNextSpecial(sl, dist));
			}
		}

		private int chooseNextSpecial(ServerLevel level, double dist) {
			if (this.empress.getPhase() >= 2 && this.royalCallCooldown <= 0 && this.empress.countAliveGuards(level) < 3) {
				this.royalCallCooldown = 660;
				return ATTACK_ROYAL_CALL;
			}

			List<Integer> candidates = new ArrayList<>();
			if (dist <= 9.5) candidates.add(ATTACK_STOMP);
			if (dist >= 3.0 && dist <= 13.5) candidates.add(ATTACK_DASH);
			if (dist >= 4.0 && dist <= 18.0) candidates.add(ATTACK_LEAP);
			if (dist >= 3.5 && dist <= 22.0) candidates.add(ATTACK_ACID);
			if (candidates.isEmpty()) {
				candidates.add(ATTACK_ACID);
				candidates.add(ATTACK_LEAP);
			}
			if (candidates.size() > 1) {
				candidates.remove(Integer.valueOf(this.lastSpecialAttack));
			}
			int chosen = candidates.get(this.empress.getRandom().nextInt(candidates.size()));
			this.lastSpecialAttack = chosen;
			return chosen;
		}

		private void startAttack(int type) {
			this.empress.setAttackType(type);
			this.empress.setAttackTick(0);
			this.empress.getNavigation().stop();
			this.dashDir = Vec3.ZERO;
			this.dashHitSet.clear();
			this.leapTargetPos = Vec3.ZERO;
			this.leapSlammed = false;
			this.secondStompDone = false;
		}

		private void finishAttack(int baseCooldown) {
			this.empress.setAttackType(ATTACK_NONE);
			this.empress.setAttackTick(0);
			this.globalAttackCooldown = this.empress.getPhase() >= 2
					? Math.max(36, (int) (baseCooldown * 0.80))
					: baseCooldown;
		}

		private void tickActiveAttack(ServerLevel level, @Nullable LivingEntity target, int type) {
			int t = this.empress.getAttackTick();
			this.empress.setAttackTick(t + 1);

			switch (type) {
				case ATTACK_PHASE_SHIFT -> tickPhaseShift(level, t);
				case ATTACK_DASH -> tickMandibleDash(level, target, t);
				case ATTACK_ACID -> tickAcidBarrage(level, target, t);
				case ATTACK_STOMP -> tickSeismicStomp(level, target, t);
				case ATTACK_LEAP -> tickLeapSlam(level, target, t);
				case ATTACK_ROYAL_CALL -> tickRoyalCall(level, target, t);
				default -> finishAttack(52);
			}
		}

		private void tickPhaseShift(ServerLevel level, int t) {
			this.empress.setDeltaMovement(0.0, this.empress.getDeltaMovement().y, 0.0);
			if (t % 4 == 0) {
				level.sendParticles(ModParticles.ROYAL_SPORE,
						this.empress.getX(), this.empress.getY() + 0.75, this.empress.getZ(),
						6, 0.9, 0.35, 0.9, 0.05);
			}
			if (t == 18) {
				this.empress.setPhase(2);
				EmpressVfxEntity.spawn(level, EmpressVfxEntity.TYPE_SHOCKWAVE_RING,
						this.empress.getX(), this.empress.getY(), this.empress.getZ(), 14, 1.0f, 6.2f, 0.0f, true);
				List<Player> nearby = level.getEntitiesOfClass(Player.class, this.empress.getBoundingBox().inflate(5.5));
				for (Player p : nearby) {
					Vec3 away = p.position().subtract(this.empress.position());
					Vec3 horiz = new Vec3(away.x, 0.0, away.z);
					if (horiz.lengthSqr() > 0.001) {
						horiz = horiz.normalize().scale(0.8);
						p.push(horiz.x, 0.3, horiz.z);
						p.hurtMarked = true;
					}
				}
			}
			if (t >= 35) {
				finishAttack(38);
			}
		}

		private void tickMandibleDash(ServerLevel level, @Nullable LivingEntity target, int t) {
			if (t < 18) {
				if (target != null && t <= 10) {
					this.empress.getLookControl().setLookAt(target, 45.0f, 30.0f);
					Vec3 diff = target.position().subtract(this.empress.position());
					Vec3 horiz = new Vec3(diff.x, 0.0, diff.z);
					this.dashDir = horiz.lengthSqr() > 0.001 ? horiz.normalize() : this.empress.getLookAngle().multiply(1, 0, 1).normalize();
					this.lockedDashYaw = (float) (Mth.atan2(this.dashDir.z, this.dashDir.x) * Mth.RAD_TO_DEG) - 90.0f;
					this.empress.setYRot(this.lockedDashYaw);
					this.empress.yBodyRot = this.lockedDashYaw;
				}
				if (t == 0) {
					level.playSound(null, this.empress.blockPosition(), ModSounds.EMPRESS_CHITTER, SoundSource.HOSTILE, 1.15f, 1.0f);
				}
				return;
			}

			if (t < 30) {
				if (t == 18) {
					level.playSound(null, this.empress.blockPosition(), SoundEvents.EVOKER_FANGS_ATTACK, SoundSource.HOSTILE, 0.85f, 1.3f);
				}
				double speed = this.empress.getPhase() >= 2 ? 0.92 : 0.82;
				this.empress.setDeltaMovement(this.dashDir.x * speed, this.empress.getDeltaMovement().y, this.dashDir.z * speed);
				this.empress.hurtMarked = true;
				if (t % 2 == 0) {
					level.sendParticles(ModParticles.CHITIN_SPARK,
							this.empress.getX(), this.empress.getY() + 0.3, this.empress.getZ(),
							2, 0.25, 0.1, 0.25, 0.04);
				}

				List<LivingEntity> hits = level.getEntitiesOfClass(LivingEntity.class, this.empress.getBoundingBox().inflate(0.5),
						e -> e.isAlive() && !(e instanceof AntEmpressEntity)
								&& !(e instanceof AntEntity ant && ant.isEmpressGuard())
								&& !this.dashHitSet.contains(e.getUUID()));
				for (LivingEntity victim : hits) {
					this.dashHitSet.add(victim.getUUID());
					victim.hurt(this.empress.damageSources().mobAttack(this.empress), 6.0f);
					victim.push(this.dashDir.x * 0.85, 0.32, this.dashDir.z * 0.85);
					victim.hurtMarked = true;
				}
				return;
			}

			// Recovery window (ticks 30..53 = 1.2s)
			this.empress.setDeltaMovement(this.empress.getDeltaMovement().multiply(0.5, 1.0, 0.5));
			if (t >= 53) {
				finishAttack(54);
			}
		}

		private void tickAcidBarrage(ServerLevel level, @Nullable LivingEntity target, int t) {
			if (target != null && t <= 16) {
				this.empress.getLookControl().setLookAt(target, 35.0f, 30.0f);
				Vec3 diff = target.position().subtract(this.empress.position());
				float yaw = (float) (Mth.atan2(diff.z, diff.x) * Mth.RAD_TO_DEG) - 90.0f;
				this.empress.setYRot(yaw);
				this.empress.yBodyRot = yaw;
			}

			if (t < 16) {
				if (t == 0) {
					level.playSound(null, this.empress.blockPosition(), ModSounds.EMPRESS_CHITTER, SoundSource.HOSTILE, 0.95f, 1.1f);
				}
				return;
			}

			if (t == 16 && target != null) {
				int count = this.empress.getPhase() >= 2 ? 5 : 3;
				double spreadDeg = this.empress.getPhase() >= 2 ? 16.0 : 19.0;
				Vec3 origin = new Vec3(this.empress.getX(), this.empress.getY() + 2.0, this.empress.getZ());
				Vec3 toTarget = target.position().add(0.0, 0.4, 0.0).subtract(origin);
				double horizDist = Math.max(1.5, Math.sqrt(toTarget.x * toTarget.x + toTarget.z * toTarget.z));
				double baseYaw = Math.atan2(toTarget.z, toTarget.x);
				double speed = Mth.clamp(0.55 + horizDist * 0.038, 0.65, 1.16);
				double upward = Mth.clamp(0.22 + horizDist * 0.018, 0.26, 0.50);

				int half = count / 2;
				for (int i = -half; i <= half; i++) {
					double yawRad = baseYaw + Math.toRadians(i * spreadDeg);
					FormicAcidProjectile glob = new FormicAcidProjectile(level, this.empress);
					glob.setPos(origin.x, origin.y, origin.z);
					glob.setDeltaMovement(Math.cos(yawRad) * speed, upward, Math.sin(yawRad) * speed);
					level.addFreshEntity(glob);
				}
				// Crisp pressurized biological acid spray hiss!
				level.playSound(null, this.empress.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.HOSTILE, 0.42f, 1.65f);
			}

			if (t >= 32) {
				finishAttack(56);
			}
		}

		private void tickSeismicStomp(ServerLevel level, @Nullable LivingEntity target, int t) {
			if (target != null && t < 20) {
				this.empress.getLookControl().setLookAt(target, 30.0f, 30.0f);
			}

			if (t == 0) {
				level.playSound(null, this.empress.blockPosition(), ModSounds.EMPRESS_CHITTER, SoundSource.HOSTILE, 1.1f, 0.9f);
			}

			if (t == 20) {
				this.empress.spawnShockwaveRing(level, this.empress.getX(), this.empress.getY(), this.empress.getZ());
				// Deep heavy organic earth thump (zero anvil/metal clang!)
				level.playSound(null, this.empress.blockPosition(), SoundEvents.WARDEN_STEP, SoundSource.HOSTILE, 1.25f, 0.72f);
			}

			if (this.empress.getPhase() >= 2 && t == 36 && !this.secondStompDone) {
				this.secondStompDone = true;
				this.empress.spawnShockwaveRing(level, this.empress.getX(), this.empress.getY(), this.empress.getZ());
				level.playSound(null, this.empress.blockPosition(), SoundEvents.WARDEN_STEP, SoundSource.HOSTILE, 1.25f, 0.82f);
			}

			int endTick = this.empress.getPhase() >= 2 ? 54 : 38;
			if (t >= endTick) {
				finishAttack(58);
			}
		}

		private void tickLeapSlam(ServerLevel level, @Nullable LivingEntity target, int t) {
			if (t < 17) {
				if (target != null && t <= 8) {
					this.empress.getLookControl().setLookAt(target, 45.0f, 30.0f);
					this.leapTargetPos = target.position();
				}
				if (t == 0) {
					level.playSound(null, this.empress.blockPosition(), ModSounds.EMPRESS_CHITTER, SoundSource.HOSTILE, 1.05f, 0.92f);
				}
				return;
			}

			if (t == 17) {
				Vec3 diff = this.leapTargetPos.subtract(this.empress.position());
				double dx = diff.x;
				double dz = diff.z;
				double horiz = Math.sqrt(dx * dx + dz * dz);
				double clamped = Math.min(horiz, 13.0);
				double factor = horiz > 0.01 ? (clamped / horiz) : 0.0;
				this.empress.setDeltaMovement((dx * factor) / 14.0, 0.74, (dz * factor) / 14.0);
				this.empress.hurtMarked = true;
				level.playSound(null, this.empress.blockPosition(), SoundEvents.WARDEN_STEP, SoundSource.HOSTILE, 0.85f, 1.25f);
			}

			if (!this.leapSlammed && t > 17 && t < 44) {
				if (t >= 23 && (this.empress.onGround() || t >= 42)) {
					this.leapSlammed = true;
					performLeapImpact(level);
					this.empress.setAttackTick(44);
				}
				return;
			}

			if (t >= 68) {
				finishAttack(60);
			}
		}

		private void performLeapImpact(ServerLevel level) {
			double radius = 3.2;
			level.playSound(null, this.empress.blockPosition(), SoundEvents.WARDEN_STEP, SoundSource.HOSTILE, 1.4f, 0.62f);
			EmpressVfxEntity.spawn(level, EmpressVfxEntity.TYPE_SHOCKWAVE_RING,
					this.empress.getX(), this.empress.getY(), this.empress.getZ(), 12, 0.7f, 3.5f, 0.0f, true);
			level.sendParticles(ModParticles.CHITIN_SPARK,
					this.empress.getX(), this.empress.getY() + 0.35, this.empress.getZ(),
					14, 1.1, 0.25, 1.1, 0.09);
			level.broadcastEntityEvent(this.empress, EVENT_SHAKE_HEAVY);

			List<LivingEntity> victims = level.getEntitiesOfClass(LivingEntity.class,
					this.empress.getBoundingBox().inflate(radius, 1.5, radius),
					e -> e.isAlive() && !(e instanceof AntEmpressEntity)
							&& !(e instanceof AntEntity ant && ant.isEmpressGuard())
							&& e.distanceToSqr(this.empress) <= radius * radius + 1.0);
			for (LivingEntity victim : victims) {
				victim.hurt(this.empress.damageSources().mobAttack(this.empress), 7.0f);
				Vec3 away = victim.position().subtract(this.empress.position());
				Vec3 horiz = new Vec3(away.x, 0.0, away.z);
				if (horiz.lengthSqr() > 0.001) {
					horiz = horiz.normalize();
					victim.push(horiz.x * 0.8, 0.4, horiz.z * 0.8);
					victim.hurtMarked = true;
				}
			}
		}

		private void tickRoyalCall(ServerLevel level, @Nullable LivingEntity target, int t) {
			this.empress.setDeltaMovement(0.0, this.empress.getDeltaMovement().y, 0.0);
			if (t == 0) {
				level.playSound(null, this.empress.blockPosition(), ModSounds.EMPRESS_ROAR, SoundSource.HOSTILE, 1.4f, 1.0f);
				EmpressVfxEntity.spawn(level, EmpressVfxEntity.TYPE_AURA_PULSE,
						this.empress.getX(), this.empress.getY(), this.empress.getZ(), 28, 0.8f, 5.2f, 0.0f, true);
			}
			if (t % 4 == 0) {
				level.sendParticles(ModParticles.ROYAL_SPORE,
						this.empress.getX(), this.empress.getY() + 1.1, this.empress.getZ(),
						5, 0.7, 0.35, 0.7, 0.04);
			}
			if (t == 20) {
				this.empress.summonRoyalGuards(level, target);
			}
			if (t >= 34) {
				finishAttack(52);
			}
		}
	}
}
