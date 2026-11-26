package dev.delusional.sync.core.anim;

import java.util.ArrayList;
import java.util.List;

import dev.delusional.sync.core.lyrics.LyricLine;
import dev.delusional.sync.core.lyrics.Lyrics;
import dev.delusional.sync.core.lyrics.Syllable;
import dev.delusional.sync.core.lyrics.SyncType;

/**
 * Splits lyric lines into short phrases, the way the "Show the Lyrics" look does: a line is cut into as few
 * pieces as possible with at most {@link #MAX_WORDS} words each, and the words are shared out evenly
 * (12 words → 4/4/4, 7 → 4/3, 10 → 5/5). Each phrase is placed in the world on its own.
 *
 * <p>Line-synced lyrics have no word times. Their words get estimated times spread over the line by
 * length, so phrases still appear one after another.
 */
public final class Phrases {
	public static final int MAX_WORDS = 5;
	/** Phrases longer than this many characters are split further. */
	public static final int MAX_CHARS = 34;
	/** Share of a line-synced line over which its words are spread. */
	static final float LINE_SPREAD = 0.85f;

	/** A word: one or more syllables (joined syllables form one word). */
	public record Word(List<Syllable> syllables, String text, long startMs, long endMs) {
	}

	public record Phrase(int line, List<Syllable> syllables, List<Word> words, long startMs, long endMs) {
		public String text() {
			return LyricLine.joinText(syllables);
		}
	}

	private Phrases() {
	}

	/** Groups syllables into words: a syllable with {@code joinsNext} continues into the next one. */
	public static List<Word> words(List<Syllable> syllables) {
		List<Word> out = new ArrayList<>();
		List<Syllable> current = new ArrayList<>();
		for (Syllable s : syllables) {
			current.add(s);
			if (!s.joinsNext()) {
				out.add(word(current));
				current = new ArrayList<>();
			}
		}
		if (!current.isEmpty()) {
			out.add(word(current));
		}
		return out;
	}

	private static Word word(List<Syllable> syllables) {
		StringBuilder sb = new StringBuilder();
		long start = Long.MAX_VALUE;
		long end = Long.MIN_VALUE;
		for (Syllable s : syllables) {
			sb.append(s.text());
			start = Math.min(start, s.startMs());
			end = Math.max(end, s.endMs());
		}
		return new Word(List.copyOf(syllables), sb.toString(), start, end);
	}

	/** All phrases of the lyrics, in order. Static lyrics have none. */
	public static List<Phrase> all(Lyrics lyrics) {
		List<Phrase> out = new ArrayList<>();
		if (lyrics == null || lyrics.type() == SyncType.STATIC) {
			return out;
		}
		boolean wordSync = lyrics.type() == SyncType.WORD;
		for (int i = 0; i < lyrics.lines().size(); i++) {
			out.addAll(split(i, lyrics.lines().get(i), wordSync));
		}
		return out;
	}

	public static List<Phrase> split(int lineIndex, LyricLine line, boolean wordSync) {
		List<Syllable> source = line.lead().isEmpty() ? line.background() : line.lead();
		if (!wordSync) {
			source = estimate(source, line.startMs(), line.endMs());
		}
		List<Word> words = words(source);
		if (words.isEmpty()) {
			return List.of();
		}
		int chars = 0;
		for (Word w : words) {
			chars += w.text().length() + 1;
		}
		int pieces = Math.max((words.size() + MAX_WORDS - 1) / MAX_WORDS, (chars + MAX_CHARS - 1) / MAX_CHARS);
		pieces = Math.max(1, Math.min(pieces, words.size()));
		List<Phrase> out = new ArrayList<>(pieces);
		int index = 0;
		for (int p = 0; p < pieces; p++) {
			int size = words.size() / pieces + (p < words.size() % pieces ? 1 : 0);
			List<Word> chunk = words.subList(index, index + size);
			index += size;
			List<Syllable> syllables = new ArrayList<>();
			for (Word w : chunk) {
				syllables.addAll(w.syllables());
			}
			// the last syllable of a phrase never joins into the next phrase
			Syllable last = syllables.get(syllables.size() - 1);
			syllables.set(syllables.size() - 1, last.withJoinsNext(false));
			out.add(new Phrase(lineIndex, List.copyOf(syllables), List.copyOf(chunk), chunk.get(0).startMs(),
					chunk.get(chunk.size() - 1).endMs()));
		}
		return out;
	}

	/** Gives the words of a line-synced line start/end times spread over the line by their length. */
	static List<Syllable> estimate(List<Syllable> syllables, long lineStart, long lineEnd) {
		List<Syllable> pieces = new ArrayList<>();
		for (Syllable s : syllables) {
			String[] parts = s.text().trim().split("\\s+");
			for (int i = 0; i < parts.length; i++) {
				if (!parts[i].isEmpty()) {
					pieces.add(new Syllable(parts[i], 0, 0, false));
				}
			}
		}
		int total = 0;
		for (Syllable s : pieces) {
			total += s.text().length() + 1;
		}
		long span = Math.max(1, (long) ((lineEnd - lineStart) * LINE_SPREAD));
		List<Syllable> out = new ArrayList<>(pieces.size());
		int before = 0;
		for (Syllable s : pieces) {
			int len = s.text().length() + 1;
			long start = lineStart + span * before / Math.max(1, total);
			long end = lineStart + span * (before + len) / Math.max(1, total);
			out.add(new Syllable(s.text(), start, end, false));
			before += len;
		}
		return out;
	}
}
