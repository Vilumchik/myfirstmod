package vilum.firstmod.entity;

import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import vilum.firstmod.registry.ModEffects;
import vilum.firstmod.registry.ModEntities;
import vilum.firstmod.registry.ModParticles;

/**
 * Ballistic Formic Acid Glob fired in a fan barrage by the Ant Empress.
 * Uses custom ACID_DROPLET particles + custom FormicAcidEffect + crisp pressurized acid hiss (zero vanilla slime/poison!).
 * Never breaks or modifies blocks.
 */
public class FormicAcidProjectile extends ThrowableProjectile {

	public FormicAcidProjectile(EntityType<? extends FormicAcidProjectile> type, Level level) {
		super(type, level);
	}

	public FormicAcidProjectile(Level level, LivingEntity shooter) {
		super(ModEntities.FORMIC_ACID_PROJECTILE, shooter, level);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		// No extra synced fields required
	}

	@Override
	protected double getDefaultGravity() {
		return 0.045;
	}

	@Override
	public void tick() {
		super.tick();
		if (this.level().isClientSide) {
			if (this.tickCount % 2 == 0) {
				this.level().addParticle(ModParticles.ACID_DROPLET,
						this.getX(), this.getY() + 0.12, this.getZ(),
						(this.random.nextDouble() - 0.5) * 0.04, 0.02, (this.random.nextDouble() - 0.5) * 0.04);
			}
		} else if (this.tickCount > 120) {
			this.discard();
		}
	}

	@Override
	protected boolean canHitEntity(Entity target) {
		if (target instanceof AntEmpressEntity) {
			return false;
		}
		if (target instanceof AntEntity ant && ant.isEmpressGuard()) {
			return false;
		}
		return super.canHitEntity(target);
	}

	@Override
	protected void onHitEntity(EntityHitResult result) {
		super.onHitEntity(result);
		if (!this.level().isClientSide && this.level() instanceof ServerLevel serverLevel) {
			Entity target = result.getEntity();
			LivingEntity owner = this.getOwner() instanceof LivingEntity le ? le : null;
			if (target instanceof LivingEntity victim) {
				victim.hurt(owner != null ? this.damageSources().mobProjectile(this, owner) : this.damageSources().magic(), 3.5f);
				victim.addEffect(new MobEffectInstance(ModEffects.FORMIC_ACID, 80, 0));
			}
			spawnAcidSplash(serverLevel, result.getLocation().x, target.getY() + 0.02, result.getLocation().z);
			this.discard();
		}
	}

	@Override
	protected void onHitBlock(BlockHitResult result) {
		super.onHitBlock(result);
		if (!this.level().isClientSide && this.level() instanceof ServerLevel serverLevel) {
			double hitX = result.getLocation().x;
			double hitY = result.getLocation().y + 0.02;
			double hitZ = result.getLocation().z;
			spawnAcidSplash(serverLevel, hitX, hitY, hitZ);
			this.discard();
		}
	}

	@Override
	protected void onHit(HitResult result) {
		super.onHit(result);
	}

	private void spawnAcidSplash(ServerLevel level, double x, double y, double z) {
		LivingEntity owner = this.getOwner() instanceof LivingEntity le ? le : null;
		FormicAcidPoolEntity pool = FormicAcidPoolEntity.create(level, x, y, z, owner);
		level.addFreshEntity(pool);
		level.sendParticles(ModParticles.ACID_DROPLET, x, y + 0.15, z, 8, 0.35, 0.12, 0.35, 0.06);
		// Subtle pressurized acid sizzle (thematic biological hiss, zero wet slime sound!)
		level.playSound(null, x, y, z, SoundEvents.FIRE_EXTINGUISH, SoundSource.HOSTILE, 0.28f, 1.85f);
	}
}
