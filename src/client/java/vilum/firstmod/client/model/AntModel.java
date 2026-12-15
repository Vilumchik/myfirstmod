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
import vilum.firstmod.colony.AntCaste;
import vilum.firstmod.entity.AntEntity;

public class AntModel extends EntityModel<AntEntity> {
	public static final ModelLayerLocation LAYER_LOCATION =
			new ModelLayerLocation(Mymod.id("ant"), "main");

	private final ModelPart root;
	private final ModelPart thorax;
	private final ModelPart head;
	private final ModelPart mandibles;
	private final ModelPart gaster;
	private final ModelPart leftWing;
	private final ModelPart rightWing;
	private final ModelPart leftFrontLeg;
	private final ModelPart leftMidLeg;
	private final ModelPart leftBackLeg;
	private final ModelPart rightFrontLeg;
	private final ModelPart rightMidLeg;
	private final ModelPart rightBackLeg;

	private float headScale = 1.0f;
	private float gasterScale = 1.0f;
	private boolean showWings = false;

	public AntModel(ModelPart root) {
		this.root = root;
		this.thorax = root.getChild("thorax");
		this.head = this.thorax.getChild("head");
		this.mandibles = this.head.getChild("mandibles");
		this.gaster = this.thorax.getChild("gaster");
		this.leftWing = this.thorax.getChild("left_wing");
		this.rightWing = this.thorax.getChild("right_wing");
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

		// Thorax (center of body, sits low to the ground)
		PartDefinition thorax = partDef.addOrReplaceChild("thorax",
				CubeListBuilder.create()
						.texOffs(0, 0)
						.addBox(-2.0f, -2.0f, -3.0f, 4.0f, 3.0f, 6.0f, CubeDeformation.NONE)
						// Petiole waist segment
						.texOffs(0, 10)
						.addBox(-1.0f, -1.5f, 3.0f, 2.0f, 2.0f, 2.0f, CubeDeformation.NONE),
				PartPose.offset(0.0f, 21.0f, 0.0f));

		// Head + antennae (integer UV dimensions for crisp pixel alignment)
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

		// Mandibles (enlarged for Soldiers)
		head.addOrReplaceChild("mandibles",
				CubeListBuilder.create()
						.texOffs(40, 10)
						.addBox(0.8f, -0.5f, -6.0f, 1.0f, 1.0f, 2.0f, CubeDeformation.NONE)
						.texOffs(40, 14)
						.addBox(-1.8f, -0.5f, -6.0f, 1.0f, 1.0f, 2.0f, CubeDeformation.NONE),
				PartPose.ZERO);

		// Abdomen / Gaster (enlarged for Queens, textured with 360-degree segments & loyalty markings!)
		thorax.addOrReplaceChild("gaster",
				CubeListBuilder.create()
						.texOffs(0, 16)
						.addBox(-3.0f, -2.8f, 0.0f, 6.0f, 5.0f, 7.0f, CubeDeformation.NONE),
				PartPose.offset(0.0f, -0.4f, 4.5f));

		// Paper-thin Bee-style Nuptial Flight Wings (0-thick planes with crisp veined cutout texture!)
		thorax.addOrReplaceChild("left_wing",
				CubeListBuilder.create()
						.texOffs(28, 18)
						.addBox(0.0f, 0.0f, -1.0f, 8.0f, 0.0f, 4.0f, CubeDeformation.NONE),
				PartPose.offset(1.5f, -2.1f, -0.5f));

		thorax.addOrReplaceChild("right_wing",
				CubeListBuilder.create()
						.texOffs(28, 24)
						.addBox(-8.0f, 0.0f, -1.0f, 8.0f, 0.0f, 4.0f, CubeDeformation.NONE),
				PartPose.offset(-1.5f, -2.1f, -0.5f));

		// 6 jointed legs
		CubeListBuilder leftLegCube = CubeListBuilder.create()
				.texOffs(20, 10)
				.addBox(0.0f, -0.5f, -0.5f, 5.0f, 1.0f, 1.0f, CubeDeformation.NONE);
		CubeListBuilder rightLegCube = CubeListBuilder.create()
				.texOffs(20, 13)
				.addBox(-5.0f, -0.5f, -0.5f, 5.0f, 1.0f, 1.0f, CubeDeformation.NONE);

		thorax.addOrReplaceChild("left_front_leg", leftLegCube, PartPose.offsetAndRotation(1.8f, 0.5f, -2.0f, 0.0f, 0.35f, 0.45f));
		thorax.addOrReplaceChild("left_mid_leg", leftLegCube, PartPose.offsetAndRotation(1.8f, 0.5f, 0.0f, 0.0f, 0.0f, 0.45f));
		thorax.addOrReplaceChild("left_back_leg", leftLegCube, PartPose.offsetAndRotation(1.8f, 0.5f, 2.0f, 0.0f, -0.35f, 0.45f));

		thorax.addOrReplaceChild("right_front_leg", rightLegCube, PartPose.offsetAndRotation(-1.8f, 0.5f, -2.0f, 0.0f, -0.35f, -0.45f));
		thorax.addOrReplaceChild("right_mid_leg", rightLegCube, PartPose.offsetAndRotation(-1.8f, 0.5f, 0.0f, 0.0f, 0.0f, -0.45f));
		thorax.addOrReplaceChild("right_back_leg", rightLegCube, PartPose.offsetAndRotation(-1.8f, 0.5f, 2.0f, 0.0f, 0.35f, -0.45f));

		return LayerDefinition.create(mesh, 64, 32);
	}

