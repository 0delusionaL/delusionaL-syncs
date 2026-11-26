package dev.delusional.sync.core.anim;

/** Small easing helpers. */
public final class Curves {
	private Curves() {
	}

	public static float clamp01(float v) {
		return v < 0 ? 0 : (v > 1 ? 1 : v);
	}

	public static float lerp(float a, float b, float t) {
		return a + (b - a) * t;
	}

	public static float smoothstep(float t) {
		t = clamp01(t);
		return t * t * (3 - 2 * t);
	}

	public static float smoothstep(float edge0, float edge1, float x) {
		if (edge1 == edge0) {
			return x < edge0 ? 0 : 1;
		}
		return smoothstep((x - edge0) / (edge1 - edge0));
	}

	/** CSS ease-in-out-sine: slow start, slow end. */
	public static float sineInOut(float t) {
		t = clamp01(t);
		return (float) (-(Math.cos(Math.PI * t) - 1) / 2);
	}

	/** Fast start, gentle stop. */
	public static float easeOutCubic(float t) {
		t = clamp01(t);
		float u = 1 - t;
		return 1 - u * u * u;
	}

	/**
	 * Interpolates through control points {@code {x0,y0, x1,y1, ...}} (x ascending) with smoothstep
	 * segments, so every point is a gentle turning point.
	 */
	public static float keyframes(float x, float... points) {
		if (x <= points[0]) {
			return points[1];
		}
		for (int i = 0; i + 3 < points.length; i += 2) {
			float x0 = points[i];
			float x1 = points[i + 2];
			if (x <= x1) {
				float t = (x - x0) / (x1 - x0);
				return lerp(points[i + 1], points[i + 3], smoothstep(t));
			}
		}
		return points[points.length - 1];
	}

	/** CSS {@code cubic-bezier(x1, y1, x2, y2)} timing function. */
	public static float cubicBezier(float x1, float y1, float x2, float y2, float x) {
		if (x <= 0) {
			return 0;
		}
		if (x >= 1) {
			return 1;
		}
		float t = x;
		for (int i = 0; i < 8; i++) {
			float cx = bezier(t, x1, x2) - x;
			float dx = bezierDerivative(t, x1, x2);
			if (Math.abs(cx) < 1e-5f) {
				break;
			}
			if (Math.abs(dx) < 1e-6f) {
				break;
			}
			t = clamp01(t - cx / dx);
		}
		return bezier(t, y1, y2);
	}

	private static float bezier(float t, float p1, float p2) {
		float u = 1 - t;
		return 3 * u * u * t * p1 + 3 * u * t * t * p2 + t * t * t;
	}

	private static float bezierDerivative(float t, float p1, float p2) {
		float u = 1 - t;
		return 3 * u * u * p1 + 6 * u * t * (p2 - p1) + 3 * t * t * (1 - p2);
	}
}
