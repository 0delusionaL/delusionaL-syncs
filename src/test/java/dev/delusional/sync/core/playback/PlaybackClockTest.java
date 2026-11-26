package dev.delusional.sync.core.playback;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class PlaybackClockTest {
	private static PlaybackState state(String id, long pos, long sampledAt, boolean playing) {
		return new PlaybackState(id, "t", "a", "al", 180_000, pos, sampledAt, playing, 1.0, null, List.of(), "test");
	}

	@Test
	void interpolatesWhilePlayingAndHoldsWhenPaused() {
		PlaybackClock clock = new PlaybackClock();
		clock.update(state("x", 10_000, 1_000, true), 1_000);
		assertEquals(10_500, clock.positionMs(1_500));
		clock.update(state("x", 12_000, 3_000, false), 3_000);
		assertEquals(12_000, clock.positionMs(9_000));
	}

	@Test
	void snapsOnSeekAndTrackChange() {
		PlaybackClock clock = new PlaybackClock();
		clock.update(state("x", 10_000, 0, true), 0);
		clock.update(state("x", 60_000, 1_000, true), 1_000);
		assertEquals(60_000, clock.positionMs(1_000));
		clock.update(state("y", 0, 2_000, true), 2_000);
		assertEquals(100, clock.positionMs(2_100));
	}

	@Test
	void smallDriftIsEasedNotJumped() {
		PlaybackClock clock = new PlaybackClock();
		clock.update(state("x", 10_000, 0, true), 0);
		// the report says we are 120 ms ahead of our prediction
		clock.update(state("x", 11_120, 1_000, true), 1_000);
		long right = clock.positionMs(1_000);
		assertEquals(11_000, right, "keeps the old prediction at the moment of the update");
		long later = clock.positionMs(1_000 + PlaybackClock.SMOOTH_MS + 10);
		assertEquals(11_120 + PlaybackClock.SMOOTH_MS + 10, later, "converges to the reported position");
	}

	@Test
	void clampsToTrackLength() {
		PlaybackClock clock = new PlaybackClock();
		clock.update(state("x", 179_000, 0, true), 0);
		assertTrue(clock.positionMs(10_000) <= 180_000);
	}
}