	@Override
	public void setupAnim(AntEntity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
		this.head.yRot = netHeadYaw * ((float) Math.PI / 180.0f) * 0.6f;
		this.head.xRot = headPitch * ((float) Math.PI / 180.0f) * 0.5f;

		AntCaste caste = entity.getCaste();
		this.headScale = (caste == AntCaste.SOLDIER) ? 1.38f : 1.0f;
		this.gasterScale = (caste == AntCaste.QUEEN || caste == AntCaste.ALATE_PRINCESS) ? 1.45f : 1.0f;
		this.showWings = entity.hasWings();

		// Alternating tripod gait animation
		float legSwing = Mth.cos(limbSwing * 1.8f) * 0.45f * limbSwingAmount;
		this.leftFrontLeg.yRot = 0.35f + legSwing;
		this.leftMidLeg.yRot = -legSwing;
		this.leftBackLeg.yRot = -0.35f + legSwing;

		this.rightFrontLeg.yRot = -0.35f - legSwing;
		this.rightMidLeg.yRot = legSwing;
		this.rightBackLeg.yRot = 0.35f - legSwing;

		// Wing flutter during nuptial flight
		this.leftWing.visible = this.showWings;
		this.rightWing.visible = this.showWings;
		if (this.showWings) {
			float flap = Mth.sin(ageInTicks * 1.4f) * 0.45f;
			this.leftWing.zRot = -0.25f + flap;
			this.rightWing.zRot = 0.25f - flap;
		}

		// Subtle breathing / abdomen bob
		this.gaster.xRot = -0.1f + Mth.sin(ageInTicks * 0.12f) * 0.04f;
		this.mandibles.xScale = (caste == AntCaste.SOLDIER) ? 1.3f : 1.0f;
		this.mandibles.zScale = (caste == AntCaste.SOLDIER) ? 1.4f : 1.0f;
	}

	@Override
	public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, int color) {
		this.head.xScale = this.headScale;
		this.head.yScale = this.headScale;
		this.head.zScale = this.headScale;
		this.gaster.xScale = this.gasterScale;
		this.gaster.yScale = this.gasterScale;
		this.gaster.zScale = this.gasterScale;

		this.root.render(poseStack, vertexConsumer, packedLight, packedOverlay, color);
	}
}
