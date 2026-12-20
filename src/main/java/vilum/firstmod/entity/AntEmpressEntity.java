package vilum.firstmod.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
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
import org.joml.Vector3f;
import vilum.firstmod.colony.AntSpecies;
import vilum.firstmod.registry.ModEntities;
import vilum.firstmod.registry.ModSounds;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * The Ant Empress Boss (Імператриця мурах):
 * - 1-block-tall giant royal Queen matching the AntSpecies of the 3 Queens used to craft her Imperial Larva.
 * - Balanced for midgame (iron / unenchanted diamond gear) ~3-minute dodge-focused fight with anti-burst chitin carapace.
 * - ZERO block breaking: completely safe to summon inside or near a player's base!
 * - 2 phases + 5 distinct telegraphed attacks:
 *   1. Mandible Lunge (Dash)
 *   2. Formic Acid Fan Barrage (spawns temporary acid pools)
 *   3. Seismic Stomp (expanding ground shockwave ring that players jump over!)
 *   4. Imperial Leap Slam (visible landing indicator ring to run out of!)
 *   5. Royal Guard Summon (Phase 2 only, rare summon of 2-3 Royal Soldiers that vanish on boss death)
 * - Drops strictly 1x Empress Crown (with empty gem socket) + 1x Royal Jelly (via loot table).
 */
public class AntEmpressEntity extends Monster {
	public static final int ATTACK_NONE = 0;
	public static final int ATTACK_DASH = 1;
	public static final int ATTACK_ACID = 2;
	public static final int ATTACK_STOMP = 3;
	public static final int ATTACK_LEAP = 4;
	public static final int ATTACK_ROYAL_CALL = 5;
	public static final int ATTACK_PHASE_SHIFT = 6;

	private static final float PHASE_2_THRESHOLD = 0.55f;
	private static final float SINGLE_HIT_DAMAGE_CAP = 12.0f;
	private static final float HARDENED_HIT_DAMAGE_CAP = 6.0f;
	private static final float PHASE_SHIFT_HIT_CAP = 2.5f;
	private static final float BURST_HARDEN_THRESHOLD = 30.0f;

	private static final DustParticleOptions GOLD_TELEGRAPH = new DustParticleOptions(new Vector3f(0.98f, 0.80f, 0.22f), 1.35f);
	private static final DustParticleOptions CRIMSON_TELEGRAPH = new DustParticleOptions(new Vector3f(0.92f, 0.24f, 0.18f), 1.45f);
	private static final DustParticleOptions ACID_TELEGRAPH = new DustParticleOptions(new Vector3f(0.48f, 0.92f, 0.22f), 1.25f);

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

	private final ServerBossEvent bossEvent = new ServerBossEvent(
			Component.translatable("entity.insects.ant_empress"),
			BossEvent.BossBarColor.YELLOW,
			BossEvent.BossBarOverlay.NOTCHED_10
	);

	// Anti-10s-burst protection state
	private float burstDamageAccum = 0.0f;
	private int carapaceHardenTicks = 0;

	// Active ground shockwave rings (allows Phase 2 double-stomp waves to coexist cleanly!)
	private final List<ShockwaveRing> activeShockwaves = new ArrayList<>();

	// Summoned Royal Guard soldiers (automatically cleared when Empress dies)
	private final List<UUID> summonedGuardIds = new ArrayList<>();

	public AntEmpressEntity(EntityType<? extends Monster> type, Level level) {
		super(type, level);
		this.xpReward = 120;
		this.setPersistenceRequired();
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
				.add(Attributes.MAX_HEALTH, 340.0)
				.add(Attributes.MOVEMENT_SPEED, 0.29)
				.add(Attributes.ATTACK_DAMAGE, 6.5)
				.add(Attributes.ARMOR, 8.0)
				.add(Attributes.ARMOR_TOUGHNESS, 2.0)
				.add(Attributes.KNOCKBACK_RESISTANCE, 0.85)
				.add(Attributes.FOLLOW_RANGE, 40.0)
				.add(Attributes.STEP_HEIGHT, 1.1);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_SPECIES, AntSpecies.HARVESTER.ordinal());
		builder.define(DATA_PHASE, 1);
		builder.define(DATA_ATTACK_TYPE, ATTACK_NONE);
		builder.define(DATA_ATTACK_TICK, 0);
		builder.define(DATA_CARAPACE_SHIELD, false);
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

