package vilum.firstmod.block;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import vilum.firstmod.block.entity.AntMoundBlockEntity;
import vilum.firstmod.colony.AntSpecies;
import vilum.firstmod.colony.ColonyData;
import vilum.firstmod.entity.AntEntity;
import vilum.firstmod.registry.ModBlockEntities;

/**
 * Filigree hollow-crater Anthill Entrance Block:
 * - Visually forms a realistic volcanic crater mound rim with an open central burrow mouth.
 * - Collision is completely EMPTY for AntEntity (and pathfindable for land mobs!) so ants walk
 *   effortlessly up the spiral gallery, straight through the mound opening, and out onto the surface!
 * - For players, has a gentle low sloped collision lip so you can walk over it without getting trapped.
 */
public class AntMoundBlock extends BaseEntityBlock {
	public static final MapCodec<AntMoundBlock> CODEC = RecordCodecBuilder.mapCodec(instance ->
			instance.group(
					net.minecraft.util.StringRepresentable.fromEnum(AntSpecies::values)
							.fieldOf("species").forGetter(AntMoundBlock::getSpecies),
					propertiesCodec()
			).apply(instance, AntMoundBlock::new)
	);

	// Outline/selection shape matches the hollow crater rim
	private static final VoxelShape OUTLINE_SHAPE = Shapes.or(
			Block.box(0.0, 0.0, 0.0, 16.0, 4.0, 16.0),
			Block.box(2.0, 4.0, 2.0, 14.0, 7.5, 14.0),
			Block.box(4.0, 7.5, 4.0, 12.0, 9.2, 12.0)
	);

	// Gentle low rim collision for non-ant entities; ants pass straight through the hollow burrow!
	private static final VoxelShape PLAYER_COLLISION = Shapes.or(
			Block.box(0.0, 0.0, 0.0, 16.0, 3.0, 4.0),
			Block.box(0.0, 0.0, 12.0, 16.0, 3.0, 16.0),
			Block.box(0.0, 0.0, 4.0, 4.0, 3.0, 12.0),
			Block.box(12.0, 0.0, 4.0, 16.0, 3.0, 12.0)
	);

	private final AntSpecies species;

	public AntMoundBlock(AntSpecies species, Properties properties) {
		super(properties);
		this.species = species;
	}

	public AntSpecies getSpecies() {
		return this.species;
	}

	@Override
	protected MapCodec<? extends BaseEntityBlock> codec() {
		return CODEC;
	}

	@Override
	protected RenderShape getRenderShape(BlockState state) {
		return RenderShape.MODEL;
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return OUTLINE_SHAPE;
	}

	@Override
	protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		if (context instanceof EntityCollisionContext ecc && ecc.getEntity() instanceof AntEntity) {
			return Shapes.empty(); // Ants walk freely through their own hollow crater entrance!
		}
		return PLAYER_COLLISION;
	}

	@Override
	protected boolean isPathfindable(BlockState state, PathComputationType type) {
		return type == PathComputationType.LAND;
	}

	@Nullable
	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new AntMoundBlockEntity(pos, state);
	}

	@Nullable
	@Override
	public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
		if (level.isClientSide) {
			return null;
		}
		return createTickerHelper(type, ModBlockEntities.ANT_MOUND, AntMoundBlockEntity::serverTick);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
		if (!level.isClientSide && level instanceof ServerLevel serverLevel && level.getBlockEntity(pos) instanceof AntMoundBlockEntity moundBe) {
			ColonyData colony = moundBe.getOrCreateColony(serverLevel);
			if (colony != null) {
				if (colony.isAtWar()) {
					player.displayClientMessage(
							Component.translatable("message.insects.anthill_status_war",
									Component.translatable(colony.getSpecies().translationKey()),
									colony.getMoundHealthPercent(),
									colony.getTerritoryRadius(),
									colony.getSoldierCount(),
									colony.getFoodStored()),
							true
					);
				} else {
					player.displayClientMessage(
							Component.translatable("message.insects.anthill_status",
									Component.translatable(colony.getSpecies().translationKey()),
									moundBe.getRoomCount(),
									colony.getTerritoryRadius(),
									Component.translatable(colony.getLoyalty().translationKey()),
									colony.getFoodStored(),
									colony.getEggs() + colony.getLarvae() + colony.getPupae()),
							true
					);
				}
			}
			return InteractionResult.SUCCESS;
		}
		return InteractionResult.sidedSuccess(level.isClientSide);
	}

	@Override
	protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
		if (!state.is(newState.getBlock()) && level instanceof ServerLevel serverLevel) {
			if (level.getBlockEntity(pos) instanceof AntMoundBlockEntity moundBe) {
				moundBe.onMoundBroken(serverLevel);
			}
		}
		super.onRemove(state, level, pos, newState, movedByPiston);
	}
}
