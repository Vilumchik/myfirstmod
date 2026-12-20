package vilum.firstmod.client.renderer;

import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import vilum.firstmod.Mymod;
import vilum.firstmod.entity.FormicAcidPoolEntity;

/**
 * No-mesh renderer for FormicAcidPoolEntity (visualized entirely through dense bubbling ground particles).
 */
public class FormicAcidPoolRenderer extends EntityRenderer<FormicAcidPoolEntity> {
	private static final ResourceLocation TEXTURE = Mymod.id("textures/item/formic_acid_glob.png");

	public FormicAcidPoolRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public ResourceLocation getTextureLocation(FormicAcidPoolEntity entity) {
		return TEXTURE;
	}
}
