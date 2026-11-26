package dev.delusional.sync.core.provider;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Function;
import java.util.function.Supplier;

import dev.delusional.sync.core.settings.ModSettings;

/** Resolves lyrics in the background and caches the results per track and provider order. */
public final class LyricsService implements AutoCloseable {
	private static final int CACHE_SIZE = 40;
	private static final long NEGATIVE_TTL_MS = 5 * 60_000;

	private record Entry(CompletableFuture<ProviderResolver.Result> future, long createdAt) {
	}

	private final Function<String, LyricsProvider> providers;
	private final Supplier<ModSettings> settings;
	private final ExecutorService executor = Executors.newFixedThreadPool(2, runnable -> {
		Thread thread = new Thread(runnable, "DelusionalSync-Lyrics");
		thread.setDaemon(true);
		return thread;
	});
	private final Map<String, Entry> cache = new LinkedHashMap<>(16, 0.75f, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<String, LyricsService.Entry> eldest) {
			return size() > CACHE_SIZE;
		}
	};

	public LyricsService(Function<String, LyricsProvider> providers, Supplier<ModSettings> settings) {
		this.providers = providers;
		this.settings = settings;
	}

	public CompletableFuture<ProviderResolver.Result> lyricsFor(TrackInfo track) {
		ModSettings s = settings.get();
		List<LyricsProvider> ordered = orderedProviders(s);
		String key = track.cacheKey() + "|" + signature(s);
		synchronized (cache) {
			Entry entry = cache.get(key);
			long now = System.currentTimeMillis();
			if (entry != null && !isStale(entry, now)) {
				return entry.future();
			}
			boolean preferWord = s.preferWordSync;
			boolean allowStatic = s.showUnsynced;
			CompletableFuture<ProviderResolver.Result> future = CompletableFuture.supplyAsync(
					() -> ProviderResolver.resolve(track, ordered, preferWord, allowStatic), executor);
			cache.put(key, new Entry(future, now));
			return future;
		}
	}

	public void prefetch(TrackInfo track) {
		if (track != null) {
			lyricsFor(track);
		}
	}

	public void clearCache() {
		synchronized (cache) {
			cache.clear();
		}
	}

	private static boolean isStale(Entry entry, long now) {
		CompletableFuture<ProviderResolver.Result> f = entry.future();
		if (f.isCompletedExceptionally()) {
			return true;
		}
		if (f.isDone()) {
			ProviderResolver.Result r = f.getNow(null);
			return (r == null || r.lyrics() == null) && now - entry.createdAt() > NEGATIVE_TTL_MS;
		}
		return false;
	}

	private List<LyricsProvider> orderedProviders(ModSettings s) {
		List<LyricsProvider> out = new ArrayList<>();
		for (String id : s.providerOrder) {
			if (s.disabledProviders.contains(id)) {
				continue;
			}
			LyricsProvider p = providers.apply(id);
			if (p != null) {
				out.add(p);
			}
		}
		return out;
	}

	private static String signature(ModSettings s) {
		return String.join(",", s.providerOrder) + "/" + String.join(",", s.disabledProviders) + "/" + s.preferWordSync
				+ "/" + s.showUnsynced + "/" + Integer.toHexString(s.spicyApiKey.hashCode());
	}

	@Override
	public void close() {
		executor.shutdownNow();
	}
}
