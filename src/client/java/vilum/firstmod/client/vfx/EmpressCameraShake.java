package vilum.firstmod.client.vfx;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Lightweight Mowzie-style client camera tremor triggered by heavy Empress impacts (Seismic Stomp, Leap Slam, Phase 2).
 * Applies smooth quadratic distance & time falloff so impacts feel weighty without motion sickness.
 */
public class EmpressCameraShake {
	private static float intensity = 0.0f;
	private static int durationTicks = 0;
	private static int elapsedTicks = 0;

	public static void trigger(Vec3 sourcePos, Vec3 cameraPos, float maxIntensity, float maxRadius, int duration) {
		double dist = sourcePos.distanceTo(cameraPos);
		if (dist >= maxRadius) {
			return;
		}
		float distFactor = 1.0f - (float) (dist / maxRadius);
		float scaled = maxIntensity * distFactor * distFactor;
		if (scaled > intensity || elapsedTicks >= durationTicks) {
			intensity = scaled;
			durationTicks = Math.max(4, duration);
			elapsedTicks = 0;
		}
	}

	public static void clientTick() {
		if (elapsedTicks < durationTicks) {
			elapsedTicks++;
		} else {
			intensity = 0.0f;
		}
	}

	public static float getCurrentAmplitude(float partialTick) {
		if (intensity <= 0.001f || elapsedTicks >= durationTicks) {
			return 0.0f;
		}
		float t = Mth.clamp((elapsedTicks + partialTick) / (float) Math.max(1, durationTicks), 0.0f, 1.0f);
		float falloff = (1.0f - t) * (1.0f - t);
		return intensity * falloff;
	}

	public static float getYawOffset(float partialTick) {
		float amp = getCurrentAmplitude(partialTick);
		if (amp <= 0.001f) return 0.0f;
		float time = elapsedTicks + partialTick;
		return Mth.sin(time * 2.6f) * amp * 1.6f;
	}

	public static float getPitchOffset(float partialTick) {
		float amp = getCurrentAmplitude(partialTick);
		if (amp <= 0.001f) return 0.0f;
		float time = elapsedTicks + partialTick;
		return Mth.cos(time * 3.1f) * amp * 1.4f;
	}
}
