package dev.delusional.sync.core.provider;

import java.util.List;

/** Known provider ids, default priority and labels for the settings screen. */
public final class Providers {
	public static final List<String> DEFAULT_ORDER = List.of(SpicyLyricsProvider.ID, AmllDbProvider.ID, SpotifyPluginProvider.ID, LrcLibProvider.ID);

	private Providers() {
	}

	public static String displayName(String id) {
		return switch (id) {
			case SpicyLyricsProvider.ID -> "Spicy Lyrics";
			case AmllDbProvider.ID -> "AMLL TTML DB";
			case SpotifyPluginProvider.ID -> "Spotify (Musixmatch)";
			case LrcLibProvider.ID -> "LRCLIB";
			default -> id;
		};
	}

	public static String description(String id) {
		return switch (id) {
			case SpicyLyricsProvider.ID -> "нужен ключ · синк сообщества, Apple Music или Spotify";
			case AmllDbProvider.ID -> "бесплатно · пословный синк от сообщества";
			case SpotifyPluginProvider.ID -> "через плагин · обычно построчно";
			case LrcLibProvider.ID -> "бесплатно · построчный синк";
			default -> "";
		};
	}
}
