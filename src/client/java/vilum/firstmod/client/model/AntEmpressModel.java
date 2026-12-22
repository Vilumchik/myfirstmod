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
import vilum.firstmod.client.animation.EmpressPoseAnimator;
import vilum.firstmod.client.animation.EmpressPoseAnimator.Ease;
import vilum.firstmod.entity.AntEmpressEntity;

import static vilum.firstmod.client.animation.EmpressPoseAnimator.deg;

/**
 * High-detail 38-part 1:1 Vanilla-Density (16 texels = 1 block, 256x128 atlas) 3D Model of the Ant Empress.
 * Built at exact 1.0-block body height in Queen proportions (~1.16 blocks to crown spire):
 * - Articulated body pivot, sculpted multi-plate thorax, 4-segment telescoping queen gaster, double-node petiole.
 * - Chiseled head with protruding 3D compound eyes, curved serrated sabre-mandibles, 3-segment whip-chain antennae.
 * - Ornate sculpted 3D Golden Crown with protruding faceted Royal Jelly Gemstone in the front bezel.
 * - Draped velvet royal mantle with 2-segment dynamically billowing trailing train + golden shoulder pauldrons.
 * - 6 multi-jointed 3-segment insect legs (femur + tibia + tarsus) with golden imperial rings on each leg!
 * - Full Mowzie's Mobs-level keyframe + eased procedural choreography across all attacks, walk, and idle states.
 */
public class AntEmpressModel extends EntityModel<AntEmpressEntity> {
	public static final ModelLayerLocation LAYER_LOCATION =
			new ModelLayerLocation(Mymod.id("ant_empress"), "main");

	private final ModelPart root;
	private final ModelPart bodyPivot;
	private final ModelPart thorax;
	private final ModelPart neckPivot;
	private final ModelPart head;
	private final ModelPart mandibleL;
	private final ModelPart mandibleR;
	private final ModelPart crown;
	private final ModelPart[] antennaL;
	private final ModelPart[] antennaR;
	private final ModelPart petiolePivot;
	private final ModelPart gasterPivot;
	private final ModelPart[] mantleTail;

	// 6 multi-jointed 3-segment legs (index order: 0=LF, 1=LM, 2=LB, 3=RF, 4=RM, 5=RB)
	private final ModelPart[] legCoxa = new ModelPart[6];
	private final ModelPart[] legTibia = new ModelPart[6];
	private final ModelPart[] legTarsus = new ModelPart[6];

	private static final String[] LEG_NAMES = {"lf", "lm", "lb", "rf", "rm", "rb"};
	private static final float[] LEG_BASE_YROT = {0.48f, 0.04f, -0.44f, -0.48f, -0.04f, 0.44f};

