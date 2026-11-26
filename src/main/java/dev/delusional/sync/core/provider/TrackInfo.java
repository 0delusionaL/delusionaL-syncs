package dev.delusional.sync.core.provider;

import java.util.Locale;

/** What we know about a track when looking up its lyrics. */
public record TrackInfo(String spotifyId, String title, String artist, String album, long durationMs) {
	public boolean hasSpotifyId() {
		return spotifyId != null && spotifyId.matches("[0-9A-Za-z]{10,32}");
	}

	public String cacheKey() {
		if (hasSpotifyId()) {
			return spotifyId;
		}
		return (String.valueOf(title) + "|" + artist).toLowerCase(Locale.ROOT);
	}
}
