package dev.delusional.sync.core.lyrics.parse;

/** Parses the clock formats used by TTML/LRC files into milliseconds. */
public final class TimeParse {
	private TimeParse() {
	}

	/**
	 * Accepts {@code H:MM:SS.mmm}, {@code M:SS.mmm}, {@code SS.mmm}, {@code 12.5s}, {@code 1500ms}.
	 *
	 * @return milliseconds, or -1 when the value is not a time
	 */
	public static long parseClock(String raw) {
		if (raw == null) {
			return -1;
		}
		String s = raw.trim();
		if (s.isEmpty()) {
			return -1;
		}
		try {
			if (s.endsWith("ms")) {
				return Math.round(Double.parseDouble(s.substring(0, s.length() - 2)));
			}
			if (s.endsWith("s")) {
				return Math.round(Double.parseDouble(s.substring(0, s.length() - 1)) * 1000.0);
			}
			if (s.endsWith("m") && !s.contains(":")) {
				return Math.round(Double.parseDouble(s.substring(0, s.length() - 1)) * 60000.0);
			}
			String[] parts = s.split(":");
			if (parts.length > 3) {
				return -1;
			}
			double seconds = 0;
			for (String part : parts) {
				if (part.isEmpty()) {
					return -1;
				}
				seconds = seconds * 60.0 + Double.parseDouble(part);
			}
			if (seconds < 0 || Double.isNaN(seconds) || Double.isInfinite(seconds)) {
				return -1;
			}
			return Math.round(seconds * 1000.0);
		} catch (NumberFormatException e) {
			return -1;
		}
	}
}
