package dev.delusional.sync.core.provider;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.function.Supplier;

import dev.delusional.sync.core.json.Json;
import dev.delusional.sync.core.lyrics.Lyrics;
import dev.delusional.sync.core.lyrics.parse.SpicyLyricsJson;

/**
 * Spicy Lyrics developer API (developers.spicylyrics.org). The API itself decides whether the sync comes
 * from the community, Apple Music or Spotify; the {@code source} field tells which one answered.
 */
public final class SpicyLyricsProvider implements LyricsProvider {
	public static final String ID = "spicy";
	private static final String BASE = "https://api.spicylyrics.org/v1";

	private final HttpTransport http;
	private final Supplier<String> apiKey;

	public SpicyLyricsProvider(HttpTransport http, Supplier<String> apiKey) {
		this.http = http;
		this.apiKey = apiKey;
	}

	@Override
	public String id() {
		return ID;
	}

	@Override
	public String displayName() {
		return "Spicy Lyrics";
	}

	@Override
	public Lyrics fetch(TrackInfo track) throws Exception {
		String key = apiKey.get();
		if (key == null || key.isBlank()) {
			throw new ProviderException("нет ключа — вставь его во вкладке «Источники»");
		}
		Map<String, String> headers = Map.of("Authorization", "Bearer " + key.trim(), "Accept", "application/json");
		String id = track.hasSpotifyId() ? track.spotifyId() : search(track, headers);
		if (id == null) {
			return null;
		}
		HttpResult result = http.send(HttpRequestSpec.get(BASE + "/lyrics/" + enc(id), headers));
		check(result);
		if (result.status() == 404) {
			return null;
		}
		Object json = Json.parseOrNull(result.body());
		Object innerStatus = Json.get(json, "Status");
		if (innerStatus != null && Json.asDouble(innerStatus, 200) == 404) {
			return null;
		}
		Lyrics lyrics = SpicyLyricsJson.parse(json);
		if (lyrics.isEmpty()) {
			return null;
		}
		String source = lyrics.sourceLabel() == null ? "Spicy Lyrics" : lyrics.sourceLabel();
		return lyrics.withProvider(ID, displayName(), source);
	}

	private String search(TrackInfo track, Map<String, String> headers) throws Exception {
		if (track.title() == null || track.title().isBlank()) {
			return null;
		}
		StringBuilder url = new StringBuilder(BASE + "/tracks/search?title=").append(enc(track.title()));
		if (track.artist() != null && !track.artist().isBlank()) {
			url.append("&artist=").append(enc(track.artist()));
		}
		if (track.durationMs() > 0) {
			url.append("&duration=").append(String.format(java.util.Locale.ROOT, "%.3f", track.durationMs() / 1000.0));
		}
		HttpResult result = http.send(HttpRequestSpec.get(url.toString(), headers));
		check(result);
		if (!result.ok()) {
			return null;
		}
		Object json = Json.parseOrNull(result.body());
		Object body = Json.get(json, "Body");
		for (Object hit : Json.arr(Json.get(body == null ? json : body, "results"))) {
			String id = Json.str(hit, "id");
			if (id != null && !id.isBlank()) {
				return id;
			}
		}
		return null;
	}

	private static void check(HttpResult result) throws ProviderException {
		int s = result.status();
		if (s == 401 || s == 403) {
			throw new ProviderException("ключ не подходит (" + s + ")");
		}
		if (s == 429) {
			throw new ProviderException("лимит запросов, попробую позже");
		}
		if (s >= 500) {
			throw new ProviderException("сервер недоступен (" + s + ")");
		}
	}

	private static String enc(String s) {
		return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20");
	}
}
