package dev.delusional.sync.core.anim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class GlyphAnimatorTest {
	private static GlyphAnimator.Visual at(AnimationStyle style, long t) {
		return GlyphAnimator.compute(style, 1f, true, 1000, 2000, 0, 3, t, GlyphAnimator.LineState.ACTIVE);
	}

	@Test
	void fillGoesFromUnsungToSung() {
		for (AnimationStyle style : AnimationStyle.values()) {
			assertEquals(0f, at(style, 500).fill(), 0.001f, style + " before");
			assertEquals(1f, at(style, 2500).fill(), 0.001f, style + " after");
		}
	}

	@Test
	void spicyLiftsAndGlowsWhileSinging() {
		GlyphAnimator.Visual mid = at(AnimationStyle.SPICY, 1800);
		assertTrue(mid.yOffset() < 0, "lifted up");
		assertTrue(mid.scale() > 1f, "slightly enlarged");
		assertTrue(at(AnimationStyle.SPICY, 1200).glow() > 0.5f, "glow early in the syllable");
	}

	@Test
	void toxiDipsDown() {
		GlyphAnimator.Visual v = at(AnimationStyle.TOXI, 1000 + 160);
		assertTrue(v.yOffset() > 0, "jumps down first");
	}

	@Test
	void simpleNeverMoves() {
		GlyphAnimator.Visual v = at(AnimationStyle.SIMPLE, 1500);
		assertEquals(0f, v.yOffset(), 0.0001f);
		assertEquals(1f, v.scale(), 0.0001f);
	}

	@Test
	void lineSyncLightsWholeLine() {
		GlyphAnimator.Visual v = GlyphAnimator.compute(AnimationStyle.SPICY, 1f, false, 1000, 5000, 0, 1, 1400, GlyphAnimator.LineState.ACTIVE);
		assertEquals(1f, v.fill(), 0.001f);
	}

	@Test
	void spicyRiseSpansTheWholeWord() {
		float early = at(AnimationStyle.SPICY, 1250).yOffset();
		float late = at(AnimationStyle.SPICY, 1750).yOffset();
		assertTrue(late < early, "keeps rising through the word: " + early + " -> " + late);
	}
}
