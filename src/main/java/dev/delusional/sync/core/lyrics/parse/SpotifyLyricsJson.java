package dev.delusional.sync.core.lyrics.parse;

import java.util.ArrayList;
import java.util.List;

import dev.delusional.sync.core.json.Json;
import dev.delusional.sync.core.lyrics.LyricLine;
import dev.delusional.sync.core.lyrics.Lyrics;
import dev.delusional.sync.core.lyrics.Syllable;
import dev.delusional.sync.core.lyrics.SyncType;

/** Reads Spotify's own "color-lyrics" JSON (delivered by the Spicetify plugin). */
public final class SpotifyLyricsJson {
	private SpotifyLyricsJson() {
	}

	public static Lyrics parse(Object root) {
		try {
			return parseUnsafe(root);
		} catch (RuntimeException e) {
			return Lyrics.of(SyncType.STATIC, List.of());
		}
	}

	private static Lyrics parseUnsafe(Object root) {
		Object lyrics = Json.get(root, "lyrics");
		if (lyrics == null) {
			lyrics = root;
		}
		String syncType = String.valueOf(Json.str(lyrics, "syncType"));
		String provider = Json.str(lyrics, "providerDisplayName");
		String label = provider == null || provider.isBlank() ? "Spotify" : "Spotify (" + provider + ")";
		List<Object> raw = Json.arr(Json.get(lyrics, "lines"));

		if (!syncType.contains("SYNCED") || syncType.equals("UNSYNCED")) {
			List<LyricLine> lines = new ArrayList<>();
			for (Object line : raw) {
				String text = clean(Json.str(line, "words"));
				if (!text.isEmpty()) {
					lines.add(new LyricLine(0, 0, List.of(new Syllable(text, 0, 0, false)), List.of(), false));
				}
			}
			return new Lyrics(SyncType.STATIC, lines, null, null, label, null);
		}

		// Spotify marks instrumental gaps with "♪" or empty lines: they end the previous line.
		List<LyricLine> lines = new ArrayList<>();
		for (int i = 0; i < raw.size(); i++) {
			Object line = raw.get(i);
			String text = clean(Json.str(line, "words"));
			if (text.isEmpty()) {
				continue;
			}
			long start = Math.round(Json.num(line, "startTimeMs", 0));
			long end = Math.round(Json.num(line, "endTimeMs", 0));
			if (end <= start) {
				end = start;
				for (int j = i + 1; j < raw.size(); j++) {
					long next = Math.round(Json.num(raw.get(j), "startTimeMs", 0));
					if (next > start) {
						end = next;
						break;
					}
				}
			}
			lines.add(new LyricLine(start, end, List.of(new Syllable(text, start, end, false)), List.of(), false));
		}
		return new Lyrics(SyncType.LINE, Lyrics.normalize(lines, 8000), null, null, label, null);
	}

	private static String clean(String text) {
		if (text == null) {
			return "";
		}
		String t = text.strip();
		return t.equals("♪") || t.equals("…") ? "" : t;
	}
}
