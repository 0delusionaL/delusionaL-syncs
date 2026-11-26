package dev.delusional.sync.core.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;

import dev.delusional.sync.core.anim.AnimationStyle;

class SettingsStoreTest {
	@Test
	void roundTripKeepsValues() throws Exception {
		Path dir = Files.createTempDirectory("ds-settings");
		Path file = dir.resolve("delusional_sync.json");
		ModSettings s = new ModSettings();
		s.sungColor = 0x12ABEF;
		s.letterSpacing = 1.5f;
		s.animationStyle = AnimationStyle.TOXI;
		s.providerOrder = new java.util.ArrayList<>(List.of("lrclib", "spicy", "amll", "spotify"));
		s.spicyApiKey = "sl_pk_test";
		SettingsStore.save(file, s);
		ModSettings back = SettingsStore.load(file);
		assertEquals(0x12ABEF, back.sungColor);
		assertEquals(1.5f, back.letterSpacing, 0.0001f);
		assertEquals(AnimationStyle.TOXI, back.animationStyle);
		assertEquals("lrclib", back.providerOrder.get(0));
		assertEquals("sl_pk_test", back.spicyApiKey);
	}

	@Test
	void missingOrBrokenFileGivesDefaultsAndSanitizes() throws Exception {
		Path dir = Files.createTempDirectory("ds-settings");
		Path file = dir.resolve("broken.json");
		Files.writeString(file, "{\"textScale\": 999, \"providerOrder\": [\"amll\", \"amll\", \"nope\"], \"animationStyle\": \"BOGUS\"");
		ModSettings s = SettingsStore.load(file);
		assertEquals(new ModSettings().textScale, s.textScale, 0.0001f);
		Files.writeString(file, "{\"version\": 2, \"textScale\": 999, \"providerOrder\": [\"amll\", \"amll\", \"nope\"], \"animationStyle\": \"BOGUS\"}");
		s = SettingsStore.load(file);
		assertTrue(s.textScale <= ModSettings.MAX_SCALE);
		assertEquals(List.of("amll", "spicy", "spotify", "lrclib"), s.providerOrder);
		assertEquals(new ModSettings().animationStyle, s.animationStyle);
	}

	@Test
	void oldSettingsSwitchToTheMinecraftFont() throws Exception {
		Path dir = Files.createTempDirectory("ds-settings");
		Path file = dir.resolve("old.json");
		Files.writeString(file, "{\"version\": 1, \"fontId\": \"delusional_sync:fira_sans_bold\", \"distance\": 7, \"textScale\": 2.5}");
		ModSettings s = SettingsStore.load(file);
		assertEquals(ModSettings.DEFAULT_FONT, s.fontId);
		assertEquals(1f, s.textScale, 0.0001f);
		assertEquals(ModSettings.CURRENT_VERSION, s.version);

		Files.writeString(file, "{\"version\": 4, \"fontId\": \"delusional_sync:fira_sans_bold\"}");
		assertEquals("delusional_sync:fira_sans_bold", SettingsStore.load(file).fontId, "a font picked after the update stays");
	}

	@Test
	void updateToTheFieldVideoLook() throws Exception {
		Path dir = Files.createTempDirectory("ds-settings");
		Path file = dir.resolve("v3.json");
		Files.writeString(file, "{\"version\": 3, \"paletteId\": \"gold\", \"sungColor\": 16769162, \"layout\": \"SCATTER\", \"showTopStrip\": true}");
		ModSettings s = SettingsStore.load(file);
		assertEquals(LyricsLayout.SKY, s.layout);
		assertEquals("clean", s.presetId);
		assertEquals(0xE4EEFA, s.sungColor);
		assertTrue(s.hideWhenPaused);
		assertTrue(!s.showTopStrip && s.widgetLeft);

		Files.writeString(file, "{\"version\": 4, \"presetId\": \"neon\", \"sungColor\": 16769162, \"layout\": \"LINE\"}");
		ModSettings kept = SettingsStore.load(file);
		assertEquals(LyricsLayout.LINE, kept.layout, "choices made after the update stay");
		assertEquals("neon", kept.presetId);
		assertEquals(16769162, kept.sungColor);
	}
}
