package dev.delusional.sync.core.place;

/**
 * Decides when the lyrics should travel with the camera instead of standing in the world.
 *
 * <p>Rule: faster than a player in a minecart (8 blocks/s on rails) means "follow". Horses run anywhere
 * from about 5 to 14.5 blocks/s, so they are judged by their actual speed, not by being a horse: a slow
 * horse keeps the lyrics in the world, a fast one makes them follow. Elytra flight, creative flight
 * sprinting and ice boats are well above the limit.
 *
 * <p>Speed is measured from the position change between client ticks and smoothed, with a short hold
 * before switching, so a jump, a single fast tick or the end of a fall does not flip the mode.
 */
public final class MotionTracker {
	/** Top speed of a minecart on normal rails, blocks per second. */
	public static final double MINECART_SPEED = 8.0;
	/** Switch to following above this (just over the minecart, so riding one never triggers it). */
	public static final double ENTER_SPEED = 8.6;
	/** Switch back below this. */
	public static final double EXIT_SPEED = 7.2;
	static final double ENTER_HOLD_S = 0.4;
	static final double EXIT_HOLD_S = 1.2;
	static final double SMOOTHING_S = 0.3;
	/** Vertical motion counts half: jumping should not trigger following, long falls and dives may. */
	static final double VERTICAL_WEIGHT = 0.5;
	/** Moves longer than this in one tick are teleports (ender pearl, /tp, respawn). */
	static final double TELEPORT_BLOCKS = 20.0;

	private boolean hasLast;
	private double lastX;
	private double lastY;
	private double lastZ;
	private double speed;
	private boolean following;
	private double above;
	private double below;
	private boolean teleported;

	/** Call once per client tick with the camera entity's position. */
	public void tick(double x, double y, double z, double dtSeconds) {
		if (!hasLast || dtSeconds <= 0) {
			remember(x, y, z);
			return;
		}
		double dx = x - lastX;
		double dy = y - lastY;
		double dz = z - lastZ;
		remember(x, y, z);
		if (dx * dx + dy * dy + dz * dz > TELEPORT_BLOCKS * TELEPORT_BLOCKS) {
			teleported = true;
			speed = 0;
			following = false;
			above = 0;
			below = 0;
			return;
		}
		double horizontal = Math.sqrt(dx * dx + dz * dz);
		double vertical = Math.abs(dy) * VERTICAL_WEIGHT;
		double instant = Math.sqrt(horizontal * horizontal + vertical * vertical) / dtSeconds;
		speed += (instant - speed) * (1 - Math.exp(-dtSeconds / SMOOTHING_S));

		if (!following) {
			above = speed > ENTER_SPEED ? above + dtSeconds : 0;
			if (above >= ENTER_HOLD_S) {
				following = true;
				below = 0;
			}
		} else {
			below = speed < EXIT_SPEED ? below + dtSeconds : 0;
			if (below >= EXIT_HOLD_S) {
				following = false;
				above = 0;
			}
		}
	}

	private void remember(double x, double y, double z) {
		lastX = x;
		lastY = y;
		lastZ = z;
		hasLast = true;
	}

	public boolean following() {
		return following;
	}

	/** Smoothed speed, blocks per second. */
	public double speed() {
		return speed;
	}

	/** {@code true} once after a teleport was seen. */
	public boolean consumeTeleport() {
		boolean t = teleported;
		teleported = false;
		return t;
	}

	public void reset() {
		hasLast = false;
		speed = 0;
		following = false;
		above = 0;
		below = 0;
		teleported = false;
	}
}
