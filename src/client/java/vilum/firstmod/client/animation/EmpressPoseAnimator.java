package vilum.firstmod.client.animation;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/**
 * Lightweight Mowzie's Mobs-inspired animation math & easing library (zero external dependencies).
 * Provides crisp anticipation (CUBIC_IN), whip-fast strike snaps (EXPO_OUT), weighty overshoot settles (BACK_OUT),
 * smooth continuous transitions (SINE_OUT / SINE_IN_OUT), and progressive wave chains for antennae & velvet mantle!
 */
public final class EmpressPoseAnimator {
	private EmpressPoseAnimator() { }

	public enum Ease {
		LINEAR,
		SINE_OUT,
		SINE_IN_OUT,
		CUBIC_IN,
		EXPO_OUT,
		BACK_OUT
	}

	public static float ease(float t, Ease mode) {
		t = Mth.clamp(t, 0.0f, 1.0f);
		return switch (mode) {
			case LINEAR -> t;
			case SINE_OUT -> Mth.sin(t * Mth.HALF_PI);
			case SINE_IN_OUT -> 0.5f * (1.0f - Mth.cos(t * Mth.PI));
			case CUBIC_IN -> t * t * t;
			case EXPO_OUT -> t >= 1.0f ? 1.0f : (1.0f - (float) Math.pow(2.0, -10.0 * t));
			case BACK_OUT -> {
				float c1 = 1.70158f;
				float c3 = c1 + 1.0f;
				float u = t - 1.0f;
				yield 1.0f + c3 * u * u * u + c1 * u * u;
			}
		};
	}

	/**
	 * Evaluates a normalized [0..1] progress across a keyframe interval [startTick, endTick] with the chosen easing curve.
	 */
	public static float segment(float time, float startTick, float endTick, Ease mode) {
		if (time <= startTick) return 0.0f;
		if (time >= endTick) return 1.0f;
		return ease((time - startTick) / (endTick - startTick), mode);
	}

	/**
	 * Evaluates a 3-stage pulse (ramp up -> hold -> ramp down) cleanly across a keyframe timeline.
	 */
	public static float pulse(float time, float inStart, float inEnd, Ease inEase,
							  float outStart, float outEnd, Ease outEase) {
		if (time <= inStart || time >= outEnd) return 0.0f;
		if (time < inEnd) return segment(time, inStart, inEnd, inEase);
		if (time <= outStart) return 1.0f;
		return 1.0f - segment(time, outStart, outEnd, outEase);
	}

	/**
	 * Mowzie-style progressive cosine wave chain down an articulated bone chain (e.g., 3-segment antennae or mantle train).
	 */
	public static void chainWave(ModelPart[] chain, float time, float speed, float degree,
								 float rootOffset, float scale) {
		float phaseStep = (rootOffset * Mth.PI) / (2.0f * Math.max(1, chain.length));
		for (int i = 0; i < chain.length; i++) {
			chain[i].xRot += Mth.cos(time * speed - i * phaseStep) * degree * scale;
		}
	}

	/**
	 * Horizontal progressive swing wave down an articulated bone chain (antennae lateral twitch / tail sway).
	 */
	public static void chainSwing(ModelPart[] chain, float time, float speed, float degree,
								  float rootOffset, float scale) {
		float phaseStep = (rootOffset * Mth.PI) / (2.0f * Math.max(1, chain.length));
		for (int i = 0; i < chain.length; i++) {
			chain[i].yRot += Mth.cos(time * speed - i * phaseStep) * degree * scale;
		}
	}

	/**
	 * Non-linear phase-warped walk parameter so heavy insect feet plant solidly during stance phase
	 * and lift briskly during swing phase (inspired by ModelWroughtnaut's gait warp).
	 */
	public static float warpedTripodPhase(float phase) {
		return phase - 0.28f * Mth.sin(2.0f * phase);
	}

	public static float deg(float degrees) {
		return degrees * Mth.DEG_TO_RAD;
	}
}
