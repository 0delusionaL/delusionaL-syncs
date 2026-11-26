package dev.delusional.sync.core.provider;

import java.io.IOException;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.delusional.sync.core.lyrics.Attribution;
import dev.delusional.sync.core.lyrics.Lyrics;
import dev.delusional.sync.core.lyrics.parse.TtmlParser;

/** AMLL TTML DB: community word-synced TTML lyrics (CC0), looked up by Spotify track id. */
public final class AmllDbProvider implements LyricsProvider {
	public static final String ID = "amll";
	private static final String RAW = "https://raw.githubusercontent.com/amll-dev/amll-ttml-db/main/spotify-lyrics/";
	private static final String MIRROR = "https://cdn.jsdelivr.net/gh/amll-dev/amll-ttml-db@main/spotify-lyrics/";
	private static final Pattern AUTHOR = Pattern.compile("key=\"ttmlAuthorGithubLogin\"\\s+value=\"([^\"]+)\"");

	private final HttpTransport http;

	public AmllDbProvider(HttpTransport http) {
		this.http = http;
	}

	@Override
	public String id() {
		return ID;
	}

	@Override
	public String displayName() {
		return "AMLL TTML DB";
	}

	@Override
	public Lyrics fetch(TrackInfo track) throws Exception {
		if (!track.hasSpotifyId()) {
			return null;
		}
		HttpResult result;
		try {
			result = http.send(HttpRequestSpec.get(RAW + track.spotifyId() + ".ttml", Map.of()));
			if (result.status() >= 500 || result.status() == 429) {
				result = http.send(HttpRequestSpec.get(MIRROR + track.spotifyId() + ".ttml", Map.of()));
			}
		} catch (IOException e) {
			result = http.send(HttpRequestSpec.get(MIRROR + track.spotifyId() + ".ttml", Map.of()));
		}
		if (result.status() == 404) {
			return null;
		}
		if (!result.ok()) {
			throw new ProviderException("ответ " + result.status());
		}
		Lyrics lyrics = TtmlParser.parse(result.body());
		if (lyrics.isEmpty()) {
			return null;
		}
		Matcher m = AUTHOR.matcher(result.body());
		Attribution attribution = m.find()
				? new Attribution(null, null, "@" + m.group(1), "https://github.com/" + m.group(1), java.util.List.of())
				: Attribution.NONE;
		return lyrics.withProvider(ID, displayName(), "сообщество AMLL").withAttribution(attribution);
	}
}
