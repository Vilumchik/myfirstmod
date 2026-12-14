package vilum.firstmod.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import vilum.firstmod.client.gui.FormicariumScreen;
import vilum.firstmod.client.model.AntModel;
import vilum.firstmod.client.renderer.AntRenderer;
import vilum.firstmod.client.renderer.FormicariumBlockEntityRenderer;
import vilum.firstmod.registry.ModBlockEntities;
import vilum.firstmod.registry.ModBlocks;
import vilum.firstmod.registry.ModEntities;
import vilum.firstmod.registry.ModMenus;

public class MymodClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		EntityModelLayerRegistry.registerModelLayer(AntModel.LAYER_LOCATION, AntModel::createBodyLayer);
		EntityRendererRegistry.register(ModEntities.ANT, AntRenderer::new);
		BlockEntityRenderers.register(ModBlockEntities.FORMICARIUM, FormicariumBlockEntityRenderer::new);
		MenuScreens.register(ModMenus.FORMICARIUM, FormicariumScreen::new);
		BlockRenderLayerMap.INSTANCE.putBlock(ModBlocks.FORMICARIUM, RenderType.translucent());
	}
}
