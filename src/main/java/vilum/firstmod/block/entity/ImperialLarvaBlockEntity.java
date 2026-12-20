package vilum.firstmod.block.entity;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;
import vilum.firstmod.block.ImperialLarvaBlock;
import vilum.firstmod.colony.AntSpecies;
import vilum.firstmod.colony.ColonyData;
import vilum.firstmod.colony.ColonyLoyalty;
import vilum.firstmod.colony.ColonyManager;
import vilum.firstmod.entity.AntEmpressEntity;
import vilum.firstmod.entity.AntEntity;
import vilum.firstmod.entity.EmpressVfxEntity;
import vilum.firstmod.registry.ModBlockEntities;
import vilum.firstmod.registry.ModEntities;
import vilum.firstmod.registry.ModParticles;
import vilum.firstmod.registry.ModSounds;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * BlockEntity driving the Imperial Larva growth lifecycle (~1 in-game day = 24,000 ticks = 20 real minutes).
 * Gather Workers from a Formicarium carry colony food here to keep careBufferTicks topped up.
 * When growth finishes, all deployed Formicarium ants safely teleport back into their Formicariums
 * before the Ant Empress boss emerges!
 */
public class ImperialLarvaBlockEntity extends BlockEntity {
	public static final int TOTAL_GROWTH_TICKS = 24_000;   // 1 in-game day (20 real minutes)
	public static final int ALARM_THRESHOLD_TICKS = 1_200; // 1 real minute warning for Imperial Clock
	public static final int CARE_TICKS_PER_FEED = 2_400;   // 2 real minutes of active growth per worker feeding
	public static final int MAX_CARE_BUFFER = 4_800;       // Max 4 minutes buffered
	public static final int FEED_BONUS_TICKS = 120;        // Small progress boost per worker delivery
	public static final int HATCH_COUNTDOWN_TICKS = 60;    // 3-second dramatic cocoon crackle before emergence

	private int growthTicks = 0;
	private int careBufferTicks = 0;
	private int feedCount = 0;
	private int hatchingCountdown = -1;
	@Nullable
	private BlockPos tendingFormicariumPos;

	public ImperialLarvaBlockEntity(BlockPos pos, BlockState state) {
		super(ModBlockEntities.IMPERIAL_LARVA, pos, state);
	}

	public static int computeStage(int growthTicks) {
		if (growthTicks >= (TOTAL_GROWTH_TICKS * 2) / 3) {
			return 2; // Imperial Cocoon
		}
		if (growthTicks >= TOTAL_GROWTH_TICKS / 3) {
			return 1; // Mature Larva
		}
		return 0; // Small Larva
	}

	public static String formatRemainingTime(int ticks) {
		int totalSec = Math.max(0, (ticks + 19) / 20);
		int min = totalSec / 60;
		int sec = totalSec % 60;
		return String.format("%d:%02d", min, sec);
	}

	public int getGrowthTicks() {
		return this.growthTicks;
	}

	public void setGrowthTicks(int ticks) {
		this.growthTicks = Math.max(0, Math.min(TOTAL_GROWTH_TICKS, ticks));
		setChanged();
	}

	public int getRemainingTicks() {
		if (this.hatchingCountdown >= 0) {
			return this.hatchingCountdown;
		}
		return Math.max(0, TOTAL_GROWTH_TICKS - this.growthTicks);
	}

	public int getProgressPercent() {
		return Math.min(100, (int) Math.round((this.growthTicks * 100.0) / TOTAL_GROWTH_TICKS));
	}

	public boolean isActivelyTended() {
		return this.careBufferTicks > 0 || this.hatchingCountdown >= 0;
	}

	public boolean isHatching() {
		return this.hatchingCountdown >= 0;
	}

	public boolean isAlarmWindow() {
		return getRemainingTicks() <= ALARM_THRESHOLD_TICKS;
	}

	public boolean needsCare() {
		return this.hatchingCountdown < 0 && this.careBufferTicks < 3_600;
	}

	/**
	 * Called by a Formicarium Gather Worker when delivering colony food to this larva.
	 */
	public void receiveWorkerCare(ServerLevel level, BlockPos formicariumPos) {
		this.tendingFormicariumPos = formicariumPos;
		this.careBufferTicks = Math.min(MAX_CARE_BUFFER, this.careBufferTicks + CARE_TICKS_PER_FEED);
		if (this.hatchingCountdown < 0) {
			this.growthTicks = Math.min(TOTAL_GROWTH_TICKS, this.growthTicks + FEED_BONUS_TICKS);
		}
		this.feedCount++;
		setChanged();

		level.sendParticles(ParticleTypes.HAPPY_VILLAGER,
				this.worldPosition.getX() + 0.5, this.worldPosition.getY() + 0.55, this.worldPosition.getZ() + 0.5,
				5, 0.25, 0.18, 0.25, 0.02);
		level.playSound(null, this.worldPosition, SoundEvents.BEE_POLLINATE, SoundSource.BLOCKS, 0.35f, 1.45f);
	}

