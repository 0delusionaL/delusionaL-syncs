package dev.delusional.sync.core.lyrics.parse;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.delusional.sync.core.lyrics.LyricLine;
import dev.delusional.sync.core.lyrics.Lyrics;
import dev.delusional.sync.core.lyrics.Syllable;
import dev.delusional.sync.core.lyrics.SyncType;

/** LRC parser with support for repeated time tags, {@code [offset:]} and enhanced {@code <mm:ss.xx>} word tags. */
public final class LrcParser {
	private static final Pattern LINE_TAG = Pattern.compile("^\\[(\\d{1,3}:\\d{1,2}(?:[.:]\\d{1,3})?)]");
	private static final Pattern META_TAG = Pattern.compile("^\\[([a-zA-Z#]+):(.*)]\\s*$");
	private static final Pattern WORD_TAG = Pattern.compile("<(\\d{1,3}:\\d{1,2}(?:[.:]\\d{1,3})?)>");
	private static final long MAX_OPEN_LINE_MS = 8000;

	private LrcParser() {
	}

	public static Lyrics parse(String lrc) {
		if (lrc == null) {
			return Lyrics.of(SyncType.STATIC, List.of());
		}
		long offset = 0;
		boolean anyTimed = false;
		boolean anyWord = false;
		List<LyricLine> timed = new ArrayList<>();
		List<Long> gaps = new ArrayList<>();
		List<LyricLine> plain = new ArrayList<>();

		for (String rawLine : lrc.split("\\r?\\n")) {
			String line = rawLine.strip();
			if (line.isEmpty()) {
				continue;
			}
			Matcher meta = META_TAG.matcher(line);
			if (meta.matches() && !LINE_TAG.matcher(line).find()) {
				if (meta.group(1).equalsIgnoreCase("offset")) {
					try {
						offset = Long.parseLong(meta.group(2).trim().replace("+", ""));
					} catch (NumberFormatException ignored) {
						// keep previous offset
					}
				}
				continue;
			}
			List<Long> starts = new ArrayList<>();
			String rest = line;
			Matcher tag = LINE_TAG.matcher(rest);
			while (tag.find()) {
				long t = parseTag(tag.group(1));
				if (t >= 0) {
					starts.add(t);
				}
				rest = rest.substring(tag.end());
				tag = LINE_TAG.matcher(rest);
			}
			if (starts.isEmpty()) {
				plain.add(new LyricLine(0, 0, List.of(new Syllable(line, 0, 0, false)), List.of(), false));
				continue;
			}
			anyTimed = true;
			List<Syllable> words = parseWords(rest);
			String text = WORD_TAG.matcher(rest).replaceAll("").strip();
			for (long start : starts) {
				if (text.isEmpty()) {
					gaps.add(start);
					continue;
				}
				if (words.size() > 1 || (words.size() == 1 && rest.contains("<"))) {
					anyWord = true;
					long shift = words.isEmpty() ? 0 : start - words.get(0).startMs();
					List<Syllable> shifted = new ArrayList<>(words.size());
					for (Syllable s : words) {
						// repeated tags reuse the same word timing relative to the line start
						shifted.add(starts.size() > 1 ? s.shifted(shift) : s);
					}
					timed.add(new LyricLine(start, 0, shifted, List.of(), false));
				} else {
					timed.add(new LyricLine(start, 0, List.of(new Syllable(text, start, start, false)), List.of(), false));
				}
			}
		}

		if (!anyTimed) {
			return Lyrics.of(SyncType.STATIC, plain);
		}
		// Close lines at the next start or at an empty "gap" timestamp, whichever comes first.
		timed.sort((a, b) -> Long.compare(a.startMs(), b.startMs()));
		gaps.sort(Long::compare);
		List<LyricLine> closed = new ArrayList<>(timed.size());
		for (int i = 0; i < timed.size(); i++) {
			LyricLine line = timed.get(i);
			long end = line.startMs() + MAX_OPEN_LINE_MS;
			if (i + 1 < timed.size()) {
				end = Math.min(end, timed.get(i + 1).startMs());
			}
			for (long gap : gaps) {
				if (gap > line.startMs()) {
					end = Math.min(end, gap);
					break;
				}
			}
			long lastWordEnd = 0;
			for (Syllable s : line.lead()) {
				lastWordEnd = Math.max(lastWordEnd, s.endMs());
			}
			if (anyWord && lastWordEnd > line.startMs()) {
				end = Math.max(end, lastWordEnd);
			}
			LyricLine fixed = closeLineSyllable(line.withEnd(end));
			closed.add(offset != 0 ? fixed.shifted(-offset) : fixed);
		}
		return Lyrics.of(anyWord ? SyncType.WORD : SyncType.LINE, closed);
	}

	/** For line-synced lines the single syllable spans the whole line. */
	private static LyricLine closeLineSyllable(LyricLine line) {
		if (line.lead().size() == 1 && line.lead().get(0).endMs() <= line.lead().get(0).startMs()) {
			Syllable s = line.lead().get(0);
			return new LyricLine(line.startMs(), line.endMs(), List.of(new Syllable(s.text(), line.startMs(), line.endMs(), false)),
					line.background(), line.oppositeAligned());
		}
		return line;
	}

	private static List<Syllable> parseWords(String rest) {
		List<Syllable> out = new ArrayList<>();
		Matcher m = WORD_TAG.matcher(rest);
		List<long[]> tags = new ArrayList<>();
		List<int[]> spans = new ArrayList<>();
		while (m.find()) {
			tags.add(new long[]{parseTag(m.group(1))});
			spans.add(new int[]{m.start(), m.end()});
		}
		if (tags.isEmpty()) {
			return out;
		}
		for (int i = 0; i < tags.size(); i++) {
			int textStart = spans.get(i)[1];
			int textEnd = i + 1 < spans.size() ? spans.get(i + 1)[0] : rest.length();
			String raw = rest.substring(textStart, textEnd);
			String text = raw.strip();
			if (text.isEmpty()) {
				continue;
			}
			long start = tags.get(i)[0];
			long end = i + 1 < tags.size() ? tags.get(i + 1)[0] : start;
			boolean joins = !raw.isEmpty() && !Character.isWhitespace(raw.charAt(raw.length() - 1));
			out.add(new Syllable(text, start, end, joins));
		}
		if (!out.isEmpty()) {
			out.set(out.size() - 1, out.get(out.size() - 1).withJoinsNext(false));
		}
		return out;
	}

	private static long parseTag(String tag) {
		// "mm:ss.xx", "mm:ss:xx" (some files use ':' before hundredths) or "mm:ss"
		String[] parts = tag.split(":");
		try {
			if (parts.length == 3) {
				long minutes = Long.parseLong(parts[0]);
				long seconds = Long.parseLong(parts[1]);
				return minutes * 60000 + seconds * 1000 + fraction(parts[2]);
			}
			if (parts.length == 2) {
				long minutes = Long.parseLong(parts[0]);
				String[] sec = parts[1].split("\\.");
				long seconds = Long.parseLong(sec[0]);
				return minutes * 60000 + seconds * 1000 + (sec.length > 1 ? fraction(sec[1]) : 0);
			}
		} catch (NumberFormatException ignored) {
			return -1;
		}
		return -1;
	}

	private static long fraction(String digits) {
		if (digits.isEmpty()) {
			return 0;
		}
		long value = Long.parseLong(digits);
		return switch (digits.length()) {
			case 1 -> value * 100;
			case 2 -> value * 10;
			default -> Math.round(value / Math.pow(10, digits.length() - 3));
		};
	}
}
