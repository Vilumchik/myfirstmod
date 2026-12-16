package vilum.firstmod.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import vilum.firstmod.item.AntClawsItem;

/**
 * Enables wall climbing whenever a Player holds Ant Claws in Mainhand or Offhand
 * and presses against a solid wall (or clings while sneaking next to a wall).
 */
@Mixin(LivingEntity.class)
public abstract class AntClawsClimbingMixin {

	@Inject(method = "onClimbable", at = @At("RETURN"), cancellable = true)
	private void insects$allowAntClawsWallClimbing(CallbackInfoReturnable<Boolean> cir) {
		if (cir.getReturnValue()) {
			return;
		}
		LivingEntity self = (LivingEntity) (Object) this;
		if (!(self instanceof Player player) || player.isSpectator() || player.getAbilities().flying) {
			return;
		}
		if (!AntClawsItem.isHoldingAntClaws(player)) {
			return;
		}
		if (player.horizontalCollision) {
			cir.setReturnValue(true);
			return;
		}
		// Allow clinging cleanly to an adjacent solid wall when sneaking mid-climb
		if (player.isShiftKeyDown() && !player.onGround()) {
			Level level = player.level();
			BlockPos pos = player.blockPosition();
			for (Direction dir : Direction.Plane.HORIZONTAL) {
				BlockPos side = pos.relative(dir);
				if (!level.getBlockState(side).getCollisionShape(level, side).isEmpty()) {
					cir.setReturnValue(true);
					return;
				}
			}
		}
	}
}
