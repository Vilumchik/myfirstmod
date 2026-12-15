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
 * Live horizontal tabletop Acrylic Formicarium interior renderer:
 * - Renders inside the flat carved gypsum chambers (front z: 0.10..0.56, y: 0.11..0.15) visible under the clear acrylic cover!
 * - Renders inside the raised clear back Arena (back z: 0.62..0.90, y: 0.14..0.24) with miniature plant decor, food dish & foraging ants!
 * - Matches vanilla JAPPA Minecraft color palettes (quartz white, lush grass green, soft water blue, distinct ant species).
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

		// 1. Back Arena decorative miniature vanilla greenery & feeding dish (just like Reference Photos 1 & 3!)
		// Left mini bush sprig inside clear arena
		drawBox(vc, mat, 0.15f, 0.145f, 0.72f, 0.25f, 0.24f, 0.84f, 0xFF3F7D24, packedLight, packedOverlay);
		drawBox(vc, mat, 0.17f, 0.24f, 0.74f, 0.23f, 0.29f, 0.81f, 0xFF5CA634, packedLight, packedOverlay);
		// Right mini bush sprig inside clear arena
		drawBox(vc, mat, 0.75f, 0.145f, 0.74f, 0.84f, 0.23f, 0.85f, 0xFF3F7D24, packedLight, packedOverlay);
		drawBox(vc, mat, 0.77f, 0.23f, 0.76f, 0.82f, 0.27f, 0.82f, 0xFF5CA634, packedLight, packedOverlay);
		// Small quartz-white feeding tray in center-back of arena
		drawBox(vc, mat, 0.43f, 0.145f, 0.73f, 0.57f, 0.165f, 0.85f, 0xFFE6E2D8, packedLight, packedOverlay);

		// Small hydration moisture glow inside the circular hydration well (front-left corner, Photo 2)
		drawBox(vc, mat, 0.13f, 0.125f, 0.13f, 0.24f, 0.142f, 0.24f, 0xFF88D0EC, packedLight, packedOverlay);

		if (be.hasColony()) {
			AntSpecies species = be.getSpecies();
			int antColor = 0xFF000000 | species.primaryColor();
			int darkColor = darken(antColor, 0.70f);
			int domesticStripe = 0xFF56E0D6;
			float time = (be.getLevel() != null ? (be.getLevel().getGameTime() + partialTick) : 0f) * 0.055f;

			// 2. Brood nestled in the right horizontal gypsum chamber (x: 0.62..0.82, z: 0.18..0.34)
			int broodCount = Math.min(6, be.getEggs() + be.getLarvae() + be.getPupae());
			for (int i = 0; i < broodCount; i++) {
				float bx = 0.63f + (i % 3) * 0.052f;
				float bz = 0.20f + (i / 3) * 0.055f;
				int broodColor = (i < be.getEggs()) ? 0xFFFBF8EE : (i < be.getEggs() + be.getLarvae() ? 0xFFF0E1AE : 0xFFD2AE76);
				drawBox(vc, mat, bx, 0.138f, bz, bx + 0.032f, 0.156f, bz + 0.024f, broodColor, packedLight, packedOverlay);
			}

			// 3. Stored Food / Leafcutter Fungus Garden in left-middle chamber (x: 0.18..0.36, z: 0.34..0.50) + arena food dish!
			if (species == AntSpecies.LEAFCUTTER && be.getFungusLevel() > 0) {
				drawBox(vc, mat, 0.18f, 0.138f, 0.36f, 0.34f, 0.165f, 0.49f, 0xFFEBE4CF, packedLight, packedOverlay);
				drawBox(vc, mat, 0.21f, 0.165f, 0.39f, 0.31f, 0.175f, 0.46f, 0xFF69B340, packedLight, packedOverlay);
				drawBox(vc, mat, 0.46f, 0.165f, 0.76f, 0.54f, 0.182f, 0.82f, 0xFF53A334, packedLight, packedOverlay);
			} else if (be.getFoodStored() > 0) {
				int foodColor = species == AntSpecies.HARVESTER ? 0xFFDAB14A : 0xFFD4524C;
				drawBox(vc, mat, 0.20f, 0.138f, 0.37f, 0.34f, 0.158f, 0.48f, foodColor, packedLight, packedOverlay);
				drawBox(vc, mat, 0.46f, 0.165f, 0.76f, 0.54f, 0.180f, 0.82f, foodColor, packedLight, packedOverlay);
			}

			// 4. Queen(s) resting horizontally in the central gypsum chamber (x: 0.40..0.58, z: 0.24..0.44)
			for (int q = 0; q < Math.min(3, be.getQueenCount()); q++) {
				float qx = 0.41f + q * 0.055f + Mth.sin(time * 0.4f + q) * 0.015f;
				float qz = 0.31f + Mth.cos(time * 0.35f + q) * 0.02f;
				drawFlatAnt(vc, mat, qx, 0.140f, qz, 1.45f, true, antColor, darkColor, domesticStripe, packedLight, packedOverlay);
			}

			// 5. Animated Workers & Soldiers crawling horizontally through the flat chambers AND foraging in the back Arena!
			int visibleAnts = Math.min(12, Math.max(2, (be.getWorkerCount() + be.getSoldierCount()) / 2));
			for (int i = 0; i < visibleAnts; i++) {
				float phase = time * (0.72f + (i % 3) * 0.22f) + i * 1.8f;
				boolean soldier = i < be.getSoldierCount();
				float scale = soldier ? 1.1f : 0.82f;
				boolean alongX = (i % 2 == 0);

				float ax, ay, az;
				if (i % 3 == 0) {
					// Walking around the clear raised back Arena!
					ax = 0.24f + (0.5f + 0.5f * Mth.sin(phase)) * 0.50f;
					ay = 0.148f;
					az = 0.65f + (0.5f + 0.5f * Mth.cos(phase * 0.75f)) * 0.22f;
				} else if (i % 3 == 1) {
					// Walking through the upper horizontal chamber corridor
					ax = 0.22f + (0.5f + 0.5f * Mth.sin(phase)) * 0.54f;
					ay = 0.140f;
					az = 0.44f + Mth.cos(phase * 1.2f) * 0.05f;
				} else {
					// Tending brood / lower chambers
					ax = 0.34f + (0.5f + 0.5f * Mth.cos(phase)) * 0.42f;
					ay = 0.140f;
					az = 0.22f + Mth.sin(phase * 0.9f) * 0.06f;
				}
				drawFlatAnt(vc, mat, ax, ay, az, scale, alongX, antColor, darkColor, domesticStripe, packedLight, packedOverlay);
			}
		}

		poseStack.popPose();
	}

	private static void drawFlatAnt(VertexConsumer vc, Matrix4f mat,
									float x, float y, float z, float scale, boolean alongX,
									int bodyColor, int headColor, int stripeColor, int light, int overlay) {
		float s = 0.014f * scale;
		float h = s * 0.85f;
		if (alongX) {
			drawBox(vc, mat, x, y, z, x + s, y + h, z + s, headColor, light, overlay);
			drawBox(vc, mat, x + s, y, z + s * 0.1f, x + s * 2.0f, y + h * 0.9f, z + s * 0.9f, bodyColor, light, overlay);
			drawBox(vc, mat, x + s * 2.0f, y, z - s * 0.1f, x + s * 3.4f, y + h * 1.1f, z + s * 1.1f, bodyColor, light, overlay);
			drawBox(vc, mat, x + s * 2.5f, y + h * 0.3f, z - s * 0.12f, x + s * 2.95f, y + h * 1.15f, z + s * 1.12f, stripeColor, light, overlay);
		} else {
			drawBox(vc, mat, x, y, z, x + s, y + h, z + s, headColor, light, overlay);
			drawBox(vc, mat, x + s * 0.1f, y, z + s, x + s * 0.9f, y + h * 0.9f, z + s * 2.0f, bodyColor, light, overlay);
			drawBox(vc, mat, x - s * 0.1f, y, z + s * 2.0f, x + s * 1.1f, y + h * 1.1f, z + s * 3.4f, bodyColor, light, overlay);
			drawBox(vc, mat, x - s * 0.12f, y + h * 0.3f, z + s * 2.5f, x + s * 1.12f, y + h * 1.15f, z + s * 2.95f, stripeColor, light, overlay);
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
