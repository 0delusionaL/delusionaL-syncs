package dev.delusional.sync.core.lyrics.parse;

import java.util.ArrayList;
import java.util.List;

import dev.delusional.sync.core.json.Json;
import dev.delusional.sync.core.lyrics.Attribution;
import dev.delusional.sync.core.lyrics.LyricLine;
import dev.delusional.sync.core.lyrics.Lyrics;
import dev.delusional.sync.core.lyrics.Syllable;
import dev.delusional.sync.core.lyrics.SyncType;

/** Reads Spicy Lyrics API bodies ({@code Syllable}, {@code Line}, {@code Static}); times are in seconds. */
public final class SpicyLyricsJson {
	private SpicyLyricsJson() {
	}

	public static Lyrics parse(Object root) {
		try {
			return parseUnsafe(root);
		} catch (RuntimeException e) {
			return Lyrics.of(SyncType.STATIC, List.of());
		}
	}

	private static Lyrics parseUnsafe(Object root) {
		Object body = Json.get(root, "Body");
		if (body == null || Json.obj(body) == null) {
			body = root;
		}
		if (Json.obj(body) == null) {
			return Lyrics.of(SyncType.STATIC, List.of());
		}
		String type = String.valueOf(Json.str(body, "Type"));
		List<LyricLine> lines = new ArrayList<>();
		SyncType syncType;
		switch (type) {
			case "Syllable" -> {
				syncType = SyncType.WORD;
				for (Object vocal : Json.arr(Json.get(body, "Content"))) {
					Object lead = Json.get(vocal, "Lead");
					List<Syllable> leadSyllables = syllables(Json.get(lead, "Syllables"));
					List<Syllable> bg = new ArrayList<>();
					for (Object group : Json.arr(Json.get(vocal, "Background"))) {
						bg.addAll(syllables(Json.get(group, "Syllables")));
					}
					if (leadSyllables.isEmpty() && bg.isEmpty()) {
						continue;
					}
					// The line spans all of its words even if Lead.StartTime/EndTime say otherwise, so no word is
					// sung before its line is shown.
					long first = Long.MAX_VALUE;
					long end = ms(Json.get(lead, "EndTime"), -1);
					for (Syllable s : leadSyllables) {
						first = Math.min(first, s.startMs());
						end = Math.max(end, s.endMs());
					}
					for (Syllable s : bg) {
						first = Math.min(first, s.startMs());
						end = Math.max(end, s.endMs());
					}
					long start = Math.min(ms(Json.get(lead, "StartTime"), first), first);
					lines.add(new LyricLine(start, end, leadSyllables, bg, Json.bool(vocal, "OppositeAligned", false)));
				}
			}
			case "Line" -> {
				syncType = SyncType.LINE;
				for (Object vocal : Json.arr(Json.get(body, "Content"))) {
					String text = Json.str(vocal, "Text");
					if (text == null || text.isBlank()) {
						continue;
					}
					long start = ms(Json.get(vocal, "StartTime"), 0);
					long end = ms(Json.get(vocal, "EndTime"), start);
					lines.add(new LyricLine(start, end, List.of(new Syllable(text.strip(), start, end, false)), List.of(),
							Json.bool(vocal, "OppositeAligned", false)));
				}
			}
			case "Static" -> {
				syncType = SyncType.STATIC;
				for (Object line : Json.arr(Json.get(body, "Lines"))) {
					String text = Json.str(line, "Text");
					if (text != null && !text.isBlank()) {
						lines.add(new LyricLine(0, 0, List.of(new Syllable(text.strip(), 0, 0, false)), List.of(), false));
					}
				}
			}
			default -> {
				return Lyrics.of(SyncType.STATIC, List.of());
			}
		}
		List<LyricLine> normalized = syncType == SyncType.STATIC ? lines : Lyrics.normalize(lines, 8000);
		return new Lyrics(syncType, normalized, null, null, sourceLabel(Json.str(body, "source")), attribution(body));
	}

	private static List<Syllable> syllables(Object array) {
		List<Syllable> out = new ArrayList<>();
		for (Object s : Json.arr(array)) {
			String text = Json.str(s, "Text");
			if (text == null || text.isBlank()) {
				continue;
			}
			long start = ms(Json.get(s, "StartTime"), -1);
			if (start < 0) {
				continue;
			}
			long end = ms(Json.get(s, "EndTime"), start);
			out.add(new Syllable(text.strip(), start, end, Json.bool(s, "IsPartOfWord", false)));
		}
		if (!out.isEmpty()) {
			out.set(out.size() - 1, out.get(out.size() - 1).withJoinsNext(false));
		}
		return out;
	}

	private static long ms(Object seconds, long fallback) {
		double value = Json.asDouble(seconds, Double.NaN);
		return Double.isNaN(value) ? fallback : Math.round(value * 1000.0);
	}

	private static Attribution attribution(Object body) {
		Object upload = Json.get(body, "UploadAttribution");
		Object uploader = Json.get(upload, "Uploader");
		Object maker = Json.get(upload, "Maker");
		List<String> writers = new ArrayList<>();
		for (Object w : Json.arr(Json.get(body, "SongWriters"))) {
			if (w != null) {
				writers.add(w.toString());
			}
		}
		return new Attribution(Json.str(uploader, "username"), Json.str(uploader, "url"), Json.str(maker, "username"),
				Json.str(maker, "url"), writers);
	}

	/** Human readable origin of the sync for the credit line. */
	public static String sourceLabel(String source) {
		if (source == null || source.isBlank()) {
			return null;
		}
		return switch (source.toLowerCase(java.util.Locale.ROOT)) {
			case "spicy_lyrics", "community", "spicy" -> "Spicy Lyrics (синк сообщества)";
			case "apple_music", "applemusic", "apple" -> "Apple Music";
			case "spotify", "musixmatch" -> "Spotify (Musixmatch)";
			default -> source;
		};
	}
}
