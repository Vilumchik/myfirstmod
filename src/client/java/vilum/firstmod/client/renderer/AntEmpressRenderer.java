package vilum.firstmod.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import vilum.firstmod.Mymod;
import vilum.firstmod.client.model.AntEmpressModel;
import vilum.firstmod.entity.AntEmpressEntity;

/**
 * Renders the Ant Empress at exact 1-block body height in Queen proportions (~2.15x model scale),
 * selecting the species-specific royal chitin & velvet mantle texture matching the 3 Queens used in crafting!
 */
public class AntEmpressRenderer extends MobRenderer<AntEmpressEntity, AntEmpressModel> {
	// Unscaled Queen body height is ~7.46 model units (0.466 blocks) -> 2.15f gives ~1.00 block body height!
	private static final float EMPRESS_SCALE = 2.15f;

	public AntEmpressRenderer(EntityRendererProvider.Context context) {
		super(context, new AntEmpressModel(context.bakeLayer(AntEmpressModel.LAYER_LOCATION)), 0.95f);
	}

	@Override
	public ResourceLocation getTextureLocation(AntEmpressEntity entity) {
		return Mymod.id("textures/entity/ant_empress/ant_empress_" + entity.getSpecies().id() + ".png");
	}

	@Override
	protected void scale(AntEmpressEntity entity, PoseStack poseStack, float partialTickTime) {
		poseStack.scale(EMPRESS_SCALE, EMPRESS_SCALE, EMPRESS_SCALE);
	}
}
