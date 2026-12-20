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
import vilum.firstmod.entity.EmpressVfxEntity;

/**
 * Renders Mowzie-style 3D pixel-art ground shockwaves, landing sigils, dash lanes, and royal aura rings
 * with smooth frame-accurate partialTick easing and zero Z-fighting.
 */
public class EmpressVfxRenderer extends EntityRenderer<EmpressVfxEntity> {
	private static final ResourceLocation TEX_RING = Mymod.id("textures/vfx/shockwave_ring.png");
	private static final ResourceLocation TEX_SIGIL = Mymod.id("textures/vfx/leap_sigil.png");
	private static final ResourceLocation TEX_LANE = Mymod.id("textures/vfx/dash_lane.png");
	private static final ResourceLocation TEX_CREST = Mymod.id("textures/vfx/royal_pulse.png");

	public EmpressVfxRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public void render(EmpressVfxEntity entity, float entityYaw, float partialTicks,
					   PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
		float progress = Mth.clamp((entity.tickCount + partialTicks) / entity.getDuration(), 0.0f, 1.0f);
		boolean p2 = entity.isPhase2Color();

		int r = p2 ? 255 : 255;
		int g = p2 ? 95 : 216;
		int b = p2 ? 78 : 88;

		switch (entity.getVfxType()) {
			case EmpressVfxEntity.TYPE_SHOCKWAVE_RING -> renderShockwaveRing(entity, progress, poseStack, buffer, r, g, b);
			case EmpressVfxEntity.TYPE_LEAP_SIGIL -> renderLeapSigil(entity, progress, poseStack, buffer, r, g, b);
			case EmpressVfxEntity.TYPE_DASH_LANE -> renderDashLane(entity, progress, poseStack, buffer, r, g, b);
			case EmpressVfxEntity.TYPE_AURA_PULSE -> renderAuraPulse(entity, progress, poseStack, buffer, r, g, b);
			default -> { }
		}
	}

	private void renderShockwaveRing(EmpressVfxEntity entity, float t, PoseStack poseStack,
									 MultiBufferSource buffer, int r, int g, int b) {
		// Linear-ish radius expansion matching exact server hitbox + smooth alpha fade
		float radius = Mth.lerp(t, entity.getStartRadius(), entity.getEndRadius());
		float alpha = t < 0.12f ? (t / 0.12f) : (1.0f - Mth.clamp((t - 0.55f) / 0.45f, 0.0f, 1.0f));
		int a = (int) (alpha * 225.0f);
		if (a <= 4) return;

		poseStack.pushPose();
		poseStack.translate(0.0, 0.04, 0.0);
		poseStack.mulPose(Axis.YP.rotationDegrees(t * 28.0f));

		VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(TEX_RING));
		PoseStack.Pose pose = poseStack.last();

		// 1. Crisp flat ground wave quad
		drawGroundQuad(vc, pose, -radius, -radius, radius, radius, 0.0f, r, g, b, a);

