package vilum.firstmod.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;
import vilum.firstmod.Mymod;
import vilum.firstmod.entity.AntEmpressEntity;

/**
 * 3D Model of the Ant Empress Boss (128x64 integer-aligned vanilla UV grid):
 * - Exact Queen proportions from AntModel (1.45x enlarged gaster), scaled to ~1.0 block body height.
 * - Golden 3D Crown atop her head with a prominent glowing Royal Jelly Gemstone in the front bezel.
 * - Imperial velvet mantle/caparison with golden trim draped over thorax & gaster.
 * - Golden rings/bands around all 6 jointed legs.
 * - Distinct procedural animations for all 5 boss attacks + Phase 2 roar!
 */
public class AntEmpressModel extends EntityModel<AntEmpressEntity> {
	public static final ModelLayerLocation LAYER_LOCATION =
			new ModelLayerLocation(Mymod.id("ant_empress"), "main");

	private final ModelPart root;
	private final ModelPart thorax;
	private final ModelPart head;
	private final ModelPart leftMandible;
	private final ModelPart rightMandible;
	private final ModelPart crown;
	private final ModelPart gaster;
	private final ModelPart leftFrontLeg;
	private final ModelPart leftMidLeg;
	private final ModelPart leftBackLeg;
	private final ModelPart rightFrontLeg;
	private final ModelPart rightMidLeg;
	private final ModelPart rightBackLeg;

