package dev.delusional.sync.core.lyrics;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Parsed lyrics of one track.
 *
 * @param providerId   which provider delivered them (e.g. {@code spicy})
 * @param providerName human readable provider name shown as credit
 * @param sourceLabel  where the sync itself comes from (e.g. "Apple Music"), shown as credit
 */
public record Lyrics(SyncType type, List<LyricLine> lines, String providerId, String providerName, String sourceLabel,
		Attribution attribution) {
	public Lyrics {
		lines = lines == null ? List.of() : List.copyOf(lines);
		attribution = attribution == null ? Attribution.NONE : attribution;
		type = type == null ? SyncType.STATIC : type;
	}

	public static Lyrics of(SyncType type, List<LyricLine> lines) {
		return new Lyrics(type, lines, null, null, null, Attribution.NONE);
	}

	public boolean isEmpty() {
		for (LyricLine line : lines) {
			if (!line.isBlank()) {
				return false;
			}
		}
		return true;
	}

	public Lyrics withProvider(String id, String name, String source) {
		return new Lyrics(type, lines, id, name, source, attribution);
	}

	public Lyrics withAttribution(Attribution value) {
		return new Lyrics(type, lines, providerId, providerName, sourceLabel, value);
	}

	/** Credit line, e.g. "Spicy Lyrics · Apple Music". */
	public String creditText() {
		StringBuilder sb = new StringBuilder();
		if (providerName != null && !providerName.isBlank()) {
			sb.append(providerName);
		}
		if (sourceLabel != null && !sourceLabel.isBlank() && !sourceLabel.equals(providerName)) {
			if (!sb.isEmpty()) {
				sb.append(" · ");
			}
			sb.append(sourceLabel);
		}
		if (attribution.maker() != null && !attribution.maker().isBlank()) {
			sb.append(" · синк: ").append(attribution.maker());
		}
		if (attribution.uploader() != null && !attribution.uploader().isBlank()
				&& !attribution.uploader().equals(attribution.maker())) {
			sb.append(" · загрузил: ").append(attribution.uploader());
		}
		return sb.toString();
	}

	/**
	 * Sorts lines, drops blank ones and closes open line ends: a line without a known end lasts until the
	 * next line starts (but at most {@code maxLineMs}).
	 */
	public static List<LyricLine> normalize(List<LyricLine> raw, long maxLineMs) {
		List<LyricLine> sorted = new ArrayList<>(raw);
		sorted.sort(Comparator.comparingLong(LyricLine::startMs));
		List<LyricLine> out = new ArrayList<>(sorted.size());
		for (int i = 0; i < sorted.size(); i++) {
			LyricLine line = sorted.get(i);
			if (line.isBlank()) {
				continue;
			}
			long end = line.endMs();
			if (end <= line.startMs()) {
				long nextStart = Long.MAX_VALUE;
				for (int j = i + 1; j < sorted.size(); j++) {
					if (sorted.get(j).startMs() > line.startMs()) {
						nextStart = sorted.get(j).startMs();
						break;
					}
				}
				end = Math.min(nextStart, line.startMs() + maxLineMs);
			}
			out.add(line.withEnd(end));
		}
		return out;
	}
}
