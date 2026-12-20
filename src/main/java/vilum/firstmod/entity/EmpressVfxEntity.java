package vilum.firstmod.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import vilum.firstmod.registry.ModEntities;

/**
 * Mowzie-style 3D ground-plane & ring VFX entity (ZERO vanilla particles, ZERO block destruction!):
 * - TYPE_SHOCKWAVE_RING (0): Expanding 3D golden/crimson shockwave ring with raised translucent crest.
 * - TYPE_LEAP_SIGIL     (1): Circular ground landing indicator (outer ring + expanding inner fill).
 * - TYPE_DASH_LANE      (2): Oriented golden lane/chevron ground telegraph for Mandible Dash.
 * - TYPE_AURA_PULSE     (3): Royal crest expansion burst (hatching / Phase 2 / Royal Call).
 */
public class EmpressVfxEntity extends Entity {
	public static final int TYPE_SHOCKWAVE_RING = 0;
	public static final int TYPE_LEAP_SIGIL = 1;
	public static final int TYPE_DASH_LANE = 2;
	public static final int TYPE_AURA_PULSE = 3;

	private static final EntityDataAccessor<Integer> DATA_VFX_TYPE =
			SynchedEntityData.defineId(EmpressVfxEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_DURATION =
			SynchedEntityData.defineId(EmpressVfxEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Float> DATA_START_RADIUS =
			SynchedEntityData.defineId(EmpressVfxEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_END_RADIUS =
			SynchedEntityData.defineId(EmpressVfxEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Boolean> DATA_PHASE2 =
			SynchedEntityData.defineId(EmpressVfxEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Float> DATA_YAW =
			SynchedEntityData.defineId(EmpressVfxEntity.class, EntityDataSerializers.FLOAT);

	public EmpressVfxEntity(EntityType<? extends EmpressVfxEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
	}

	public static EmpressVfxEntity spawn(ServerLevel level, int vfxType, double x, double y, double z,
										 int duration, float startRadius, float endRadius,
										 float yawDeg, boolean phase2) {
		EmpressVfxEntity vfx = new EmpressVfxEntity(ModEntities.EMPRESS_VFX, level);
		vfx.setPos(x, y, z);
		vfx.entityData.set(DATA_VFX_TYPE, vfxType);
		vfx.entityData.set(DATA_DURATION, Math.max(4, duration));
		vfx.entityData.set(DATA_START_RADIUS, startRadius);
		vfx.entityData.set(DATA_END_RADIUS, endRadius);
		vfx.entityData.set(DATA_YAW, yawDeg);
		vfx.entityData.set(DATA_PHASE2, phase2);
		level.addFreshEntity(vfx);
		return vfx;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_VFX_TYPE, TYPE_SHOCKWAVE_RING);
		builder.define(DATA_DURATION, 20);
		builder.define(DATA_START_RADIUS, 1.0f);
		builder.define(DATA_END_RADIUS, 8.5f);
		builder.define(DATA_PHASE2, false);
		builder.define(DATA_YAW, 0.0f);
	}

	public int getVfxType() { return this.entityData.get(DATA_VFX_TYPE); }
	public int getDuration() { return Math.max(1, this.entityData.get(DATA_DURATION)); }
	public float getStartRadius() { return this.entityData.get(DATA_START_RADIUS); }
	public float getEndRadius() { return this.entityData.get(DATA_END_RADIUS); }
	public boolean isPhase2Color() { return this.entityData.get(DATA_PHASE2); }
	public float getVfxYaw() { return this.entityData.get(DATA_YAW); }

	@Override
	public void tick() {
		super.tick();
		if (!this.level().isClientSide && this.tickCount >= getDuration()) {
			this.discard();
		}
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
		this.entityData.set(DATA_VFX_TYPE, tag.getInt("VfxType"));
		this.entityData.set(DATA_DURATION, Math.max(1, tag.getInt("Duration")));
		this.entityData.set(DATA_START_RADIUS, tag.getFloat("StartRadius"));
		this.entityData.set(DATA_END_RADIUS, tag.getFloat("EndRadius"));
		this.entityData.set(DATA_PHASE2, tag.getBoolean("Phase2"));
		this.entityData.set(DATA_YAW, tag.getFloat("VfxYaw"));
	}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
		tag.putInt("VfxType", getVfxType());
		tag.putInt("Duration", getDuration());
		tag.putFloat("StartRadius", getStartRadius());
		tag.putFloat("EndRadius", getEndRadius());
		tag.putBoolean("Phase2", isPhase2Color());
		tag.putFloat("VfxYaw", getVfxYaw());
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		return distance < 96.0 * 96.0;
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
