package dev.delusional.sync.core.spotify;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Supplier;

import dev.delusional.sync.core.json.Json;
import dev.delusional.sync.core.playback.PlaybackState;
import dev.delusional.sync.core.provider.HttpRequestSpec;
import dev.delusional.sync.core.provider.HttpResult;
import dev.delusional.sync.core.provider.HttpTransport;
import dev.delusional.sync.core.provider.ProviderException;
import dev.delusional.sync.core.provider.TrackInfo;
import dev.delusional.sync.core.settings.ModSettings;

/**
 * "Spotify Premium" mode: reads what is playing through the official Web API after an OAuth login.
 * Spotify only allows this for apps whose owner has Premium (development mode, up to 5 users).
 */
public final class SpotifyAccount {
	private static final String TOKEN_URL = "https://accounts.spotify.com/api/token";
	private static final String API = "https://api.spotify.com/v1";

	private final HttpTransport http;
	private final Supplier<ModSettings> settings;
	private final Consumer<ModSettings> save;
	private volatile String accessToken;
	private volatile long accessTokenExpiresAt;
	private volatile long retryAfterUntil;
	private volatile String status = "не подключено";

	public SpotifyAccount(HttpTransport http, Supplier<ModSettings> settings, Consumer<ModSettings> save) {
		this.http = http;
		this.settings = settings;
		this.save = save;
	}

	public String status() {
		return status;
	}

	public boolean isLoggedIn() {
		ModSettings s = settings.get();
		return !s.spotifyClientId.isBlank() && !s.spotifyRefreshToken.isBlank();
	}

	/**
	 * Full PKCE login. {@code openBrowser} receives the authorize URL. Completes with {@code true} when a
	 * refresh token was stored.
	 */
	public CompletableFuture<Boolean> login(Consumer<String> openBrowser) {
		ModSettings s = settings.get();
		if (s.spotifyClientId.isBlank()) {
			status = "сначала вставь Client ID";
			return CompletableFuture.completedFuture(false);
		}
		String verifier = SpotifyAuth.newVerifier();
		String state = SpotifyAuth.newState();
		LoopbackCallbackServer server;
		try {
			server = new LoopbackCallbackServer(SpotifyAuth.CALLBACK_PORT);
		} catch (Exception e) {
			status = "порт " + SpotifyAuth.CALLBACK_PORT + " занят";
			return CompletableFuture.completedFuture(false);
		}
		status = "жду подтверждения в браузере…";
		openBrowser.accept(SpotifyAuth.authorizeUrl(s.spotifyClientId, SpotifyAuth.REDIRECT_URI, SpotifyAuth.challenge(verifier), state));
		return server.result().orTimeout(5, TimeUnit.MINUTES).handle((query, error) -> {
			server.close();
			if (error != null || query == null || !query.containsKey("code")) {
				status = query != null && query.containsKey("error") ? "вход отменён: " + query.get("error") : "вход не завершён";
				return false;
			}
			if (!state.equals(query.get("state"))) {
				status = "неверный state — попробуй ещё раз";
				return false;
			}
			try {
				Map<String, String> form = new LinkedHashMap<>();
				form.put("grant_type", "authorization_code");
				form.put("code", query.get("code"));
				form.put("redirect_uri", SpotifyAuth.REDIRECT_URI);
				form.put("client_id", settings.get().spotifyClientId);
				form.put("code_verifier", verifier);
				storeTokens(http.send(HttpRequestSpec.postForm(TOKEN_URL, form, Map.of())));
				status = "подключено";
				return true;
			} catch (Exception e) {
				status = "ошибка входа: " + e.getMessage();
				return false;
			}
		});
	}

	public void logout() {
		ModSettings s = settings.get();
		s.spotifyRefreshToken = "";
		accessToken = null;
		save.accept(s);
		status = "не подключено";
	}

