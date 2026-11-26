package dev.delusional.sync.core.playback;

import java.util.List;

import dev.delusional.sync.core.provider.TrackInfo;

/**
 * Snapshot of what Spotify is playing.
 *
 * @param positionMs  playback position at {@code sampledAtMs} (wall clock, {@link System#currentTimeMillis()})
 * @param source      who reported it ({@code spicetify} or {@code spotify-api})
 */
public record PlaybackState(String trackId, String title, String artist, String album, long durationMs, long positionMs,
		long sampledAtMs, boolean playing, double speed, String coverUrl, List<TrackInfo> next, String source) {
	public PlaybackState {
		next = next == null ? List.of() : List.copyOf(next);
		speed = speed <= 0 || Double.isNaN(speed) ? 1.0 : speed;
	}

	public TrackInfo track() {
		return new TrackInfo(trackId, title, artist, album, durationMs);
	}

	public long positionAt(long nowMs) {
		long pos = positionMs;
		if (playing) {
			pos += Math.round(Math.max(0, nowMs - sampledAtMs) * speed);
		}
		if (durationMs > 0) {
			pos = Math.min(pos, durationMs);
		}
		return Math.max(0, pos);
	}

	public boolean sameTrack(PlaybackState other) {
		if (other == null) {
			return false;
		}
		if (trackId != null && other.trackId != null) {
			return trackId.equals(other.trackId);
		}
		return String.valueOf(title).equals(String.valueOf(other.title)) && String.valueOf(artist).equals(String.valueOf(other.artist));
	}
}
