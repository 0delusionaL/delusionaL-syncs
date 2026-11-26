package dev.delusional.sync.core.place;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Picks where a lyric line stands in the world: distance, height and size are chosen automatically so the
 * whole line floats in free air (or stands on the ground) and can be seen from the camera.
 *
 * <p>Directions use Minecraft's convention: yaw in radians with 0 = +Z, look vector
 * {@code (-sin(yaw)·cos(pitch), -sin(pitch), cos(yaw)·cos(pitch))}, positive pitch looks down.
 *
 * <p>The line is placed along the horizontal look direction, so looking at the floor never pushes the
 * text into it. Looking down lowers the preferred height a little, but every candidate is checked
 * against the blocks around it.
 *
 * <p>Lines stand to the left or right of the path straight ahead (the caller picks the side, usually at
 * random), far enough out that walking forward passes beside the letters instead of through them. Only
 * when there is no room on either side does a line go in the middle.
 */
public final class LyricPlacer {
	/** Preferred distance from the player's eyes, in blocks. */
	public static final double PREFERRED_DISTANCE = 5.0;
	/** Size of one font pixel per block of distance to the camera (0.031 at 5 blocks). */
	public static final double SCALE_PER_BLOCK = 0.0062;
	/** Extra room kept around the text so letters lifted by the animation do not touch blocks. */
	private static final double MARGIN_X = 0.15;
	private static final double MARGIN_Y = 0.12;
	private static final double SAMPLE_STEP = 0.33;
	private static final double MAX_DOWN_PITCH = Math.toRadians(32);
	private static final double MAX_UP_PITCH = Math.toRadians(18);
	/** Free space between the walking path's centre and the near edge of the text (player is 0.6 wide). */
	public static final double PASS_CLEARANCE = 0.75;
	/** Lines whose far edge would sit further off-centre than this are skipped (would leave the screen). */
	private static final double MAX_EDGE_ANGLE = Math.toRadians(44);

	/**
	 * @param yaw       camera yaw (radians)
	 * @param pitch     camera pitch (radians, positive = down)
	 * @param widthPx   widest row of the line in font pixels
	 * @param heightPx  height of the whole line block in font pixels
	 * @param sizeBias  user size multiplier (1 = automatic size)
	 * @param side      preferred side: +1 = right of the path, -1 = left
	 * @param jitterA   0..1 random value, varies the sideways distance and height a little
	 * @param jitterB   0..1 random value, varies the distance a little
	 */
	public record Request(double eyeX, double eyeY, double eyeZ, double camX, double camY, double camZ, double yaw, double pitch,
			float widthPx, float heightPx, float sizeBias, int side, float jitterA, float jitterB) {
	}

	/**
	 * @param viewYaw   yaw of the direction from the camera to the text (the text faces back along it)
	 * @param viewPitch pitch of that direction, limited to a gentle tilt
	 * @param scale     blocks per font pixel
	 * @param fallback  no free spot was found; the line sits close to the camera
	 */
	public record Spot(double x, double y, double z, float viewYaw, float viewPitch, float scale, boolean fallback) {
	}

	/**
	 * {@code sideMode}: 0 = preferred side, 1 = the other side, 2 = middle of the path. {@code extraLateral}
	 * moves a side line further out; for the middle it is a small signed shift (narrow corridors).
	 */
	private record Candidate(double distance, int sideMode, double extraLateral, double heightOffset, double cost) {
	}

	private static final List<Candidate> CANDIDATES = buildCandidates();

	private LyricPlacer() {
	}

	private static List<Candidate> buildCandidates() {
		double[] distances = {5.0, 4.3, 5.8, 3.6, 6.8, 3.0, 8.0, 2.4};
		double[] sideCosts = {0, 0.7, 2.4};
		double[] extras = {0, 0.8};
		double[] middleShifts = {0, 0.6, -0.6, 1.2, -1.2};
		double[] heights = {0, 0.45, -0.45, 0.9, -0.9, 1.4, 2.0};
		List<Candidate> out = new ArrayList<>();
		for (double d : distances) {
			for (int side = 0; side < sideCosts.length; side++) {
				for (double extra : side == 2 ? middleShifts : extras) {
					for (double h : heights) {
						double cost = Math.abs(d - PREFERRED_DISTANCE) * 0.55 + (d < 3 ? (3 - d) * 0.8 : 0)
								+ sideCosts[side] + Math.abs(extra) * 0.35 + Math.abs(h) * 0.9;
						out.add(new Candidate(d, side, extra, h, cost));
					}
				}
			}
		}
		out.sort(Comparator.comparingDouble(Candidate::cost));
		return List.copyOf(out);
	}

