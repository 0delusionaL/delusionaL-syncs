package dev.delusional.sync.core.lyrics;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import dev.delusional.sync.core.json.Json;
import dev.delusional.sync.core.lyrics.parse.SpotifyLyricsJson;

class SpotifyLyricsJsonTest {
	@Test
	void lineSyncedColorLyrics() throws Exception {
		String json = """
				{"lyrics": {"syncType": "LINE_SYNCED", "providerDisplayName": "Musixmatch", "lines": [
				  {"startTimeMs": "960", "words": "First", "syllables": [], "endTimeMs": "0"},
				  {"startTimeMs": "4000", "words": "♪", "syllables": [], "endTimeMs": "0"},
				  {"startTimeMs": "6000", "words": "Second", "syllables": [], "endTimeMs": "0"},
				  {"startTimeMs": "9000", "words": "", "syllables": [], "endTimeMs": "0"}]}}
				""";
		Lyrics lyrics = SpotifyLyricsJson.parse(Json.parse(json));
		assertEquals(SyncType.LINE, lyrics.type());
		assertEquals(2, lyrics.lines().size());
		assertEquals(960, lyrics.lines().get(0).startMs());
		assertEquals(4000, lyrics.lines().get(0).endMs(), "instrumental marker ends previous line");
		assertEquals(9000, lyrics.lines().get(1).endMs());
		assertEquals("Spotify (Musixmatch)", lyrics.sourceLabel());
	}

	@Test
	void unsyncedBecomesStatic() throws Exception {
		Lyrics lyrics = SpotifyLyricsJson.parse(Json.parse("{\"lyrics\":{\"syncType\":\"UNSYNCED\",\"lines\":[{\"startTimeMs\":\"0\",\"words\":\"a\"}]}}"));
		assertEquals(SyncType.STATIC, lyrics.type());
	}
}
