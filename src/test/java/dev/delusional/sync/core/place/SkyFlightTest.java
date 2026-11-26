package dev.delusional.sync.core.place;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SkyFlightTest {
	@Test
	void appearsAboveTheViewAndRises() {
		SkyFlight.Flight f = SkyFlight.plan(0f, 0f, 0f);
		assertEquals(7.0, Math.toDegrees(f.startElevation()), 0.01);
		assertEquals(27.0, Math.toDegrees(f.endElevation()), 0.01);
	}

	@Test
	void lookingAtTheGroundStillShowsTheLine() {
		SkyFlight.Flight f = SkyFlight.plan(0f, (float) Math.toRadians(60), 0f);
		double viewCentre = -60;
		double start = Math.toDegrees(f.startElevation());
		assertTrue(Math.abs(start - viewCentre) < 36, "inside the view: " + start);
	}

	@Test
	void fliesTowardsYouAndGrowsLikeInTheVideo() {
		assertEquals(SkyFlight.START_DISTANCE, SkyFlight.distance(0f), 1e-9);
		assertEquals(SkyFlight.END_DISTANCE, SkyFlight.distance(1f), 1e-9);
		double growth = SkyFlight.distance(0f) / SkyFlight.distance(1f);
		assertTrue(growth > 1.6 && growth < 2.0, "about 1.8x bigger at the end: " + growth);
		assertTrue(SkyFlight.distance(1.3f) < SkyFlight.distance(1f), "keeps coming while it fades");
	}

	@Test
	void progressFollowsTheSong() {
		assertEquals(0f, SkyFlight.progress(500, 1000, 5000), 1e-6);
		assertEquals(0.5f, SkyFlight.progress(3000, 1000, 5000), 1e-6);
		assertEquals(SkyFlight.MAX_PROGRESS, SkyFlight.progress(60_000, 1000, 5000), 1e-6);
		assertEquals(0.5f, SkyFlight.progress(2100, 1000, 1500), 1e-6, "short lines fly for 2.2 s");
	}

	@Test
	void directionIsAUnitVector() {
		double[] d = SkyFlight.direction(0.3, 0.4);
		assertEquals(1.0, d[0] * d[0] + d[1] * d[1] + d[2] * d[2], 1e-9);
		assertTrue(d[1] > 0, "positive elevation points up");
	}
}
