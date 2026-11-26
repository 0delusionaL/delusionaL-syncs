package dev.delusional.sync.core.anim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import dev.delusional.sync.core.lyrics.LyricLine;
import dev.delusional.sync.core.lyrics.Lyrics;
import dev.delusional.sync.core.lyrics.Syllable;
import dev.delusional.sync.core.lyrics.SyncType;

class LineFocusTest {
	private static LyricLine line(long start, long end) {
		return new LyricLine(start, end, List.of(new Syllable("x", start, end, false)), List.of(), false);
	}

	private static final Lyrics LYRICS = Lyrics.of(SyncType.LINE, List.of(
			line(5_000, 8_000), line(8_500, 11_000), line(10_000, 12_000), line(30_000, 33_000)));

	@Test
	void showsFirstLineShortlyBeforeItStarts() {
		assertFalse(LineFocus.at(LYRICS, 1_000, 200_000).visible());
		LineFocus.Focus f = LineFocus.at(LYRICS, 4_000, 200_000);
		assertTrue(f.visible());
		assertEquals(0, f.index());
	}

	@Test
	void shortGapJumpsToNextLine() {
		assertEquals(0, LineFocus.at(LYRICS, 7_000, 200_000).index());
		assertEquals(1, LineFocus.at(LYRICS, 8_100, 200_000).index(), "next line starts within 1.2 s");
	}

	@Test
	void overlappingLinesFocusTheLatestStart() {
		assertEquals(2, LineFocus.at(LYRICS, 10_500, 200_000).index());
	}

	@Test
	void longInstrumentalGapHidesTheLyrics() {
		assertTrue(LineFocus.at(LYRICS, 12_500, 200_000).visible(), "just ended");
		assertFalse(LineFocus.at(LYRICS, 20_000, 200_000).visible(), "mid instrumental");
		LineFocus.Focus soon = LineFocus.at(LYRICS, 29_200, 200_000);
		assertTrue(soon.visible());
		assertEquals(3, soon.index());
	}

	@Test
	void staticLyricsAreSpreadOverTheSong() {
		Lyrics stat = Lyrics.of(SyncType.STATIC, List.of(line(0, 0), line(0, 0), line(0, 0), line(0, 0)));
		assertEquals(0, LineFocus.at(stat, 10_000, 100_000).index());
		assertEquals(2, LineFocus.at(stat, 60_000, 100_000).index());
		assertEquals(3, LineFocus.at(stat, 100_000, 100_000).index());
	}
}
