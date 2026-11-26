package dev.delusional.sync.core.spotify;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;

/** OAuth 2.0 Authorization Code + PKCE helpers for the Spotify Web API (no client secret needed). */
public final class SpotifyAuth {
	public static final int CALLBACK_PORT = 24851;
	/** Must be added exactly like this in the Spotify developer dashboard. */
	public static final String REDIRECT_URI = "http://127.0.0.1:" + CALLBACK_PORT + "/callback";
	public static final String SCOPES = "user-read-currently-playing user-read-playback-state";
	private static final SecureRandom RANDOM = new SecureRandom();
	private static final String VERIFIER_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~";

	private SpotifyAuth() {
	}

	public static String newVerifier() {
		StringBuilder sb = new StringBuilder(64);
		for (int i = 0; i < 64; i++) {
			sb.append(VERIFIER_CHARS.charAt(RANDOM.nextInt(VERIFIER_CHARS.length())));
		}
		return sb.toString();
	}

	public static String newState() {
		byte[] bytes = new byte[16];
		RANDOM.nextBytes(bytes);
		return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
	}

	public static String challenge(String verifier) {
		try {
			byte[] digest = MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII));
			return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

	public static String authorizeUrl(String clientId, String redirectUri, String challenge, String state) {
		return "https://accounts.spotify.com/authorize?response_type=code"
				+ "&client_id=" + enc(clientId)
				+ "&scope=" + enc(SCOPES)
				+ "&redirect_uri=" + enc(redirectUri)
				+ "&code_challenge_method=S256"
				+ "&code_challenge=" + enc(challenge)
				+ "&state=" + enc(state);
	}

	private static String enc(String s) {
		return URLEncoder.encode(s, StandardCharsets.UTF_8);
	}
}
