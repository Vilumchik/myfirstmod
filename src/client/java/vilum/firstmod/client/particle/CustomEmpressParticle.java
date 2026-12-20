package vilum.firstmod.client.particle;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;

/**
 * Crisp Mowzie-style eased pixel-art particles (smooth grow-in / ease-out fade, fullbright option)
 * used for Royal Pheromone Spores, Acid Bubbles, and Golden Chitin Sparks.
 */
public class CustomEmpressParticle extends TextureSheetParticle {
	private final SpriteSet sprites;
	private final float baseScale;
	private final boolean fullbright;
	private final boolean gravityDrop;

	protected CustomEmpressParticle(ClientLevel level, double x, double y, double z,
									double xd, double yd, double zd,
									SpriteSet sprites, float baseScale, int lifetime,
									boolean fullbright, boolean gravityDrop) {
		super(level, x, y, z, xd, yd, zd);
		this.sprites = sprites;
		this.baseScale = baseScale;
		this.fullbright = fullbright;
		this.gravityDrop = gravityDrop;
		this.lifetime = lifetime;
		this.xd = xd;
		this.yd = yd;
		this.zd = zd;
		this.friction = gravityDrop ? 0.96f : 0.90f;
		this.gravity = gravityDrop ? 0.35f : -0.02f;
		this.quadSize = baseScale * 0.35f;
		this.setSpriteFromAge(sprites);
	}

	@Override
	public void tick() {
		super.tick();
		this.setSpriteFromAge(this.sprites);
		float t = (float) this.age / (float) Math.max(1, this.lifetime);
		// Smooth ease-out grow then soft shrink-out
		float scaleCurve = t < 0.25f
				? Mth.sin((t / 0.25f) * Mth.HALF_PI)
				: Mth.cos(((t - 0.25f) / 0.75f) * Mth.HALF_PI);
		this.quadSize = Math.max(0.01f, this.baseScale * scaleCurve);
		this.alpha = t > 0.65f ? Mth.clamp(1.0f - (t - 0.65f) / 0.35f, 0.0f, 1.0f) : 1.0f;
		if (!this.gravityDrop) {
			this.xd += (this.random.nextDouble() - 0.5) * 0.008;
			this.zd += (this.random.nextDouble() - 0.5) * 0.008;
		}
	}

	@Override
	public int getLightColor(float partialTick) {
		return this.fullbright ? 0x00F000F0 : super.getLightColor(partialTick);
	}

	@Override
	public ParticleRenderType getRenderType() {
		return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
	}

	public static class RoyalSporeProvider implements ParticleProvider<SimpleParticleType> {
		private final SpriteSet sprites;
		public RoyalSporeProvider(SpriteSet sprites) { this.sprites = sprites; }

		@Override
		public Particle createParticle(SimpleParticleType type, ClientLevel level,
									   double x, double y, double z, double xd, double yd, double zd) {
			return new CustomEmpressParticle(level, x, y, z, xd, yd, zd, this.sprites,
					0.16f + level.random.nextFloat() * 0.08f, 22 + level.random.nextInt(14), true, false);
		}
	}

	public static class AcidDropletProvider implements ParticleProvider<SimpleParticleType> {
		private final SpriteSet sprites;
		public AcidDropletProvider(SpriteSet sprites) { this.sprites = sprites; }

		@Override
		public Particle createParticle(SimpleParticleType type, ClientLevel level,
									   double x, double y, double z, double xd, double yd, double zd) {
			return new CustomEmpressParticle(level, x, y, z, xd, yd, zd, this.sprites,
					0.14f + level.random.nextFloat() * 0.07f, 16 + level.random.nextInt(10), true, true);
		}
	}

	public static class ChitinSparkProvider implements ParticleProvider<SimpleParticleType> {
		private final SpriteSet sprites;
		public ChitinSparkProvider(SpriteSet sprites) { this.sprites = sprites; }

		@Override
		public Particle createParticle(SimpleParticleType type, ClientLevel level,
									   double x, double y, double z, double xd, double yd, double zd) {
			return new CustomEmpressParticle(level, x, y, z, xd, yd, zd, this.sprites,
					0.20f + level.random.nextFloat() * 0.10f, 12 + level.random.nextInt(8), true, true);
		}
	}
}