	public AntEmpressModel(ModelPart root) {
		this.root = root;
		this.bodyPivot = root.getChild("body_pivot");
		this.thorax = this.bodyPivot.getChild("thorax");
		this.neckPivot = this.thorax.getChild("neck_pivot");
		this.head = this.neckPivot.getChild("head");
		this.mandibleL = this.head.getChild("mandible_l");
		this.mandibleR = this.head.getChild("mandible_r");
		this.crown = this.head.getChild("crown");

		ModelPart aL1 = this.head.getChild("antenna_l1");
		ModelPart aL2 = aL1.getChild("antenna_l2");
		ModelPart aL3 = aL2.getChild("antenna_l3");
		this.antennaL = new ModelPart[]{aL1, aL2, aL3};

		ModelPart aR1 = this.head.getChild("antenna_r1");
		ModelPart aR2 = aR1.getChild("antenna_r2");
		ModelPart aR3 = aR2.getChild("antenna_r3");
		this.antennaR = new ModelPart[]{aR1, aR2, aR3};

		this.petiolePivot = this.thorax.getChild("petiole_pivot");
		this.gasterPivot = this.petiolePivot.getChild("gaster_pivot");
		ModelPart mTail1 = this.gasterPivot.getChild("mantle_tail_1");
		ModelPart mTail2 = mTail1.getChild("mantle_tail_2");
		this.mantleTail = new ModelPart[]{mTail1, mTail2};

		for (int i = 0; i < 6; i++) {
			this.legCoxa[i] = this.thorax.getChild("leg_" + LEG_NAMES[i] + "_coxa");
			this.legTibia[i] = this.legCoxa[i].getChild("tibia");
			this.legTarsus[i] = this.legTibia[i].getChild("tarsus");
		}
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();

		// Master body pivot centered 6.5 model-units (0.41 blocks) above floor (y = 24 is floor)
		PartDefinition bodyPivot = root.addOrReplaceChild("body_pivot",
				CubeListBuilder.create(),
				PartPose.offset(0.0f, 17.5f, -3.5f));

		// Sculpted multi-plate royal thorax + golden shoulder pauldrons + draped front velvet cape
		PartDefinition thorax = bodyPivot.addOrReplaceChild("thorax",
				CubeListBuilder.create()
						// Pronotum (front sculpted chest dome)
						.texOffs(0, 0)
						.addBox(-4.0f, -3.5f, -6.0f, 8.0f, 6.0f, 7.0f, CubeDeformation.NONE)
						// Mesonotum (tapered rear thorax)
						.texOffs(32, 0)
						.addBox(-3.5f, -3.0f, 1.0f, 7.0f, 5.0f, 5.0f, CubeDeformation.NONE)
						// Ventral sternum keel
						.texOffs(58, 0)
						.addBox(-3.0f, 2.0f, -5.0f, 6.0f, 2.0f, 10.0f, CubeDeformation.NONE)
						// Left & Right royal chitin-and-gold shoulder pauldrons
						.texOffs(92, 0)
						.addBox(3.4f, -3.8f, -5.4f, 2.0f, 4.0f, 6.0f, CubeDeformation.NONE)
						.texOffs(92, 0)
						.addBox(-5.4f, -3.8f, -5.4f, 2.0f, 4.0f, 6.0f, CubeDeformation.NONE)
						// Raised golden imperial collar behind neck
						.texOffs(128, 62)
						.addBox(-5.0f, -4.6f, -6.2f, 10.0f, 3.0f, 2.0f, new CubeDeformation(0.15f))
						// Draped imperial velvet mantle over thorax
						.texOffs(128, 70)
						.addBox(-4.5f, -3.9f, -4.2f, 9.0f, 5.0f, 10.0f, new CubeDeformation(0.22f)),
				PartPose.ZERO);

		// Neck pivot -> Head -> Eyes, Brow, Mandibles, 3-segment Antennae, Ornate 3D Crown + Royal Jelly Gem
		PartDefinition neckPivot = thorax.addOrReplaceChild("neck_pivot",
				CubeListBuilder.create(),
				PartPose.offset(0.0f, -0.8f, -6.0f));

		PartDefinition head = neckPivot.addOrReplaceChild("head",
				CubeListBuilder.create()
						// Main sculpted cranium (10x8x8 at true 16px/block density!)
						.texOffs(0, 16)
						.addBox(-5.0f, -4.5f, -7.5f, 10.0f, 8.0f, 8.0f, CubeDeformation.NONE)
						// Chiseled royal brow ridge
						.texOffs(38, 16)
						.addBox(-4.5f, -5.1f, -7.8f, 9.0f, 3.0f, 5.0f, CubeDeformation.NONE)
						// Protruding 3D glossy compound eyes (left & right!)
						.texOffs(68, 16)
						.addBox(4.1f, -2.6f, -6.4f, 2.0f, 4.0f, 4.0f, CubeDeformation.NONE)
						.texOffs(68, 16)
						.addBox(-6.1f, -2.6f, -6.4f, 2.0f, 4.0f, 4.0f, CubeDeformation.NONE)
						// Clypeus snout guard
						.texOffs(82, 16)
						.addBox(-3.0f, 1.0f, -8.5f, 6.0f, 3.0f, 2.0f, CubeDeformation.NONE),
				PartPose.ZERO);

		// Curved serrated imperial sabre-mandibles
		head.addOrReplaceChild("mandible_l",
				CubeListBuilder.create()
						.texOffs(100, 16)
						.addBox(-0.6f, -1.0f, -4.6f, 2.0f, 2.0f, 5.0f, CubeDeformation.NONE)
						.texOffs(116, 16)
						.addBox(-1.9f, -0.8f, -6.6f, 2.0f, 2.0f, 3.0f, CubeDeformation.NONE),
				PartPose.offset(2.4f, 2.2f, -7.6f));

		head.addOrReplaceChild("mandible_r",
				CubeListBuilder.create()
						.texOffs(100, 24)
						.addBox(-1.4f, -1.0f, -4.6f, 2.0f, 2.0f, 5.0f, CubeDeformation.NONE)
						.texOffs(116, 24)
						.addBox(-0.1f, -0.8f, -6.6f, 2.0f, 2.0f, 3.0f, CubeDeformation.NONE),
				PartPose.offset(-2.4f, 2.2f, -7.6f));

		// 3-segment articulated whip-chain antennae (Left & Right)
		PartDefinition aL1 = head.addOrReplaceChild("antenna_l1",
				CubeListBuilder.create().texOffs(0, 34).addBox(-0.5f, -0.5f, -4.0f, 1.0f, 1.0f, 4.0f, CubeDeformation.NONE),
				PartPose.offsetAndRotation(2.8f, -3.4f, -7.5f, -0.35f, -0.32f, 0.0f));
		PartDefinition aL2 = aL1.addOrReplaceChild("antenna_l2",
				CubeListBuilder.create().texOffs(12, 34).addBox(-0.5f, -0.5f, -5.0f, 1.0f, 1.0f, 5.0f, CubeDeformation.NONE),
				PartPose.offsetAndRotation(0.0f, 0.0f, -3.8f, 0.45f, -0.18f, 0.0f));
		aL2.addOrReplaceChild("antenna_l3",
				CubeListBuilder.create().texOffs(26, 34).addBox(-0.5f, -0.5f, -3.0f, 1.0f, 1.0f, 3.0f, CubeDeformation.NONE),
				PartPose.offsetAndRotation(0.0f, 0.0f, -4.8f, 0.25f, 0.0f, 0.0f));

		PartDefinition aR1 = head.addOrReplaceChild("antenna_r1",
				CubeListBuilder.create().texOffs(0, 34).addBox(-0.5f, -0.5f, -4.0f, 1.0f, 1.0f, 4.0f, CubeDeformation.NONE),
				PartPose.offsetAndRotation(-2.8f, -3.4f, -7.5f, -0.35f, 0.32f, 0.0f));
		PartDefinition aR2 = aR1.addOrReplaceChild("antenna_r2",
				CubeListBuilder.create().texOffs(12, 34).addBox(-0.5f, -0.5f, -5.0f, 1.0f, 1.0f, 5.0f, CubeDeformation.NONE),
				PartPose.offsetAndRotation(0.0f, 0.0f, -3.8f, 0.45f, 0.18f, 0.0f));
		aR2.addOrReplaceChild("antenna_r3",
				CubeListBuilder.create().texOffs(26, 34).addBox(-0.5f, -0.5f, -3.0f, 1.0f, 1.0f, 3.0f, CubeDeformation.NONE),
				PartPose.offsetAndRotation(0.0f, 0.0f, -4.8f, 0.25f, 0.0f, 0.0f));

		// Ornate Sculpted 3D Golden Imperial Crown + Protruding Multi-Faceted Royal Jelly Gemstone!
		head.addOrReplaceChild("crown",
				CubeListBuilder.create()
						// Main carved filigree golden circlet
						.texOffs(128, 0)
						.addBox(-5.5f, -2.0f, -4.5f, 11.0f, 2.0f, 9.0f, new CubeDeformation(0.15f))
						// Front royal crest arch
						.texOffs(170, 0)
						.addBox(-3.0f, -4.2f, -4.7f, 6.0f, 3.0f, 1.0f, CubeDeformation.NONE)
						// Tall central sovereign spire
						.texOffs(186, 0)
						.addBox(-1.0f, -6.2f, -4.6f, 2.0f, 3.0f, 1.0f, CubeDeformation.NONE)
						// 4 Corner imperial prongs
						.texOffs(194, 0)
						.addBox(3.6f, -4.6f, -4.4f, 2.0f, 3.0f, 2.0f, CubeDeformation.NONE)
						.texOffs(194, 0)
						.addBox(-5.6f, -4.6f, -4.4f, 2.0f, 3.0f, 2.0f, CubeDeformation.NONE)
						.texOffs(194, 0)
						.addBox(3.6f, -4.1f, 2.5f, 2.0f, 3.0f, 2.0f, CubeDeformation.NONE)
						.texOffs(194, 0)
						.addBox(-5.6f, -4.1f, 2.5f, 2.0f, 3.0f, 2.0f, CubeDeformation.NONE)
						// 4 Side prongs
						.texOffs(204, 0)
						.addBox(4.8f, -4.0f, -1.6f, 1.0f, 2.0f, 2.0f, CubeDeformation.NONE)
						.texOffs(204, 0)
						.addBox(-5.8f, -4.0f, -1.6f, 1.0f, 2.0f, 2.0f, CubeDeformation.NONE)
						.texOffs(204, 0)
						.addBox(4.8f, -3.6f, 0.8f, 1.0f, 2.0f, 2.0f, CubeDeformation.NONE)
						.texOffs(204, 0)
						.addBox(-5.8f, -3.6f, 0.8f, 1.0f, 2.0f, 2.0f, CubeDeformation.NONE)
						// Back crown arch
						.texOffs(170, 6)
						.addBox(-3.5f, -3.5f, 3.6f, 7.0f, 2.0f, 1.0f, CubeDeformation.NONE)
						// Carved golden bezel setting around the Royal Jelly gem
						.texOffs(188, 6)
						.addBox(-2.0f, -4.0f, -5.2f, 4.0f, 4.0f, 1.0f, new CubeDeformation(-0.12f))
						// GLOWING PROTRUDING ROYAL JELLY GEMSTONE!
						.texOffs(200, 6)
						.addBox(-1.0f, -3.2f, -5.85f, 2.0f, 2.0f, 1.0f, new CubeDeformation(0.2f))
						.texOffs(208, 6)
						.addBox(-0.5f, -3.85f, -5.65f, 1.0f, 1.0f, 1.0f, CubeDeformation.NONE),
				PartPose.offset(0.0f, -4.8f, -3.5f));

		// Double-node articulated petiole waist -> 4-segment telescoping queen gaster + billowing royal mantle!
		PartDefinition petiolePivot = thorax.addOrReplaceChild("petiole_pivot",
				CubeListBuilder.create()
						.texOffs(0, 44)
						.addBox(-2.0f, -2.0f, 0.0f, 4.0f, 4.0f, 3.0f, CubeDeformation.NONE)
						.texOffs(16, 44)
						.addBox(-2.5f, -2.5f, 2.5f, 5.0f, 5.0f, 2.0f, CubeDeformation.NONE),
				PartPose.offset(0.0f, 0.0f, 5.8f));

		PartDefinition gasterPivot = petiolePivot.addOrReplaceChild("gaster_pivot",
				CubeListBuilder.create()
						// Segment 1 (anterior bulbous tergite)
						.texOffs(0, 56)
						.addBox(-6.0f, -5.5f, 0.0f, 12.0f, 10.0f, 7.0f, CubeDeformation.NONE)
						// Segment 2 (grand central queen tergite -> peaks at ~1.0 block body height!)
						.texOffs(40, 56)
						.addBox(-6.5f, -6.8f, 6.2f, 13.0f, 12.0f, 8.0f, CubeDeformation.NONE)
						// Segment 3 (tapered posterior tergite)
						.texOffs(0, 78)
						.addBox(-5.0f, -5.2f, 13.5f, 10.0f, 9.0f, 6.0f, CubeDeformation.NONE)
						// Segment 4 (acid-nozzle pygidium tip)
						.texOffs(34, 78)
						.addBox(-3.0f, -3.2f, 19.0f, 6.0f, 5.0f, 4.0f, CubeDeformation.NONE)
						// Draped imperial velvet royal cape with gold embroidery over gaster_1 & gaster_2
						.texOffs(128, 16)
						.addBox(-7.0f, -7.2f, 0.4f, 14.0f, 7.0f, 13.0f, new CubeDeformation(0.18f))
						// Raised gold royal crest stripe down center of mantle
						.texOffs(184, 16)
						.addBox(-2.0f, -7.65f, 1.4f, 4.0f, 1.0f, 11.0f, CubeDeformation.NONE)
						// Fitted rear velvet skirt hugging gaster_3 cleanly (zero gap & zero clipping!)
						.texOffs(128, 40)
						.addBox(-5.5f, -5.55f, 13.4f, 11.0f, 5.0f, 6.0f, new CubeDeformation(0.16f)),
				PartPose.offset(0.0f, -0.5f, 4.0f));

		// Short tailored flowing royal train hugging above gaster_tip + delicate golden fringe tip behind!
		PartDefinition mantleTail1 = gasterPivot.addOrReplaceChild("mantle_tail_1",
				CubeListBuilder.create()
						.texOffs(164, 40)
						.addBox(-4.0f, -0.35f, 0.0f, 8.0f, 1.0f, 4.0f, CubeDeformation.NONE),
				PartPose.offsetAndRotation(0.0f, -4.9f, 19.2f, -0.26f, 0.0f, 0.0f));

		mantleTail1.addOrReplaceChild("mantle_tail_2",
				CubeListBuilder.create()
						.texOffs(164, 48)
						.addBox(-3.0f, -0.25f, 0.0f, 6.0f, 1.0f, 3.0f, CubeDeformation.NONE),
				PartPose.offsetAndRotation(0.0f, 0.15f, 3.8f, -0.22f, 0.0f, 0.0f));

		// 6 Multi-Jointed 3-Segment Insect Legs (Femur + Golden Band -> Tibia + Golden Ankle Ring -> Claw Tarsus!)
		float[] legZ = {-4.0f, -0.2f, 3.6f, -4.0f, -0.2f, 3.6f};
		for (int i = 0; i < 6; i++) {
			boolean left = i < 3;
			float sign = left ? 1.0f : -1.0f;

			// Coxa / Femur rising gently outward
			CubeListBuilder femurBuilder = CubeListBuilder.create()
					.texOffs(128, 90)
					.addBox(left ? 0.0f : -6.0f, -1.0f, -1.0f, 6.0f, 2.0f, 2.0f, CubeDeformation.NONE)
					// Sculpted golden imperial femur ring!
					.texOffs(146, 90)
					.addBox(left ? 2.4f : -4.4f, -1.0f, -1.0f, 2.0f, 2.0f, 2.0f, new CubeDeformation(0.28f));

			PartDefinition coxa = thorax.addOrReplaceChild("leg_" + LEG_NAMES[i] + "_coxa",
					femurBuilder,
					PartPose.offsetAndRotation(sign * 3.6f, 1.2f, legZ[i], 0.0f, LEG_BASE_YROT[i], sign * -0.22f));

			// Tibia angling steeply downward toward the ground
			CubeListBuilder tibiaBuilder = CubeListBuilder.create()
					.texOffs(156, 90)
					.addBox(left ? 0.0f : -7.0f, -1.0f, -1.0f, 7.0f, 2.0f, 2.0f, new CubeDeformation(-0.2f))
					// Golden ankle band!
					.texOffs(176, 90)
					.addBox(left ? 4.2f : -6.2f, -1.0f, -1.0f, 2.0f, 2.0f, 2.0f, new CubeDeformation(0.08f));

			PartDefinition tibia = coxa.addOrReplaceChild("tibia",
					tibiaBuilder,
					PartPose.offsetAndRotation(sign * 5.6f, 0.0f, 0.0f, 0.0f, 0.0f, sign * 1.12f));

			// Compact planted royal claw-foot tarsus touching floor cleanly at y = 24
			CubeListBuilder tarsusBuilder = CubeListBuilder.create()
					.texOffs(186, 90)
					.addBox(left ? 0.0f : -3.0f, -0.5f, -1.0f, 3.0f, 1.0f, 2.0f, CubeDeformation.NONE);

			tibia.addOrReplaceChild("tarsus",
					tarsusBuilder,
					PartPose.offsetAndRotation(sign * 6.6f, 0.0f, 0.0f, 0.0f, 0.0f, sign * -0.82f));
		}

		return LayerDefinition.create(mesh, 256, 128);
	}

