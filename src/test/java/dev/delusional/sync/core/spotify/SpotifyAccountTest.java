package dev.delusional.sync.core.spotify;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.delusional.sync.core.playback.PlaybackState;
import dev.delusional.sync.core.provider.HttpRequestSpec;
import dev.delusional.sync.core.provider.HttpResult;
import dev.delusional.sync.core.settings.ModSettings;

class SpotifyAccountTest {
	@Test
	void pkceChallengeMatchesRfc7636Example() {
		assertEquals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM", SpotifyAuth.challenge("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"));
		String v = SpotifyAuth.newVerifier();
		assertTrue(v.length() >= 43 && v.length() <= 128);
		assertTrue(SpotifyAuth.authorizeUrl("cid", SpotifyAuth.REDIRECT_URI, "ch", "st").contains("code_challenge_method=S256"));
	}

	@Test
	void refreshesTokenThenReadsCurrentlyPlaying() throws Exception {
		ModSettings settings = new ModSettings();
		settings.spotifyClientId = "client";
		settings.spotifyRefreshToken = "refresh-1";
		List<String> calls = new ArrayList<>();
		SpotifyAccount account = new SpotifyAccount(request -> {
			calls.add(request.method() + " " + request.url());
			if (request.url().startsWith("https://accounts.spotify.com/api/token")) {
				assertTrue(request.body().contains("grant_type=refresh_token"));
				return new HttpResult(200, "{\"access_token\":\"tok\",\"expires_in\":3600,\"refresh_token\":\"refresh-2\"}", Map.of());
			}
			if (request.url().contains("/me/player/currently-playing")) {
				assertEquals("Bearer tok", request.headers().get("Authorization"));
				return new HttpResult(200, """
						{"progress_ms": 42000, "is_playing": true, "currently_playing_type": "track",
						 "item": {"id": "4uLU6hMCjMI75M1A2tKUQC", "name": "Song", "duration_ms": 213000,
						  "artists": [{"name": "Rick"}, {"name": "Astley"}],
						  "album": {"name": "Album", "images": [{"url": "https://i.scdn.co/image/big", "width": 640}, {"url": "https://i.scdn.co/image/small", "width": 64}]}}}
						""", Map.of());
			}
			if (request.url().contains("/me/player/queue")) {
				return new HttpResult(200, "{\"queue\":[{\"id\":\"0VjIjW4GlUZAMYd2vXMi3b\",\"name\":\"Next\",\"duration_ms\":100000,\"artists\":[{\"name\":\"X\"}],\"album\":{\"name\":\"N\",\"images\":[]}}]}", Map.of());
			}
			return new HttpResult(404, "", Map.of());
		}, () -> settings, s -> { });

		PlaybackState state = account.poll(true);
		assertEquals("4uLU6hMCjMI75M1A2tKUQC", state.trackId());
		assertEquals("Rick, Astley", state.artist());
		assertEquals("https://i.scdn.co/image/small", state.coverUrl(), "prefers the smallest image >= 64px");
		assertEquals(1, state.next().size());
		assertEquals("refresh-2", settings.spotifyRefreshToken, "rotated refresh token is stored");
		assertTrue(calls.get(0).contains("api/token"));
	}

	@Test
	void nothingPlayingIsNull() throws Exception {
		ModSettings settings = new ModSettings();
		settings.spotifyClientId = "client";
		settings.spotifyRefreshToken = "r";
		SpotifyAccount account = new SpotifyAccount(request -> request.url().contains("api/token")
				? new HttpResult(200, "{\"access_token\":\"tok\",\"expires_in\":3600}", Map.of())
				: new HttpResult(204, "", Map.of()), () -> settings, s -> { });
		assertNull(account.poll(false));
	}
}
