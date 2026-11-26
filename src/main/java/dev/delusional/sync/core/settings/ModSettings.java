package dev.delusional.sync.core.settings;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import dev.delusional.sync.core.anim.AnimationStyle;
import dev.delusional.sync.core.provider.Providers;

/** All user settings. Public fields are serialized by {@link SettingsStore}. */
public final class ModSettings {
	public static final float MIN_SCALE = 0.5f;
	public static final float MAX_SCALE = 1.8f;
	public static final int CURRENT_VERSION = 4;
	public static final String DEFAULT_FONT = "minecraft:default";

	public int version = CURRENT_VERSION;
	public boolean enabled = true;

	// ---- Look (defaults = the "Clean" preset: the field video)
	public String presetId = "clean";
	public int sungColor = 0xE4EEFA;
	public int unsungColor = 0x8C9AB0;
	public int inactiveColor = 0x8C9AB0;
	public int glowColor = 0xFFFFFF;
	public String paletteId = "custom";
	public dev.delusional.sync.core.style.TextEffect textEffect = dev.delusional.sync.core.style.TextEffect.PLAIN;
	public boolean uppercase = false;
	public boolean italic = false;
	public boolean bold = false;
	public boolean wave = false;
	public LyricsLayout layout = LyricsLayout.SKY;
	/** Widest row of a line in font pixels before it wraps (sky and line layouts). */
	public float rowWidth = 104f;
	public boolean hideWhenPaused = true;
	public boolean showTopStrip = false;
	/** Now-playing card in the top-left corner (like the video); off = top-right. */
	public boolean widgetLeft = true;
	/** Settings panel on the right side of the screen instead of the left. */
	public boolean menuRight = false;
	/** The settings key has been set to its default (B) once; see SyncClient. */
	public boolean settingsKeyBound = false;
	public String fontId = DEFAULT_FONT;
	public String customFontId = "";
	public float letterSpacing = 0f;
	public AnimationStyle animationStyle = AnimationStyle.SIMPLE;
	public float animationIntensity = 1f;
	public boolean showBackgroundVocals = true;
	public boolean textShadow = true;
	public float backgroundOpacity = 0f;

	// ---- Атмосфера (distance, height and size are automatic; textScale only nudges the size)
	public float textScale = 1f;
	public LyricsPlacement placement = LyricsPlacement.WORLD;
	public boolean followWhenFast = true;
	public float glowStrength = 0.6f;
	public boolean glowOnlyInDarkness = true;
	public float sunReflection = 0.6f;
	public float skyTint = 0.5f;
	public boolean rainDrops = true;
	public float rainDropDensity = 0.5f;
	public ShaderMode shaderMode = ShaderMode.AUTO;
	public boolean seeThroughWalls = false;
	public boolean doubleSided = true;

	// ---- Источники
	public List<String> providerOrder = new ArrayList<>(Providers.DEFAULT_ORDER);
	public List<String> disabledProviders = new ArrayList<>();
	public String spicyApiKey = "";
	public boolean preferWordSync = true;
	public boolean showUnsynced = false;
	public int syncOffsetMs = 0;
	public int bridgePort = 24850;
	public boolean hudEnabled = true;

	// ---- Spotify Premium (Web API, behind the password)
	public boolean premiumUnlocked = false;
	public boolean useSpotifyAccount = false;
	public String spotifyClientId = "";
	public String spotifyRefreshToken = "";

	public ModSettings copy() {
		ModSettings c = new ModSettings();
		SettingsStore.copyFields(this, c);
		c.providerOrder = new ArrayList<>(providerOrder);
		c.disabledProviders = new ArrayList<>(disabledProviders);
		return c;
	}

