package dev.delusional.sync.core.lyrics;

/**
 * One timed piece of a line.
 *
 * @param joinsNext true when the next syllable continues the same word (no space between them)
 */
public record Syllable(String text, long startMs, long endMs, boolean joinsNext) {
	public Syllable {
		text = text == null ? "" : text;
		if (endMs < startMs) {
			endMs = startMs;
		}
	}

	public long durationMs() {
		return endMs - startMs;
	}

	public Syllable withJoinsNext(boolean value) {
		return new Syllable(text, startMs, endMs, value);
	}

	public Syllable shifted(long deltaMs) {
		return new Syllable(text, startMs + deltaMs, endMs + deltaMs, joinsNext);
	}
}