	/**
	 * Dev/creative test helper (/larvaboost): fast-forwards larva to 65 seconds before hatching
	 * so the 1-minute Imperial Clock alarm and full hatching sequence can be tested immediately.
	 */
	public void boostToAlarmWindow(ServerLevel level) {
		this.growthTicks = TOTAL_GROWTH_TICKS - (ALARM_THRESHOLD_TICKS + 100);
		this.careBufferTicks = MAX_CARE_BUFFER;
		this.hatchingCountdown = -1;
		updateBlockStage(level);
		setChanged();
	}

	public void sendStatusToPlayer(Player player) {
		BlockState state = getBlockState();
		AntSpecies species = state.getValue(ImperialLarvaBlock.SPECIES);
		int stage = state.getValue(ImperialLarvaBlock.STAGE);
		String stageKey = "message.insects.larva_stage_" + stage;
		if (isActivelyTended()) {
			player.displayClientMessage(Component.translatable(
					"message.insects.larva_status_growing",
					Component.translatable(species.translationKey()),
					Component.translatable(stageKey),
					getProgressPercent(),
					formatRemainingTime(getRemainingTicks())
			).withStyle(ChatFormatting.GOLD), true);
		} else {
			player.displayClientMessage(Component.translatable(
					"message.insects.larva_status_paused",
					Component.translatable(species.translationKey()),
					Component.translatable(stageKey),
					getProgressPercent()
			).withStyle(ChatFormatting.YELLOW), true);
		}
	}

	public static void serverTick(Level level, BlockPos pos, BlockState state, ImperialLarvaBlockEntity be) {
		if (!(level instanceof ServerLevel serverLevel)) {
			return;
		}

		// Dramatic 3-second hatching countdown once full maturity is reached
		if (be.hatchingCountdown >= 0) {
			be.hatchingCountdown--;
			if (be.hatchingCountdown % 8 == 0) {
				serverLevel.sendParticles(ModParticles.ROYAL_SPORE,
						pos.getX() + 0.5, pos.getY() + 0.6, pos.getZ() + 0.5,
						6, 0.35, 0.35, 0.35, 0.04);
				serverLevel.playSound(null, pos, SoundEvents.TURTLE_EGG_CRACK, SoundSource.BLOCKS, 0.9f, 0.75f);
			}
			if (be.hatchingCountdown <= 0) {
				be.hatchEmpress(serverLevel, state);
			}
			return;
		}

		if (be.careBufferTicks > 0) {
			be.careBufferTicks--;
			be.growthTicks++;

			if (be.growthTicks % 40 == 0) {
				be.updateBlockStage(serverLevel);
				be.setChanged();
			}

			// Subtle custom golden royal nourishment shimmer while tended
			if (be.growthTicks % 30 == 0) {
				serverLevel.sendParticles(ModParticles.ROYAL_SPORE,
						pos.getX() + 0.5, pos.getY() + 0.45, pos.getZ() + 0.5,
						2, 0.25, 0.18, 0.25, 0.01);
			}

			// Extra anticipation sparkles during final minute before awakening
			if (be.isAlarmWindow() && be.growthTicks % 15 == 0) {
				serverLevel.sendParticles(ModParticles.CHITIN_SPARK,
						pos.getX() + 0.5, pos.getY() + 0.75, pos.getZ() + 0.5,
						2, 0.25, 0.25, 0.25, 0.02);
			}

			if (be.growthTicks >= TOTAL_GROWTH_TICKS) {
				be.growthTicks = TOTAL_GROWTH_TICKS;
				be.updateBlockStage(serverLevel);
				be.hatchingCountdown = HATCH_COUNTDOWN_TICKS;
				be.setChanged();
			}
		} else if (serverLevel.getGameTime() % 60 == 0) {
			// Gentle smoke puff indicating growth is paused awaiting worker care
			serverLevel.sendParticles(ParticleTypes.SMOKE,
					pos.getX() + 0.5, pos.getY() + 0.55, pos.getZ() + 0.5,
					1, 0.15, 0.1, 0.15, 0.005);
		}
	}

	private void updateBlockStage(ServerLevel level) {
		BlockState state = getBlockState();
		if (!(state.getBlock() instanceof ImperialLarvaBlock)) {
			return;
		}
		int newStage = computeStage(this.growthTicks);
		if (state.getValue(ImperialLarvaBlock.STAGE) != newStage) {
			level.setBlock(this.worldPosition, state.setValue(ImperialLarvaBlock.STAGE, newStage), Block.UPDATE_ALL);
			level.sendParticles(ParticleTypes.HAPPY_VILLAGER,
					this.worldPosition.getX() + 0.5, this.worldPosition.getY() + 0.6, this.worldPosition.getZ() + 0.5,
					14, 0.35, 0.3, 0.35, 0.03);
			level.playSound(null, this.worldPosition, SoundEvents.PLAYER_LEVELUP, SoundSource.BLOCKS, 0.45f, 1.35f);
		}
	}

