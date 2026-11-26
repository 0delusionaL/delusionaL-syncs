package dev.delusional.sync.core.anim;

import java.util.List;

import dev.delusional.sync.core.lyrics.LyricLine;
import dev.delusional.sync.core.lyrics.Lyrics;
import dev.delusional.sync.core.lyrics.SyncType;

/** Decides which line is "current" at a playback time, and whether lyrics should be visible at all. */
public final class LineFocus {
	/** Lines are shown this long before they start. */
	public static final long LEAD_IN_MS = 1200;
	/** Gaps longer than this hide the lyrics (instrumental parts). */
	public static final long LONG_GAP_MS = 4500;
	/** How long the last line lingers before a long gap hides it. */
	public static final long LINGER_MS = 1500;

	public record Focus(int index, boolean visible) {
	}

	private LineFocus() {
	}

	public static Focus at(Lyrics lyrics, long t, long durationMs) {
		List<LyricLine> lines = lyrics.lines();
		if (lines.isEmpty()) {
			return new Focus(0, false);
		}
		if (lyrics.type() == SyncType.STATIC) {
			int index = durationMs <= 0 ? 0 : (int) Math.min(lines.size() - 1, t * lines.size() / Math.max(1, durationMs));
			return new Focus(Math.max(0, index), true);
		}
		int last = -1;
		for (int i = 0; i < lines.size(); i++) {
			if (lines.get(i).startMs() <= t) {
				last = i;
			} else {
				break;
			}
		}
		if (last < 0) {
			return new Focus(0, lines.get(0).startMs() - t <= LEAD_IN_MS + 300);
		}
		LyricLine current = lines.get(last);
		if (t < current.endMs()) {
			return new Focus(last, true);
		}
		boolean hasNext = last + 1 < lines.size();
		long untilNext = hasNext ? lines.get(last + 1).startMs() - t : Long.MAX_VALUE;
		if (hasNext && untilNext <= LEAD_IN_MS) {
			return new Focus(last + 1, true);
		}
		boolean longGap = !hasNext || untilNext > LONG_GAP_MS;
		long sinceEnd = t - current.endMs();
		return new Focus(last, !(longGap && sinceEnd > LINGER_MS));
	}
}
