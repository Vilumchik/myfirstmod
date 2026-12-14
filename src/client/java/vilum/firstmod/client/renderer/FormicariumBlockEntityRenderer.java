package vilum.firstmod.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import vilum.firstmod.block.FormicariumBlock;
import vilum.firstmod.block.entity.FormicariumBlockEntity;
import vilum.firstmod.colony.AntSpecies;

/**
 * Rich live miniature Formicarium interior renderer:
 * - Layered gypsum/sand ant nest cutaway + mossy/pebbled top foraging arena with miniature rock & food bowl
 * - Sculpted multi-depth chambers (Queen vault, Nursery with eggs/larvae/pupae, Food/Fungus garden, Trash corner)
 * - Side hydration water reservoir with cotton wick
 * - Multi-segmented animated miniature Queens, Soldiers, and Workers crawling along tunnels & arena!
 */
public class FormicariumBlockEntityRenderer implements BlockEntityRenderer<FormicariumBlockEntity> {
	private static final ResourceLocation WHITE_TEX = ResourceLocation.withDefaultNamespace("textures/misc/white.png");

	public FormicariumBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
	}

	@Override
	public void render(FormicariumBlockEntity be, float partialTick, PoseStack poseStack,
					   MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
		poseStack.pushPose();

		Direction facing = be.getBlockState().hasProperty(FormicariumBlock.FACING)
				? be.getBlockState().getValue(FormicariumBlock.FACING) : Direction.NORTH;
		poseStack.translate(0.5, 0.0, 0.5);
		float yRot = switch (facing) {
			case SOUTH -> 180f;
			case WEST -> 90f;
			case EAST -> -90f;
			default -> 0f;
		};
		poseStack.mulPose(Axis.YP.rotationDegrees(yRot));
		poseStack.translate(-0.5, 0.0, -0.5);

		VertexConsumer vc = bufferSource.getBuffer(RenderType.entitySolid(WHITE_TEX));
		Matrix4f mat = poseStack.last().pose();

		// 1. Layered Substrate Cross-Section inside the glass frame
		// Deep rich soil backing layer
		drawBox(vc, mat, 0.14f, 0.10f, 0.24f, 0.78f, 0.56f, 0.84f, 0xFF7B5436, packedLight, packedOverlay);
		// Warm sandy gypsum front nest wall (lighter strata bands for realistic look)
		drawBox(vc, mat, 0.14f, 0.10f, 0.20f, 0.78f, 0.28f, 0.25f, 0xFF9C724D, packedLight, packedOverlay);
		drawBox(vc, mat, 0.14f, 0.28f, 0.20f, 0.78f, 0.44f, 0.25f, 0xFFB0845B, packedLight, packedOverlay);
		drawBox(vc, mat, 0.14f, 0.44f, 0.20f, 0.78f, 0.57f, 0.25f, 0xFF8D6342, packedLight, packedOverlay);

		// Top Foraging Arena floor (natural sand + tiny mossy corner + pebble + mini feeding dish)
		drawBox(vc, mat, 0.13f, 0.56f, 0.15f, 0.79f, 0.60f, 0.85f, 0xFFC8A977, packedLight, packedOverlay);
		// Mini green moss patch on back-left of arena
		drawBox(vc, mat, 0.16f, 0.60f, 0.54f, 0.36f, 0.63f, 0.78f, 0xFF5D8A3E, packedLight, packedOverlay);
		drawBox(vc, mat, 0.20f, 0.63f, 0.58f, 0.31f, 0.65f, 0.72f, 0xFF6FA34B, packedLight, packedOverlay);
		// Mini stone pebble on arena
		drawBox(vc, mat, 0.55f, 0.60f, 0.55f, 0.70f, 0.68f, 0.70f, 0xFF8C8F91, packedLight, packedOverlay);
		drawBox(vc, mat, 0.58f, 0.68f, 0.58f, 0.67f, 0.71f, 0.67f, 0xFFA2A6A8, packedLight, packedOverlay);
		// Mini white acrylic feeding dish on front-left of arena
		drawBox(vc, mat, 0.19f, 0.60f, 0.24f, 0.33f, 0.625f, 0.38f, 0xFFE8E4DC, packedLight, packedOverlay);

		// Side Hydration Chamber (clear blue water column + white cotton plug on right side!)
		drawBox(vc, mat, 0.79f, 0.10f, 0.22f, 0.87f, 0.46f, 0.78f, 0xFF3E95D6, packedLight, packedOverlay);
		drawBox(vc, mat, 0.79f, 0.46f, 0.22f, 0.87f, 0.56f, 0.78f, 0xFFEFECE6, packedLight, packedOverlay);

		// 2. Recessed Dark Miniature Chambers & Curved Tunnels visible on the front viewing window!
		// Queen's Royal Chamber (bottom center, wider vaulted niche)
		drawBox(vc, mat, 0.32f, 0.13f, 0.18f, 0.58f, 0.25f, 0.22f, 0xFF362216, packedLight, packedOverlay);
		drawBox(vc, mat, 0.35f, 0.25f, 0.185f, 0.55f, 0.27f, 0.22f, 0xFF3E281A, packedLight, packedOverlay);
		// Nursery Chamber (mid-right)
		drawBox(vc, mat, 0.53f, 0.34f, 0.18f, 0.74f, 0.47f, 0.22f, 0xFF3D2719, packedLight, packedOverlay);
		// Food / Fungus Chamber (mid-left)
		drawBox(vc, mat, 0.17f, 0.34f, 0.18f, 0.38f, 0.47f, 0.22f, 0xFF3D2719, packedLight, packedOverlay);
		// Trash Corner (bottom right)
		drawBox(vc, mat, 0.62f, 0.13f, 0.18f, 0.75f, 0.22f, 0.22f, 0xFF2B1C13, packedLight, packedOverlay);
		// Organic winding tunnels connecting arena -> food/nursery -> queen -> trash
		drawBox(vc, mat, 0.43f, 0.25f, 0.185f, 0.48f, 0.605f, 0.22f, 0xFF452E1E, packedLight, packedOverlay);
		drawBox(vc, mat, 0.37f, 0.38f, 0.185f, 0.54f, 0.43f, 0.22f, 0xFF452E1E, packedLight, packedOverlay);
		drawBox(vc, mat, 0.57f, 0.16f, 0.185f, 0.63f, 0.20f, 0.22f, 0xFF3B2618, packedLight, packedOverlay);

		if (be.hasColony()) {
			AntSpecies species = be.getSpecies();
			int antColor = 0xFF000000 | species.primaryColor();
			int darkColor = darken(antColor, 0.72f);
			int domesticStripe = 0xFF56E0D6; // glossy cyan domestic formicarium stripe!
			float time = (be.getLevel() != null ? (be.getLevel().getGameTime() + partialTick) : 0f) * 0.055f;

			// 3. Nursery Brood: pearly eggs, creamy larvae, tan pupae
			int broodCount = Math.min(7, be.getEggs() + be.getLarvae() + be.getPupae());
			for (int i = 0; i < broodCount; i++) {
				float bx = 0.55f + (i % 4) * 0.045f;
				float by = 0.35f + (i / 4) * 0.032f;
				int broodColor = (i < be.getEggs()) ? 0xFFF7F4E8 : (i < be.getEggs() + be.getLarvae() ? 0xFFEDE0AD : 0xFFCBA974);
				drawBox(vc, mat, bx, by, 0.168f, bx + 0.030f, by + 0.022f, 0.195f, broodColor, packedLight, packedOverlay);
			}

			// 4. Food / Fungus Garden in left chamber + snack in arena dish
			if (species == AntSpecies.LEAFCUTTER && be.getFungusLevel() > 0) {
				drawBox(vc, mat, 0.19f, 0.35f, 0.165f, 0.35f, 0.43f, 0.20f, 0xFFEAE3CD, packedLight, packedOverlay);
				drawBox(vc, mat, 0.21f, 0.43f, 0.17f, 0.33f, 0.455f, 0.195f, 0xFF6EB544, packedLight, packedOverlay);
				// Fresh leaf piece in arena bowl
				drawBox(vc, mat, 0.22f, 0.625f, 0.27f, 0.30f, 0.642f, 0.35f, 0xFF4FA336, packedLight, packedOverlay);
			} else if (be.getFoodStored() > 0) {
				int foodColor = species == AntSpecies.HARVESTER ? 0xFFD9AE48 : 0xFFD4524C;
				drawBox(vc, mat, 0.19f, 0.35f, 0.168f, 0.35f, 0.40f, 0.20f, foodColor, packedLight, packedOverlay);
				drawBox(vc, mat, 0.22f, 0.625f, 0.27f, 0.30f, 0.642f, 0.35f, foodColor, packedLight, packedOverlay);
			}

			// 5. Trash specks in bottom right corner
			drawBox(vc, mat, 0.64f, 0.14f, 0.17f, 0.72f, 0.17f, 0.195f, 0xFF5A4332, packedLight, packedOverlay);

			// 6. Multi-segmented Miniature Queen(s) in royal chamber!
			for (int q = 0; q < Math.min(3, be.getQueenCount()); q++) {
				float qx = 0.36f + q * 0.065f + Mth.sin(time * 0.45f + q) * 0.015f;
				drawMiniAnt(vc, mat, qx, 0.145f, 0.162f, 1.55f, true, antColor, darkColor, domesticStripe, packedLight, packedOverlay);
			}

			// 7. Animated Multi-segmented Workers & Soldiers crawling through chambers and top arena!
			int visibleAnts = Math.min(12, Math.max(1, (be.getWorkerCount() + be.getSoldierCount()) / 2));
			for (int i = 0; i < visibleAnts; i++) {
				float phase = time * (0.75f + (i % 3) * 0.22f) + i * 1.9f;
				boolean soldier = i < be.getSoldierCount();
				float scale = soldier ? 1.15f : 0.85f;
				float ax, ay, az;
				boolean horizontal = true;

				if (i % 3 == 0) {
					// Foraging on the top sandy arena!
					ax = 0.20f + (0.5f + 0.5f * Mth.sin(phase)) * 0.50f;
					ay = 0.605f;
					az = 0.24f + (0.5f + 0.5f * Mth.cos(phase * 0.65f)) * 0.45f;
				} else if (i % 3 == 1) {
					// Walking along horizontal gallery between food & nursery
					ax = 0.21f + (0.5f + 0.5f * Mth.sin(phase)) * 0.48f;
					ay = 0.388f;
					az = 0.165f;
				} else {
					// Climbing vertical central shaft
					ax = 0.44f;
					ay = 0.20f + (0.5f + 0.5f * Mth.sin(phase)) * 0.37f;
					az = 0.165f;
					horizontal = false;
				}
				drawMiniAnt(vc, mat, ax, ay, az, scale, horizontal, antColor, darkColor, domesticStripe, packedLight, packedOverlay);
			}
		}

		poseStack.popPose();
	}

	private static void drawMiniAnt(VertexConsumer vc, Matrix4f mat,
									float x, float y, float z, float scale, boolean horizontal,
									int bodyColor, int headColor, int stripeColor, int light, int overlay) {
		float s = 0.016f * scale;
		if (horizontal) {
			// Head
			drawBox(vc, mat, x, y, z, x + s, y + s, z + s, headColor, light, overlay);
			// Thorax
			drawBox(vc, mat, x + s, y, z + s * 0.1f, x + s * 2.1f, y + s * 0.9f, z + s * 0.9f, bodyColor, light, overlay);
			// Gaster (abdomen) + domestic stripe
			drawBox(vc, mat, x + s * 2.1f, y, z - s * 0.1f, x + s * 3.5f, y + s * 1.15f, z + s * 1.1f, bodyColor, light, overlay);
			drawBox(vc, mat, x + s * 2.5f, y + s * 0.2f, z - s * 0.15f, x + s * 3.0f, y + s * 1.18f, z + s * 1.15f, stripeColor, light, overlay);
		} else {
			// Climbing vertically
			drawBox(vc, mat, x, y + s * 2.1f, z, x + s, y + s * 3.1f, z + s, headColor, light, overlay);
			drawBox(vc, mat, x, y + s * 1.0f, z, x + s, y + s * 2.1f, z + s, bodyColor, light, overlay);
			drawBox(vc, mat, x - s * 0.1f, y, z, x + s * 1.1f, y + s * 1.1f, z + s, stripeColor, light, overlay);
		}
	}

	private static int darken(int argb, float f) {
		int a = (argb >>> 24) & 0xFF;
		int r = (int) (((argb >>> 16) & 0xFF) * f);
		int g = (int) (((argb >>> 8) & 0xFF) * f);
		int b = (int) ((argb & 0xFF) * f);
		return (a << 24) | (r << 16) | (g << 8) | b;
	}

	private static void drawBox(VertexConsumer vc, Matrix4f mat,
								float x0, float y0, float z0, float x1, float y1, float z1,
								int argb, int light, int overlay) {
		int a = (argb >>> 24) & 0xFF;
		int r = (argb >>> 16) & 0xFF;
		int g = (argb >>> 8) & 0xFF;
		int b = argb & 0xFF;

		quad(vc, mat, x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0, r, g, b, a, 0, 0, -1, light, overlay);
		quad(vc, mat, x1, y0, z1, x0, y0, z1, x0, y1, z1, x1, y1, z1, r, g, b, a, 0, 0, 1, light, overlay);
		quad(vc, mat, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, r, g, b, a, 0, 1, 0, light, overlay);
		quad(vc, mat, x0, y0, z1, x1, y0, z1, x1, y0, z0, x0, y0, z0, r, g, b, a, 0, -1, 0, light, overlay);
		quad(vc, mat, x0, y0, z1, x0, y0, z0, x0, y1, z0, x0, y1, z1, r, g, b, a, -1, 0, 0, light, overlay);
		quad(vc, mat, x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0, r, g, b, a, 1, 0, 0, light, overlay);
	}

	private static void quad(VertexConsumer vc, Matrix4f mat,
							 float x0, float y0, float z0,
							 float x1, float y1, float z1,
							 float x2, float y2, float z2,
							 float x3, float y3, float z3,
							 int r, int g, int b, int a,
							 float nx, float ny, float nz, int light, int overlay) {
		vc.addVertex(mat, x0, y0, z0).setColor(r, g, b, a).setUv(0, 0).setOverlay(overlay).setLight(light).setNormal(nx, ny, nz);
		vc.addVertex(mat, x1, y1, z1).setColor(r, g, b, a).setUv(1, 0).setOverlay(overlay).setLight(light).setNormal(nx, ny, nz);
		vc.addVertex(mat, x2, y2, z2).setColor(r, g, b, a).setUv(1, 1).setOverlay(overlay).setLight(light).setNormal(nx, ny, nz);
		vc.addVertex(mat, x3, y3, z3).setColor(r, g, b, a).setUv(0, 1).setOverlay(overlay).setLight(light).setNormal(nx, ny, nz);
	}
}
