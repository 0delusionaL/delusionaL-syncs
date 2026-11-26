package dev.delusional.sync.core.lyrics;

import java.util.List;

/**
 * A line of lyrics. For line-synced lyrics {@code lead} holds a single syllable spanning the whole line.
 *
 * @param background backing vocals sung under the lead line (may be empty)
 * @param oppositeAligned second singer of a duet
 */
public record LyricLine(long startMs, long endMs, List<Syllable> lead, List<Syllable> background, boolean oppositeAligned) {
	public LyricLine {
		lead = lead == null ? List.of() : List.copyOf(lead);
		background = background == null ? List.of() : List.copyOf(background);
		if (endMs < startMs) {
			endMs = startMs;
		}
	}

	public String text() {
		return joinText(lead);
	}

	public String backgroundText() {
		return joinText(background);
	}

	public boolean isBlank() {
		return text().isBlank() && backgroundText().isBlank();
	}

	public boolean isActiveAt(long timeMs) {
		return timeMs >= startMs && timeMs < endMs;
	}

	public LyricLine withEnd(long newEnd) {
		return new LyricLine(startMs, newEnd, lead, background, oppositeAligned);
	}

	public LyricLine shifted(long deltaMs) {
		return new LyricLine(startMs + deltaMs, endMs + deltaMs,
				lead.stream().map(s -> s.shifted(deltaMs)).toList(),
				background.stream().map(s -> s.shifted(deltaMs)).toList(),
				oppositeAligned);
	}

	public static String joinText(List<Syllable> syllables) {
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < syllables.size(); i++) {
			Syllable s = syllables.get(i);
			sb.append(s.text());
			if (i < syllables.size() - 1 && !s.joinsNext()) {
				sb.append(' ');
			}
		}
		return sb.toString().trim();
	}
}
