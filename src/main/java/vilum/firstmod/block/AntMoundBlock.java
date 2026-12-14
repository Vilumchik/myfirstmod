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
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import vilum.firstmod.block.entity.AntMoundBlockEntity;
import vilum.firstmod.colony.AntSpecies;
import vilum.firstmod.colony.ColonyData;
import vilum.firstmod.registry.ModBlockEntities;

/**
 * Compact surface anthill mound (1 block footprint with realistic sloped silhouette and entrance hole)
 * sitting directly above the underground anthill chamber network.
 */
public class AntMoundBlock extends BaseEntityBlock {
	public static final MapCodec<AntMoundBlock> CODEC = RecordCodecBuilder.mapCodec(instance ->
			instance.group(
					net.minecraft.util.StringRepresentable.fromEnum(AntSpecies::values)
							.fieldOf("species").forGetter(AntMoundBlock::getSpecies),
					propertiesCodec()
			).apply(instance, AntMoundBlock::new)
	);

	private static final VoxelShape SHAPE = Shapes.or(
			Block.box(1.0, 0.0, 1.0, 15.0, 4.0, 15.0),
			Block.box(3.0, 4.0, 3.0, 13.0, 8.0, 13.0),
			Block.box(5.0, 8.0, 5.0, 11.0, 10.0, 11.0)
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
		return SHAPE;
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
				player.displayClientMessage(
						Component.translatable("message.mymod.anthill_status",
								Component.translatable(colony.getSpecies().translationKey()),
								Component.translatable(moundBe.getHillSize().translationKey()),
								Component.translatable(colony.getLoyalty().translationKey()),
								colony.getFoodStored(),
								colony.getEggs() + colony.getLarvae() + colony.getPupae()),
						true
				);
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
