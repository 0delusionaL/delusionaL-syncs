package dev.delusional.sync.core.provider;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import dev.delusional.sync.core.lyrics.LyricLine;
import dev.delusional.sync.core.lyrics.Lyrics;
import dev.delusional.sync.core.lyrics.Syllable;
import dev.delusional.sync.core.lyrics.SyncType;

class ProviderResolverTest {
	private static final TrackInfo TRACK = new TrackInfo("abc", "Song", "Artist", "Album", 200_000);

	private static LyricsProvider fixed(String id, SyncType type, List<String> calls) {
		return new LyricsProvider() {
			@Override
			public String id() {
				return id;
			}

			@Override
			public String displayName() {
				return id;
			}

			@Override
			public Lyrics fetch(TrackInfo track) {
				calls.add(id);
				if (type == null) {
					return null;
				}
				LyricLine line = new LyricLine(0, 1000, List.of(new Syllable(id, 0, 1000, false)), List.of(), false);
				return Lyrics.of(type, List.of(line));
			}
		};
	}

	private static LyricsProvider failing(String id, List<String> calls) {
		return new LyricsProvider() {
			@Override
			public String id() {
				return id;
			}

			@Override
			public String displayName() {
				return id;
			}

			@Override
			public Lyrics fetch(TrackInfo track) throws Exception {
				calls.add(id);
				throw new ProviderException("ключ не подходит");
			}
		};
	}

	@Test
	void firstWordSyncWinsAndStopsEarly() {
		List<String> calls = new ArrayList<>();
		ProviderResolver.Result r = ProviderResolver.resolve(TRACK,
				List.of(fixed("a", SyncType.WORD, calls), fixed("b", SyncType.WORD, calls)), true, false);
		assertEquals("a", r.lyrics().providerId());
		assertEquals(List.of("a"), calls);
	}

	@Test
	void preferWordSkipsEarlierLineSync() {
		List<String> calls = new ArrayList<>();
		ProviderResolver.Result r = ProviderResolver.resolve(TRACK,
				List.of(fixed("a", SyncType.LINE, calls), fixed("b", SyncType.WORD, calls)), true, false);
		assertEquals("b", r.lyrics().providerId());
	}

	@Test
	void withoutPreferWordFirstSyncedWins() {
		List<String> calls = new ArrayList<>();
		ProviderResolver.Result r = ProviderResolver.resolve(TRACK,
				List.of(fixed("a", SyncType.LINE, calls), fixed("b", SyncType.WORD, calls)), false, false);
		assertEquals("a", r.lyrics().providerId());
		assertEquals(List.of("a"), calls);
	}

	@Test
	void errorsFallThroughAndAreReported() {
		List<String> calls = new ArrayList<>();
		ProviderResolver.Result r = ProviderResolver.resolve(TRACK,
				List.of(failing("a", calls), fixed("b", null, calls), fixed("c", SyncType.LINE, calls)), true, false);
		assertEquals("c", r.lyrics().providerId());
		assertEquals(3, r.attempts().size());
		assertTrue(r.attempts().get(0).outcome().contains("ключ не подходит"));
	}

	@Test
	void staticOnlyWhenAllowed() {
		List<String> calls = new ArrayList<>();
		assertNull(ProviderResolver.resolve(TRACK, List.of(fixed("a", SyncType.STATIC, calls)), true, false).lyrics());
		assertEquals("a", ProviderResolver.resolve(TRACK, List.of(fixed("a", SyncType.STATIC, calls)), true, true).lyrics().providerId());
	}
}
