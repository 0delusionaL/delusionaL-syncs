package dev.delusional.sync.core.place;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class MotionTrackerTest {
	private static final double TICK = 0.05;

	/** Moves horizontally at {@code speed} blocks/s for {@code seconds}, starting from {@code x}. */
	private static double run(MotionTracker m, double x, double speed, double seconds) {
		int ticks = (int) Math.round(seconds / TICK);
		for (int i = 0; i < ticks; i++) {
			x += speed * TICK;
			m.tick(x, 64, 0, TICK);
		}
		return x;
	}

	@Test
	void minecartAtTopSpeedKeepsLyricsInTheWorld() {
		MotionTracker m = new MotionTracker();
		run(m, 0, MotionTracker.MINECART_SPEED, 6);
		assertFalse(m.following());
	}

	@Test
	void elytraFlightFollowsTheCamera() {
		MotionTracker m = new MotionTracker();
		run(m, 0, 25, 1.0);
		assertTrue(m.following());
	}

	@Test
	void horsesAreJudgedBySpeed() {
		MotionTracker fast = new MotionTracker();
		run(fast, 0, 12.5, 2);
		assertTrue(fast.following(), "fast horse");
		MotionTracker slow = new MotionTracker();
		run(slow, 0, 7.0, 4);
		assertFalse(slow.following(), "slow horse");
	}

	@Test
	void sprintJumpingDoesNotFollow() {
		MotionTracker m = new MotionTracker();
		double x = 0;
		double y = 64;
		double vy = 0;
		for (int i = 0; i < 200; i++) {
			if (y <= 64) {
				y = 64;
				vy = 0.42; // jump
			}
			x += 7.1 * TICK;
			y += vy;
			vy = (vy - 0.08) * 0.98;
			m.tick(x, y, 0, TICK);
		}
		assertFalse(m.following());
	}

	@Test
	void slowingDownReturnsToTheWorld() {
		MotionTracker m = new MotionTracker();
		double x = run(m, 0, 25, 1.0);
		assertTrue(m.following());
		x = run(m, x, 25, 0.5);
		run(m, x, 3, 2.5);
		assertFalse(m.following());
	}

	@Test
	void shortBurstDoesNotFlipTheMode() {
		MotionTracker m = new MotionTracker();
		double x = run(m, 0, 4, 1);
		x = run(m, x, 20, 0.15);
		run(m, x, 4, 1);
		assertFalse(m.following());
	}

	@Test
	void teleportIsReportedOnceAndNotCountedAsSpeed() {
		MotionTracker m = new MotionTracker();
		run(m, 0, 4, 1);
		m.tick(500, 64, 0, TICK);
		assertTrue(m.consumeTeleport());
		assertFalse(m.consumeTeleport());
		assertFalse(m.following());
	}
}
