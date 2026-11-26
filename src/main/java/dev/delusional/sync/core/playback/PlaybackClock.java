package dev.delusional.sync.core.playback;

/**
 * Turns the (irregular) playback reports into a smooth per-frame position. Small disagreements with a
 * new report are eased out over {@link #SMOOTH_MS} so the lyrics never stutter; seeks, pauses and track
 * changes snap immediately.
 */
public final class PlaybackClock {
	public static final long SNAP_MS = 400;
	public static final long SMOOTH_MS = 350;

	private PlaybackState state;
	private long correctionMs;
	private long correctionStartMs;
	private long lastUpdateMs;

	public synchronized void update(PlaybackState next, long nowMs) {
		long predicted = state == null ? 0 : positionMs(nowMs);
		boolean continuous = state != null && state.sameTrack(next) && state.playing() == next.playing() && next.playing();
		long actual = next.positionAt(nowMs);
		long diff = predicted - actual;
		if (continuous && Math.abs(diff) < SNAP_MS) {
			correctionMs = diff;
			correctionStartMs = nowMs;
		} else {
			correctionMs = 0;
		}
		state = next;
		lastUpdateMs = nowMs;
	}

	public synchronized long positionMs(long nowMs) {
		if (state == null) {
			return 0;
		}
		long raw = state.positionAt(nowMs);
		if (correctionMs != 0) {
			double left = 1.0 - (nowMs - correctionStartMs) / (double) SMOOTH_MS;
			if (left <= 0) {
				correctionMs = 0;
			} else {
				raw += Math.round(correctionMs * left);
			}
		}
		if (state.durationMs() > 0) {
			raw = Math.min(raw, state.durationMs());
		}
		return Math.max(0, raw);
	}

	public synchronized PlaybackState state() {
		return state;
	}

	public synchronized boolean isPlaying() {
		return state != null && state.playing();
	}

	public synchronized long lastUpdateMs() {
		return lastUpdateMs;
	}

	public synchronized void clear() {
		state = null;
		correctionMs = 0;
	}
}
