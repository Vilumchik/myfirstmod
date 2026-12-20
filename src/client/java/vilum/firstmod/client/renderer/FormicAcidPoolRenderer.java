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
import net.minecraft.util.Mth;
import vilum.firstmod.Mymod;
import vilum.firstmod.entity.FormicAcidPoolEntity;

/**
 * Custom 3D rendered pixel-art bubbling Formic Acid Pool (ZERO vanilla slime/redstone particles!).
 * Features smooth backOut splash-in expansion, organic breathing ripple, rising miniature 3D bubble quads,
 * and smooth shrink-out when evaporating.
 */
public class FormicAcidPoolRenderer extends EntityRenderer<FormicAcidPoolEntity> {
	private static final ResourceLocation TEX_POOL = Mymod.id("textures/vfx/acid_pool.png");
	private static final ResourceLocation TEX_BUBBLE = Mymod.id("textures/item/formic_acid_glob.png");

	public FormicAcidPoolRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public void render(FormicAcidPoolEntity entity, float entityYaw, float partialTicks,
					   PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
		float age = entity.tickCount + partialTicks;
		float lifeFrac = Mth.clamp(age / (float) FormicAcidPoolEntity.MAX_LIFETIME_TICKS, 0.0f, 1.0f);

		// Eased splash-in (first 6 ticks) and gentle shrink-out (last 14 ticks)
		float scaleIn = Mth.clamp(age / 6.0f, 0.0f, 1.0f);
		float easedIn = 1.0f - (1.0f - scaleIn) * (1.0f - scaleIn);
		float fadeOut = lifeFrac > 0.80f ? (1.0f - (lifeFrac - 0.80f) / 0.20f) : 1.0f;
		float wobble = 1.0f + Mth.sin(age * 0.22f + entity.getId()) * 0.035f;

		float radius = FormicAcidPoolEntity.RADIUS * easedIn * wobble * (0.4f + 0.6f * fadeOut);
		int alpha = (int) (Mth.clamp(fadeOut * 230.0f, 0.0f, 230.0f));
		if (alpha <= 5 || radius <= 0.05f) return;

		// 1. Flat organic pixel-art acid puddle decal on ground (zero Z-fighting)
		poseStack.pushPose();
		poseStack.translate(0.0, 0.028, 0.0);
		poseStack.mulPose(Axis.YP.rotationDegrees((entity.getId() * 53.0f) % 360.0f + age * 0.35f));

		VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(TEX_POOL));
		PoseStack.Pose pose = poseStack.last();
		emit(vc, pose, -radius, 0.0f, radius, 0.0f, 1.0f, alpha);
		emit(vc, pose, radius, 0.0f, radius, 1.0f, 1.0f, alpha);
		emit(vc, pose, radius, 0.0f, -radius, 1.0f, 0.0f, alpha);
		emit(vc, pose, -radius, 0.0f, -radius, 0.0f, 0.0f, alpha);
		poseStack.popPose();

		// 2. 4 bobbing miniature 3D pixel-art acid bubbles rising from the surface
		VertexConsumer bvc = buffer.getBuffer(RenderType.entityTranslucent(TEX_BUBBLE));
		for (int i = 0; i < 4; i++) {
			float phase = ((age * 0.075f) + i * 0.27f + (entity.getId() * 0.13f)) % 1.0f;
			float angle = i * 1.57f + entity.getId() * 0.7f;
			float dist = radius * (0.28f + 0.42f * ((i % 2 == 0) ? 0.85f : 0.45f));
			float bx = Mth.cos(angle) * dist;
			float bz = Mth.sin(angle) * dist;
			float by = 0.04f + phase * 0.38f;
			float bSize = 0.16f * Mth.sin(phase * Mth.PI) * fadeOut;
			int ba = (int) (Mth.sin(phase * Mth.PI) * 210.0f * fadeOut);
			if (bSize <= 0.01f || ba <= 5) continue;

			poseStack.pushPose();
			poseStack.translate(bx, by, bz);
			poseStack.mulPose(this.entityRenderDispatcher.cameraOrientation());
			PoseStack.Pose bPose = poseStack.last();
			emit(bvc, bPose, -bSize, -bSize, 0.0f, 0.0f, 1.0f, ba);
			emit(bvc, bPose, bSize, -bSize, 0.0f, 1.0f, 1.0f, ba);
			emit(bvc, bPose, bSize, bSize, 0.0f, 1.0f, 0.0f, ba);
			emit(bvc, bPose, -bSize, bSize, 0.0f, 0.0f, 0.0f, ba);
			poseStack.popPose();
		}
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
	public ResourceLocation getTextureLocation(FormicAcidPoolEntity entity) {
		return TEX_POOL;
	}
}
