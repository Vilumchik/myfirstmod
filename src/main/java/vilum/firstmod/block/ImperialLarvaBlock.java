package vilum.firstmod.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import vilum.firstmod.block.entity.ImperialLarvaBlockEntity;
import vilum.firstmod.colony.AntSpecies;
import vilum.firstmod.item.ImperialClockItem;
import vilum.firstmod.item.ImperialLarvaBlockItem;
import vilum.firstmod.registry.ModBlockEntities;
import vilum.firstmod.registry.ModItems;

/**
 * Imperial Larva block (Імператорська личинка):
 * Placed in a Formicarium's Work Zone so Gather Workers feed and tend it over ~1 in-game day (~20 min).
 * Passes through 3 visual stages: 0 = Small Larva, 1 = Mature Larva, 2 = Imperial Cocoon -> hatches Ant Empress!
 * Right-clicking with a vanilla Clock binds an Imperial Clock alarm that warns 1 minute before hatching.
 */
public class ImperialLarvaBlock extends BaseEntityBlock {
	public static final MapCodec<ImperialLarvaBlock> CODEC = simpleCodec(ImperialLarvaBlock::new);
	public static final IntegerProperty STAGE = IntegerProperty.create("stage", 0, 2);
	public static final EnumProperty<AntSpecies> SPECIES = EnumProperty.create("species", AntSpecies.class);

	private static final VoxelShape SHAPE_STAGE_0 = Block.box(3.0, 0.0, 3.0, 13.0, 6.0, 13.0);
	private static final VoxelShape SHAPE_STAGE_1 = Block.box(2.0, 0.0, 2.0, 14.0, 9.0, 14.0);
	private static final VoxelShape SHAPE_STAGE_2 = Block.box(1.5, 0.0, 1.5, 14.5, 13.0, 14.5);

	public ImperialLarvaBlock(Properties properties) {
		super(properties);
		this.registerDefaultState(this.stateDefinition.any()
				.setValue(STAGE, 0)
				.setValue(SPECIES, AntSpecies.HARVESTER));
	}

	@Override
	protected MapCodec<? extends BaseEntityBlock> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(STAGE, SPECIES);
	}

	@Override
	protected RenderShape getRenderShape(BlockState state) {
		return RenderShape.MODEL;
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return switch (state.getValue(STAGE)) {
			case 1 -> SHAPE_STAGE_1;
			case 2 -> SHAPE_STAGE_2;
			default -> SHAPE_STAGE_0;
		};
	}

	@Nullable
	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		ItemStack stack = context.getItemInHand();
		AntSpecies species = ImperialLarvaBlockItem.getSpecies(stack);
		int savedGrowth = ImperialLarvaBlockItem.getSavedGrowth(stack);
		int stage = ImperialLarvaBlockEntity.computeStage(savedGrowth);
		return this.defaultBlockState()
				.setValue(SPECIES, species)
				.setValue(STAGE, stage);
	}

	@Override
	public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
		super.setPlacedBy(level, pos, state, placer, stack);
		if (!level.isClientSide && level.getBlockEntity(pos) instanceof ImperialLarvaBlockEntity larvaBe) {
			int savedGrowth = ImperialLarvaBlockItem.getSavedGrowth(stack);
			if (savedGrowth > 0) {
				larvaBe.setGrowthTicks(savedGrowth);
			}
		}
	}

	@Nullable
	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new ImperialLarvaBlockEntity(pos, state);
	}

	@Nullable
	@Override
	public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
		if (level.isClientSide) {
			return null;
		}
		return createTickerHelper(type, ModBlockEntities.IMPERIAL_LARVA, ImperialLarvaBlockEntity::serverTick);
	}

	@Override
	protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
											  Player player, InteractionHand hand, BlockHitResult hitResult) {
		if (!(level.getBlockEntity(pos) instanceof ImperialLarvaBlockEntity larvaBe)) {
			return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
		}

		// Right-click with vanilla Clock -> bind Imperial Clock alarm (1-minute warning before hatching!)
		if (stack.is(Items.CLOCK) || stack.is(ModItems.IMPERIAL_CLOCK)) {
			if (!level.isClientSide && level instanceof ServerLevel serverLevel) {
				ItemStack linkedClock = ImperialClockItem.createLinked(
						pos, serverLevel.dimension().location(), larvaBe.isAlarmWindow());
				if (stack.is(ModItems.IMPERIAL_CLOCK) || stack.getCount() == 1) {
					player.setItemInHand(hand, linkedClock);
				} else {
					if (!player.isCreative()) {
						stack.shrink(1);
					}
					if (!player.getInventory().add(linkedClock)) {
						player.drop(linkedClock, false);
					}
				}
				serverLevel.playSound(null, pos, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 0.7f, 1.45f);
				serverLevel.sendParticles(ParticleTypes.WAX_ON,
						pos.getX() + 0.5, pos.getY() + 0.65, pos.getZ() + 0.5,
						10, 0.25, 0.25, 0.25, 0.02);
				player.displayClientMessage(Component.translatable("message.insects.clock_linked",
						ImperialLarvaBlockEntity.formatRemainingTime(larvaBe.getRemainingTicks())), true);
			}
			return ItemInteractionResult.sidedSuccess(level.isClientSide);
		}

		return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
		if (!level.isClientSide && level.getBlockEntity(pos) instanceof ImperialLarvaBlockEntity larvaBe) {
			larvaBe.sendStatusToPlayer(player);
			return InteractionResult.SUCCESS;
		}
		return InteractionResult.sidedSuccess(level.isClientSide);
	}

	@Override
	public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
		if (!level.isClientSide && !player.isCreative()
				&& level.getBlockEntity(pos) instanceof ImperialLarvaBlockEntity larvaBe) {
			ItemStack drop = ImperialLarvaBlockItem.createForSpecies(state.getValue(SPECIES), larvaBe.getGrowthTicks());
			ItemEntity entity = new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 0.35, pos.getZ() + 0.5, drop);
			entity.setDefaultPickUpDelay();
			level.addFreshEntity(entity);
		}
		return super.playerWillDestroy(level, pos, state, player);
	}
}