	/**
	 * Reads the current playback.
	 *
	 * @param withQueue also fetch the next track (costs one more request)
	 * @return {@code null} when nothing is playing
	 */
	public PlaybackState poll(boolean withQueue) throws Exception {
		if (System.currentTimeMillis() < retryAfterUntil) {
			return null;
		}
		String token = token();
		long t0 = System.currentTimeMillis();
		HttpResult result = http.send(HttpRequestSpec.get(API + "/me/player/currently-playing?additional_types=track",
				Map.of("Authorization", "Bearer " + token)));
		long t1 = System.currentTimeMillis();
		if (result.status() == 401) {
			accessToken = null;
			throw new ProviderException("токен устарел");
		}
		if (result.status() == 429) {
			String retry = result.header("Retry-After");
			retryAfterUntil = System.currentTimeMillis() + 1000L * (retry == null ? 5 : Math.max(1, Integer.parseInt(retry.trim())));
			return null;
		}
		if (result.status() == 204 || !result.ok()) {
			status = result.status() == 204 ? "подключено · ничего не играет" : "ответ Spotify " + result.status();
			return null;
		}
		Object json = Json.parseOrNull(result.body());
		Object item = Json.get(json, "item");
		if (Json.obj(item) == null || !"track".equals(String.valueOf(Json.str(json, "currently_playing_type")))) {
			return null;
		}
		List<TrackInfo> next = new ArrayList<>();
		if (withQueue) {
			HttpResult queue = http.send(HttpRequestSpec.get(API + "/me/player/queue", Map.of("Authorization", "Bearer " + token)));
			if (queue.ok()) {
				for (Object q : Json.arr(Json.get(Json.parseOrNull(queue.body()), "queue"))) {
					next.add(track(q));
					if (next.size() >= 2) {
						break;
					}
				}
			}
		}
		TrackInfo info = track(item);
		status = "подключено";
		return new PlaybackState(info.spotifyId(), info.title(), info.artist(), info.album(), info.durationMs(),
				Math.round(Json.num(json, "progress_ms", 0)), (t0 + t1) / 2, Json.bool(json, "is_playing", false), 1.0,
				cover(item), next, "spotify-api");
	}

	private static TrackInfo track(Object item) {
		List<String> artists = new ArrayList<>();
		for (Object a : Json.arr(Json.get(item, "artists"))) {
			String name = Json.str(a, "name");
			if (name != null) {
				artists.add(name);
			}
		}
		return new TrackInfo(Json.str(item, "id"), Json.str(item, "name"), String.join(", ", artists),
				Json.str(Json.get(item, "album"), "name"), Math.round(Json.num(item, "duration_ms", 0)));
	}

	/** Smallest album image that is still at least 64 px wide. */
	private static String cover(Object item) {
		String best = null;
		double bestWidth = Double.MAX_VALUE;
		for (Object image : Json.arr(Json.path(item, "album", "images"))) {
			double w = Json.num(image, "width", 300);
			String url = Json.str(image, "url");
			if (url != null && w >= 64 && w < bestWidth) {
				best = url;
				bestWidth = w;
			}
		}
		return best;
	}

	private String token() throws Exception {
		if (accessToken != null && System.currentTimeMillis() < accessTokenExpiresAt - 30_000) {
			return accessToken;
		}
		ModSettings s = settings.get();
		if (s.spotifyRefreshToken.isBlank() || s.spotifyClientId.isBlank()) {
			throw new ProviderException("нужно войти в Spotify");
		}
		Map<String, String> form = new LinkedHashMap<>();
		form.put("grant_type", "refresh_token");
		form.put("refresh_token", s.spotifyRefreshToken);
		form.put("client_id", s.spotifyClientId);
		storeTokens(http.send(HttpRequestSpec.postForm(TOKEN_URL, form, Map.of())));
		return accessToken;
	}

	private void storeTokens(HttpResult result) throws ProviderException {
		if (!result.ok()) {
			String error = Json.str(Json.parseOrNull(result.body()), "error");
			if ("invalid_grant".equals(error)) {
				ModSettings s = settings.get();
				s.spotifyRefreshToken = "";
				save.accept(s);
			}
			throw new ProviderException("Spotify отказал: " + (error == null ? result.status() : error));
		}
		Object json = Json.parseOrNull(result.body());
		String access = Json.str(json, "access_token");
		if (access == null) {
			throw new ProviderException("нет токена в ответе");
		}
		accessToken = access;
		accessTokenExpiresAt = System.currentTimeMillis() + 1000L * Math.round(Json.num(json, "expires_in", 3600));
		String refresh = Json.str(json, "refresh_token");
		if (refresh != null && !refresh.isBlank()) {
			ModSettings s = settings.get();
			s.spotifyRefreshToken = refresh;
			save.accept(s);
		}
	}
}
