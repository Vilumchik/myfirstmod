package vilum.firstmod.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.particle.v1.ParticleFactoryRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.client.renderer.item.ItemProperties;
import vilum.firstmod.Mymod;
import vilum.firstmod.client.gui.FormicariumScreen;
import vilum.firstmod.client.model.AntEmpressModel;
import vilum.firstmod.client.model.AntModel;
import vilum.firstmod.client.particle.CustomEmpressParticle;
import vilum.firstmod.client.renderer.AntEmpressRenderer;
import vilum.firstmod.client.renderer.AntRenderer;
import vilum.firstmod.client.renderer.EmpressVfxRenderer;
import vilum.firstmod.client.renderer.FormicAcidPoolRenderer;
import vilum.firstmod.client.renderer.FormicAcidProjectileRenderer;
import vilum.firstmod.client.renderer.FormicariumBlockEntityRenderer;
import vilum.firstmod.client.vfx.EmpressCameraShake;
import vilum.firstmod.colony.AntSpecies;
import vilum.firstmod.entity.AntEmpressEntity;
import vilum.firstmod.item.ImperialClockItem;
import vilum.firstmod.item.ImperialLarvaBlockItem;
import vilum.firstmod.item.TestTubeItem;
import vilum.firstmod.item.TooltipHelper;
import vilum.firstmod.registry.ModBlockEntities;
import vilum.firstmod.registry.ModBlocks;
import vilum.firstmod.registry.ModEntities;
import vilum.firstmod.registry.ModItems;
import vilum.firstmod.registry.ModMenus;
import vilum.firstmod.registry.ModParticles;

public class MymodClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		EntityModelLayerRegistry.registerModelLayer(AntModel.LAYER_LOCATION, AntModel::createBodyLayer);
		EntityModelLayerRegistry.registerModelLayer(AntEmpressModel.LAYER_LOCATION, AntEmpressModel::createBodyLayer);

		EntityRendererRegistry.register(ModEntities.ANT, AntRenderer::new);
		EntityRendererRegistry.register(ModEntities.ANT_EMPRESS, AntEmpressRenderer::new);
		EntityRendererRegistry.register(ModEntities.FORMIC_ACID_PROJECTILE, FormicAcidProjectileRenderer::new);
		EntityRendererRegistry.register(ModEntities.FORMIC_ACID_POOL, FormicAcidPoolRenderer::new);
		EntityRendererRegistry.register(ModEntities.EMPRESS_VFX, EmpressVfxRenderer::new);

		BlockEntityRenderers.register(ModBlockEntities.FORMICARIUM, FormicariumBlockEntityRenderer::new);
		MenuScreens.register(ModMenus.FORMICARIUM, FormicariumScreen::new);
		BlockRenderLayerMap.INSTANCE.putBlock(ModBlocks.FORMICARIUM, RenderType.translucent());

		// Register custom vanilla-style pixel-art particles
		ParticleFactoryRegistry.getInstance().register(ModParticles.ROYAL_SPORE, CustomEmpressParticle.RoyalSporeProvider::new);
		ParticleFactoryRegistry.getInstance().register(ModParticles.ACID_DROPLET, CustomEmpressParticle.AcidDropletProvider::new);
		ParticleFactoryRegistry.getInstance().register(ModParticles.CHITIN_SPARK, CustomEmpressParticle.ChitinSparkProvider::new);

		// Mowzie-style subtle client camera shake on heavy Empress slams & Phase 2 awakening!
		ClientTickEvents.END_CLIENT_TICK.register(client -> EmpressCameraShake.clientTick());
		AntEmpressEntity.setClientCameraShakeHandler((empress, eventId) -> {
			Minecraft mc = Minecraft.getInstance();
			if (mc.gameRenderer != null && mc.gameRenderer.getMainCamera() != null) {
				boolean heavy = (eventId == AntEmpressEntity.EVENT_SHAKE_HEAVY);
				EmpressCameraShake.trigger(
						empress.position(),
						mc.gameRenderer.getMainCamera().getPosition(),
						heavy ? 2.4f : 1.5f,
						heavy ? 24.0f : 18.0f,
						heavy ? 16 : 11
				);
			}
		});

		// Switch Test Tube texture cleanly between empty and queen-filled vanilla glass tube!
		ItemProperties.register(ModItems.TEST_TUBE, Mymod.id("filled"),
				(stack, level, entity, seed) -> TestTubeItem.hasQueen(stack) ? 1.0f : 0.0f);

		// Switch Imperial Clock texture to urgent ant-alarm version 1 minute before boss awakening!
		ItemProperties.register(ModItems.IMPERIAL_CLOCK, Mymod.id("alarm"),
				(stack, level, entity, seed) -> ImperialClockItem.isAlarmActive(stack) ? 1.0f : 0.0f);

		// Distinct species cradle preview in inventory & JEI for Imperial Larva BlockItem!
		ItemProperties.register(ModBlocks.IMPERIAL_LARVA.asItem(), Mymod.id("species"),
				(stack, level, entity, seed) -> {
					AntSpecies sp = ImperialLarvaBlockItem.getSpecies(stack);
					return switch (sp) {
						case PHARAOH -> 0.5f;
						case LEAFCUTTER -> 1.0f;
						default -> 0.0f;
					};
				});

		TooltipHelper.setShiftCheck(Screen::hasShiftDown);
	}
}
