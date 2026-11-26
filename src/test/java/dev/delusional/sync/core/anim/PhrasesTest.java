package dev.delusional.sync.core.anim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import dev.delusional.sync.core.lyrics.LyricLine;
import dev.delusional.sync.core.lyrics.Syllable;

class PhrasesTest {
	private static LyricLine wordLine(String text) {
		List<Syllable> syllables = new ArrayList<>();
		long t = 1000;
		for (String w : text.split(" ")) {
			syllables.add(new Syllable(w, t, t + 300, false));
			t += 350;
		}
		return new LyricLine(1000, t, syllables, List.of(), false);
	}

	private static List<String> texts(List<Phrases.Phrase> phrases) {
		return phrases.stream().map(Phrases.Phrase::text).toList();
	}

	@Test
	void splitsLikeTheVideo() {
		assertEquals(List.of("You gotta say that", "you're sorry at the", "end of the night"),
				texts(Phrases.split(0, wordLine("You gotta say that you're sorry at the end of the night"), true)));
		assertEquals(List.of("Wake up in the", "mornin', everything's alright"),
				texts(Phrases.split(0, wordLine("Wake up in the mornin', everything's alright"), true)));
		assertEquals(List.of("At the end of the", "story, you're holdin' me tight"),
				texts(Phrases.split(0, wordLine("At the end of the story, you're holdin' me tight"), true)));
	}

	@Test
	void shortLineStaysWhole() {
		assertEquals(List.of("look into my eyes"), texts(Phrases.split(0, wordLine("look into my eyes"), true)));
	}

	@Test
	void syllablesOfOneWordStayTogether() {
		List<Syllable> s = List.of(new Syllable("Hel", 0, 100, true), new Syllable("lo", 100, 200, false),
				new Syllable("there", 200, 400, false));
		List<Phrases.Word> words = Phrases.words(s);
		assertEquals(2, words.size());
		assertEquals("Hello", words.get(0).text());
		assertEquals(0, words.get(0).startMs());
		assertEquals(200, words.get(0).endMs());
	}

	@Test
	void lineSyncedWordsGetSpreadOutTimes() {
		LyricLine line = new LyricLine(10_000, 14_000, List.of(new Syllable("one two three four five six", 10_000, 14_000, false)),
				List.of(), false);
		List<Phrases.Phrase> phrases = Phrases.split(0, line, false);
		assertEquals(2, phrases.size());
		assertEquals(10_000, phrases.get(0).startMs());
		assertTrue(phrases.get(1).startMs() > phrases.get(0).startMs());
		assertTrue(phrases.get(1).endMs() <= 14_000);
	}
}
