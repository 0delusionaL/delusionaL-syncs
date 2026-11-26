package dev.delusional.sync.core.anim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import dev.delusional.sync.core.lyrics.LyricLine;
import dev.delusional.sync.core.lyrics.Syllable;

class PhrasePresenterTest {
	private static PhrasePresenter presenter() {
		LyricLine line = new LyricLine(1000, 2500, List.of(new Syllable("end", 1000, 1400, false), new Syllable("of", 1500, 1800, false),
				new Syllable("night", 1900, 2500, false)), List.of(), false);
		Phrases.Phrase phrase = Phrases.split(0, line, true).get(0);
		LineLayout layout = LineLayout.layout(phrase.syllables(), text -> 6f, 0f, 400f);
		return new PhrasePresenter(phrase, layout, 42L);
	}

	@Test
	void wordsAppearOnlyWhenSung() {
		PhrasePresenter p = presenter();
		p.update(1200, 0, 1f);
		assertTrue(p.alpha[0] > 0f, "first word visible");
		assertEquals(0f, p.alpha[1], 0.0001f, "second not yet");
		assertEquals(0f, p.alpha[2], 0.0001f, "third not yet");
		p.update(1950, 0, 1f);
		assertTrue(p.alpha[1] > 0.99f && p.alpha[2] > 0f);
	}

	@Test
	void wordPopsFromBiggerAndSettles() {
		PhrasePresenter p = presenter();
		p.update(1010, 0, 1f);
		assertTrue(p.scale[0] > 1.2f, "starts bigger: " + p.scale[0]);
		p.update(1000 + PhrasePresenter.POP_MS + 10, 0, 1f);
		assertEquals(1f, p.scale[0], 0.001f);
	}

	@Test
	void freshColourCoolsDownAfterTheWord() {
		PhrasePresenter p = presenter();
		p.update(1300, 0, 1f);
		assertEquals(1f, p.fresh[0], 0.0001f, "fresh while sung");
		p.update(1400 + PhrasePresenter.COOL_MS / 2, 0, 1f);
		assertTrue(p.fresh[0] > 0.3f && p.fresh[0] < 0.7f, "cooling");
		p.update(1400 + PhrasePresenter.COOL_MS + 10, 0, 1f);
		assertEquals(0f, p.fresh[0], 0.0001f, "settled");
	}

	@Test
	void wordsHaveTheirOwnSmallTilt() {
		PhrasePresenter p = presenter();
		boolean differs = false;
		for (int w = 0; w < p.words(); w++) {
			assertTrue(Math.abs(p.tilt[w]) <= PhrasePresenter.MAX_TILT);
			differs |= Math.abs(p.tilt[w] - p.tilt[0]) > 1e-4;
		}
		assertTrue(differs);
		assertTrue(p.centerX[0] < p.centerX[1] && p.centerX[1] < p.centerX[2], "left to right");
	}

	@Test
	void exitFadesEverything() {
		PhrasePresenter p = presenter();
		p.update(3000, 0, 1f);
		p.beginExit(10_000);
		p.update(3000, 10_000 + PhrasePresenter.EXIT_MS, 1f);
		for (int w = 0; w < p.words(); w++) {
			assertTrue(p.alpha[w] < 0.01f);
		}
		assertTrue(p.finished(10_000 + PhrasePresenter.EXIT_MS));
	}
}
