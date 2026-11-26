package dev.delusional.sync.core.lyrics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import dev.delusional.sync.core.lyrics.parse.LrcParser;

class LrcParserTest {
	@Test
	void lineSyncWithRepeatsAndGaps() {
		String lrc = """
				[ar:Someone]
				[00:12.00]First line
				[00:15.50][01:00.00]Chorus line
				[00:20.00]
				[00:25.123]After gap
				""";
		Lyrics lyrics = LrcParser.parse(lrc);
		assertEquals(SyncType.LINE, lyrics.type());
		assertEquals(4, lyrics.lines().size());
		assertEquals(12000, lyrics.lines().get(0).startMs());
		assertEquals(15500, lyrics.lines().get(0).endMs(), "ends where next starts");
		assertEquals(20000, lyrics.lines().get(1).endMs(), "empty timestamp closes the chorus line");
		assertEquals(25123, lyrics.lines().get(2).startMs());
		assertEquals("Chorus line", lyrics.lines().get(3).text());
		assertEquals(60000, lyrics.lines().get(3).startMs());
	}

	@Test
	void enhancedWordTimestamps() {
		String lrc = "[00:01.00]<00:01.00>Hel<00:01.40>lo <00:01.90>world<00:02.50>\n[00:03.00]<00:03.00>next";
		Lyrics lyrics = LrcParser.parse(lrc);
		assertEquals(SyncType.WORD, lyrics.type());
		LyricLine line = lyrics.lines().get(0);
		assertEquals(3, line.lead().size());
		assertTrue(line.lead().get(0).joinsNext());
		assertFalse(line.lead().get(1).joinsNext());
		assertEquals(1900, line.lead().get(2).startMs());
		assertEquals(2500, line.lead().get(2).endMs());
		assertEquals("Hello world", line.text());
	}

	@Test
	void offsetTagShiftsEarlier() {
		Lyrics lyrics = LrcParser.parse("[offset:+500]\n[00:10.00]Line");
		assertEquals(9500, lyrics.lines().get(0).startMs());
	}

	@Test
	void plainTextIsStatic() {
		Lyrics lyrics = LrcParser.parse("just\nwords");
		assertEquals(SyncType.STATIC, lyrics.type());
		assertEquals(2, lyrics.lines().size());
	}
}