	public int getPhase() {
		return this.entityData.get(DATA_PHASE);
	}

	public void setPhase(int phase) {
		this.entityData.set(DATA_PHASE, phase);
		this.bossEvent.setColor(phase >= 2 ? BossEvent.BossBarColor.RED : BossEvent.BossBarColor.YELLOW);
	}

	public int getAttackType() {
		return this.entityData.get(DATA_ATTACK_TYPE);
	}

	public void setAttackType(int attackType) {
		this.entityData.set(DATA_ATTACK_TYPE, attackType);
	}

	public int getAttackTick() {
		return this.entityData.get(DATA_ATTACK_TICK);
	}

	public void setAttackTick(int attackTick) {
		this.entityData.set(DATA_ATTACK_TICK, attackTick);
	}

	public boolean isCarapaceShieldActive() {
		return this.entityData.get(DATA_CARAPACE_SHIELD);
	}

	public void setCarapaceShieldActive(boolean active) {
		this.entityData.set(DATA_CARAPACE_SHIELD, active);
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
	public boolean canBeAffected(MobEffectInstance effect) {
		// Immune to her own formic acid poison and slowness
		if (effect.getEffect() == MobEffects.POISON) {
			return false;
		}
		return super.canBeAffected(effect);
	}

	@Override
	public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
		return false; // Imperial Leap Slam should never hurt the Empress!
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
					sl.sendParticles(ParticleTypes.WAX_ON,
							this.getX(), this.getY() + 0.65, this.getZ(),
							6, 0.55, 0.3, 0.55, 0.05);
				}
			}

			// Sliding burst-damage window prevents overgeared 10-second melt while feeling natural in iron/diamond gear
			if (!phaseTransition) {
				this.burstDamageAccum += actualLoss;
				if (this.burstDamageAccum >= BURST_HARDEN_THRESHOLD && this.carapaceHardenTicks <= 0) {
					this.burstDamageAccum = 0.0f;
					this.carapaceHardenTicks = 40; // 2 seconds of golden chitin hardening
					if (this.level() instanceof ServerLevel sl) {
						sl.sendParticles(ParticleTypes.ENCHANTED_HIT,
								this.getX(), this.getY() + 0.7, this.getZ(),
								14, 0.65, 0.35, 0.65, 0.08);
						sl.playSound(null, this.blockPosition(), SoundEvents.SHIELD_BLOCK, SoundSource.HOSTILE, 0.9f, 1.35f);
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
		if (shieldNow && this.tickCount % 5 == 0 && this.level() instanceof ServerLevel sl) {
			sl.sendParticles(ParticleTypes.WAX_ON,
					this.getX(), this.getY() + 0.65, this.getZ(),
					3, 0.65, 0.3, 0.65, 0.02);
		}

		// Tick expanding ground shockwave rings from Seismic Stomp (ZERO block destruction!)
		if (!this.activeShockwaves.isEmpty() && this.level() instanceof ServerLevel sl) {
			Iterator<ShockwaveRing> it = this.activeShockwaves.iterator();
			while (it.hasNext()) {
				ShockwaveRing ring = it.next();
				if (!ring.tick(sl, this)) {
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
			sl.sendParticles(ParticleTypes.TOTEM_OF_UNDYING,
					this.getX(), this.getY() + 0.6, this.getZ(),
					40, 0.8, 0.5, 0.8, 0.18);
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
				level.sendParticles(ParticleTypes.POOF, ant.getX(), ant.getY() + 0.2, ant.getZ(), 6, 0.15, 0.15, 0.15, 0.02);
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

	private void spawnShockwaveRing(double originX, double originY, double originZ) {
		this.activeShockwaves.add(new ShockwaveRing(originX, originY, originZ));
	}

	private void summonRoyalGuards(ServerLevel level, @Nullable LivingEntity target) {
		int existing = countAliveGuards(level);
		int toSpawn = Math.min(3 - existing, 2 + this.random.nextInt(2));
		AntSpecies species = getSpecies();
		for (int i = 0; i < toSpawn; i++) {
			AntEntity guard = ModEntities.ANT.create(level);
			if (guard == null) {
				continue;
			}
			double angle = (Math.PI * 2.0 * i) / Math.max(1, toSpawn) + this.random.nextDouble() * 0.5;
			double gx = this.getX() + Math.cos(angle) * 1.8;
			double gz = this.getZ() + Math.sin(angle) * 1.8;
			guard.moveTo(gx, this.getY() + 0.1, gz, this.getYRot(), 0.0f);
			guard.configureAsEmpressGuard(species, this.getUUID());
			if (target != null && target.isAlive()) {
				guard.setTarget(target);
			}
			level.addFreshEntity(guard);
			this.summonedGuardIds.add(guard.getUUID());
			level.sendParticles(ParticleTypes.WAX_ON, gx, this.getY() + 0.35, gz, 10, 0.25, 0.25, 0.25, 0.04);
		}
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
		// Deep resonant royal stridulation
		return 0.56f + (this.random.nextFloat() - 0.5f) * 0.08f;
	}

	@Override
	protected float getSoundVolume() {
		return 1.35f;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
		this.playSound(SoundEvents.SPIDER_STEP, 0.45f, 0.65f);
	}

	@Override
	public void addAdditionalSaveData(CompoundTag tag) {
		super.addAdditionalSaveData(tag);
		tag.putString("Species", getSpecies().id());
		tag.putInt("Phase", getPhase());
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
	 * Expanding low-to-the-ground golden shockwave ring that players can cleanly jump over!
	 * Zero block modification.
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
			this.radius += 0.46;
			if (this.radius > 8.6) {
				return false;
			}

			// Draw crisp visible golden ring on ground so players time their jump cleanly
			int points = Math.max(16, (int) (this.radius * 7));
			DustParticleOptions ringDust = empress.getPhase() >= 2 ? CRIMSON_TELEGRAPH : GOLD_TELEGRAPH;
			for (int i = 0; i < points; i++) {
				double angle = (Math.PI * 2.0 * i) / points;
				double px = this.ox + Math.cos(angle) * this.radius;
				double pz = this.oz + Math.sin(angle) * this.radius;
				level.sendParticles(ringDust, px, this.oy + 0.22, pz, 1, 0.04, 0.05, 0.04, 0.0);
			}

			// Check ground-level victims (jumping >= 0.85 blocks above origin Y cleanly dodges!)
			AABB box = new AABB(
					this.ox - this.radius - 1.0, this.oy - 1.2, this.oz - this.radius - 1.0,
					this.ox + this.radius + 1.0, this.oy + 1.5, this.oz + this.radius + 1.0);
			List<LivingEntity> victims = level.getEntitiesOfClass(LivingEntity.class, box,
					e -> e.isAlive()
							&& e != empress
							&& !(e instanceof AntEntity ant && ant.isEmpressGuard())
							&& !this.alreadyHit.contains(e.getUUID()));
			for (LivingEntity victim : victims) {
				double dx = victim.getX() - this.ox;
				double dz = victim.getZ() - this.oz;
				double horizDist = Math.sqrt(dx * dx + dz * dz);
				double dy = victim.getY() - this.oy;
				if (Math.abs(horizDist - this.radius) <= 0.72 && dy >= -1.0 && dy < 0.85) {
					this.alreadyHit.add(victim.getUUID());
					victim.hurt(empress.damageSources().mobAttack(empress), 6.5f);
					double inv = horizDist > 0.01 ? 1.0 / horizDist : 0.0;
					victim.push(dx * inv * 0.55, 0.36, dz * inv * 0.55);
					victim.hurtMarked = true;
				}
			}
			return true;
		}
	}

	/**
	 * Main boss choreography AI: paces between melee pressure and 5 telegraphed dodgeable special attacks.
	 */
	private static class EmpressCombatGoal extends Goal {
		private final AntEmpressEntity empress;
		private int globalAttackCooldown = 35;
		private int meleeCooldown = 0;
		private int royalCallCooldown = 140;
		private int lastSpecialAttack = ATTACK_NONE;

		// Per-attack transient state
		private Vec3 dashDir = Vec3.ZERO;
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
			LivingEntity target = this.empress.getTarget();
			return target != null && target.isAlive();
		}

		@Override
		public boolean canContinueToUse() {
			if (this.empress.getAttackType() != ATTACK_NONE) {
				return true;
			}
			LivingEntity target = this.empress.getTarget();
			return target != null && target.isAlive();
		}

		@Override
		public void stop() {
			this.empress.setAttackType(ATTACK_NONE);
			this.empress.setAttackTick(0);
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

			// Trigger Phase 2 cinematic transition once when HP drops <= 55%
			if (this.empress.getPhase() == 1
					&& this.empress.getHealth() <= this.empress.getMaxHealth() * PHASE_2_THRESHOLD
					&& this.empress.getAttackType() != ATTACK_PHASE_SHIFT) {
				startAttack(ATTACK_PHASE_SHIFT);
				sl.playSound(null, this.empress.blockPosition(), ModSounds.ANT_HURT, SoundSource.HOSTILE, 1.8f, 0.45f);
				sl.playSound(null, this.empress.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.HOSTILE, 0.9f, 1.25f);
			}

			int active = this.empress.getAttackType();
			if (active != ATTACK_NONE) {
				tickActiveAttack(sl, target, active);
				return;
			}

			if (target == null || !target.isAlive()) {
				return;
			}

			// Neutral phase: stalk target, deliver occasional mandible bite if hugging closely, pick next telegraphed attack!
			this.empress.getLookControl().setLookAt(target, 30.0f, 30.0f);
			double distSq = this.empress.distanceToSqr(target);
			double dist = Math.sqrt(distSq);

			if (dist > 3.2) {
				this.empress.getNavigation().moveTo(target, this.empress.getPhase() >= 2 ? 1.15 : 1.0);
			} else {
				this.empress.getNavigation().stop();
				if (this.meleeCooldown <= 0 && dist <= 3.1) {
					this.meleeCooldown = 28;
					this.empress.doHurtTarget(target);
					sl.playSound(null, this.empress.blockPosition(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.HOSTILE, 0.7f, 0.75f);
				}
			}

			if (this.globalAttackCooldown <= 0) {
				int next = chooseNextSpecial(sl, dist);
				startAttack(next);
			}
		}

		private int chooseNextSpecial(ServerLevel level, double dist) {
			// Phase 2: rare Royal Guard summon if cooldown ready and < 3 guards alive
			if (this.empress.getPhase() >= 2 && this.royalCallCooldown <= 0 && this.empress.countAliveGuards(level) < 3) {
				this.royalCallCooldown = 640; // ~32 seconds
				return ATTACK_ROYAL_CALL;
			}

			List<Integer> candidates = new ArrayList<>();
			if (dist <= 9.5) {
				candidates.add(ATTACK_STOMP);
			}
			if (dist >= 3.0 && dist <= 13.5) {
				candidates.add(ATTACK_DASH);
			}
			if (dist >= 4.0 && dist <= 18.0) {
				candidates.add(ATTACK_LEAP);
			}
			if (dist >= 3.5 && dist <= 22.0) {
				candidates.add(ATTACK_ACID);
			}
			if (candidates.isEmpty()) {
				candidates.add(ATTACK_ACID);
				candidates.add(ATTACK_LEAP);
			}
			// Avoid repeating the exact same move twice in a row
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
					? Math.max(24, (int) (baseCooldown * 0.78))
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
				default -> finishAttack(35);
			}
		}

		private void tickPhaseShift(ServerLevel level, int t) {
			this.empress.setDeltaMovement(0.0, this.empress.getDeltaMovement().y, 0.0);
			if (t % 3 == 0) {
				level.sendParticles(CRIMSON_TELEGRAPH,
						this.empress.getX(), this.empress.getY() + 0.75, this.empress.getZ(),
						14, 1.0, 0.45, 1.0, 0.04);
				level.sendParticles(ParticleTypes.WAX_ON,
						this.empress.getX(), this.empress.getY() + 0.9, this.empress.getZ(),
						6, 0.7, 0.3, 0.7, 0.04);
			}
			if (t == 18) {
				this.empress.setPhase(2);
				// Gentle non-damaging radial gust pushes hugging players back cleanly
				List<Player> nearby = level.getEntitiesOfClass(Player.class, this.empress.getBoundingBox().inflate(5.5));
				for (Player p : nearby) {
					Vec3 away = p.position().subtract(this.empress.position());
					Vec3 horiz = new Vec3(away.x, 0.0, away.z);
					if (horiz.lengthSqr() > 0.001) {
						horiz = horiz.normalize().scale(0.85);
						p.push(horiz.x, 0.32, horiz.z);
						p.hurtMarked = true;
					}
				}
				level.playSound(null, this.empress.blockPosition(), SoundEvents.TOTEM_USE, SoundSource.HOSTILE, 0.7f, 0.85f);
			}
			if (t >= 35) {
				finishAttack(26);
			}
		}

		private void tickMandibleDash(ServerLevel level, @Nullable LivingEntity target, int t) {
			// Ticks 0..17 (0.9s): crouch telegraph + visible golden direction line
			if (t < 18) {
				if (target != null && t <= 12) {
					this.empress.getLookControl().setLookAt(target, 45.0f, 30.0f);
					Vec3 diff = target.position().subtract(this.empress.position());
					Vec3 horiz = new Vec3(diff.x, 0.0, diff.z);
					this.dashDir = horiz.lengthSqr() > 0.001 ? horiz.normalize() : this.empress.getLookAngle().multiply(1, 0, 1).normalize();
					float yaw = (float) (Mth.atan2(this.dashDir.z, this.dashDir.x) * (180.0 / Math.PI)) - 90.0f;
					this.empress.setYRot(yaw);
					this.empress.yBodyRot = yaw;
				}
				if (t == 0) {
					level.playSound(null, this.empress.blockPosition(), ModSounds.ANT_HURT, SoundSource.HOSTILE, 1.1f, 0.75f);
				}
				if (t % 2 == 0 && this.dashDir.lengthSqr() > 0.01) {
					for (int step = 1; step <= 6; step++) {
						double px = this.empress.getX() + this.dashDir.x * step;
						double pz = this.empress.getZ() + this.dashDir.z * step;
						level.sendParticles(GOLD_TELEGRAPH, px, this.empress.getY() + 0.25, pz, 1, 0.08, 0.05, 0.08, 0.0);
					}
				}
				return;
			}

			// Ticks 18..29 (0.6s): rapid lunge along locked vector
			if (t < 30) {
				if (t == 18) {
					level.playSound(null, this.empress.blockPosition(), SoundEvents.RAVAGER_ATTACK, SoundSource.HOSTILE, 0.9f, 1.2f);
				}
				double speed = this.empress.getPhase() >= 2 ? 0.94 : 0.84;
				this.empress.setDeltaMovement(this.dashDir.x * speed, this.empress.getDeltaMovement().y, this.dashDir.z * speed);
				this.empress.hurtMarked = true;
				level.sendParticles(ParticleTypes.CLOUD, this.empress.getX(), this.empress.getY() + 0.2, this.empress.getZ(), 2, 0.25, 0.05, 0.25, 0.02);

				List<LivingEntity> hits = level.getEntitiesOfClass(LivingEntity.class, this.empress.getBoundingBox().inflate(0.55),
						e -> e.isAlive() && e != this.empress
								&& !(e instanceof AntEntity ant && ant.isEmpressGuard())
								&& !this.dashHitSet.contains(e.getUUID()));
				for (LivingEntity victim : hits) {
					this.dashHitSet.add(victim.getUUID());
					victim.hurt(this.empress.damageSources().mobAttack(this.empress), 7.0f);
					victim.push(this.dashDir.x * 0.9, 0.34, this.dashDir.z * 0.9);
					victim.hurtMarked = true;
				}
				return;
			}

			// Ticks 30..53 (1.2s): recovery counter-attack window
			this.empress.setDeltaMovement(this.empress.getDeltaMovement().multiply(0.5, 1.0, 0.5));
			if (t >= 53) {
				finishAttack(38);
			}
		}

		private void tickAcidBarrage(ServerLevel level, @Nullable LivingEntity target, int t) {
			if (target != null && t <= 16) {
				this.empress.getLookControl().setLookAt(target, 35.0f, 30.0f);
				Vec3 diff = target.position().subtract(this.empress.position());
				float yaw = (float) (Mth.atan2(diff.z, diff.x) * (180.0 / Math.PI)) - 90.0f;
				this.empress.setYRot(yaw);
				this.empress.yBodyRot = yaw;
			}

			// Ticks 0..15: abdomen raised, sizzling acid warning particles
			if (t < 16) {
				if (t == 0) {
					level.playSound(null, this.empress.blockPosition(), SoundEvents.SLIME_ATTACK, SoundSource.HOSTILE, 0.9f, 0.7f);
				}
				if (t % 2 == 0) {
					level.sendParticles(ACID_TELEGRAPH,
							this.empress.getX(), this.empress.getY() + 1.15, this.empress.getZ(),
							4, 0.45, 0.25, 0.45, 0.02);
				}
				return;
			}

			// Tick 16: launch ballistic fan of 3 (Phase 1) or 5 (Phase 2) acid projectiles
			if (t == 16 && target != null) {
				int count = this.empress.getPhase() >= 2 ? 5 : 3;
				double spreadDeg = this.empress.getPhase() >= 2 ? 16.0 : 19.0;
				Vec3 origin = new Vec3(this.empress.getX(), this.empress.getY() + 1.05, this.empress.getZ());
				Vec3 toTarget = target.position().add(0.0, 0.4, 0.0).subtract(origin);
				double horizDist = Math.max(1.5, Math.sqrt(toTarget.x * toTarget.x + toTarget.z * toTarget.z));
				double baseYaw = Math.atan2(toTarget.z, toTarget.x);
				double speed = Mth.clamp(0.55 + horizDist * 0.038, 0.65, 1.18);
				double upward = Mth.clamp(0.22 + horizDist * 0.018, 0.26, 0.52);

				int half = count / 2;
				for (int i = -half; i <= half; i++) {
					double yawRad = baseYaw + Math.toRadians(i * spreadDeg);
					FormicAcidProjectile glob = new FormicAcidProjectile(level, this.empress);
					glob.setPos(origin.x, origin.y, origin.z);
					glob.setDeltaMovement(Math.cos(yawRad) * speed, upward, Math.sin(yawRad) * speed);
					level.addFreshEntity(glob);
				}
				level.playSound(null, this.empress.blockPosition(), SoundEvents.LLAMA_SPIT, SoundSource.HOSTILE, 1.1f, 0.65f);
			}

			if (t >= 32) {
				finishAttack(42);
			}
		}

		private void tickSeismicStomp(ServerLevel level, @Nullable LivingEntity target, int t) {
			if (target != null && t < 20) {
				this.empress.getLookControl().setLookAt(target, 30.0f, 30.0f);
			}

			// Ticks 0..19 (1.0s): rears up onto hind legs, crown blazes with gold telegraph
			if (t < 20) {
				if (t == 0) {
					level.playSound(null, this.empress.blockPosition(), SoundEvents.BELL_BLOCK, SoundSource.HOSTILE, 0.8f, 0.7f);
				}
				if (t % 3 == 0) {
					level.sendParticles(ParticleTypes.END_ROD,
							this.empress.getX(), this.empress.getY() + 1.35, this.empress.getZ(),
							4, 0.35, 0.25, 0.35, 0.02);
				}
				return;
			}

			// Tick 20: primary stomp shockwave ring!
			if (t == 20) {
				this.empress.spawnShockwaveRing(this.empress.getX(), this.empress.getY(), this.empress.getZ());
				level.playSound(null, this.empress.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 0.75f, 0.65f);
				level.sendParticles(ParticleTypes.EXPLOSION, this.empress.getX(), this.empress.getY() + 0.15, this.empress.getZ(), 1, 0, 0, 0, 0);
			}

			// Phase 2 bonus: second stomp ring 16 ticks later!
			if (this.empress.getPhase() >= 2 && t == 36 && !this.secondStompDone) {
				this.secondStompDone = true;
				this.empress.spawnShockwaveRing(this.empress.getX(), this.empress.getY(), this.empress.getZ());
				level.playSound(null, this.empress.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 0.75f, 0.8f);
			}

			int endTick = this.empress.getPhase() >= 2 ? 54 : 38;
			if (t >= endTick) {
				finishAttack(44);
			}
		}

		private void tickLeapSlam(ServerLevel level, @Nullable LivingEntity target, int t) {
			// Ticks 0..16 (0.85s): lock landing zone at tick 8 & paint bright landing ring on floor!
			if (t < 17) {
				if (target != null && t <= 8) {
					this.empress.getLookControl().setLookAt(target, 45.0f, 30.0f);
					this.leapTargetPos = target.position();
				}
				if (t == 0) {
					level.playSound(null, this.empress.blockPosition(), ModSounds.ANT_HURT, SoundSource.HOSTILE, 1.0f, 0.62f);
				}
				if (this.leapTargetPos.lengthSqr() > 0.01 && t % 2 == 0) {
					drawLandingZoneRing(level, this.leapTargetPos, 3.2);
				}
				return;
			}

			// Tick 17: launch along parabolic trajectory to locked target spot (non-homing so player can run out!)
			if (t == 17) {
				Vec3 diff = this.leapTargetPos.subtract(this.empress.position());
				double dx = diff.x;
				double dz = diff.z;
				double horiz = Math.sqrt(dx * dx + dz * dz);
				double clamped = Math.min(horiz, 13.0);
				double factor = horiz > 0.01 ? (clamped / horiz) : 0.0;
				double vx = (dx * factor) / 14.0;
				double vz = (dz * factor) / 14.0;
				double vy = 0.74;
				this.empress.setDeltaMovement(vx, vy, vz);
				this.empress.hurtMarked = true;
				level.playSound(null, this.empress.blockPosition(), SoundEvents.GOAT_LONG_JUMP, SoundSource.HOSTILE, 1.0f, 0.65f);
			}

			// Keep painting landing indicator while airborne
			if (!this.leapSlammed && t > 17 && t < 44) {
				if (t % 2 == 0 && this.leapTargetPos.lengthSqr() > 0.01) {
					drawLandingZoneRing(level, this.leapTargetPos, 3.2);
				}
				if (t >= 23 && (this.empress.onGround() || t >= 42)) {
					this.leapSlammed = true;
					performLeapImpact(level);
					this.empress.setAttackTick(44); // Enter 24-tick recovery window
				}
				return;
			}

			// Recovery window (ticks 44..67 = 1.2s)
			if (t >= 68) {
				finishAttack(44);
			}
		}

		private void drawLandingZoneRing(ServerLevel level, Vec3 center, double radius) {
			int pts = 20;
			for (int i = 0; i < pts; i++) {
				double a = (Math.PI * 2.0 * i) / pts;
				level.sendParticles(CRIMSON_TELEGRAPH,
						center.x + Math.cos(a) * radius, center.y + 0.15, center.z + Math.sin(a) * radius,
						1, 0.04, 0.04, 0.04, 0.0);
			}
		}

		private void performLeapImpact(ServerLevel level) {
			double radius = 3.2;
			level.playSound(null, this.empress.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 0.75f, 1.15f);
			level.sendParticles(ParticleTypes.EXPLOSION, this.empress.getX(), this.empress.getY() + 0.3, this.empress.getZ(), 2, 0.6, 0.2, 0.6, 0.0);
			for (int i = 0; i < 24; i++) {
				double a = (Math.PI * 2.0 * i) / 24.0;
				level.sendParticles(GOLD_TELEGRAPH,
						this.empress.getX() + Math.cos(a) * radius, this.empress.getY() + 0.25, this.empress.getZ() + Math.sin(a) * radius,
						1, 0.1, 0.1, 0.1, 0.02);
			}
			List<LivingEntity> victims = level.getEntitiesOfClass(LivingEntity.class,
					this.empress.getBoundingBox().inflate(radius, 1.5, radius),
					e -> e.isAlive() && e != this.empress
							&& !(e instanceof AntEntity ant && ant.isEmpressGuard())
							&& e.distanceToSqr(this.empress) <= radius * radius + 1.0);
			for (LivingEntity victim : victims) {
				victim.hurt(this.empress.damageSources().mobAttack(this.empress), 8.0f);
				Vec3 away = victim.position().subtract(this.empress.position());
				Vec3 horiz = new Vec3(away.x, 0.0, away.z);
				if (horiz.lengthSqr() > 0.001) {
					horiz = horiz.normalize();
					victim.push(horiz.x * 0.85, 0.42, horiz.z * 0.85);
					victim.hurtMarked = true;
				}
			}
		}

		private void tickRoyalCall(ServerLevel level, @Nullable LivingEntity target, int t) {
			this.empress.setDeltaMovement(0.0, this.empress.getDeltaMovement().y, 0.0);
			if (t == 0) {
				level.playSound(null, this.empress.blockPosition(), ModSounds.ANT_HURT, SoundSource.HOSTILE, 1.5f, 0.50f);
				level.playSound(null, this.empress.blockPosition(), SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 0.7f, 1.35f);
			}
			if (t % 3 == 0) {
				level.sendParticles(ParticleTypes.WAX_ON,
						this.empress.getX(), this.empress.getY() + 1.2, this.empress.getZ(),
						8, 0.8, 0.4, 0.8, 0.04);
			}
			if (t == 20) {
				this.empress.summonRoyalGuards(level, target);
			}
			if (t >= 34) {
				finishAttack(40);
			}
		}
	}
}