	private void hatchEmpress(ServerLevel level, BlockState state) {
		AntSpecies species = state.getValue(ImperialLarvaBlock.SPECIES);
		BlockPos pos = this.worldPosition;

		// 1. Safely teleport ALL deployed Formicarium ants back into their Formicariums!
		int recalledFormicariums = recallAllNearbyFormicariums(level, pos);

		// 2. Replace the cocoon block cleanly with air (zero surrounding block damage!)
		level.removeBlock(pos, false);

		// 3. Dramatic custom pixel-art awakening visuals & deep insect stridulation roar (zero vanilla totem/dragon!)
		EmpressVfxEntity.spawn(level, EmpressVfxEntity.TYPE_AURA_PULSE,
				pos.getX() + 0.5, pos.getY() + 0.05, pos.getZ() + 0.5, 26, 0.6f, 5.5f, 0.0f, false);
		level.sendParticles(ModParticles.ROYAL_SPORE,
				pos.getX() + 0.5, pos.getY() + 0.7, pos.getZ() + 0.5,
				26, 0.55, 0.4, 0.55, 0.08);
		level.playSound(null, pos, ModSounds.EMPRESS_ROAR, SoundSource.HOSTILE, 1.5f, 1.0f);

		// 4. Spawn the Ant Empress matching the exact species of the 3 Queens!
		AntEmpressEntity empress = ModEntities.ANT_EMPRESS.create(level);
		if (empress != null) {
			empress.moveTo(pos.getX() + 0.5, pos.getY() + 0.05, pos.getZ() + 0.5,
					level.random.nextFloat() * 360.0f, 0.0f);
			empress.setSpecies(species);
			empress.setPersistenceRequired();
			level.addFreshEntity(empress);
		}

		// 5. Notify nearby players
		List<Player> nearbyPlayers = level.getEntitiesOfClass(Player.class, new AABB(pos).inflate(48.0));
		for (Player player : nearbyPlayers) {
			player.displayClientMessage(Component.translatable(
					"message.insects.empress_awakened",
					Component.translatable(species.translationKey())
			).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
			if (recalledFormicariums > 0) {
				player.displayClientMessage(Component.translatable("message.insects.ants_retreated_formicarium")
						.withStyle(ChatFormatting.AQUA), true);
			}
		}
	}

	private int recallAllNearbyFormicariums(ServerLevel level, BlockPos center) {
		Set<BlockPos> formicariumPositions = new HashSet<>();
		if (this.tendingFormicariumPos != null) {
			formicariumPositions.add(this.tendingFormicariumPos);
		}
		// Include all Formicarium colonies within 40 blocks
		for (ColonyData colony : ColonyManager.get(level).getAllColonies()) {
			if (colony.isFormicarium() && colony.getHomePos() != null
					&& colony.getHomePos().distSqr(center) <= 40.0 * 40.0) {
				formicariumPositions.add(colony.getHomePos());
			}
		}
		// Also include home Formicarium of any deployed Formicarium ant currently near the hatch site
		List<AntEntity> nearbyAnts = level.getEntitiesOfClass(AntEntity.class, new AABB(center).inflate(36.0),
				a -> a.isAlive() && a.getLoyalty() == ColonyLoyalty.FORMICARIUM);
		for (AntEntity ant : nearbyAnts) {
			if (ant.getHomePos() != null) {
				formicariumPositions.add(ant.getHomePos());
			}
			level.sendParticles(ModParticles.ROYAL_SPORE,
					ant.getX(), ant.getY() + 0.25, ant.getZ(),
					4, 0.12, 0.12, 0.12, 0.03);
		}

		int recalledCount = 0;
		for (BlockPos fPos : formicariumPositions) {
			if (level.isLoaded(fPos) && level.getBlockEntity(fPos) instanceof FormicariumBlockEntity formicarium) {
				formicarium.recallSquad(level, null);
				level.sendParticles(ModParticles.ROYAL_SPORE,
						fPos.getX() + 0.5, fPos.getY() + 0.6, fPos.getZ() + 0.5,
						10, 0.3, 0.2, 0.3, 0.03);
				recalledCount++;
			}
		}
		return recalledCount;
	}

	@Override
	protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.saveAdditional(tag, registries);
		tag.putInt("GrowthTicks", this.growthTicks);
		tag.putInt("CareBufferTicks", this.careBufferTicks);
		tag.putInt("FeedCount", this.feedCount);
		tag.putInt("HatchingCountdown", this.hatchingCountdown);
		if (this.tendingFormicariumPos != null) {
			tag.putLong("TendingFormicariumPos", this.tendingFormicariumPos.asLong());
		}
	}

	@Override
	protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.loadAdditional(tag, registries);
		this.growthTicks = tag.getInt("GrowthTicks");
		this.careBufferTicks = tag.getInt("CareBufferTicks");
		this.feedCount = tag.getInt("FeedCount");
		this.hatchingCountdown = tag.contains("HatchingCountdown") ? tag.getInt("HatchingCountdown") : -1;
		this.tendingFormicariumPos = tag.contains("TendingFormicariumPos")
				? BlockPos.of(tag.getLong("TendingFormicariumPos"))
				: null;
	}
}
