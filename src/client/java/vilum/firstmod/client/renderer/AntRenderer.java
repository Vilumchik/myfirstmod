package vilum.firstmod.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import vilum.firstmod.Mymod;
import vilum.firstmod.client.model.AntModel;
import vilum.firstmod.colony.AntSpecies;
import vilum.firstmod.colony.ColonyLoyalty;
import vilum.firstmod.entity.AntEntity;

/**
 * Renders ants at realistic tiny scale with distinct textures per (Species x Loyalty),
 * smooth 3D surface orientation on floors, vertical walls, and upside-down ceilings,
 * and renders any carried item (seeds, leaves, flowers, crops) locked in front of mandibles!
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

	private float computeFinalScale(AntEntity entity) {
		float speciesScale = entity.getSpecies().sizeScale();
		float casteScale = switch (entity.getCaste()) {
			case WORKER, ALATE_MALE -> 0.42f;
			case SOLDIER -> 0.54f;
			case QUEEN -> 0.64f;
			case ALATE_PRINCESS -> 0.58f;
		};
		return speciesScale * casteScale;
	}

	@Override
	protected void scale(AntEntity entity, PoseStack poseStack, float partialTickTime) {
		float finalScale = computeFinalScale(entity);
		poseStack.scale(finalScale, finalScale, finalScale);
		this.shadowRadius = entity.isClimbingSurface() ? 0.0f : (0.25f * finalScale);
	}

	@Override
	protected float getShadowRadius(AntEntity entity) {
		return entity.isClimbingSurface() ? 0.0f : (0.25f * computeFinalScale(entity));
	}

	@Override
	protected void setupRotations(AntEntity entity, PoseStack poseStack, float bob, float yBodyRot, float partialTicks, float scale) {
		Vec3 up = entity.getInterpolatedUp(partialTicks);
		if (!entity.isClimbingSurface() && up.y > 0.998) {
			super.setupRotations(entity, poseStack, bob, yBodyRot, partialTicks, scale);
			return;
		}

		Vec3 forward = entity.getInterpolatedForward(partialTicks);
		applySurfaceTransform(entity, poseStack, up, forward);

		if (entity.deathTime > 0) {
			float f = ((float) entity.deathTime + partialTicks - 1.0f) / 20.0f * 1.6f;
			f = Mth.sqrt(f);
			if (f > 1.0f) {
				f = 1.0f;
			}
			poseStack.mulPose(Axis.ZP.rotationDegrees(f * this.getFlipDegrees(entity)));
		}
	}

	private static void applySurfaceTransform(AntEntity entity, PoseStack poseStack, Vec3 up, Vec3 forward) {
		float halfW = entity.getBbWidth() * 0.5f;
		float halfH = entity.getBbHeight() * 0.5f;

		// Shift local feet origin (0, 0, 0) cleanly onto the exact AABB face touching the floor/wall/ceiling
		poseStack.translate(-up.x * halfW, halfH - up.y * halfH, -up.z * halfW);

		// Build right-handed orthonormal rotation matrix:
		// local +Y (feet -> back) => up
		// local -Z (head forward) => forward  (so local +Z => -forward)
		// local +X => forward x up
		Vec3 right = forward.cross(up);
		if (right.lengthSqr() < 1.0E-5) {
			right = new Vec3(1.0, 0.0, 0.0);
		} else {
			right = right.normalize();
		}
		Vec3 back = forward.scale(-1.0);

		Matrix3f basis = new Matrix3f()
				.setColumn(0, (float) right.x, (float) right.y, (float) right.z)
				.setColumn(1, (float) up.x, (float) up.y, (float) up.z)
				.setColumn(2, (float) back.x, (float) back.y, (float) back.z);
		poseStack.mulPose(new Quaternionf().setFromNormalized(basis));
	}

	@Override
	public void render(AntEntity entity, float entityYaw, float partialTicks, PoseStack poseStack,
					   MultiBufferSource buffer, int packedLight) {
		super.render(entity, entityYaw, partialTicks, poseStack, buffer, packedLight);

		ItemStack carried = entity.getCarryingItem();
		if (!carried.isEmpty()) {
			poseStack.pushPose();
			Vec3 up = entity.getInterpolatedUp(partialTicks);
			double forwardDist = 0.22 * entity.getSpecies().sizeScale();
			if (!entity.isClimbingSurface() && up.y > 0.998) {
				float bodyRot = Mth.rotLerp(partialTicks, entity.yBodyRotO, entity.yBodyRot);
				float bodyRotRad = (float) Math.toRadians(-bodyRot);
				poseStack.translate(Math.sin(bodyRotRad) * forwardDist, 0.24, Math.cos(bodyRotRad) * forwardDist);
				poseStack.mulPose(Axis.YP.rotationDegrees(-bodyRot));
				poseStack.mulPose(Axis.XP.rotationDegrees(25.0f));
			} else {
				Vec3 forward = entity.getInterpolatedForward(partialTicks);
				applySurfaceTransform(entity, poseStack, up, forward);
				poseStack.translate(0.0, 0.24, -forwardDist);
				poseStack.mulPose(Axis.YP.rotationDegrees(180.0f));
				poseStack.mulPose(Axis.XP.rotationDegrees(25.0f));
			}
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
