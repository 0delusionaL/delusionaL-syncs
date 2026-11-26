package dev.delusional.sync.core.color;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SkyModelTest {
	@Test
	void noonIsNeutralDay() {
		SkyModel m = SkyModel.compute(90f, 0f, 0f);
		assertEquals(1f, m.daylight(), 0.05f);
		assertTrue(m.twilight() < 0.1f);
		assertTrue(m.sunY() > 0.95f);
	}

	@Test
	void sunsetIsWarm() {
		SkyModel m = SkyModel.compute(178f, 0f, 0f);
		assertTrue(m.twilight() > 0.6f);
		int tint = m.tintColor();
		assertTrue(((tint >> 16) & 0xFF) > (tint & 0xFF), "more red than blue");
	}

	@Test
	void midnightIsDarkAndBlue() {
		SkyModel m = SkyModel.compute(270f, 0f, 0f);
		assertTrue(m.daylight() < 0.1f);
		int tint = m.tintColor();
		assertTrue((tint & 0xFF) > ((tint >> 16) & 0xFF), "more blue than red");
	}

	@Test
	void rainRemovesSunGlint() {
		assertTrue(SkyModel.compute(90f, 1f, 0f).sunStrength() < SkyModel.compute(90f, 0f, 0f).sunStrength());
	}
}
