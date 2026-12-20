package vilum.firstmod.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;
import vilum.firstmod.registry.ModEffects;
import vilum.firstmod.registry.ModEntities;
import vilum.firstmod.registry.ModParticles;

import java.util.List;
import java.util.UUID;

/**
 * Temporary non-destructive Formic Acid Pool (Калюжа мурашиної кислоти).
 * Rendered via a custom bubbling 3D pixel-art puddle quad + custom ACID_DROPLET pops (ZERO vanilla slime/redstone particles!).
 * Applies custom ModEffects.FORMIC_ACID (curable by Ant Antibiotics) instead of vanilla Poison/Slowness.
 */
public class FormicAcidPoolEntity extends Entity {
	public static final int MAX_LIFETIME_TICKS = 80; // 4 seconds
	public static final float RADIUS = 1.6f;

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

	public int getAgeTicks() {
		return this.ageTicks;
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
			// Subtle custom pixel-art acid droplets popping from the rendered 3D puddle surface
			if (this.ageTicks % 3 == 0) {
				double angle = this.random.nextDouble() * Math.PI * 2.0;
				double dist = Math.sqrt(this.random.nextDouble()) * (RADIUS * 0.85);
				this.level().addParticle(ModParticles.ACID_DROPLET,
						this.getX() + Math.cos(angle) * dist, this.getY() + 0.06, this.getZ() + Math.sin(angle) * dist,
						(this.random.nextDouble() - 0.5) * 0.03, 0.06 + this.random.nextDouble() * 0.05, (this.random.nextDouble() - 0.5) * 0.03);
			}
			return;
		}

		if (this.ageTicks >= MAX_LIFETIME_TICKS) {
			this.discard();
			return;
		}

		if (this.ageTicks % 16 == 1 && this.level() instanceof ServerLevel serverLevel) {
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
				victim.hurt(owner != null ? this.damageSources().indirectMagic(this, owner) : this.damageSources().magic(), 1.0f);
				victim.addEffect(new MobEffectInstance(ModEffects.FORMIC_ACID, 70, 0));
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
