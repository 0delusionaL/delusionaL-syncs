package dev.delusional.sync.core.provider;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Function;

import dev.delusional.sync.core.lyrics.Lyrics;
import dev.delusional.sync.core.lyrics.parse.SpotifyLyricsJson;

/** Spotify's own lyrics (Musixmatch), fetched inside the Spotify app by the Spicetify plugin. */
public final class SpotifyPluginProvider implements LyricsProvider {
	public static final String ID = "spotify";

	private final Function<String, CompletableFuture<Object>> requester;
	private final long timeoutMs;

	/**
	 * @param requester asks the plugin for the color-lyrics JSON of a Spotify track id; returns {@code null}
	 *                  when the plugin is not connected
	 */
	public SpotifyPluginProvider(Function<String, CompletableFuture<Object>> requester, long timeoutMs) {
		this.requester = requester;
		this.timeoutMs = timeoutMs;
	}

	@Override
	public String id() {
		return ID;
	}

	@Override
	public String displayName() {
		return "Spotify";
	}

	@Override
	public Lyrics fetch(TrackInfo track) throws Exception {
		if (!track.hasSpotifyId()) {
			return null;
		}
		CompletableFuture<Object> future = requester.apply(track.spotifyId());
		if (future == null) {
			throw new ProviderException("плагин Spicetify не подключён");
		}
		Object json;
		try {
			json = future.get(timeoutMs, TimeUnit.MILLISECONDS);
		} catch (TimeoutException e) {
			throw new ProviderException("плагин не ответил");
		}
		if (json == null) {
			return null;
		}
		Lyrics lyrics = SpotifyLyricsJson.parse(json);
		return lyrics.isEmpty() ? null : lyrics.withProvider(ID, displayName(), lyrics.sourceLabel());
	}
}