	private void resetToDefaultPose() {
		this.bodyPivot.setPos(0.0f, 17.5f, -3.5f);
		this.bodyPivot.setRotation(0.0f, 0.0f, 0.0f);
		this.thorax.setRotation(0.0f, 0.0f, 0.0f);
		this.neckPivot.setRotation(0.0f, 0.0f, 0.0f);
		this.head.setRotation(0.0f, 0.0f, 0.0f);
		this.mandibleL.setRotation(0.0f, 0.0f, 0.0f);
		this.mandibleR.setRotation(0.0f, 0.0f, 0.0f);
		this.crown.setRotation(0.0f, 0.0f, 0.0f);

		this.antennaL[0].setRotation(-0.35f, -0.32f, 0.0f);
		this.antennaL[1].setRotation(0.45f, -0.18f, 0.0f);
		this.antennaL[2].setRotation(0.25f, 0.0f, 0.0f);
		this.antennaR[0].setRotation(-0.35f, 0.32f, 0.0f);
		this.antennaR[1].setRotation(0.45f, 0.18f, 0.0f);
		this.antennaR[2].setRotation(0.25f, 0.0f, 0.0f);

		this.petiolePivot.setRotation(0.0f, 0.0f, 0.0f);
		this.gasterPivot.setRotation(-0.08f, 0.0f, 0.0f);
		this.mantleTail[0].setRotation(-0.26f, 0.0f, 0.0f);
		this.mantleTail[1].setRotation(-0.22f, 0.0f, 0.0f);

		for (int i = 0; i < 6; i++) {
			float sign = i < 3 ? 1.0f : -1.0f;
			this.legCoxa[i].setRotation(0.0f, LEG_BASE_YROT[i], sign * -0.22f);
			this.legTibia[i].setRotation(0.0f, 0.0f, sign * 1.12f);
			this.legTarsus[i].setRotation(0.0f, 0.0f, sign * -0.82f);
		}
	}

