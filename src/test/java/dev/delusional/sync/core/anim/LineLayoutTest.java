package dev.delusional.sync.core.anim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import dev.delusional.sync.core.lyrics.Syllable;

class LineLayoutTest {
	private static final WidthMeasurer SIX = s -> s.equals(" ") ? 4f : 6f * s.codePointCount(0, s.length());

	@Test
	void lettersAndSpacesAreLaidOutWithSpacing() {
		List<Syllable> syl = List.of(new Syllable("ab", 0, 100, false), new Syllable("cd", 100, 200, false));
		LineLayout layout = LineLayout.layout(syl, SIX, 1f, 1000f);
		// a(6)+1, b(6)+1, space(4)+1, c(6)+1, d(6) => 6+1+6+1+4+1+6+1+6 = 32
		assertEquals(32f, layout.width(), 0.001f);
		assertEquals(1, layout.rows());
		assertEquals(4, layout.glyphs().stream().filter(g -> !g.space()).count());
		LineLayout.Glyph c = layout.glyphs().stream().filter(g -> g.text().equals("c")).findFirst().orElseThrow();
		assertEquals(1, c.syllable());
		assertEquals(0, c.letter());
		assertEquals(2, c.letters());
	}

	@Test
	void wrapsAtWordBoundaries() {
		List<Syllable> syl = List.of(new Syllable("aaaa", 0, 1, false), new Syllable("bbbb", 1, 2, false), new Syllable("cccc", 2, 3, false));
		LineLayout layout = LineLayout.layout(syl, SIX, 0f, 60f);
		assertEquals(2, layout.rows());
		assertTrue(layout.rowWidth(0) <= 60f);
	}

	@Test
	void joinedSyllablesHaveNoSpace() {
		List<Syllable> syl = List.of(new Syllable("Hel", 0, 1, true), new Syllable("lo", 1, 2, false));
		LineLayout layout = LineLayout.layout(syl, SIX, 0f, 1000f);
		assertEquals(30f, layout.width(), 0.001f);
	}
}
