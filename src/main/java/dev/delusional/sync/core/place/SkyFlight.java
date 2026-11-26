package dev.delusional.sync.core.place;

/**
 * The motion of the field video: a line appears far ahead, a little above where you look, and while it is
 * sung it flies towards you and rises, so it grows and drifts up the screen (about 1.8 times bigger at
 * the end). The next line starts far away again.
 *
 * <p>Positions are relative to the camera, like the sky: walking, sprinting or flying never leaves a line
 * behind, and the direction stays where it appeared (turning your head looks away from it). Directions use
 * Minecraft's yaw (radians, 0 = +Z, larger = further right) and an elevation angle (positive = up).
 */
public final class SkyFlight {
	public static final double START_DISTANCE = 24.0;
	public static final double END_DISTANCE = 13.5;
	/** Blocks per font pixel at size 1: a 100 px row is about 4.8 blocks wide. */
	public static final double SCALE = 0.048;
	static final double START_LIFT = Math.toRadians(7);
	static final double RISE = Math.toRadians(20);
	static final double MIN_ELEVATION = Math.toRadians(-25);
	static final double MAX_START_ELEVATION = Math.toRadians(24);
	static final double MAX_ELEVATION = Math.toRadians(50);
	static final long MIN_DURATION_MS = 2200;
	/** Progress keeps going a little after the line ends, while it fades out. */
	public static final float MAX_PROGRESS = 1.3f;

	/** Where a line flies: its direction and the elevation at the start and at the end. */
	public record Flight(float yaw, float startElevation, float endElevation) {
	}

	private SkyFlight() {
	}

	/**
	 * @param camPitch  Minecraft pitch (radians, positive = looking down)
	 * @param yawOffset small sideways offset so lines do not always sit dead centre
	 */
	public static Flight plan(float camYaw, float camPitch, float yawOffset) {
		double view = -camPitch;
		double start = clamp(view + START_LIFT, MIN_ELEVATION, MAX_START_ELEVATION);
		double end = Math.min(start + RISE, MAX_ELEVATION);
		return new Flight(camYaw + yawOffset, (float) start, (float) end);
	}

	/** 0 when the line starts, 1 when it ends (lines shorter than 2.2 s fly for 2.2 s), up to {@link #MAX_PROGRESS}. */
	public static float progress(long songMs, long lineStart, long lineEnd) {
		long duration = Math.max(MIN_DURATION_MS, lineEnd - lineStart);
		float p = (songMs - lineStart) / (float) duration;
		return (float) clamp(p, 0, MAX_PROGRESS);
	}

	public static double distance(float progress) {
		if (progress <= 1f) {
			return START_DISTANCE + (END_DISTANCE - START_DISTANCE) * Math.max(0f, progress);
		}
		return END_DISTANCE - (progress - 1f) * (START_DISTANCE - END_DISTANCE) * 0.5;
	}

	public static double elevation(Flight flight, float progress) {
		double e = flight.startElevation() + (flight.endElevation() - flight.startElevation()) * Math.max(0f, progress);
		return Math.min(e, MAX_ELEVATION);
	}

	/** Unit vector for a yaw and an elevation. */
	public static double[] direction(double yaw, double elevation) {
		double c = Math.cos(elevation);
		return new double[]{-Math.sin(yaw) * c, Math.sin(elevation), Math.cos(yaw) * c};
	}

	private static double clamp(double v, double lo, double hi) {
		return Math.max(lo, Math.min(hi, v));
	}
}