	public AntEmpressModel(ModelPart root) {
		this.root = root;
		this.thorax = root.getChild("thorax");
		this.head = this.thorax.getChild("head");
		this.leftMandible = this.head.getChild("left_mandible");
		this.rightMandible = this.head.getChild("right_mandible");
		this.crown = this.head.getChild("crown");
		this.gaster = this.thorax.getChild("gaster");
		this.leftFrontLeg = this.thorax.getChild("left_front_leg");
		this.leftMidLeg = this.thorax.getChild("left_mid_leg");
		this.leftBackLeg = this.thorax.getChild("left_back_leg");
		this.rightFrontLeg = this.thorax.getChild("right_front_leg");
		this.rightMidLeg = this.thorax.getChild("right_mid_leg");
		this.rightBackLeg = this.thorax.getChild("right_back_leg");
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition partDef = mesh.getRoot();

		// Thorax (same Queen proportions as AntModel)
		PartDefinition thorax = partDef.addOrReplaceChild("thorax",
				CubeListBuilder.create()
						.texOffs(0, 0)
						.addBox(-2.0f, -2.0f, -3.0f, 4.0f, 3.0f, 6.0f, CubeDeformation.NONE)
						// Petiole waist segment
						.texOffs(0, 10)
						.addBox(-1.0f, -1.5f, 3.0f, 2.0f, 2.0f, 2.0f, CubeDeformation.NONE)
						// Imperial velvet mantle over thorax
						.texOffs(64, 12)
						.addBox(-2.0f, -2.0f, -2.5f, 4.0f, 3.0f, 5.0f, new CubeDeformation(0.28f))
						// Golden royal collar trim
						.texOffs(84, 12)
						.addBox(-2.5f, -2.3f, -3.1f, 5.0f, 2.0f, 1.0f, new CubeDeformation(0.15f)),
				PartPose.offset(0.0f, 21.0f, 0.0f));

		// Head + antennae
		PartDefinition head = thorax.addOrReplaceChild("head",
				CubeListBuilder.create()
						.texOffs(20, 0)
						.addBox(-2.5f, -2.5f, -4.0f, 5.0f, 4.0f, 4.0f, CubeDeformation.NONE)
						// Left antenna
						.texOffs(40, 0)
						.addBox(1.2f, -3.5f, -7.0f, 1.0f, 1.0f, 3.0f, CubeDeformation.NONE)
						// Right antenna
						.texOffs(40, 5)
						.addBox(-2.2f, -3.5f, -7.0f, 1.0f, 1.0f, 3.0f, CubeDeformation.NONE),
				PartPose.offset(0.0f, -0.3f, -3.0f));

		// Articulated imperial mandibles (spread wide during Mandible Dash!)
		head.addOrReplaceChild("left_mandible",
				CubeListBuilder.create()
						.texOffs(50, 0)
						.addBox(0.0f, -0.6f, -2.5f, 1.0f, 1.0f, 3.0f, CubeDeformation.NONE),
				PartPose.offset(0.9f, 0.1f, -3.8f));

		head.addOrReplaceChild("right_mandible",
				CubeListBuilder.create()
						.texOffs(50, 5)
						.addBox(-1.0f, -0.6f, -2.5f, 1.0f, 1.0f, 3.0f, CubeDeformation.NONE),
				PartPose.offset(-0.9f, 0.1f, -3.8f));

		// Golden 3D Imperial Crown + Glowing Royal Jelly Gemstone seated in the front bezel!
		head.addOrReplaceChild("crown",
				CubeListBuilder.create()
						// Main golden circlet
						.texOffs(64, 0)
						.addBox(-2.5f, -3.5f, -4.0f, 5.0f, 1.0f, 4.0f, new CubeDeformation(0.2f))
						// Tall central spire behind gem
						.texOffs(84, 0)
						.addBox(-0.5f, -5.3f, -4.15f, 1.0f, 2.0f, 1.0f, CubeDeformation.NONE)
						// Front-left & front-right prongs
						.texOffs(90, 0)
						.addBox(1.45f, -4.85f, -4.1f, 1.0f, 1.0f, 1.0f, CubeDeformation.NONE)
						.texOffs(90, 0)
						.addBox(-2.45f, -4.85f, -4.1f, 1.0f, 1.0f, 1.0f, CubeDeformation.NONE)
						// Side prongs
						.texOffs(90, 3)
						.addBox(1.75f, -4.7f, -2.1f, 1.0f, 1.0f, 1.0f, CubeDeformation.NONE)
						.texOffs(90, 3)
						.addBox(-2.75f, -4.7f, -2.1f, 1.0f, 1.0f, 1.0f, CubeDeformation.NONE)
						// Back prongs
						.texOffs(96, 0)
						.addBox(0.6f, -4.5f, -0.95f, 1.0f, 1.0f, 1.0f, CubeDeformation.NONE)
						.texOffs(96, 0)
						.addBox(-1.6f, -4.5f, -0.95f, 1.0f, 1.0f, 1.0f, CubeDeformation.NONE)
						// Front gold bezel setting
						.texOffs(84, 5)
						.addBox(-1.0f, -4.45f, -4.35f, 2.0f, 2.0f, 1.0f, new CubeDeformation(-0.14f))
						// Glowing Royal Jelly Gemstone seated inside the bezel!
						.texOffs(92, 6)
						.addBox(-0.5f, -4.05f, -4.55f, 1.0f, 1.0f, 1.0f, new CubeDeformation(0.08f)),
				PartPose.ZERO);

		// Enlarged Queen Gaster (1.45x scale applied at render) + draped royal velvet mantle with gold hem
		thorax.addOrReplaceChild("gaster",
				CubeListBuilder.create()
						.texOffs(0, 16)
						.addBox(-3.0f, -2.8f, 0.0f, 6.0f, 5.0f, 7.0f, CubeDeformation.NONE)
						// Draped imperial velvet mantle over upper gaster
						.texOffs(64, 24)
						.addBox(-3.0f, -2.8f, 0.25f, 6.0f, 3.0f, 6.0f, new CubeDeformation(0.24f))
						// Rear golden imperial hem/crest
						.texOffs(90, 24)
						.addBox(-2.0f, -2.4f, 6.2f, 4.0f, 2.0f, 1.0f, new CubeDeformation(0.14f)),
				PartPose.offset(0.0f, -0.4f, 4.5f));

		// 6 Jointed legs with golden imperial rings/bands!
		CubeListBuilder leftLegCube = CubeListBuilder.create()
				.texOffs(20, 10)
				.addBox(0.0f, -0.5f, -0.5f, 5.0f, 1.0f, 1.0f, CubeDeformation.NONE)
				.texOffs(34, 10)
				.addBox(1.8f, -0.5f, -0.5f, 1.0f, 1.0f, 1.0f, new CubeDeformation(0.22f));

		CubeListBuilder rightLegCube = CubeListBuilder.create()
				.texOffs(20, 13)
				.addBox(-5.0f, -0.5f, -0.5f, 5.0f, 1.0f, 1.0f, CubeDeformation.NONE)
				.texOffs(34, 10)
				.addBox(-2.8f, -0.5f, -0.5f, 1.0f, 1.0f, 1.0f, new CubeDeformation(0.22f));

		thorax.addOrReplaceChild("left_front_leg", leftLegCube, PartPose.offsetAndRotation(1.8f, 0.5f, -2.0f, 0.0f, 0.35f, 0.45f));
		thorax.addOrReplaceChild("left_mid_leg", leftLegCube, PartPose.offsetAndRotation(1.8f, 0.5f, 0.0f, 0.0f, 0.0f, 0.45f));
		thorax.addOrReplaceChild("left_back_leg", leftLegCube, PartPose.offsetAndRotation(1.8f, 0.5f, 2.0f, 0.0f, -0.35f, 0.45f));

		thorax.addOrReplaceChild("right_front_leg", rightLegCube, PartPose.offsetAndRotation(-1.8f, 0.5f, -2.0f, 0.0f, -0.35f, -0.45f));
		thorax.addOrReplaceChild("right_mid_leg", rightLegCube, PartPose.offsetAndRotation(-1.8f, 0.5f, 0.0f, 0.0f, 0.0f, -0.45f));
		thorax.addOrReplaceChild("right_back_leg", rightLegCube, PartPose.offsetAndRotation(-1.8f, 0.5f, 2.0f, 0.0f, 0.35f, -0.45f));

		return LayerDefinition.create(mesh, 128, 64);
	}

