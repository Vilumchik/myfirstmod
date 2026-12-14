package vilum.firstmod.item;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import vilum.firstmod.colony.AntCaste;
import vilum.firstmod.colony.AntSpecies;
import vilum.firstmod.colony.ColonyLoyalty;
import vilum.firstmod.entity.AntEntity;
import vilum.firstmod.registry.ModEntities;

/**
 * Custom species spawn egg that spawns a wild ant of the given species (Worker, Soldier, or fertilized Queen if sneaking!).
 */
public class AntSpeciesSpawnEggItem extends Item {
	private final AntSpecies species;

	public AntSpeciesSpawnEggItem(AntSpecies species, Properties properties) {
		super(properties);
		this.species = species;
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		Level level = context.getLevel();
		if (level.isClientSide || !(level instanceof ServerLevel serverLevel)) {
			return InteractionResult.SUCCESS;
		}
		BlockPos clicked = context.getClickedPos();
		Direction face = context.getClickedFace();
		BlockPos spawnPos = level.getBlockState(clicked).getCollisionShape(level, clicked).isEmpty()
				? clicked : clicked.relative(face);

		AntEntity ant = ModEntities.ANT.create(serverLevel);
		if (ant != null) {
			ant.moveTo(spawnPos.getX() + 0.5, spawnPos.getY() + 0.05, spawnPos.getZ() + 0.5,
					level.random.nextFloat() * 360f, 0f);
			boolean sneaking = context.getPlayer() != null && context.getPlayer().isShiftKeyDown();
			if (sneaking) {
				ant.configure(this.species, AntCaste.QUEEN, ColonyLoyalty.WILD, null, null, spawnPos);
				ant.setFertilized(true);
				ant.setHasWings(false);
			} else {
				AntCaste caste = level.random.nextFloat() < 0.25f ? AntCaste.SOLDIER : AntCaste.WORKER;
				ant.configure(this.species, caste, ColonyLoyalty.WILD, null, null, spawnPos);
			}
			serverLevel.addFreshEntity(ant);
			if (context.getPlayer() == null || !context.getPlayer().isCreative()) {
				context.getItemInHand().shrink(1);
			}
		}
		return InteractionResult.CONSUME;
	}
}
