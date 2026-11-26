package dev.delusional.sync.core.security;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PremiumLockTest {
	@Test
	void rejectsWrongPasswords() {
		assertFalse(PremiumLock.verify("".toCharArray()));
		assertFalse(PremiumLock.verify("password1234".toCharArray()));
		assertFalse(PremiumLock.verify(null));
	}

	@Test
	void acceptsThePasswordFromTheEnvironmentWhenGiven() {
		String pw = System.getProperty("ds.premium.password");
		if (pw != null) {
			assertTrue(PremiumLock.verify(pw.toCharArray()));
		}
	}
}