	@Override
	public void setupAnim(AntEmpressEntity entity, float limbSwing, float limbSwingAmount,
						  float ageInTicks, float netHeadYaw, float headPitch) {
		resetToDefaultPose();

		float partialTick = ageInTicks - entity.tickCount;
		int attack = entity.getAttackType();
		float animTime = entity.getAttackTick() + partialTick;
		float moveWeight = Mth.clamp(limbSwingAmount * 1.45f, 0.0f, 1.0f);
		float idleWeight = attack == AntEmpressEntity.ATTACK_NONE ? 1.0f : 0.25f;

		// 1. Regal head tracking (damped during committed attack animations)
		float lookBlend = (attack == AntEmpressEntity.ATTACK_NONE || attack == AntEmpressEntity.ATTACK_ACID) ? 1.0f : 0.3f;
		this.neckPivot.yRot += deg(Mth.clamp(netHeadYaw, -48.0f, 48.0f)) * 0.55f * lookBlend;
		this.neckPivot.xRot += deg(Mth.clamp(headPitch, -28.0f, 28.0f)) * 0.45f * lookBlend;
		this.head.yRot += deg(Mth.clamp(netHeadYaw, -48.0f, 48.0f)) * 0.25f * lookBlend;

		// 2. Mowzie-style staggered out-of-phase sinusoidal breathing & secondary motion!
		float breath = Mth.sin(ageInTicks * 0.09f);
		float breathLag = Mth.sin(ageInTicks * 0.09f - 0.85f);
		this.bodyPivot.y += breath * 0.38f * idleWeight;
		this.thorax.xRot += breath * 0.03f * idleWeight;
		this.petiolePivot.xRot += breathLag * 0.045f * idleWeight;
		this.gasterPivot.xRot += breathLag * 0.06f * idleWeight;
		this.head.xRot -= breath * 0.035f * idleWeight;
		// Subtle mandible idle micro-twitch
		float jawPulse = Mth.sin(ageInTicks * 0.14f) * 0.04f * idleWeight;
		this.mandibleL.yRot -= jawPulse;
		this.mandibleR.yRot += jawPulse;

		// Progressive wave-chain antennae (feels alive even while standing still!)
		EmpressPoseAnimator.chainWave(this.antennaL, ageInTicks, 0.15f, 0.10f, 0.85f, idleWeight);
		EmpressPoseAnimator.chainSwing(this.antennaL, ageInTicks + 4.0f, 0.11f, 0.09f, 0.75f, idleWeight);
		EmpressPoseAnimator.chainWave(this.antennaR, ageInTicks + 2.2f, 0.15f, 0.10f, 0.85f, idleWeight);
		EmpressPoseAnimator.chainSwing(this.antennaR, ageInTicks + 6.2f, 0.11f, -0.09f, 0.75f, idleWeight);

		// Dynamic royal velvet mantle billowing (responds to both idle breeze & horizontal speed!)
		float speedFactor = (float) Mth.clamp(entity.getDeltaMovement().horizontalDistance() * 3.8, 0.0, 1.6);
		this.mantleTail[0].xRot += speedFactor * 0.32f;
		this.mantleTail[1].xRot += speedFactor * 0.28f;
		EmpressPoseAnimator.chainWave(this.mantleTail, ageInTicks, 0.16f + speedFactor * 0.25f,
				0.08f + speedFactor * 0.14f, 0.9f, 1.0f);

		// 3. Biological Phase-Warped 3-Segment Alternating Tripod Gait!
		// Tripod A = {LF (0), RM (4), LB (2)}; Tripod B = {RF (3), LM (1), RB (5)}
		float walkScale = (attack == AntEmpressEntity.ATTACK_NONE) ? moveWeight : (moveWeight * 0.25f);
		if (walkScale > 0.01f) {
			float rawPhase = limbSwing * 1.15f;
			float warped = EmpressPoseAnimator.warpedTripodPhase(rawPhase);

			// Subtle body weight roll & thorax/gaster counter-yaw during heavy strides
			this.bodyPivot.zRot += Mth.sin(warped) * 0.055f * walkScale;
			this.bodyPivot.y -= Math.abs(Mth.sin(warped)) * 0.45f * walkScale;
			this.gasterPivot.yRot -= Mth.sin(warped) * 0.08f * walkScale;

			for (int i = 0; i < 6; i++) {
				boolean left = i < 3;
				float sign = left ? 1.0f : -1.0f;
				boolean tripodA = (i == 0 || i == 4 || i == 2);
				float legPhase = tripodA ? warped : (warped + Mth.PI);

				float stride = Mth.cos(legPhase) * 0.34f * walkScale;
				float lift = Math.max(0.0f, Mth.sin(legPhase)) * walkScale;

				this.legCoxa[i].yRot += sign * stride;
				this.legCoxa[i].zRot -= sign * lift * 0.38f;
				this.legTibia[i].zRot += sign * lift * 0.28f;
				this.legTarsus[i].zRot += sign * lift * 0.18f;
			}
		}

		// 4. Mowzie's Mobs-Level Choreographed Keyframe Attack Animations!
		switch (attack) {
			case AntEmpressEntity.ATTACK_DASH -> animMandibleDash(animTime);
			case AntEmpressEntity.ATTACK_ACID -> animAcidBarrage(animTime);
			case AntEmpressEntity.ATTACK_STOMP -> animSeismicStomp(animTime, entity.getPhase() >= 2);
			case AntEmpressEntity.ATTACK_LEAP -> animLeapSlam(animTime, entity);
			case AntEmpressEntity.ATTACK_ROYAL_CALL -> animRoyalRoar(animTime, 34.0f, ageInTicks);
			case AntEmpressEntity.ATTACK_PHASE_SHIFT -> animRoyalRoar(animTime, 35.0f, ageInTicks);
			case AntEmpressEntity.ATTACK_BURROW_DOWN -> animBurrowDown(animTime, ageInTicks);
			case AntEmpressEntity.ATTACK_EMERGE_UP -> animEmergeUp(animTime, ageInTicks);
			default -> { }
		}

		// Anti-clipping floor clamp: short tailored train hugs gaster_tip cleanly without floating gap or clipping!
		this.mantleTail[0].xRot = Math.max(-0.28f, this.mantleTail[0].xRot);
		this.mantleTail[1].xRot = Math.max(-0.35f, this.mantleTail[1].xRot);
	}

