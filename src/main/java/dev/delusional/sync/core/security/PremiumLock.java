package dev.delusional.sync.core.security;

import java.security.MessageDigest;
import java.util.HexFormat;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * Password gate for the "Spotify Premium" menu. Only a PBKDF2 hash of the password is stored here,
 * so the password itself cannot be read out of the mod's files.
 */
public final class PremiumLock {
	private static final String SALT_HEX = "aaa636701890162cd7c606d0a6b3cc6a";
	private static final String HASH_HEX = "12b5f741ad4d1270d134eb371e55b7b6de176f142c31fd4cdd0e745c77e98f87";
	private static final int ITERATIONS = 120000;
	public static final int PASSWORD_LENGTH = 12;

	private PremiumLock() {
	}

	public static boolean verify(char[] password) {
		if (password == null || password.length == 0 || password.length > 256) {
			return false;
		}
		try {
			PBEKeySpec spec = new PBEKeySpec(password, HexFormat.of().parseHex(SALT_HEX), ITERATIONS, 256);
			byte[] derived = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
			spec.clearPassword();
			return MessageDigest.isEqual(derived, HexFormat.of().parseHex(HASH_HEX));
		} catch (Exception e) {
			return false;
		}
	}
}
