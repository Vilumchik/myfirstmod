package vilum.firstmod.client.mixin;

import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vilum.firstmod.client.vfx.EmpressCameraShake;

@Mixin(Camera.class)
public abstract class CameraShakeMixin {
	@Shadow
	private float yRot;
	@Shadow
	private float xRot;
	@Shadow
	protected abstract void setRotation(float yRot, float xRot);

	@Inject(method = "setup", at = @At("TAIL"))
	private void insects$applyEmpressCameraShake(BlockGetter level, Entity entity, boolean detached,
												 boolean thirdPersonReverse, float partialTick, CallbackInfo ci) {
		float amp = EmpressCameraShake.getCurrentAmplitude(partialTick);
		if (amp > 0.001f) {
			this.setRotation(
					this.yRot + EmpressCameraShake.getYawOffset(partialTick),
					this.xRot + EmpressCameraShake.getPitchOffset(partialTick)
			);
		}
	}
}