	private void animMandibleDash(float t) {
		// Stage 1 (0..18): Deep predator coil + wide serrated mandible flare + antennae pinned back
		float windup = EmpressPoseAnimator.pulse(t, 0.0f, 16.0f, Ease.CUBIC_IN, 17.5f, 20.5f, Ease.EXPO_OUT);
		if (windup > 0.0f) {
			this.bodyPivot.y += windup * 2.1f;
			this.bodyPivot.z += windup * 2.6f;
			this.thorax.xRot -= deg(10.0f) * windup;
			this.neckPivot.xRot += deg(14.0f) * windup;
			this.mandibleL.yRot -= deg(52.0f) * windup;
			this.mandibleR.yRot += deg(52.0f) * windup;
			this.gasterPivot.xRot += deg(22.0f) * windup;
			this.antennaL[0].xRot -= deg(30.0f) * windup;
			this.antennaR[0].xRot -= deg(30.0f) * windup;
			for (int i = 0; i < 6; i++) {
				float sign = i < 3 ? 1.0f : -1.0f;
				this.legCoxa[i].zRot -= sign * deg(22.0f) * windup;
				this.legTibia[i].zRot += sign * deg(20.0f) * windup;
			}
		}

		// Stage 2 (18..30): Explosive forward lunge + rapid snapping mandibles + streaming mantle!
		float lunge = EmpressPoseAnimator.pulse(t, 17.5f, 20.0f, Ease.EXPO_OUT, 28.0f, 33.0f, Ease.SINE_IN_OUT);
		if (lunge > 0.0f) {
			this.bodyPivot.z -= lunge * 3.8f;
			this.bodyPivot.y += lunge * 0.6f;
			this.thorax.xRot += deg(8.0f) * lunge;
			float snap = Mth.sin((t - 18.0f) * 1.4f) * deg(36.0f) * lunge;
			this.mandibleL.yRot += deg(14.0f) * lunge - snap;
			this.mandibleR.yRot -= deg(14.0f) * lunge - snap;
			this.mantleTail[0].xRot += deg(38.0f) * lunge;
			this.mantleTail[1].xRot += deg(28.0f) * lunge;
			for (int i = 0; i < 6; i++) {
				float sign = i < 3 ? 1.0f : -1.0f;
				this.legCoxa[i].yRot -= sign * deg(30.0f) * lunge;
			}
		}

		// Stage 3 (30..53): Weighty skid brake, momentum gaster pitch, and panting recovery window!
		float rec = EmpressPoseAnimator.pulse(t, 29.5f, 34.0f, Ease.BACK_OUT, 45.0f, 53.0f, Ease.SINE_IN_OUT);
		if (rec > 0.0f) {
			float pant = Mth.sin((t - 30.0f) * 0.55f);
			this.bodyPivot.y += (1.1f + pant * 0.35f) * rec;
			this.neckPivot.xRot += (deg(22.0f) + pant * deg(5.0f)) * rec;
			this.gasterPivot.xRot += (deg(10.0f) - pant * deg(4.0f)) * rec;
			this.legCoxa[0].yRot += deg(24.0f) * rec;
			this.legCoxa[3].yRot -= deg(24.0f) * rec;
		}
	}

