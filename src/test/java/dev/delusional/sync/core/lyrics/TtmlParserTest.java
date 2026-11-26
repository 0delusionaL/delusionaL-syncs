package dev.delusional.sync.core.lyrics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import dev.delusional.sync.core.lyrics.parse.TtmlParser;

class TtmlParserTest {
	private static final String WORD_TTML = """
			<tt xmlns="http://www.w3.org/ns/ttml" xmlns:ttm="http://www.w3.org/ns/ttml#metadata" xmlns:itunes="http://music.apple.com/lyric-ttml-internal">
			<head><metadata><ttm:agent type="person" xml:id="v1"/><ttm:agent type="person" xml:id="v2"/></metadata></head>
			<body dur="3:07.440"><div begin="1.000" end="3:07.440">
			<p begin="00:01.000" end="00:03.500" ttm:agent="v1" itunes:key="L1"><span begin="00:01.000" end="00:01.400">Hel</span><span begin="00:01.400" end="00:01.800">lo</span> <span begin="00:01.900" end="00:02.600">bright</span> <span begin="00:02.700" end="00:03.500">world,</span><span ttm:role="x-translation" xml:lang="ru">Привет, яркий мир</span><span ttm:role="x-bg" begin="00:03.000" end="00:03.400"><span begin="00:03.000" end="00:03.200">(ooh</span> <span begin="00:03.200" end="00:03.400">yeah)</span></span></p>
			<p begin="1:02.345" end="1:04" ttm:agent="v2"><span begin="1:02.345" end="1:03">Second</span> <span begin="1:03" end="1:04">voice</span></p>
			</div></body></tt>
			""";

	@Test
	void parsesWordsJoinsAndBackground() {
		Lyrics lyrics = TtmlParser.parse(WORD_TTML);
		assertEquals(SyncType.WORD, lyrics.type());
		assertEquals(2, lyrics.lines().size());
		LyricLine first = lyrics.lines().get(0);
		assertEquals(1000, first.startMs());
		assertEquals(3500, first.endMs());
		List<Syllable> lead = first.lead();
		assertEquals(4, lead.size());
		assertTrue(lead.get(0).joinsNext(), "Hel+lo is one word");
		assertFalse(lead.get(1).joinsNext(), "space after lo");
		assertEquals("Hello bright world,", first.text());
		assertEquals("ooh yeah", first.backgroundText());
		assertFalse(first.oppositeAligned());
	}

	@Test
	void parsesClockFormatsAndDuetSide() {
		LyricLine second = TtmlParser.parse(WORD_TTML).lines().get(1);
		assertEquals(62345, second.startMs());
		assertEquals(64000, second.endMs());
		assertTrue(second.oppositeAligned());
	}

	@Test
	void lineSyncedTtmlWithoutSpans() {
		String ttml = "<tt xmlns=\"http://www.w3.org/ns/ttml\"><body><div><p begin=\"5s\" end=\"7.5s\">Just a line</p>"
				+ "<p begin=\"00:00:08.000\" end=\"00:00:09.000\">Next one</p></div></body></tt>";
		Lyrics lyrics = TtmlParser.parse(ttml);
		assertEquals(SyncType.LINE, lyrics.type());
		assertEquals(5000, lyrics.lines().get(0).startMs());
		assertEquals(7500, lyrics.lines().get(0).endMs());
		assertEquals("Next one", lyrics.lines().get(1).text());
	}

	@Test
	void malformedInputGivesEmptyLyrics() {
		assertTrue(TtmlParser.parse("<tt><body><p begin=").isEmpty());
		assertTrue(TtmlParser.parse("<!DOCTYPE x [<!ENTITY e SYSTEM \"file:///etc/passwd\">]><tt>&e;</tt>").isEmpty());
	}
}
