package vilum.firstmod.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import vilum.firstmod.colony.AntSpecies;
import vilum.firstmod.entity.AntEntity;

/**
 * Directional species-matched burrow entrance embedded flush into the anthill dome skirt:
 * - FACING points outward away from the dome center so the burrow archway ALWAYS aligns with the tunnel!
 * - SPECIES matches the exact dome texture (Harvester / Pharaoh / Leafcutter).
 * - OPEN toggles automatically day/night: completely passable for ants during day, sealed at night for warmth.
 */
public class AntEntranceBlock extends Block {
	public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
	public static final BooleanProperty OPEN = BooleanProperty.create("open");
	public static final EnumProperty<AntSpecies> SPECIES = EnumProperty.create("species", AntSpecies.class);

	// Archway along Z axis (for NORTH / SOUTH facing)
	private static final VoxelShape OPEN_Z = Shapes.or(
			Block.box(0.0, 0.0, 0.0, 16.0, 2.0, 16.0),
			Block.box(0.0, 2.0, 0.0, 4.0, 12.0, 16.0),
			Block.box(12.0, 2.0, 0.0, 16.0, 12.0, 16.0),
			Block.box(0.0, 11.0, 0.0, 16.0, 16.0, 16.0)
	);
	// Archway along X axis (for EAST / WEST facing)
	private static final VoxelShape OPEN_X = Shapes.or(
			Block.box(0.0, 0.0, 0.0, 16.0, 2.0, 16.0),
			Block.box(0.0, 2.0, 0.0, 16.0, 12.0, 4.0),
			Block.box(0.0, 2.0, 12.0, 16.0, 12.0, 16.0),
			Block.box(0.0, 11.0, 0.0, 16.0, 16.0, 16.0)
	);
	private static final VoxelShape CLOSED_SHAPE = Shapes.block();

	public AntEntranceBlock(Properties properties) {
		super(properties);
		this.registerDefaultState(this.stateDefinition.any()
				.setValue(FACING, Direction.NORTH)
				.setValue(OPEN, true)
				.setValue(SPECIES, AntSpecies.HARVESTER));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING, OPEN, SPECIES);
	}

	@Nullable
	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		return this.defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		if (!state.getValue(OPEN)) {
			return CLOSED_SHAPE;
		}
		Direction dir = state.getValue(FACING);
		return (dir == Direction.EAST || dir == Direction.WEST) ? OPEN_X : OPEN_Z;
	}

	@Override
	protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		if (state.getValue(OPEN)) {
			if (context instanceof EntityCollisionContext ecc && ecc.getEntity() instanceof AntEntity) {
				return Shapes.empty(); // Ants pass smoothly right through open burrow doors!
			}
			return Block.box(0.0, 0.0, 0.0, 16.0, 2.0, 16.0);
		}
		return CLOSED_SHAPE;
	}

	@Override
	protected boolean isPathfindable(BlockState state, PathComputationType type) {
		return type == PathComputationType.LAND && state.getValue(OPEN);
	}
}
