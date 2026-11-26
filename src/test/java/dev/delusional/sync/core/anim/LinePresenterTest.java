package dev.delusional.sync.core.anim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import dev.delusional.sync.core.lyrics.LyricLine;
import dev.delusional.sync.core.lyrics.Syllable;
import dev.delusional.sync.core.lyrics.SyncType;

class LinePresenterTest {
	private static final WidthMeasurer SIX = text -> 6f;

	private static LinePresenter presenter(List<Syllable> syllables, SyncType type, long start, long end) {
		LyricLine line = new LyricLine(start, end, syllables, List.of(), false);
		LineLayout layout = LineLayout.layout(syllables, SIX, 0f, 400f);
		return new LinePresenter(line, syllables, layout, type, 0);
	}

	/** Runs frames at 60 fps from {@code fromMs} to {@code toMs} (wall clock == song time). */
	private static void play(LinePresenter p, long fromMs, long toMs) {
		for (long t = fromMs; t <= toMs; t += 16) {
			p.update(t, t, 0.016f, AnimationStyle.SPICY, 1f);
		}
	}

	@Test
	void lettersAppearOneAfterAnother() {
		LinePresenter p = presenter(List.of(new Syllable("hello", 2000, 3000, false)), SyncType.WORD, 2000, 3000);
		play(p, 0, 100);
		assertTrue(p.alpha[0] > p.alpha[4], "first letter ahead of the last");
		play(p, 116, 1200);
		for (int i = 0; i < 5; i++) {
			assertEquals(1f, p.alpha[i], 0.001f, "letter " + i + " fully shown");
		}
	}

	@Test
	void shortWordRisesSlowlyNotInAHop() {
		LinePresenter p = presenter(List.of(new Syllable("go", 1000, 1200, false)), SyncType.WORD, 1000, 1200);
		play(p, 0, 1000);
		float before = p.y[0];
		play(p, 1016, 1200);
		float atEnd = p.y[0];
		play(p, 1216, 3500);
		float settled = p.y[0];
		assertTrue(atEnd < before, "started rising");
		assertTrue(atEnd - settled > 0.4f, "still rising after a 200 ms word: " + atEnd + " vs " + settled);
		float rowCenter = -LinePresenter.ROW_HEIGHT / 2f + 4.5f;
		assertEquals(rowCenter - GlyphAnimator.SUNG_LIFT, settled, 0.15f, "rests slightly lifted");
	}

	@Test
	void lineSyncedLyricsDoNotPretendToKnowWords() {
		List<Syllable> words = List.of(new Syllable("look", 0, 0, false), new Syllable("into", 0, 0, false));
		LinePresenter p = presenter(words, SyncType.LINE, 1000, 4000);
		play(p, 500, 2500);
		float rowCenter = -LinePresenter.ROW_HEIGHT / 2f + 4.5f;
		for (int i = 0; i < p.y.length; i++) {
			if (p.alpha[i] > 0) {
				assertEquals(rowCenter, p.y[i], 0.01f, "no per-word lift");
				assertEquals(1f, p.fill[i], 0.001f, "whole line lit");
			}
		}
	}

	@Test
	void exitFadesOutAndFinishes() {
		LinePresenter p = presenter(List.of(new Syllable("bye", 0, 500, false)), SyncType.WORD, 0, 500);
		play(p, 0, 800);
		p.beginExit(800);
		play(p, 816, 800 + LinePresenter.EXIT_MS);
		assertTrue(p.alpha[0] < 0.02f);
		assertTrue(p.finished(800 + LinePresenter.EXIT_MS));
	}

	@Test
	void lineShownEarlyAfterAPauseStartsUnsungAndFillsWordByWord() {
		List<Syllable> words = List.of(new Syllable("one", 70000, 70600, false), new Syllable("two", 70600, 71400, false));
		LinePresenter p = presenter(words, SyncType.WORD, 70000, 71400);
		play(p, 68800, 69990);
		assertEquals(0f, p.fill[0], 0.001f, "nothing sung during the lead-in");
		play(p, 70006, 70300);
		assertTrue(p.fill[0] > 0f && p.fill[4] == 0f, "first word filling, second still waiting");
		play(p, 70316, 71500);
		assertEquals(1f, p.fill[4], 0.001f);
	}
}
