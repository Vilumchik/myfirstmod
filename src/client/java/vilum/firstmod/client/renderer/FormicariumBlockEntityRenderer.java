package vilum.firstmod.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import vilum.firstmod.Mymod;
import vilum.firstmod.block.FormicariumBlock;
import vilum.firstmod.block.entity.FormicariumBlockEntity;
import vilum.firstmod.colony.AntSpecies;

/**
 * Renders visible miniature chambers (Queen chamber, Nursery with eggs/larvae, Food/Fungus chamber, Trash corner)
 * and live animated tiny ants crawling inside the transparent glass Formicarium block!
 */
public class FormicariumBlockEntityRenderer implements BlockEntityRenderer<FormicariumBlockEntity> {
	private static final ResourceLocation WHITE_TEX = ResourceLocation.withDefaultNamespace("textures/misc/white.png");

	public FormicariumBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
	}

	@Override
	public void render(FormicariumBlockEntity be, float partialTick, PoseStack poseStack,
					   MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
		poseStack.pushPose();

		// Rotate to match block facing so the viewing cutaway faces the player
		Direction facing = be.getBlockState().hasProperty(FormicariumBlock.FACING)
				? be.getBlockState().getValue(FormicariumBlock.FACING) : Direction.NORTH;
		poseStack.translate(0.5, 0.0, 0.5);
		float yRot = switch (facing) {
			case SOUTH -> 180f;
			case WEST -> 90f;
			case EAST -> -90f;
			default -> 0f;
		};
		poseStack.mulPose(com.mojang.math.Axis.YP.rotationDegrees(yRot));
		poseStack.translate(-0.5, 0.0, -0.5);

		VertexConsumer vc = bufferSource.getBuffer(RenderType.entitySolid(WHITE_TEX));
		Matrix4f mat = poseStack.last().pose();

		// 1. Render miniature soil slice with carved chamber niches inside the glass box
		// Base sand/soil slab (0.12..0.88 x, 0.06..0.68 y, 0.25..0.75 z)
		drawBox(vc, mat, 0.13f, 0.07f, 0.30f, 0.87f, 0.65f, 0.72f, 0xFF8B6343, packedLight, packedOverlay);

		// Miniature visible dark chamber alcoves on front viewing face (z = 0.26..0.31)
		// Queen chamber (bottom center)
		drawBox(vc, mat, 0.38f, 0.10f, 0.26f, 0.62f, 0.24f, 0.32f, 0xFF3E291A, packedLight, packedOverlay);
		// Nursery chamber (middle right)
		drawBox(vc, mat, 0.60f, 0.32f, 0.26f, 0.83f, 0.46f, 0.32f, 0xFF452E1E, packedLight, packedOverlay);
		// Food / Fungus chamber (middle left)
		drawBox(vc, mat, 0.17f, 0.32f, 0.26f, 0.40f, 0.46f, 0.32f, 0xFF452E1E, packedLight, packedOverlay);
		// Trash corner (bottom right)
		drawBox(vc, mat, 0.68f, 0.10f, 0.26f, 0.84f, 0.20f, 0.32f, 0xFF342419, packedLight, packedOverlay);
		// Connecting mini-tunnels
		drawBox(vc, mat, 0.47f, 0.24f, 0.27f, 0.53f, 0.66f, 0.32f, 0xFF493221, packedLight, packedOverlay);
		drawBox(vc, mat, 0.39f, 0.36f, 0.27f, 0.61f, 0.42f, 0.32f, 0xFF493221, packedLight, packedOverlay);

		if (be.hasColony()) {
			AntSpecies species = be.getSpecies();
			int antColor = 0xFF000000 | species.primaryColor();
			int accentColor = 0xFF000000 | species.secondaryColor();
			float time = (be.getLevel() != null ? (be.getLevel().getGameTime() + partialTick) : 0f) * 0.06f;

			// 2. Render Nursery Brood (tiny ivory eggs/larvae dots)
			int broodCount = Math.min(6, be.getEggs() + be.getLarvae() + be.getPupae());
			for (int i = 0; i < broodCount; i++) {
				float bx = 0.63f + (i % 3) * 0.06f;
				float by = 0.335f + (i / 3) * 0.03f;
				drawBox(vc, mat, bx, by, 0.245f, bx + 0.032f, by + 0.024f, 0.275f, 0xFFF2EBD4, packedLight, packedOverlay);
			}

			// 3. Render Food / Fungus Garden in left chamber
			if (species == AntSpecies.LEAFCUTTER && be.getFungusLevel() > 0) {
				// Creamy spongy fungus garden
				drawBox(vc, mat, 0.19f, 0.33f, 0.24f, 0.37f, 0.42f, 0.29f, 0xFFE6DEC5, packedLight, packedOverlay);
				drawBox(vc, mat, 0.22f, 0.42f, 0.25f, 0.34f, 0.45f, 0.28f, 0xFF7CB342, packedLight, packedOverlay);
			} else if (be.getFoodStored() > 0) {
				int foodColor = species == AntSpecies.HARVESTER ? 0xFFD4A843 : 0xFFC84A4A;
				drawBox(vc, mat, 0.19f, 0.33f, 0.245f, 0.36f, 0.39f, 0.285f, foodColor, packedLight, packedOverlay);
			}

			// 4. Render miniature Queen(s) in bottom royal chamber
			for (int q = 0; q < Math.min(3, be.getQueenCount()); q++) {
				float qx = 0.44f + q * 0.07f + Mth.sin(time * 0.5f + q) * 0.02f;
				drawBox(vc, mat, qx, 0.12f, 0.23f, qx + 0.07f, 0.165f, 0.27f, antColor, packedLight, packedOverlay);
				// Golden domestic stripe on abdomen
				drawBox(vc, mat, qx + 0.045f, 0.13f, 0.225f, qx + 0.068f, 0.16f, 0.275f, accentColor, packedLight, packedOverlay);
			}

			// 5. Render animated live miniature Workers & Soldiers crawling in tunnels and arena!
			int visibleAnts = Math.min(12, Math.max(1, (be.getWorkerCount() + be.getSoldierCount()) / 2));
			for (int i = 0; i < visibleAnts; i++) {
				float phase = time * (0.8f + (i % 3) * 0.25f) + i * 1.7f;
				float ax, ay, az;
				if (i % 3 == 0) {
					// Arena surface above soil
					ax = 0.20f + (0.5f + 0.5f * Mth.sin(phase)) * 0.60f;
					ay = 0.655f;
					az = 0.32f + (0.5f + 0.5f * Mth.cos(phase * 0.7f)) * 0.35f;
				} else if (i % 3 == 1) {
					// Horizontal tunnel between food & nursery
					ax = 0.22f + (0.5f + 0.5f * Mth.sin(phase)) * 0.56f;
					ay = 0.37f;
					az = 0.24f;
				} else {
					// Vertical shaft between queen chamber & arena
					ax = 0.485f;
					ay = 0.18f + (0.5f + 0.5f * Mth.sin(phase)) * 0.46f;
					az = 0.24f;
				}
				float size = (i < be.getSoldierCount()) ? 0.036f : 0.026f;
				drawBox(vc, mat, ax, ay, az, ax + size, ay + size * 0.75f, az + size, antColor, packedLight, packedOverlay);
			}
		}

		poseStack.popPose();
	}

	private static void drawBox(VertexConsumer vc, Matrix4f mat,
								float x0, float y0, float z0, float x1, float y1, float z1,
								int argb, int light, int overlay) {
		int a = (argb >>> 24) & 0xFF;
		int r = (argb >>> 16) & 0xFF;
		int g = (argb >>> 8) & 0xFF;
		int b = argb & 0xFF;

		// Front (-Z)
		quad(vc, mat, x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0, r, g, b, a, 0, 0, -1, light, overlay);
		// Back (+Z)
		quad(vc, mat, x1, y0, z1, x0, y0, z1, x0, y1, z1, x1, y1, z1, r, g, b, a, 0, 0, 1, light, overlay);
		// Top (+Y)
		quad(vc, mat, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, r, g, b, a, 0, 1, 0, light, overlay);
		// Bottom (-Y)
		quad(vc, mat, x0, y0, z1, x1, y0, z1, x1, y0, z0, x0, y0, z0, r, g, b, a, 0, -1, 0, light, overlay);
		// Left (-X)
		quad(vc, mat, x0, y0, z1, x0, y0, z0, x0, y1, z0, x0, y1, z1, r, g, b, a, -1, 0, 0, light, overlay);
		// Right (+X)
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
