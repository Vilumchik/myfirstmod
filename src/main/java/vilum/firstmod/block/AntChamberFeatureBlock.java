package vilum.firstmod.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Compact decorative/functional chamber floor piles (Trash, Food Storage, Fungus Garden).
 */
public class AntChamberFeatureBlock extends Block {
	private final VoxelShape shape;

	public AntChamberFeatureBlock(Properties properties, double heightPx) {
		super(properties);
		this.shape = Block.box(1.0, 0.0, 1.0, 15.0, heightPx, 15.0);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return this.shape;
	}
}
