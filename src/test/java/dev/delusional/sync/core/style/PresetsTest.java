package dev.delusional.sync.core.style;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import dev.delusional.sync.core.settings.ModSettings;

class PresetsTest {
	@Test
	void sameOrderAsTheVideo() {
		assertEquals(List.of("Clean", "Neon", "Music Video", "Rainbow Wave", "Karaoke", "Sunset", "Retro", "Elegant", "Dreamy", "Poster"),
				Presets.ALL.stream().map(LyricPreset::name).toList());
	}

	@Test
	void applyingAPresetCopiesTheWholeLook() {
		ModSettings s = new ModSettings();
		Presets.apply(Presets.byId("poster"), s);
		assertEquals("poster", s.presetId);
		assertEquals(0xFFD23F, s.sungColor);
		assertTrue(s.uppercase && s.bold);
		assertEquals(TextEffect.PLAIN, s.textEffect);
		Presets.apply(Presets.byId("dreamy"), s);
		assertEquals(Presets.SERIF_ITALIC, s.fontId);
		assertEquals(false, s.uppercase);
	}

	@Test
	void defaultsAreTheCleanPreset() {
		ModSettings s = new ModSettings();
		LyricPreset clean = Presets.byId(Presets.DEFAULT);
		assertNotNull(clean);
		assertEquals(clean.sung(), s.sungColor);
		assertEquals(clean.effect(), s.textEffect);
	}

	@Test
	void rainbowLettersDifferAndMove() {
		int a = TextLook.color(TextEffect.RAINBOW, 0, 0, 0, 0f, 0, 0f, 1000);
		int b = TextLook.color(TextEffect.RAINBOW, 0, 0, 0, 0f, 1, 0f, 1000);
		int later = TextLook.color(TextEffect.RAINBOW, 0, 0, 0, 0f, 0, 0f, 1500);
		assertNotEquals(a, b);
		assertNotEquals(a, later);
	}

	@Test
	void karaokeFillsAndGradientRuns() {
		assertEquals(0x111111, TextLook.color(TextEffect.KARAOKE, 0xEEEEEE, 0x111111, 0, 0f, 0, 0f, 0));
		assertEquals(0xEEEEEE, TextLook.color(TextEffect.KARAOKE, 0xEEEEEE, 0x111111, 0, 1f, 0, 0f, 0));
		assertEquals(0xFF0000, TextLook.color(TextEffect.GRADIENT, 0xFF0000, 0, 0x0000FF, 0f, 0, 0f, 0));
		assertEquals(0x0000FF, TextLook.color(TextEffect.GRADIENT, 0xFF0000, 0, 0x0000FF, 0f, 0, 1f, 0));
		assertEquals(0xABCDEF, TextLook.color(TextEffect.PLAIN, 0xABCDEF, 0x111111, 0, 0f, 3, 0.5f, 0), "plain ignores fill");
	}
}