	/** Clamps every value into its valid range and repairs the provider list. */
	public void sanitize() {
		sungColor &= 0xFFFFFF;
		unsungColor &= 0xFFFFFF;
		inactiveColor &= 0xFFFFFF;
		glowColor &= 0xFFFFFF;
		letterSpacing = clamp(letterSpacing, -1f, 4f);
		animationIntensity = clamp(animationIntensity, 0f, 2f);
		backgroundOpacity = clamp(backgroundOpacity, 0f, 1f);
		textScale = clamp(textScale, MIN_SCALE, MAX_SCALE);
		glowStrength = clamp(glowStrength, 0f, 1f);
		sunReflection = clamp(sunReflection, 0f, 1f);
		skyTint = clamp(skyTint, 0f, 1f);
		rainDropDensity = clamp(rainDropDensity, 0f, 1f);
		syncOffsetMs = Math.max(-3000, Math.min(3000, syncOffsetMs));
		if (bridgePort < 1024 || bridgePort > 65535) {
			bridgePort = 24850;
		}
		if (animationStyle == null) {
			animationStyle = AnimationStyle.SPICY;
		}
		if (layout == null) {
			layout = LyricsLayout.SKY;
		}
		if (textEffect == null) {
			textEffect = dev.delusional.sync.core.style.TextEffect.PLAIN;
		}
		rowWidth = clamp(rowWidth, 60f, 220f);
		presetId = presetId == null ? "custom" : presetId;
		if (placement == null) {
			placement = LyricsPlacement.WORLD;
		}
		if (shaderMode == null) {
			shaderMode = ShaderMode.AUTO;
		}
		fontId = fontId == null || fontId.isBlank() ? DEFAULT_FONT : fontId;
		customFontId = customFontId == null ? "" : customFontId.trim();
		spicyApiKey = spicyApiKey == null ? "" : spicyApiKey.trim();
		spotifyClientId = spotifyClientId == null ? "" : spotifyClientId.trim();
		spotifyRefreshToken = spotifyRefreshToken == null ? "" : spotifyRefreshToken.trim();
		paletteId = paletteId == null ? "custom" : paletteId;

		Set<String> order = new LinkedHashSet<>();
		if (providerOrder != null) {
			for (String id : providerOrder) {
				if (Providers.DEFAULT_ORDER.contains(id)) {
					order.add(id);
				}
			}
		}
		order.addAll(Providers.DEFAULT_ORDER);
		providerOrder = new ArrayList<>(order);
		List<String> disabled = new ArrayList<>();
		if (disabledProviders != null) {
			for (String id : disabledProviders) {
				if (Providers.DEFAULT_ORDER.contains(id) && !disabled.contains(id)) {
					disabled.add(id);
				}
			}
		}
		disabledProviders = disabled;
	}

	/**
	 * Upgrades settings saved by an older version. Version 2: lines are placed and sized automatically, and
	 * the Minecraft font is the default (the TrueType fonts were too slow on some graphics cards).
	 */
	public void migrate() {
		if (version < 2) {
			fontId = DEFAULT_FONT;
			textScale = 1f;
		}
		if (version < 3) {
			// version 3: the look of the "Show the Lyrics" videos is the base design
			layout = LyricsLayout.SCATTER;
			dev.delusional.sync.core.color.Palette dusk = dev.delusional.sync.core.color.Palettes.byId("dusk");
			if (dusk != null) {
				dev.delusional.sync.core.color.Palettes.apply(dusk, this);
			}
		}
		if (version < 4) {
			// version 4: the field video ("Clean" preset, lyrics flying in the sky) and the new menu
			dev.delusional.sync.core.style.Presets.apply(dev.delusional.sync.core.style.Presets.byId("clean"), this);
			layout = LyricsLayout.SKY;
			showTopStrip = false;
			widgetLeft = true;
			rowWidth = 104f;
		}
		if ("spicy".equals(paletteId) || "lavender".equals(paletteId)) {
			paletteId = "mono";
		}
		version = CURRENT_VERSION;
	}

	public String effectiveFontId() {
		if ("custom".equals(fontId)) {
			return customFontId.isBlank() ? "minecraft:default" : customFontId;
		}
		return fontId;
	}

	private static float clamp(float v, float min, float max) {
		if (Float.isNaN(v)) {
			return min;
		}
		return Math.max(min, Math.min(max, v));
	}
}
