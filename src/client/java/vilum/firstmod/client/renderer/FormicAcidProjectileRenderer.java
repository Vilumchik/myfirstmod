package vilum.firstmod.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import vilum.firstmod.Mymod;
import vilum.firstmod.entity.FormicAcidProjectile;

/**
 * Renders the spinning Formic Acid Glob with a Mowzie-style tapered glowing ribbon wake behind its trajectory!
 */
public class FormicAcidProjectileRenderer extends EntityRenderer<FormicAcidProjectile> {
	private static final ResourceLocation TEXTURE = Mymod.id("textures/item/formic_acid_glob.png");
	private static final ResourceLocation TRAIL_TEX = Mymod.id("textures/vfx/acid_trail.png");

	public FormicAcidProjectileRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public void render(FormicAcidProjectile entity, float entityYaw, float partialTicks,
					   PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
		// 1. Tapered luminous acid ribbon wake behind velocity vector
		Vec3 vel = entity.getDeltaMovement();
		double speed = vel.length();
		if (speed > 0.08) {
			Vec3 tail = vel.normalize().scale(-Math.min(1.6, speed * 1.9));
			Vec3 side = vel.cross(new Vec3(0.0, 1.0, 0.0));
			if (side.lengthSqr() < 1.0E-4) side = new Vec3(1.0, 0.0, 0.0);
			side = side.normalize().scale(0.18);
			Vec3 up = new Vec3(0.0, 0.16, 0.0);

			poseStack.pushPose();
			poseStack.translate(0.0, 0.22, 0.0);
			PoseStack.Pose tPose = poseStack.last();
			VertexConsumer tvc = buffer.getBuffer(RenderType.entityTranslucent(TRAIL_TEX));

			// Horizontal ribbon blade
			emit(tvc, tPose, (float) side.x, (float) side.y, (float) side.z, 0.0f, 0.0f, 220);
			emit(tvc, tPose, (float) -side.x, (float) -side.y, (float) -side.z, 0.0f, 1.0f, 220);
			emit(tvc, tPose, (float) (tail.x - side.x * 0.15), (float) (tail.y - side.y * 0.15), (float) (tail.z - side.z * 0.15), 1.0f, 1.0f, 0);
			emit(tvc, tPose, (float) (tail.x + side.x * 0.15), (float) (tail.y + side.y * 0.15), (float) (tail.z + side.z * 0.15), 1.0f, 0.0f, 0);

			// Vertical ribbon blade (X-cross section visible from all angles!)
			emit(tvc, tPose, 0.0f, (float) up.y, 0.0f, 0.0f, 0.0f, 220);
			emit(tvc, tPose, 0.0f, (float) -up.y, 0.0f, 0.0f, 1.0f, 220);
			emit(tvc, tPose, (float) tail.x, (float) (tail.y - up.y * 0.15), (float) tail.z, 1.0f, 1.0f, 0);
			emit(tvc, tPose, (float) tail.x, (float) (tail.y + up.y * 0.15), (float) tail.z, 1.0f, 0.0f, 0);
			poseStack.popPose();
		}

		// 2. Spinning glowing acid glob core
		poseStack.pushPose();
		poseStack.translate(0.0, 0.22, 0.0);
		poseStack.mulPose(this.entityRenderDispatcher.cameraOrientation());
		poseStack.mulPose(Axis.ZP.rotationDegrees((entity.tickCount + partialTicks) * 18.0f));
		poseStack.scale(0.62f, 0.62f, 0.62f);

		PoseStack.Pose pose = poseStack.last();
		VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
		emit(vc, pose, -0.5f, -0.5f, 0.0f, 0.0f, 1.0f, 255);
		emit(vc, pose, 0.5f, -0.5f, 0.0f, 1.0f, 1.0f, 255);
		emit(vc, pose, 0.5f, 0.5f, 0.0f, 1.0f, 0.0f, 255);
		emit(vc, pose, -0.5f, 0.5f, 0.0f, 0.0f, 0.0f, 255);

		poseStack.popPose();
		super.render(entity, entityYaw, partialTicks, poseStack, buffer, packedLight);
	}

	private static void emit(VertexConsumer vc, PoseStack.Pose pose,
							 float x, float y, float z, float u, float v, int alpha) {
		vc.addVertex(pose, x, y, z)
				.setColor(255, 255, 255, alpha)
				.setUv(u, v)
				.setOverlay(OverlayTexture.NO_OVERLAY)
				.setLight(LightTexture.FULL_BRIGHT)
				.setNormal(pose, 0.0f, 1.0f, 0.0f);
	}

	@Override
	public ResourceLocation getTextureLocation(FormicAcidProjectile entity) {
		return TEXTURE;
	}
}
