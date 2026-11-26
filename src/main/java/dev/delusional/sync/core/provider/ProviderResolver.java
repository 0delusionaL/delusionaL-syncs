package dev.delusional.sync.core.provider;

import java.util.ArrayList;
import java.util.List;

import dev.delusional.sync.core.lyrics.Lyrics;
import dev.delusional.sync.core.lyrics.SyncType;

/** Walks the user's provider priority list and picks the best lyrics. */
public final class ProviderResolver {
	private ProviderResolver() {
	}

	public record Attempt(String providerId, String outcome) {
	}

	public record Result(Lyrics lyrics, List<Attempt> attempts) {
		public Result {
			attempts = List.copyOf(attempts);
		}
	}

	/**
	 * @param preferWord when an earlier provider only has line sync, keep asking later ones for word sync
	 * @param allowStatic accept lyrics without timing when nothing synced exists
	 */
	public static Result resolve(TrackInfo track, List<LyricsProvider> ordered, boolean preferWord, boolean allowStatic) {
		List<Attempt> attempts = new ArrayList<>();
		Lyrics bestLine = null;
		Lyrics bestStatic = null;
		for (LyricsProvider provider : ordered) {
			Lyrics lyrics;
			try {
				lyrics = provider.fetch(track);
			} catch (ProviderException e) {
				attempts.add(new Attempt(provider.id(), "ошибка: " + e.getMessage()));
				continue;
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				attempts.add(new Attempt(provider.id(), "прервано"));
				break;
			} catch (Exception e) {
				attempts.add(new Attempt(provider.id(), "ошибка сети: " + e.getClass().getSimpleName()));
				continue;
			}
			if (lyrics == null || lyrics.isEmpty()) {
				attempts.add(new Attempt(provider.id(), "нет текста"));
				continue;
			}
			Lyrics tagged = lyrics.providerId() == null
					? lyrics.withProvider(provider.id(), provider.displayName(), lyrics.sourceLabel())
					: lyrics;
			if (tagged.providerName() == null) {
				tagged = tagged.withProvider(tagged.providerId(), provider.displayName(), tagged.sourceLabel());
			}
			if (tagged.type() == SyncType.WORD) {
				attempts.add(new Attempt(provider.id(), "пословный синк"));
				return new Result(tagged, attempts);
			}
			if (tagged.type() == SyncType.LINE) {
				attempts.add(new Attempt(provider.id(), "построчный синк"));
				if (!preferWord) {
					return new Result(tagged, attempts);
				}
				if (bestLine == null) {
					bestLine = tagged;
				}
				continue;
			}
			attempts.add(new Attempt(provider.id(), "текст без синка"));
			if (bestStatic == null) {
				bestStatic = tagged;
			}
		}
		if (bestLine != null) {
			return new Result(bestLine, attempts);
		}
		return new Result(allowStatic ? bestStatic : null, attempts);
	}
}