	/** Scale (blocks per font pixel) for text this far from the camera. */
	public static float scaleFor(double cameraDistance, float sizeBias) {
		return (float) (SCALE_PER_BLOCK * Math.max(0.6, cameraDistance) * sizeBias);
	}

	public static Spot place(Request r, BlockView world) {
		BlockView cached = cache(world);
		double aimPitch = Math.max(-MAX_UP_PITCH, Math.min(MAX_DOWN_PITCH, r.pitch()));
		double drop = Math.tan(aimPitch) * 0.85;
		double fx = -Math.sin(r.yaw());
		double fz = Math.cos(r.yaw());
		double rx = -Math.cos(r.yaw());
		double rz = -Math.sin(r.yaw());
		double camToEye = Math.sqrt(sq(r.camX() - r.eyeX()) + sq(r.camY() - r.eyeY()) + sq(r.camZ() - r.eyeZ()));
		int preferred = r.side() < 0 ? -1 : 1;
		for (Candidate c : CANDIDATES) {
			double d = c.distance() + (r.jitterB() - 0.5) * 0.8;
			double halfW = r.widthPx() * scaleFor(d + camToEye, r.sizeBias()) / 2.0;
			double lateral = 0;
			if (c.sideMode() < 2) {
				int sign = c.sideMode() == 0 ? preferred : -preferred;
				lateral = sign * (halfW + PASS_CLEARANCE + c.extraLateral() + r.jitterA() * 0.5);
				double far = Math.abs(lateral) + halfW;
				if (Math.atan2(far, d) > MAX_EDGE_ANGLE) {
					continue;
				}
			} else {
				lateral = c.extraLateral();
			}
			double x = r.eyeX() + fx * d + rx * lateral;
			double z = r.eyeZ() + fz * d + rz * lateral;
			double y = r.eyeY() - d * drop + c.heightOffset() + (r.jitterA() - 0.5) * 0.3;
			Spot spot = spotAt(r, x, y, z, false);
			if (spot == null) {
				continue;
			}
			if (fits(spot, r.widthPx(), r.heightPx(), r.camX(), r.camY(), r.camZ(), cached)) {
				return spot;
			}
		}
		double x = r.eyeX() + fx * 1.8;
		double z = r.eyeZ() + fz * 1.8;
		Spot fallback = spotAt(r, x, r.eyeY(), z, true);
		return fallback != null ? fallback
				: new Spot(x, r.eyeY(), z, (float) r.yaw(), 0f, scaleFor(1.8, r.sizeBias()), true);
	}

	private static double sq(double v) {
		return v * v;
	}

	private static Spot spotAt(Request r, double x, double y, double z, boolean fallback) {
		return facing(x, y, z, r.camX(), r.camY(), r.camZ(), r.sizeBias(), fallback);
	}

	/** A spot at this position facing the camera, sized for its distance; {@code null} if too close. */
	public static Spot facing(double x, double y, double z, double camX, double camY, double camZ, float sizeBias, boolean fallback) {
		double dx = x - camX;
		double dy = y - camY;
		double dz = z - camZ;
		double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
		if (dist < 1.2) {
			return null;
		}
		float viewYaw = (float) Math.atan2(-dx, dz);
		float viewPitch = (float) Math.max(-0.35, Math.min(0.35, Math.asin(Math.max(-1, Math.min(1, -dy / dist)))));
		return new Spot(x, y, z, viewYaw, viewPitch, scaleFor(dist, sizeBias), fallback);
	}