	private void animAcidBarrage(float t) {
		// Stage 1 (0..16): Plant front legs wide, dip thorax, arch massive gaster skyward like a formicine ant!
		float aim = EmpressPoseAnimator.pulse(t, 0.0f, 14.0f, Ease.CUBIC_IN, 22.0f, 32.0f, Ease.SINE_IN_OUT);
		if (aim > 0.0f) {
			this.bodyPivot.y += aim * 1.2f;
			this.thorax.xRot += deg(15.0f) * aim;
			this.neckPivot.xRot -= deg(14.0f) * aim;
			this.petiolePivot.xRot += deg(22.0f) * aim;
			this.gasterPivot.xRot += deg(40.0f) * aim;
			this.mantleTail[0].xRot += deg(18.0f) * aim;
			this.mantleTail[1].xRot += deg(14.0f) * aim;
			// Brace front & mid legs wide
			this.legCoxa[0].yRot += deg(18.0f) * aim;
			this.legCoxa[3].yRot -= deg(18.0f) * aim;
		}
		// Stage 2 (16..24): Elastic recoil snap when firing the fan volley!
		float recoil = EmpressPoseAnimator.pulse(t, 15.8f, 18.0f, Ease.EXPO_OUT, 18.5f, 24.5f, Ease.BACK_OUT);
		if (recoil > 0.0f) {
			this.gasterPivot.xRot -= deg(24.0f) * recoil;
			this.bodyPivot.z -= recoil * 1.4f;
			this.mandibleL.yRot -= deg(20.0f) * recoil;
			this.mandibleR.yRot += deg(20.0f) * recoil;
		}
	}

