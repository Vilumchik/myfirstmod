package vilum.firstmod.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import vilum.firstmod.Mymod;
import vilum.firstmod.client.model.AntModel;
import vilum.firstmod.colony.AntCaste;
import vilum.firstmod.colony.AntSpecies;
import vilum.firstmod.colony.ColonyLoyalty;
import vilum.firstmod.entity.AntEntity;

/**
 * Renders ants at realistic tiny scale with distinct textures per (Species x Loyalty)
 * and renders any carried item (seeds, leaves, flowers, crops) held in front of mandibles!
 */
public class AntRenderer extends MobRenderer<AntEntity, AntModel> {

	public AntRenderer(EntityRendererProvider.Context context) {
		super(context, new AntModel(context.bakeLayer(AntModel.LAYER_LOCATION)), 0.16f);
	}

	@Override
	public ResourceLocation getTextureLocation(AntEntity entity) {
		AntSpecies species = entity.getSpecies();
		ColonyLoyalty loyalty = entity.getLoyalty();
		return Mymod.id("textures/entity/ant/" + species.id() + "_" + loyalty.id() + ".png");
	}

	@Override
	protected void scale(AntEntity entity, PoseStack poseStack, float partialTickTime) {
		float speciesScale = entity.getSpecies().sizeScale();
		float casteScale = switch (entity.getCaste()) {
			case WORKER, ALATE_MALE -> 0.42f;
			case SOLDIER -> 0.54f;
			case QUEEN -> 0.64f;
			case ALATE_PRINCESS -> 0.58f;
		};
		float finalScale = speciesScale * casteScale;
		poseStack.scale(finalScale, finalScale, finalScale);
		this.shadowRadius = 0.25f * finalScale;
	}

	@Override
	public void render(AntEntity entity, float entityYaw, float partialTicks, PoseStack poseStack,
					   MultiBufferSource buffer, int packedLight) {
		super.render(entity, entityYaw, partialTicks, poseStack, buffer, packedLight);

		ItemStack carried = entity.getCarryingItem();
		if (!carried.isEmpty()) {
			poseStack.pushPose();
			float bodyRotRad = (float) Math.toRadians(-entity.yBodyRot);
			double forward = 0.22 * entity.getSpecies().sizeScale();
			poseStack.translate(Math.sin(bodyRotRad) * forward, 0.24, Math.cos(bodyRotRad) * forward);
			poseStack.mulPose(Axis.YP.rotationDegrees(-entity.yBodyRot));
			poseStack.mulPose(Axis.XP.rotationDegrees(25.0f));
			poseStack.scale(0.32f, 0.32f, 0.32f);
			Minecraft.getInstance().getItemRenderer().renderStatic(
					carried,
					ItemDisplayContext.GROUND,
					packedLight,
					OverlayTexture.NO_OVERLAY,
					poseStack,
					buffer,
					entity.level(),
					entity.getId()
			);
			poseStack.popPose();
		}
	}
}
