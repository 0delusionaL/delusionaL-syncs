package dev.delusional.sync.core.lyrics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import dev.delusional.sync.core.json.Json;
import dev.delusional.sync.core.lyrics.parse.SpicyLyricsJson;

class SpicyLyricsJsonTest {
	@Test
	void syllableBodyWithWrapperAndAttribution() throws Exception {
		String json = """
				{"Body": {"Type": "Syllable", "StartTime": 7.357, "EndTime": 20.5, "SongWriters": ["A", "B"],
				 "source": "spicy_lyrics",
				 "UploadAttribution": {"Uploader": {"username": "up", "url": "https://u"}, "Maker": {"username": "mk", "url": "https://m"}},
				 "Content": [
				  {"Type": "Vocal", "OppositeAligned": false,
				   "Lead": {"StartTime": 7.357, "EndTime": 9.0, "Syllables": [
				     {"Text": "Hel", "IsPartOfWord": true, "StartTime": 7.357, "EndTime": 7.6},
				     {"Text": "lo", "IsPartOfWord": false, "StartTime": 7.6, "EndTime": 8.0},
				     {"Text": "there", "IsPartOfWord": false, "StartTime": 8.1, "EndTime": 9.0}]},
				   "Background": [{"StartTime": 8.5, "EndTime": 9.0, "Syllables": [{"Text": "ah", "IsPartOfWord": false, "StartTime": 8.5, "EndTime": 9.0}]}]},
				  {"Type": "Vocal", "OppositeAligned": true,
				   "Lead": {"StartTime": 10, "EndTime": 12, "Syllables": [{"Text": "Duet", "IsPartOfWord": false, "StartTime": 10, "EndTime": 12}]}}
				 ]}, "Status": 200, "Type": "object"}
				""";
		Lyrics lyrics = SpicyLyricsJson.parse(Json.parse(json));
		assertEquals(SyncType.WORD, lyrics.type());
		assertEquals(2, lyrics.lines().size());
		LyricLine first = lyrics.lines().get(0);
		assertEquals(7357, first.startMs());
		assertEquals("Hello there", first.text());
		assertEquals("ah", first.backgroundText());
		assertTrue(lyrics.lines().get(1).oppositeAligned());
		assertEquals("Spicy Lyrics (синк сообщества)", lyrics.sourceLabel());
		assertEquals("mk", lyrics.attribution().maker());
		assertEquals(2, lyrics.attribution().songwriters().size());
	}

	@Test
	void lineCoversAllItsWordsEvenIfItsOwnTimesAreOff() throws Exception {
		String json = """
				{"Type": "Syllable", "Content": [
				  {"Type": "Vocal", "Lead": {"StartTime": 70.0, "EndTime": 71.0, "Syllables": [
				     {"Text": "back", "IsPartOfWord": false, "StartTime": 69.4, "EndTime": 69.9},
				     {"Text": "again", "IsPartOfWord": false, "StartTime": 70.0, "EndTime": 72.5}]}}]}
				""";
		LyricLine line = SpicyLyricsJson.parse(Json.parse(json)).lines().get(0);
		assertEquals(69400, line.startMs(), "starts with its first word");
		assertEquals(72500, line.endMs(), "ends with its last word");
	}

	@Test
	void lineAndStaticBodies() throws Exception {
		Lyrics line = SpicyLyricsJson.parse(Json.parse("""
				{"Type": "Line", "source": "apple_music", "Content": [
				 {"Type": "Vocal", "Text": "One", "StartTime": 1.0, "EndTime": 2.0, "OppositeAligned": false},
				 {"Type": "Vocal", "Text": "Two", "StartTime": 2.0, "EndTime": 3.0, "OppositeAligned": false}]}
				"""));
		assertEquals(SyncType.LINE, line.type());
		assertEquals("Apple Music", line.sourceLabel());
		assertEquals(2000, line.lines().get(1).startMs());

		Lyrics stat = SpicyLyricsJson.parse(Json.parse("{\"Type\":\"Static\",\"Lines\":[{\"Text\":\"a\"},{\"Text\":\"b\"}]}"));
		assertEquals(SyncType.STATIC, stat.type());
		assertEquals(2, stat.lines().size());
	}

	@Test
	void garbageGivesEmpty() throws Exception {
		assertTrue(SpicyLyricsJson.parse(Json.parse("{\"Body\": 5}")).isEmpty());
		assertTrue(SpicyLyricsJson.parse(null).isEmpty());
	}
}
