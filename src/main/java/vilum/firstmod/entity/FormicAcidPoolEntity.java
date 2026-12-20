package vilum.firstmod.entity;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import vilum.firstmod.registry.ModEntities;

import java.util.List;
import java.util.UUID;

/**
 * Temporary non-destructive Formic Acid Pool (Калюжа мурашиної кислоти).
 * Lasts 4 seconds (80 ticks), never breaks or modifies blocks, and applies light acid damage +
 * Poison/Slowness to players who stand inside (giving Ant Antibiotics real tactical value!).
 */
public class FormicAcidPoolEntity extends Entity {
	public static final int MAX_LIFETIME_TICKS = 80; // 4 seconds
	public static final float RADIUS = 1.6f;
	private static final DustParticleOptions ACID_DUST = new DustParticleOptions(new Vector3f(0.45f, 0.88f, 0.22f), 1.15f);

	private int ageTicks = 0;
	@Nullable
	private UUID ownerUuid;

	public FormicAcidPoolEntity(EntityType<? extends FormicAcidPoolEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
	}

	public static FormicAcidPoolEntity create(ServerLevel level, double x, double y, double z, @Nullable LivingEntity owner) {
		FormicAcidPoolEntity pool = new FormicAcidPoolEntity(ModEntities.FORMIC_ACID_POOL, level);
		pool.setPos(x, y, z);
		if (owner != null) {
			pool.ownerUuid = owner.getUUID();
		}
		return pool;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		// No synced entity data needed
	}

	@Override
	public void tick() {
		super.tick();
		this.ageTicks++;

		if (this.level().isClientSide) {
			// Bubbling emerald-amber acid puddle visuals on the ground
			for (int i = 0; i < 4; i++) {
				double angle = this.random.nextDouble() * Math.PI * 2.0;
				double dist = Math.sqrt(this.random.nextDouble()) * RADIUS;
				double px = this.getX() + Math.cos(angle) * dist;
				double pz = this.getZ() + Math.sin(angle) * dist;
				double py = this.getY() + 0.06;
				this.level().addParticle(ACID_DUST, px, py, pz, 0.0, 0.02, 0.0);
			}
			if (this.ageTicks % 4 == 0) {
				double angle = this.random.nextDouble() * Math.PI * 2.0;
				double dist = this.random.nextDouble() * (RADIUS * 0.85);
				this.level().addParticle(ParticleTypes.ITEM_SLIME,
						this.getX() + Math.cos(angle) * dist, this.getY() + 0.08, this.getZ() + Math.sin(angle) * dist,
						0.0, 0.06, 0.0);
			}
			return;
		}

		if (this.ageTicks >= MAX_LIFETIME_TICKS) {
			this.discard();
			return;
		}

		if (this.ageTicks % 15 == 1 && this.level() instanceof ServerLevel serverLevel) {
			LivingEntity owner = (this.ownerUuid != null && serverLevel.getEntity(this.ownerUuid) instanceof LivingEntity le) ? le : null;
			AABB area = new AABB(
					this.getX() - RADIUS, this.getY() - 0.3, this.getZ() - RADIUS,
					this.getX() + RADIUS, this.getY() + 0.9, this.getZ() + RADIUS);
			List<LivingEntity> victims = serverLevel.getEntitiesOfClass(LivingEntity.class, area,
					e -> e.isAlive()
							&& !(e instanceof AntEmpressEntity)
							&& !(e instanceof AntEntity ant && ant.isEmpressGuard())
							&& e.distanceToSqr(this.getX(), e.getY(), this.getZ()) <= RADIUS * RADIUS);
			for (LivingEntity victim : victims) {
				victim.hurt(owner != null ? this.damageSources().indirectMagic(this, owner) : this.damageSources().magic(), 1.5f);
				victim.addEffect(new MobEffectInstance(MobEffects.POISON, 60, 0));
				victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 45, 0));
			}
		}
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
		this.ageTicks = tag.getInt("AgeTicks");
		this.ownerUuid = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
	}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
		tag.putInt("AgeTicks", this.ageTicks);
		if (this.ownerUuid != null) {
			tag.putUUID("Owner", this.ownerUuid);
		}
	}

	@Override
	public boolean isPickable() {
		return false;
	}

	@Override
	public boolean isPushable() {
		return false;
	}
}
