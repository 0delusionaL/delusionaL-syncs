package dev.delusional.sync.core.place;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class LyricPlacerTest {
	private static final double EYE_Y = 65.62;
	/** Grass surface: blocks up to y=63, standing on y=64. */
	private static final BlockView FLAT = (x, y, z) -> y <= 63;

	private static LyricPlacer.Request look(double pitchDegrees) {
		return look(pitchDegrees, 1);
	}

	private static LyricPlacer.Request look(double pitchDegrees, int side) {
		return new LyricPlacer.Request(0.5, EYE_Y, 0.5, 0.5, EYE_Y, 0.5, 0, Math.toRadians(pitchDegrees), 120f, 10f, 1f, side, 0.5f, 0.5f);
	}

	private static double halfWidth(LyricPlacer.Spot s, LyricPlacer.Request r) {
		return r.widthPx() * s.scale() / 2.0;
	}

	private static double bottom(LyricPlacer.Spot s, LyricPlacer.Request r) {
		return s.y() - r.heightPx() * s.scale() / 2.0;
	}

	@Test
	void openFieldPutsTheLineAheadAtEyeHeight() {
		LyricPlacer.Request r = look(0);
		LyricPlacer.Spot s = LyricPlacer.place(r, FLAT);
		assertFalse(s.fallback());
		assertTrue(s.z() > 4 && s.z() < 7, "about five blocks ahead: " + s.z());
		assertTrue(Math.abs(s.y() - EYE_Y) < 0.5, "near eye height: " + s.y());
	}

	@Test
	void linesStandBesideThePathSoWalkingPassesThem() {
		for (int side : new int[]{1, -1}) {
			LyricPlacer.Request r = look(0, side);
			LyricPlacer.Spot s = LyricPlacer.place(r, FLAT);
			double offset = s.x() - 0.5; // looking along +Z, screen-right is -X
			assertTrue(side > 0 ? offset < 0 : offset > 0, "on the requested side " + side + ": " + offset);
			double nearEdge = Math.abs(offset) - halfWidth(s, r);
			assertTrue(nearEdge >= 0.6, "path stays free: near edge at " + nearEdge);
		}
	}

	@Test
	void narrowCorridorUsesTheOtherSideOrTheMiddle() {
		// wall on the right (x <= -1) and a 3 wide corridor
		BlockView corridor = (x, y, z) -> y <= 63 || x <= -1 || x >= 3;
		LyricPlacer.Request r = look(0, 1);
		LyricPlacer.Spot s = LyricPlacer.place(r, corridor);
		assertFalse(s.fallback());
		assertTrue(LyricPlacer.fits(s, r.widthPx(), r.heightPx(), 0.5, EYE_Y, 0.5, corridor));
	}

	@Test
	void lookingAtTheFloorNeverPutsTextIntoIt() {
		for (double pitch : new double[]{30, 60, 89}) {
			LyricPlacer.Request r = look(pitch);
			LyricPlacer.Spot s = LyricPlacer.place(r, FLAT);
			assertTrue(bottom(s, r) > 64.0, "above the grass at pitch " + pitch + ": " + bottom(s, r));
			assertTrue(s.z() > 1.5, "still in front at pitch " + pitch);
		}
	}

	@Test
	void sizeGrowsWithDistanceSoTheLineLooksTheSame() {
		assertTrue(LyricPlacer.scaleFor(8, 1f) > LyricPlacer.scaleFor(4, 1f));
		assertTrue(Math.abs(LyricPlacer.scaleFor(5, 1f) - 0.031f) < 0.001f);
	}

	@Test
	void wallInFrontKeepsTheLineOnThisSide() {
		BlockView wall = (x, y, z) -> y <= 63 || z == 3;
		LyricPlacer.Request r = look(0);
		LyricPlacer.Spot s = LyricPlacer.place(r, wall);
		assertFalse(s.fallback());
		assertTrue(s.z() < 3, "in front of the wall: " + s.z());
		assertTrue(LyricPlacer.clearLine(0.5, EYE_Y, 0.5, s.x(), s.y(), s.z(), wall));
	}

	@Test
	void treeTrunkAheadIsAvoided() {
		BlockView trunk = (x, y, z) -> y <= 63 || (x == 0 && z == 5 && y <= 70);
		LyricPlacer.Request r = look(0);
		LyricPlacer.Spot s = LyricPlacer.place(r, trunk);
		assertFalse(s.fallback());
		assertTrue(LyricPlacer.fits(s, r.widthPx(), r.heightPx(), 0.5, EYE_Y, 0.5, trunk), "free and visible");
	}

	@Test
	void lowCaveStillFindsRoom() {
		BlockView cave = (x, y, z) -> y <= 63 || y >= 67;
		LyricPlacer.Request r = look(0);
		LyricPlacer.Spot s = LyricPlacer.place(r, cave);
		assertFalse(s.fallback());
		double half = r.heightPx() * s.scale() / 2.0;
		assertTrue(s.y() - half > 64 && s.y() + half < 67, "between floor and ceiling");
	}

	@Test
	void fullyEnclosedFallsBackCloseToTheCamera() {
		BlockView buried = (x, y, z) -> !(x == 0 && z == 0 && (y == 64 || y == 65));
		LyricPlacer.Spot s = LyricPlacer.place(look(0), buried);
		assertTrue(s.fallback());
	}

	@Test
	void clearLineSeesBlocksInBetween() {
		BlockView one = (x, y, z) -> x == 2 && y == 0 && z == 0;
		assertFalse(LyricPlacer.clearLine(0.5, 0.5, 0.5, 4.5, 0.5, 0.5, one));
		assertTrue(LyricPlacer.clearLine(0.5, 1.5, 0.5, 4.5, 1.5, 0.5, one), "passes above the block");
		assertTrue(LyricPlacer.clearLine(0.5, 0.5, 0.5, 4.5, 0.5, 0.5, (x, y, z) -> false), "empty world");
	}
}