	private void animSeismicStomp(float t, boolean phase2) {
		applySingleStompCycle(t, 0.0f, 20.0f);
		if (phase2 && t >= 23.0f) {
			applySingleStompCycle(t, 23.0f, 36.0f);
		}
	}

	private void applySingleStompCycle(float t, float start, float slamTick) {
		// Stage 1: Dramatic Wroughtnaut-style rear-up onto rear legs, lifting front legs & gleaming crown high!
		float rear = EmpressPoseAnimator.pulse(t, start, slamTick - 2.0f, Ease.CUBIC_IN, slamTick - 1.0f, slamTick + 2.0f, Ease.EXPO_OUT);
		if (rear > 0.0f) {
			this.bodyPivot.y -= rear * 3.2f;
			this.bodyPivot.z += rear * 1.5f;
			this.bodyPivot.xRot -= deg(38.0f) * rear;
			this.neckPivot.xRot -= deg(10.0f) * rear;
			this.gasterPivot.xRot -= deg(18.0f) * rear;
			this.mandibleL.yRot -= deg(34.0f) * rear;
			this.mandibleR.yRot += deg(34.0f) * rear;

			// Raise front legs high with flexed tibias ready to crash down!
			this.legCoxa[0].zRot -= deg(52.0f) * rear;
			this.legCoxa[0].yRot += deg(22.0f) * rear;
			this.legTibia[0].zRot -= deg(28.0f) * rear;

			this.legCoxa[3].zRot += deg(52.0f) * rear;
			this.legCoxa[3].yRot -= deg(22.0f) * rear;
			this.legTibia[3].zRot += deg(28.0f) * rear;

			// Rear legs extend to support raised body
			this.legCoxa[2].zRot += deg(20.0f) * rear;
			this.legCoxa[5].zRot -= deg(20.0f) * rear;
		}

		// Stage 2: Explosive heavy slam down + overshoot squash + mantle whip!
		float slam = EmpressPoseAnimator.pulse(t, slamTick - 0.5f, slamTick + 2.5f, Ease.EXPO_OUT, slamTick + 3.5f, slamTick + 12.0f, Ease.BACK_OUT);
		if (slam > 0.0f) {
			this.bodyPivot.y += slam * 2.4f;
			this.bodyPivot.xRot += deg(14.0f) * slam;
			this.gasterPivot.xRot += deg(18.0f) * slam;
			this.mantleTail[0].xRot += deg(42.0f) * slam;
			this.mantleTail[1].xRot += deg(32.0f) * slam;
			for (int i = 0; i < 6; i++) {
				float sign = i < 3 ? 1.0f : -1.0f;
				this.legCoxa[i].zRot -= sign * deg(22.0f) * slam;
				this.legTibia[i].zRot += sign * deg(18.0f) * slam;
			}
		}
	}