	/**
	 * Whether text of this size at {@code spot} stays clear of blocks and can be seen from the camera.
	 * Used for new spots and to check that the spot of the previous line also fits the next one.
	 */
	public static boolean fits(Spot spot, float widthPx, float heightPx, double camX, double camY, double camZ, BlockView world) {
		double halfW = widthPx * spot.scale() / 2.0 + MARGIN_X;
		double halfH = heightPx * spot.scale() / 2.0 + MARGIN_Y;
		// screen-right direction of a viewer looking along viewYaw
		double rx = -Math.cos(spot.viewYaw());
		double rz = -Math.sin(spot.viewYaw());

		int columns = Math.max(2, (int) Math.ceil(2 * halfW / SAMPLE_STEP) + 1);
		int rows = Math.max(3, (int) Math.ceil(2 * halfH / SAMPLE_STEP) + 1);
		for (int i = 0; i < columns; i++) {
			double u = -halfW + 2 * halfW * i / (columns - 1);
			for (int j = 0; j < rows; j++) {
				double v = -halfH + 2 * halfH * j / (rows - 1);
				if (world.blocks(floor(spot.x() + rx * u), floor(spot.y() + v), floor(spot.z() + rz * u))) {
					return false;
				}
			}
		}
		double inner = Math.max(0, halfW - MARGIN_X);
		return clearLine(camX, camY, camZ, spot.x(), spot.y(), spot.z(), world)
				&& clearLine(camX, camY, camZ, spot.x() + rx * inner, spot.y(), spot.z() + rz * inner, world)
				&& clearLine(camX, camY, camZ, spot.x() - rx * inner, spot.y(), spot.z() - rz * inner, world);
	}

	/**
	 * Voxel walk from {@code a} to {@code b}: {@code true} if no blocking cell lies in between. The cell
	 * containing {@code a} (the camera may sit inside a block in third person) is not tested.
	 */
	public static boolean clearLine(double ax, double ay, double az, double bx, double by, double bz, BlockView world) {
		double dx = bx - ax;
		double dy = by - ay;
		double dz = bz - az;
		double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
		if (length < 1e-6) {
			return true;
		}
		int x = floor(ax);
		int y = floor(ay);
		int z = floor(az);
		int endX = floor(bx);
		int endY = floor(by);
		int endZ = floor(bz);
		int stepX = dx > 0 ? 1 : dx < 0 ? -1 : 0;
		int stepY = dy > 0 ? 1 : dy < 0 ? -1 : 0;
		int stepZ = dz > 0 ? 1 : dz < 0 ? -1 : 0;
		double tDeltaX = stepX == 0 ? Double.POSITIVE_INFINITY : Math.abs(1.0 / dx);
		double tDeltaY = stepY == 0 ? Double.POSITIVE_INFINITY : Math.abs(1.0 / dy);
		double tDeltaZ = stepZ == 0 ? Double.POSITIVE_INFINITY : Math.abs(1.0 / dz);
		double tMaxX = stepX == 0 ? Double.POSITIVE_INFINITY : (stepX > 0 ? (x + 1 - ax) : (ax - x)) * tDeltaX;
		double tMaxY = stepY == 0 ? Double.POSITIVE_INFINITY : (stepY > 0 ? (y + 1 - ay) : (ay - y)) * tDeltaY;
		double tMaxZ = stepZ == 0 ? Double.POSITIVE_INFINITY : (stepZ > 0 ? (z + 1 - az) : (az - z)) * tDeltaZ;
		int guard = 0;
		while ((x != endX || y != endY || z != endZ) && guard++ < 512) {
			if (tMaxX < tMaxY && tMaxX < tMaxZ) {
				if (tMaxX > 1) {
					break;
				}
				x += stepX;
				tMaxX += tDeltaX;
			} else if (tMaxY < tMaxZ) {
				if (tMaxY > 1) {
					break;
				}
				y += stepY;
				tMaxY += tDeltaY;
			} else {
				if (tMaxZ > 1) {
					break;
				}
				z += stepZ;
				tMaxZ += tDeltaZ;
			}
			if (world.blocks(x, y, z)) {
				return false;
			}
		}
		return true;
	}

	private static BlockView cache(BlockView world) {
		Map<Long, Boolean> seen = new HashMap<>();
		return (x, y, z) -> {
			long key = ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (y & 0xFFF);
			Boolean known = seen.get(key);
			if (known == null) {
				known = world.blocks(x, y, z);
				seen.put(key, known);
			}
			return known;
		};
	}

	private static int floor(double v) {
		return (int) Math.floor(v);
	}
}
