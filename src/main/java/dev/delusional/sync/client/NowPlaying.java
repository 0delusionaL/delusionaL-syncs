package dev.delusional.sync.client;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import dev.delusional.sync.core.bridge.BridgeServer;
import dev.delusional.sync.core.lyrics.Lyrics;
import dev.delusional.sync.core.lyrics.SyncType;
import dev.delusional.sync.core.playback.PlaybackClock;
import dev.delusional.sync.core.playback.PlaybackState;
import dev.delusional.sync.core.provider.ProviderResolver;
import dev.delusional.sync.core.provider.Providers;
import dev.delusional.sync.core.provider.TrackInfo;
import dev.delusional.sync.core.settings.ModSettings;

/**
 * What is playing right now and its lyrics. Fed by the Spicetify bridge (preferred) or, in Premium mode,
 * by polling the Spotify Web API.
 */
public final class NowPlaying implements BridgeServer.Listener {
	private static final long STALE_MS = 6_000;
	private static final long POLL_MS = 1_500;
	private static final long QUEUE_EVERY_MS = 15_000;

	private final SyncClient mod;
	private final PlaybackClock clock = new PlaybackClock();
	private final AtomicBoolean polling = new AtomicBoolean();

	private volatile Lyrics lyrics;
	private volatile String lyricsKey;
	private volatile String lyricsStatus = "ничего не играет";
	private volatile List<ProviderResolver.Attempt> attempts = List.of();
	private volatile boolean pluginConnected;
	private volatile String pluginVersion;
	private volatile long nextPollAt;
	private volatile long lastQueueAt;
	private volatile String trackStartKey;
	private volatile long trackStartedAtMs;

	NowPlaying(SyncClient mod) {
		this.mod = mod;
	}

	// ------------------------------------------------------------------ bridge listener (bridge thread)

	@Override
	public void onState(PlaybackState state) {
		accept(state);
	}

	@Override
	public void onConnected(String version) {
		pluginConnected = true;
		pluginVersion = version;
	}

	@Override
	public void onDisconnected() {
		pluginConnected = false;
	}

	// ------------------------------------------------------------------ state

	private void accept(PlaybackState state) {
		long now = System.currentTimeMillis();
		if (state.trackId() == null && (state.title() == null || state.title().isBlank())) {
			clock.clear();
			lyrics = null;
			lyricsKey = null;
			lyricsStatus = "ничего не играет";
			return;
		}
		clock.update(state, now);
		TrackInfo track = state.track();
		String key = track.cacheKey();
		if (!key.equals(trackStartKey)) {
			trackStartKey = key;
			trackStartedAtMs = now;
		}
		if (!key.equals(lyricsKey)) {
			lyricsKey = key;
			lyrics = null;
			attempts = List.of();
			lyricsStatus = "ищу текст…";
			request(track);
			if (!state.next().isEmpty()) {
				mod.lyricsService().prefetch(state.next().get(0));
			}
		}
	}

	private void request(TrackInfo track) {
		String key = track.cacheKey();
		mod.lyricsService().lyricsFor(track).whenComplete((result, error) -> {
			if (!key.equals(lyricsKey)) {
				return;
			}
			if (error != null || result == null) {
				lyricsStatus = "ошибка поиска текста";
				return;
			}
			attempts = result.attempts();
			lyrics = result.lyrics();
			if (result.lyrics() == null) {
				lyricsStatus = "текст не найден";
			} else {
				Lyrics l = result.lyrics();
				String kind = l.type() == SyncType.WORD ? "пословный синк" : l.type() == SyncType.LINE ? "построчный синк" : "без синка";
				lyricsStatus = Providers.displayName(l.providerId() == null ? "" : l.providerId()) + " · " + kind;
			}
		});
	}

	/** Drops cached lyrics and asks the providers again (after changing the key or the order). */
	public void refetch() {
		mod.lyricsService().clearCache();
		lyricsKey = null;
		PlaybackState state = clock.state();
		if (state != null) {
			accept(state);
		}
	}

	void tick(long now) {
		PlaybackState state = clock.state();
		if (state != null && now - clock.lastUpdateMs() > STALE_MS) {
			boolean fromPlugin = "spicetify".equals(state.source());
			if ((fromPlugin && !pluginConnected) || !fromPlugin) {
				clock.clear();
				lyrics = null;
				lyricsKey = null;
				lyricsStatus = "ничего не играет";
			}
		}
		ModSettings s = mod.settings();
		boolean useAccount = s.premiumUnlocked && s.useSpotifyAccount && mod.spotifyAccount().isLoggedIn();
		if (useAccount && !pluginConnected && now >= nextPollAt && polling.compareAndSet(false, true)) {
			boolean withQueue = now - lastQueueAt > QUEUE_EVERY_MS;
			mod.io().execute(() -> {
				try {
					PlaybackState polled = mod.spotifyAccount().poll(withQueue);
					if (withQueue) {
						lastQueueAt = System.currentTimeMillis();
					}
					if (polled != null) {
						accept(polled);
					}
				} catch (Exception e) {
					SyncClient.LOGGER.debug("Spotify poll failed: {}", e.getMessage());
				} finally {
					nextPollAt = System.currentTimeMillis() + POLL_MS;
					polling.set(false);
				}
			});
		}
	}

	// ------------------------------------------------------------------ queries (any thread)

	public PlaybackState state() {
		return clock.state();
	}

	public boolean isPlaying() {
		return clock.isPlaying();
	}

	/** Playback position including the user's sync offset. */
	public long positionMs(long nowMs) {
		return clock.positionMs(nowMs) + mod.settings().syncOffsetMs;
	}

	public Lyrics lyrics() {
		return lyrics;
	}

	public String lyricsStatus() {
		return lyricsStatus;
	}

	public List<ProviderResolver.Attempt> attempts() {
		return attempts;
	}

	public boolean pluginConnected() {
		return pluginConnected;
	}

	public String pluginVersion() {
		return pluginVersion;
	}

	public long trackStartedAtMs() {
		return trackStartedAtMs;
	}
}