		// 2. Raised 3D cylindrical wave crest around outer rim (clearly shows jumpable wave height!)
		int segments = 24;
		float crestHeight = 0.55f * (1.0f - t * 0.45f);
		float innerR = Math.max(0.5f, radius - 0.55f);
		int crestA = (int) (a * 0.72f);
		for (int i = 0; i < segments; i++) {
			float a0 = (float) ((Math.PI * 2.0 * i) / segments);
			float a1 = (float) ((Math.PI * 2.0 * (i + 1)) / segments);
			float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
			float c1 = Mth.cos(a1), s1 = Mth.sin(a1);

			// Slanted outer-to-inner raised ridge
			emit(vc, pose, c0 * radius, 0.0f, s0 * radius, 0.0f, 1.0f, r, g, b, crestA);
			emit(vc, pose, c1 * radius, 0.0f, s1 * radius, 1.0f, 1.0f, r, g, b, crestA);
			emit(vc, pose, c1 * innerR, crestHeight, s1 * innerR, 1.0f, 0.0f, r, g, b, 0);
			emit(vc, pose, c0 * innerR, crestHeight, s0 * innerR, 0.0f, 0.0f, r, g, b, 0);
		}
		poseStack.popPose();
	}

	private void renderLeapSigil(EmpressVfxEntity entity, float t, PoseStack poseStack,
								 MultiBufferSource buffer, int r, int g, int b) {
		float maxR = entity.getEndRadius();
		float fadeIn = Mth.clamp(t / 0.15f, 0.0f, 1.0f);
		float fadeOut = t > 0.88f ? (1.0f - (t - 0.88f) / 0.12f) : 1.0f;
		float alpha = fadeIn * fadeOut;
		int outerA = (int) (alpha * 220.0f);
		if (outerA <= 4) return;

		VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(TEX_SIGIL));

		// 1. Crisp rotating outer impact boundary ring
		poseStack.pushPose();
		poseStack.translate(0.0, 0.035, 0.0);
		poseStack.mulPose(Axis.YP.rotationDegrees(t * 45.0f));
		drawGroundQuad(vc, poseStack.last(), -maxR, -maxR, maxR, maxR, 0.0f, 255, 86, 64, outerA);
		poseStack.popPose();

		// 2. Inner fill circle expanding smoothly from 15% -> 100% showing exact impact timing!
		float innerR = maxR * (0.15f + 0.85f * (1.0f - (1.0f - t) * (1.0f - t)));
		poseStack.pushPose();
		poseStack.translate(0.0, 0.045, 0.0);
		poseStack.mulPose(Axis.YP.rotationDegrees(-t * 30.0f));
		drawGroundQuad(vc, poseStack.last(), -innerR, -innerR, innerR, innerR, 0.0f, r, g, b, (int) (alpha * 160.0f));
		poseStack.popPose();
	}

	private void renderDashLane(EmpressVfxEntity entity, float t, PoseStack poseStack,
								MultiBufferSource buffer, int r, int g, int b) {
		float halfW = entity.getStartRadius(); // lane half-width (~0.95)
		float fullLen = entity.getEndRadius(); // lane length (~7.5)
		float easeLen = fullLen * Mth.sin(Mth.clamp(t * 1.4f, 0.0f, 1.0f) * Mth.HALF_PI);
		float alpha = t < 0.15f ? (t / 0.15f) : (t > 0.82f ? (1.0f - (t - 0.82f) / 0.18f) : 1.0f);
		int a = (int) (alpha * 215.0f);
		if (a <= 4) return;

		poseStack.pushPose();
		poseStack.translate(0.0, 0.038, 0.0);
		// Rotate around Y to point along locked dash yaw (Minecraft entity yaw: +Z is 0 deg, -X is +90 deg)
		poseStack.mulPose(Axis.YP.rotationDegrees(-entity.getVfxYaw()));

		VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(TEX_LANE));
		PoseStack.Pose pose = poseStack.last();
		// Draw lane extending forward (+Z in local rotated space)
		drawGroundQuad(vc, pose, -halfW, 0.4f, halfW, 0.4f + easeLen, 0.0f, r, g, b, a);
		poseStack.popPose();
	}

	private void renderAuraPulse(EmpressVfxEntity entity, float t, PoseStack poseStack,
								 MultiBufferSource buffer, int r, int g, int b) {
		float eased = 1.0f - (1.0f - t) * (1.0f - t) * (1.0f - t);
		float radius = Mth.lerp(eased, entity.getStartRadius(), entity.getEndRadius());
		float alpha = t < 0.18f ? (t / 0.18f) : (1.0f - (t - 0.18f) / 0.82f);
		int a = (int) (alpha * 220.0f);
		if (a <= 4) return;

		poseStack.pushPose();
		poseStack.translate(0.0, 0.042, 0.0);
		poseStack.mulPose(Axis.YP.rotationDegrees(t * 75.0f));
		VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(TEX_CREST));
		drawGroundQuad(vc, poseStack.last(), -radius, -radius, radius, radius, 0.0f, r, g, b, a);
		poseStack.popPose();
	}

	private static void drawGroundQuad(VertexConsumer vc, PoseStack.Pose pose,
									   float minX, float minZ, float maxX, float maxZ, float y,
									   int r, int g, int b, int a) {
		// Top-facing + bottom-facing double-sided horizontal quad
		emit(vc, pose, minX, y, maxZ, 0.0f, 1.0f, r, g, b, a);
		emit(vc, pose, maxX, y, maxZ, 1.0f, 1.0f, r, g, b, a);
		emit(vc, pose, maxX, y, minZ, 1.0f, 0.0f, r, g, b, a);
		emit(vc, pose, minX, y, minZ, 0.0f, 0.0f, r, g, b, a);

		emit(vc, pose, minX, y, minZ, 0.0f, 0.0f, r, g, b, a);
		emit(vc, pose, maxX, y, minZ, 1.0f, 0.0f, r, g, b, a);
		emit(vc, pose, maxX, y, maxZ, 1.0f, 1.0f, r, g, b, a);
		emit(vc, pose, minX, y, maxZ, 0.0f, 1.0f, r, g, b, a);
	}

	private static void emit(VertexConsumer vc, PoseStack.Pose pose,
							 float x, float y, float z, float u, float v,
							 int r, int g, int b, int a) {
		vc.addVertex(pose, x, y, z)
				.setColor(r, g, b, a)
				.setUv(u, v)
				.setOverlay(OverlayTexture.NO_OVERLAY)
				.setLight(LightTexture.FULL_BRIGHT)
				.setNormal(pose, 0.0f, 1.0f, 0.0f);
	}

	@Override
	public ResourceLocation getTextureLocation(EmpressVfxEntity entity) {
		return TEX_RING;
	}
}
