package dev.delusional.sync.core.anim;

/**
 * Damped springs stored in plain arrays (one slot per letter). A spring with a low frequency follows its
 * target slowly and smoothly, which is what makes letters float up the way Spicy Lyrics does instead of
 * hopping.
 */
public final class Springs {
	private static final float MAX_STEP = 1f / 240f;

	/** Spring tuning: {@code frequency} in Hz (lower = slower), {@code damping} 1 = no overshoot. */
	public record Tuning(float frequency, float damping) {
		public static final Tuning INSTANT = new Tuning(0f, 1f);
	}

	private final float[] value;
	private final float[] velocity;

	public Springs(int size) {
		value = new float[size];
		velocity = new float[size];
	}

	public float get(int i) {
		return value[i];
	}

	public void snap(int i, float target) {
		value[i] = target;
		velocity[i] = 0f;
	}

	/** Moves slot {@code i} towards {@code target} by {@code dt} seconds and returns the new value. */
	public float step(int i, float target, float dt, Tuning tuning) {
		if (tuning.frequency() <= 0f || dt <= 0f) {
			if (tuning.frequency() <= 0f) {
				snap(i, target);
			}
			return value[i];
		}
		float omega = (float) (2 * Math.PI * tuning.frequency());
		float x = value[i];
		float v = velocity[i];
		float left = Math.min(dt, 0.25f);
		while (left > 0f) {
			float h = Math.min(MAX_STEP, left);
			float a = omega * omega * (target - x) - 2f * tuning.damping() * omega * v;
			v += a * h;
			x += v * h;
			left -= h;
		}
		value[i] = x;
		velocity[i] = v;
		return x;
	}
}
