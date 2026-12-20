package vilum.firstmod.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import vilum.firstmod.Mymod;
import vilum.firstmod.entity.FormicAcidProjectile;

/**
 * Billboard sprite renderer for the Ant Empress's Formic Acid Glob projectile.
 */
public class FormicAcidProjectileRenderer extends EntityRenderer<FormicAcidProjectile> {
	private static final ResourceLocation TEXTURE = Mymod.id("textures/item/formic_acid_glob.png");

	public FormicAcidProjectileRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public void render(FormicAcidProjectile entity, float entityYaw, float partialTicks,
					   PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
		poseStack.pushPose();
		poseStack.translate(0.0, 0.22, 0.0);
		poseStack.mulPose(this.entityRenderDispatcher.cameraOrientation());
		poseStack.scale(0.65f, 0.65f, 0.65f);

		PoseStack.Pose pose = poseStack.last();
		VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
		vertex(vc, pose, packedLight, -0.5f, -0.5f, 0.0f, 1.0f);
		vertex(vc, pose, packedLight, 0.5f, -0.5f, 1.0f, 1.0f);
		vertex(vc, pose, packedLight, 0.5f, 0.5f, 1.0f, 0.0f);
		vertex(vc, pose, packedLight, -0.5f, 0.5f, 0.0f, 0.0f);

		poseStack.popPose();
		super.render(entity, entityYaw, partialTicks, poseStack, buffer, packedLight);
	}

	private static void vertex(VertexConsumer vc, PoseStack.Pose pose, int packedLight,
							   float x, float y, float u, float v) {
		vc.addVertex(pose, x, y, 0.0f)
				.setColor(255, 255, 255, 255)
				.setUv(u, v)
				.setOverlay(OverlayTexture.NO_OVERLAY)
				.setLight(packedLight)
				.setNormal(pose, 0.0f, 1.0f, 0.0f);
	}

	@Override
	public ResourceLocation getTextureLocation(FormicAcidProjectile entity) {
		return TEXTURE;
	}
}