	private void animLeapSlam(float t, AntEmpressEntity entity) {
		// Stage 1 (0..17): Deep coiled spring compression
		float coil = EmpressPoseAnimator.pulse(t, 0.0f, 15.0f, Ease.CUBIC_IN, 16.5f, 19.5f, Ease.EXPO_OUT);
		if (coil > 0.0f) {
			this.bodyPivot.y += coil * 3.0f;
			this.thorax.xRot -= deg(12.0f) * coil;
			this.gasterPivot.xRot += deg(16.0f) * coil;
			for (int i = 0; i < 6; i++) {
				float sign = i < 3 ? 1.0f : -1.0f;
				this.legCoxa[i].zRot -= sign * deg(34.0f) * coil;
				this.legTibia[i].zRot += sign * deg(30.0f) * coil;
			}
		}

		// Stage 2 (17..43): Dynamic airborne arc driven by actual vertical velocity!
		if (t >= 17.0f && t < 44.0f) {
			float airBlend = EmpressPoseAnimator.pulse(t, 16.8f, 20.0f, Ease.SINE_OUT, 38.0f, 44.0f, Ease.SINE_IN_OUT);
			float vy = (float) Mth.clamp(entity.getDeltaMovement().y, -0.8, 0.8);
			this.bodyPivot.xRot -= vy * 0.72f * airBlend;
			this.gasterPivot.xRot += vy * 0.35f * airBlend;
			this.mantleTail[0].xRot += deg(45.0f) * airBlend;
			this.mantleTail[1].xRot += deg(35.0f) * airBlend;
			this.mandibleL.yRot -= deg(38.0f) * airBlend;
			this.mandibleR.yRot += deg(38.0f) * airBlend;
			for (int i = 0; i < 6; i++) {
				float sign = i < 3 ? 1.0f : -1.0f;
				this.legCoxa[i].zRot += sign * deg(24.0f) * airBlend;
				this.legTibia[i].zRot -= sign * deg(16.0f) * airBlend;
			}
		}

		// Stage 3 (44..68): Heavy impact squash & recovery breath!
		float land = EmpressPoseAnimator.pulse(t, 43.5f, 47.0f, Ease.BACK_OUT, 58.0f, 68.0f, Ease.SINE_IN_OUT);
		if (land > 0.0f) {
			this.bodyPivot.y += land * 2.2f;
			this.neckPivot.xRot += deg(24.0f) * land;
			this.gasterPivot.xRot += deg(14.0f) * land;
			for (int i = 0; i < 6; i++) {
				float sign = i < 3 ? 1.0f : -1.0f;
				this.legCoxa[i].zRot -= sign * deg(20.0f) * land;
				this.legTibia[i].zRot += sign * deg(16.0f) * land;
			}
		}
	}

	private void animRoyalRoar(float t, float duration, float ageInTicks) {
		float rise = EmpressPoseAnimator.pulse(t, 0.0f, 9.0f, Ease.BACK_OUT, duration - 9.0f, duration, Ease.SINE_IN_OUT);
		if (rise > 0.0f) {
			float stridulate = Mth.sin(ageInTicks * 2.4f);
			this.bodyPivot.y -= rise * 2.6f;
			this.bodyPivot.xRot -= deg(30.0f) * rise;
			this.neckPivot.xRot -= (deg(22.0f) + stridulate * deg(4.0f)) * rise;
			this.mandibleL.yRot -= (deg(40.0f) + stridulate * deg(10.0f)) * rise;
			this.mandibleR.yRot += (deg(40.0f) + stridulate * deg(10.0f)) * rise;
			this.gasterPivot.xRot -= deg(15.0f) * rise;
			this.mantleTail[0].xRot += (deg(26.0f) + stridulate * deg(6.0f)) * rise;
			this.legCoxa[0].zRot -= deg(42.0f) * rise;
			this.legCoxa[3].zRot += deg(42.0f) * rise;
		}
	}

	private void animBurrowDown(float t, float ageInTicks) {
		float dive = EmpressPoseAnimator.segment(t, 0.0f, 10.0f, Ease.SINE_OUT);
		float sink = EmpressPoseAnimator.segment(t, 4.0f, 24.0f, Ease.CUBIC_IN);
		float dig = Mth.sin(ageInTicks * 2.2f);

		this.bodyPivot.xRot += deg(38.0f) * dive;
		this.bodyPivot.y += sink * 30.0f;
		this.neckPivot.xRot += deg(18.0f) * dive;
		this.mandibleL.yRot -= (deg(25.0f) + dig * deg(15.0f)) * dive;
		this.mandibleR.yRot += (deg(25.0f) + dig * deg(15.0f)) * dive;

		// Rapid digging scramble of all 6 legs
		for (int i = 0; i < 6; i++) {
			float sign = i < 3 ? 1.0f : -1.0f;
			float phase = (i % 2 == 0) ? dig : -dig;
			this.legCoxa[i].yRot += sign * phase * deg(28.0f) * dive;
			this.legCoxa[i].zRot -= sign * Math.abs(phase) * deg(22.0f) * dive;
		}
	}

	private void animEmergeUp(float t, float ageInTicks) {
		float rise = EmpressPoseAnimator.segment(t, 0.0f, 18.0f, Ease.BACK_OUT);
		float settle = EmpressPoseAnimator.pulse(t, 0.0f, 10.0f, Ease.SINE_OUT, 14.0f, 22.0f, Ease.SINE_IN_OUT);
		float stridulate = Mth.sin(ageInTicks * 2.2f);

		this.bodyPivot.y += (1.0f - rise) * 28.0f;
		this.bodyPivot.xRot -= deg(32.0f) * settle;
		this.neckPivot.xRot -= deg(18.0f) * settle;
		this.mandibleL.yRot -= (deg(38.0f) + stridulate * deg(8.0f)) * settle;
		this.mandibleR.yRot += (deg(38.0f) + stridulate * deg(8.0f)) * settle;
		this.legCoxa[0].zRot -= deg(44.0f) * settle;
		this.legCoxa[3].zRot += deg(44.0f) * settle;
	}

	@Override
	public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer,
							   int packedLight, int packedOverlay, int color) {
		this.root.render(poseStack, vertexConsumer, packedLight, packedOverlay, color);
	}
}
