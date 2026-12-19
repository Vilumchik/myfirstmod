package vilum.firstmod.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import vilum.firstmod.block.entity.FormicariumBlockEntity;
import vilum.firstmod.item.TestTubeItem;
import vilum.firstmod.registry.ModBlockEntities;
import vilum.firstmod.registry.ModItems;

/**
 * Compact transparent glass Formicarium (Формікарій) with visible mini-chambers & live ants inside,
 * GUI management, feeding, antibiotic bottle extraction, and Ant Squad dispatch!
 */
public class FormicariumBlock extends BaseEntityBlock {
	public static final MapCodec<FormicariumBlock> CODEC = simpleCodec(FormicariumBlock::new);
	public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;

	// Sleek non-full-block tabletop acrylic Formicarium silhouette:
	// Elongated 16x12px horizontal nest plate (y: 0..2.7px) + lower transparent arena box at back (y: 2.2..6.6px)
	private static final VoxelShape BASE_NS = Block.box(2.0, 0.0, 0.0, 14.0, 2.7, 16.0);
	private static final VoxelShape BASE_EW = Block.box(0.0, 0.0, 2.0, 16.0, 2.7, 14.0);
	private static final VoxelShape SHAPE_NORTH = Shapes.or(BASE_NS, Block.box(2.2, 2.2, 10.0, 13.8, 6.6, 16.0));
	private static final VoxelShape SHAPE_SOUTH = Shapes.or(BASE_NS, Block.box(2.2, 2.2, 0.0, 13.8, 6.6, 6.0));
	private static final VoxelShape SHAPE_EAST  = Shapes.or(BASE_EW, Block.box(0.0, 2.2, 2.2, 6.0, 6.6, 13.8));
	private static final VoxelShape SHAPE_WEST  = Shapes.or(BASE_EW, Block.box(10.0, 2.2, 2.2, 16.0, 6.6, 13.8));

	public FormicariumBlock(Properties properties) {
		super(properties);
		this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
	}

	@Override
	protected MapCodec<? extends BaseEntityBlock> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING);
	}

	@Nullable
	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		return this.defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
	}

	@Override
	protected RenderShape getRenderShape(BlockState state) {
		return RenderShape.MODEL;
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return switch (state.getValue(FACING)) {
			case SOUTH -> SHAPE_SOUTH;
			case EAST -> SHAPE_EAST;
			case WEST -> SHAPE_WEST;
			default -> SHAPE_NORTH;
		};
	}

	@Nullable
	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new FormicariumBlockEntity(pos, state);
	}

	@Nullable
	@Override
	public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
		if (level.isClientSide) {
			return null;
		}
		return createTickerHelper(type, ModBlockEntities.FORMICARIUM, FormicariumBlockEntity::serverTick);
	}

	@Override
	protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
											  Player player, InteractionHand hand, BlockHitResult hitResult) {
		if (!(level.getBlockEntity(pos) instanceof FormicariumBlockEntity formicarium)) {
			return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
		}

		// 0. Bind Pheromone Wand to this Formicarium (to designate Worker Work Zones!)
		if (stack.is(ModItems.PHEROMONE_WAND)) {
			if (!level.isClientSide && level instanceof ServerLevel serverLevel) {
				vilum.firstmod.item.PheromoneWandItem.bindToFormicarium(stack, pos);
				formicarium.highlightWorkZone(serverLevel);
				level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.8f, 1.4f);
				player.displayClientMessage(Component.translatable("message.insects.wand_bound"), true);
			}
			return ItemInteractionResult.sidedSuccess(level.isClientSide);
		}

		// 1. Settle a Queen from a filled Test Tube into the Formicarium!
		if (stack.is(ModItems.TEST_TUBE) && TestTubeItem.hasQueen(stack)) {
			if (!level.isClientSide && level instanceof ServerLevel serverLevel) {
				if (formicarium.trySettleQueenFromTube(serverLevel, player, stack)) {
					level.playSound(null, pos, SoundEvents.BEEHIVE_ENTER, SoundSource.BLOCKS, 0.8f, 1.2f);
					return ItemInteractionResult.SUCCESS;
				}
			}
			return ItemInteractionResult.sidedSuccess(level.isClientSide);
		}

		// 2. Collect Ant Antibiotic Bottle (ONLY from Formicariums!) with an empty Glass Bottle
		if (stack.is(Items.GLASS_BOTTLE)) {
			if (!level.isClientSide && level instanceof ServerLevel serverLevel) {
				if (formicarium.tryExtractAntibiotic(serverLevel, player, stack)) {
					level.playSound(null, pos, SoundEvents.BOTTLE_FILL, SoundSource.BLOCKS, 0.8f, 1.15f);
					return ItemInteractionResult.SUCCESS;
				}
			}
			return ItemInteractionResult.sidedSuccess(level.isClientSide);
		}

		// 3. Sneak + right-click with food quick-feeds the colony
		if (player.isShiftKeyDown() && formicarium.hasColony() && formicarium.getSpecies().isPreferredFood(stack)) {
			if (!level.isClientSide && level instanceof ServerLevel serverLevel) {
				int val = formicarium.getSpecies().getFoodValue(stack);
				formicarium.addFoodDirect(serverLevel, val);
				if (!player.isCreative()) {
					stack.shrink(1);
				}
				player.displayClientMessage(Component.translatable("message.insects.formicarium_fed", val), true);
				level.playSound(null, pos, SoundEvents.GENERIC_EAT, SoundSource.BLOCKS, 0.5f, 1.5f);
			}
			return ItemInteractionResult.sidedSuccess(level.isClientSide);
		}

		return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
		if (!level.isClientSide && level.getBlockEntity(pos) instanceof FormicariumBlockEntity formicarium) {
			player.openMenu(formicarium);
			return InteractionResult.SUCCESS;
		}
		return InteractionResult.sidedSuccess(level.isClientSide);
	}

	@Override
	protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
		if (!state.is(newState.getBlock())) {
			if (level.getBlockEntity(pos) instanceof FormicariumBlockEntity formicarium) {
				if (level instanceof ServerLevel serverLevel) {
					formicarium.onBroken(serverLevel);
				}
				Containers.dropContents(level, pos, formicarium);
			}
		}
		super.onRemove(state, level, pos, newState, movedByPiston);
	}
}
