package dev.delusional.sync.core.provider;

import dev.delusional.sync.core.lyrics.Lyrics;

/** A source of lyrics. Implementations are called from a background thread. */
public interface LyricsProvider {
	String id();

	String displayName();

	/**
	 * @return the lyrics, or {@code null} when this provider has none for the track
	 * @throws ProviderException with a short Russian message for the user (bad key, outage, ...)
	 */
	Lyrics fetch(TrackInfo track) throws Exception;
}