	@Override
	public void setupAnim(AntEmpressEntity entity, float limbSwing, float limbSwingAmount,
						  float ageInTicks, float netHeadYaw, float headPitch) {
		// Reset base pose
		this.thorax.xRot = 0.0f;
		this.thorax.y = 21.0f;
		this.head.yRot = netHeadYaw * ((float) Math.PI / 180.0f) * 0.6f;
		this.head.xRot = headPitch * ((float) Math.PI / 180.0f) * 0.45f;
		this.leftMandible.yRot = 0.0f;
		this.rightMandible.yRot = 0.0f;
		this.gaster.xRot = -0.08f + Mth.sin(ageInTicks * 0.10f) * 0.035f;

		// Standard alternating tripod ant gait
		float legSwing = Mth.cos(limbSwing * 1.4f) * 0.42f * limbSwingAmount;
		this.leftFrontLeg.yRot = 0.35f + legSwing;
		this.leftMidLeg.yRot = -legSwing;
		this.leftBackLeg.yRot = -0.35f + legSwing;
		this.leftFrontLeg.zRot = 0.45f;
		this.leftMidLeg.zRot = 0.45f;
		this.leftBackLeg.zRot = 0.45f;

		this.rightFrontLeg.yRot = -0.35f - legSwing;
		this.rightMidLeg.yRot = legSwing;
		this.rightBackLeg.yRot = 0.35f - legSwing;
		this.rightFrontLeg.zRot = -0.45f;
		this.rightMidLeg.zRot = -0.45f;
		this.rightBackLeg.zRot = -0.45f;

		// Procedural attack telegraph & action animations!
		int attack = entity.getAttackType();
		int t = entity.getAttackTick();

		switch (attack) {
			case AntEmpressEntity.ATTACK_DASH -> {
				if (t < 18) {
					// Crouch low and spread mandibles wide before lunging
					float p = Mth.clamp(t / 15.0f, 0.0f, 1.0f);
					this.thorax.y = 21.0f + p * 0.85f;
					this.thorax.xRot = -0.10f * p;
					this.leftMandible.yRot = -0.55f * p;
					this.rightMandible.yRot = 0.55f * p;
				} else if (t < 30) {
					// Snapping jaws during lunge
					float snap = Mth.sin((t - 18) * 1.1f) * 0.35f;
					this.leftMandible.yRot = -0.15f + snap;
					this.rightMandible.yRot = 0.15f - snap;
				} else {
					// Panting recovery
					this.head.xRot += 0.22f + Mth.sin(t * 0.6f) * 0.05f;
				}
			}
			case AntEmpressEntity.ATTACK_ACID -> {
				// Raise gaster high to launch formic acid barrage!
				float lift = t < 16 ? Mth.clamp(t / 12.0f, 0.0f, 1.0f) : Mth.clamp(1.0f - (t - 16) / 14.0f, 0.0f, 1.0f);
				this.gaster.xRot = -0.08f + lift * 0.68f;
				this.thorax.xRot = -0.12f * lift;
			}
			case AntEmpressEntity.ATTACK_STOMP -> {
				if (t < 20) {
					// Rear up onto hind legs, raising front legs high!
					float rear = Mth.clamp(t / 14.0f, 0.0f, 1.0f);
					this.thorax.xRot = -0.48f * rear;
					this.thorax.y = 21.0f - rear * 1.4f;
					this.leftFrontLeg.zRot = 0.45f - 0.95f * rear;
					this.rightFrontLeg.zRot = -0.45f + 0.95f * rear;
				} else if (t < 25) {
					// Heavy slam down!
					this.thorax.xRot = 0.12f;
					this.thorax.y = 21.45f;
				}
			}
			case AntEmpressEntity.ATTACK_LEAP -> {
				if (t < 17) {
					float crouch = Mth.clamp(t / 12.0f, 0.0f, 1.0f);
					this.thorax.y = 21.0f + crouch * 1.0f;
					this.thorax.xRot = -0.15f * crouch;
				} else if (t < 42) {
					// Midair pounce posture
					this.thorax.xRot = -0.25f;
					this.leftFrontLeg.zRot = 0.1f;
					this.rightFrontLeg.zRot = -0.1f;
				} else {
					// Brief recovery after landing
					this.head.xRot += 0.25f;
				}
			}
			case AntEmpressEntity.ATTACK_ROYAL_CALL, AntEmpressEntity.ATTACK_PHASE_SHIFT -> {
				// Regal head-high roar with vibrating mandibles
				float roar = Mth.sin(ageInTicks * 1.2f) * 0.12f;
				this.thorax.xRot = -0.28f;
				this.thorax.y = 20.3f;
				this.head.xRot = -0.35f + roar;
				this.leftMandible.yRot = -0.35f + roar;
				this.rightMandible.yRot = 0.35f - roar;
			}
			default -> { }
		}
	}

	@Override
	public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer,
							   int packedLight, int packedOverlay, int color) {
		// Exact Queen gaster proportion (1.45x) matching AntModel!
		this.gaster.xScale = 1.45f;
		this.gaster.yScale = 1.45f;
		this.gaster.zScale = 1.45f;
		this.root.render(poseStack, vertexConsumer, packedLight, packedOverlay, color);
	}
}
