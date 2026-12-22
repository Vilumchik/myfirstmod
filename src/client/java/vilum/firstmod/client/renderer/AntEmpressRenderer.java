package vilum.firstmod.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import vilum.firstmod.Mymod;
import vilum.firstmod.client.model.AntEmpressModel;
import vilum.firstmod.entity.AntEmpressEntity;

/**
 * Renders the 1:1 Vanilla-Density Ant Empress Model (1.0f scale = exact 16 texels/block, 1-block body height!)
 * with:
 * - Species-specific ultra-detailed 256x128 textures (Harvester, Pharaoh, Leafcutter).
 * - Mowzie-style scrolling golden Chitin Carapace energy swirl overlay when hardened/shielded!
 * - Translucent golden crescent mandible slash arc during Mandible Dash!
 */
public class AntEmpressRenderer extends MobRenderer<AntEmpressEntity, AntEmpressModel> {
	private static final ResourceLocation CARAPACE_AURA_TEX = Mymod.id("textures/vfx/carapace_aura.png");
	private static final ResourceLocation SLASH_ARC_TEX = Mymod.id("textures/vfx/mandible_slash.png");

	public AntEmpressRenderer(EntityRendererProvider.Context context) {
		super(context, new AntEmpressModel(context.bakeLayer(AntEmpressModel.LAYER_LOCATION)), 2.0f);
		this.addLayer(new CarapaceAuraLayer(this, new AntEmpressModel(context.bakeLayer(AntEmpressModel.LAYER_LOCATION))));
	}

	@Override
	protected void scale(AntEmpressEntity entity, PoseStack poseStack, float partialTickTime) {
		poseStack.scale(2.0f, 2.0f, 2.0f);
	}

	@Override
	public ResourceLocation getTextureLocation(AntEmpressEntity entity) {
		return Mymod.id("textures/entity/ant_empress/ant_empress_" + entity.getSpecies().id() + ".png");
	}

	@Override
	protected float getShadowRadius(AntEmpressEntity entity) {
		return entity.isBurrowed() ? 0.0f : 2.0f;
	}

	@Override
	public void render(AntEmpressEntity entity, float entityYaw, float partialTicks,
					   PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
		if (entity.isBurrowed() && entity.getAttackType() == AntEmpressEntity.ATTACK_NONE) {
			return;
		}
		super.render(entity, entityYaw, partialTicks, poseStack, buffer, packedLight);

		// Render translucent Mowzie-style crescent mandible slash arc during Dash lunge!
		if (entity.getAttackType() == AntEmpressEntity.ATTACK_DASH) {
			float t = entity.getAttackTick() + partialTicks;
			if (t >= 18.0f && t <= 31.0f) {
				float p = Mth.clamp((t - 18.0f) / 13.0f, 0.0f, 1.0f);
				float alpha = Mth.sin(p * Mth.PI);
				int a = (int) (alpha * 225.0f);
				if (a > 6) {
					float bodyRot = Mth.rotLerp(partialTicks, entity.yBodyRotO, entity.yBodyRot);
					poseStack.pushPose();
					poseStack.translate(0.0, 0.9, 0.0);
					poseStack.mulPose(Axis.YP.rotationDegrees(-bodyRot));
					poseStack.translate(0.0, 0.0, 2.3 + p * 0.9);
					float s = 2.7f + p * 0.7f;
					VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(SLASH_ARC_TEX));
					PoseStack.Pose pose = poseStack.last();
					int r = entity.getPhase() >= 2 ? 255 : 255;
					int g = entity.getPhase() >= 2 ? 120 : 216;
					int b = entity.getPhase() >= 2 ? 75 : 92;
					emit(vc, pose, -s, 0.0f, -s * 0.65f, 0.0f, 0.0f, r, g, b, a);
					emit(vc, pose, s, 0.0f, -s * 0.65f, 1.0f, 0.0f, r, g, b, a);
					emit(vc, pose, s, 0.0f, s * 0.65f, 1.0f, 1.0f, r, g, b, a);
					emit(vc, pose, -s, 0.0f, s * 0.65f, 0.0f, 1.0f, r, g, b, a);
					poseStack.popPose();
				}
			}
		}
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

	/**
	 * Scrolling translucent golden carapace energy swirl rendered cleanly over the Empress's armor
	 * whenever her chitin hardens or she enters Phase 2 / Royal Call (zero ugly vanilla particles!).
	 */
	private static class CarapaceAuraLayer extends RenderLayer<AntEmpressEntity, AntEmpressModel> {
		private final AntEmpressModel auraModel;

		CarapaceAuraLayer(RenderLayerParent<AntEmpressEntity, AntEmpressModel> parent, AntEmpressModel auraModel) {
			super(parent);
			this.auraModel = auraModel;
		}

		@Override
		public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
						   AntEmpressEntity entity, float limbSwing, float limbSwingAmount,
						   float partialTicks, float ageInTicks, float netHeadYaw, float headPitch) {
			if (!entity.isCarapaceShieldActive()) {
				return;
			}
			float scroll = (entity.tickCount + partialTicks) * 0.018f;
			this.getParentModel().copyPropertiesTo(this.auraModel);
			this.auraModel.prepareMobModel(entity, limbSwing, limbSwingAmount, partialTicks);
			this.auraModel.setupAnim(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);

			poseStack.pushPose();
			poseStack.scale(1.035f, 1.035f, 1.035f);
			poseStack.translate(0.0, -0.02, 0.0);
			VertexConsumer vc = buffer.getBuffer(RenderType.energySwirl(CARAPACE_AURA_TEX, scroll, scroll * 0.6f));
			int color = entity.getPhase() >= 2 ? 0xAAFF7A48 : 0xAAFFE26A;
			this.auraModel.renderToBuffer(poseStack, vc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, color);
			poseStack.popPose();
		}
	}
}
