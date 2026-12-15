package vilum.firstmod.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import vilum.firstmod.entity.AntEntity;

/**
 * Natural burrow entrance & microclimate ventilation tunnel mouth around the dome skirt:
 * - OPEN during daytime: completely passable for ants (empty collision + pathfindable) so they stream out to forage!
 * - CLOSED at night: sealed with loose soil by the colony to conserve nest warmth (as in real ant nests!).
 */
public class AntEntranceBlock extends Block {
	public static final BooleanProperty OPEN = BooleanProperty.create("open");

	private static final VoxelShape OPEN_OUTLINE = Shapes.or(
			Block.box(0.0, 0.0, 0.0, 16.0, 2.0, 16.0),
			Block.box(0.0, 2.0, 0.0, 4.0, 12.0, 16.0),
			Block.box(12.0, 2.0, 0.0, 16.0, 12.0, 16.0),
			Block.box(4.0, 10.0, 0.0, 12.0, 14.0, 16.0)
	);
	private static final VoxelShape CLOSED_SHAPE = Block.box(0.0, 0.0, 0.0, 16.0, 12.0, 16.0);

	public AntEntranceBlock(Properties properties) {
		super(properties);
		this.registerDefaultState(this.stateDefinition.any().setValue(OPEN, true));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(OPEN);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return state.getValue(OPEN) ? OPEN_OUTLINE : CLOSED_SHAPE;
	}

	@Override
	protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		if (state.getValue(OPEN)) {
			if (context instanceof EntityCollisionContext ecc && ecc.getEntity() instanceof AntEntity) {
				return Shapes.empty(); // Ants walk right through open burrow entrances with zero hindrance!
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
