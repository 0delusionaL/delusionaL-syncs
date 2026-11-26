package dev.delusional.sync.core.provider;

/** A provider failure that should be shown to the player as-is. */
public final class ProviderException extends Exception {
	public ProviderException(String userMessage) {
		super(userMessage);
	}
}
