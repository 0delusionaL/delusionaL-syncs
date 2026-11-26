package dev.delusional.sync.core.provider;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import dev.delusional.sync.core.json.Json;
import dev.delusional.sync.core.lyrics.Lyrics;
import dev.delusional.sync.core.lyrics.parse.LrcParser;

/** LRCLIB (lrclib.net): free, community line-synced lyrics, looked up by title/artist/duration. */
public final class LrcLibProvider implements LyricsProvider {
	public static final String ID = "lrclib";
	private static final String BASE = "https://lrclib.net/api";

	private final HttpTransport http;

	public LrcLibProvider(HttpTransport http) {
		this.http = http;
	}

	@Override
	public String id() {
		return ID;
	}

	@Override
	public String displayName() {
		return "LRCLIB";
	}

	@Override
	public Lyrics fetch(TrackInfo track) throws Exception {
		if (track.title() == null || track.title().isBlank() || track.artist() == null) {
			return null;
		}
		Map<String, String> headers = Map.of("Lrclib-Client", JdkHttpTransport.USER_AGENT);
		StringBuilder url = new StringBuilder(BASE + "/get?track_name=").append(enc(track.title()))
				.append("&artist_name=").append(enc(firstArtist(track.artist())));
		if (track.album() != null && !track.album().isBlank()) {
			url.append("&album_name=").append(enc(track.album()));
		}
		if (track.durationMs() > 0) {
			url.append("&duration=").append(Math.round(track.durationMs() / 1000.0));
		}
		HttpResult result = http.send(HttpRequestSpec.get(url.toString(), headers));
		Object entry = null;
		if (result.ok()) {
			entry = Json.parseOrNull(result.body());
		} else if (result.status() == 404) {
			entry = search(track, headers);
		} else if (result.status() >= 500 || result.status() == 429) {
			throw new ProviderException("сервер занят (" + result.status() + ")");
		}
		return entry == null ? null : toLyrics(entry);
	}

	private Object search(TrackInfo track, Map<String, String> headers) throws Exception {
		String url = BASE + "/search?track_name=" + enc(track.title()) + "&artist_name=" + enc(firstArtist(track.artist()));
		HttpResult result = http.send(HttpRequestSpec.get(url, headers));
		if (!result.ok()) {
			return null;
		}
		Object best = null;
		double bestScore = Double.MAX_VALUE;
		for (Object hit : Json.arr(Json.parseOrNull(result.body()))) {
			String synced = Json.str(hit, "syncedLyrics");
			if (synced == null || synced.isBlank()) {
				continue;
			}
			double diff = track.durationMs() > 0 ? Math.abs(Json.num(hit, "duration", 0) - track.durationMs() / 1000.0) : 0;
			if (diff <= 4 && diff < bestScore) {
				bestScore = diff;
				best = hit;
			}
		}
		return best;
	}

	private Lyrics toLyrics(Object entry) {
		if (Json.bool(entry, "instrumental", false)) {
			return null;
		}
		String synced = Json.str(entry, "syncedLyrics");
		Lyrics lyrics = null;
		if (synced != null && !synced.isBlank()) {
			lyrics = LrcParser.parse(synced);
		}
		if (lyrics == null || lyrics.isEmpty()) {
			String plain = Json.str(entry, "plainLyrics");
			lyrics = plain == null ? null : LrcParser.parse(plain);
		}
		return lyrics == null || lyrics.isEmpty() ? null : lyrics.withProvider(ID, displayName(), "LRCLIB");
	}

	private static String firstArtist(String artist) {
		int comma = artist.indexOf(", ");
		return comma > 0 ? artist.substring(0, comma) : artist;
	}

	private static String enc(String s) {
		return URLEncoder.encode(s, StandardCharsets.UTF_8);
	}
}
