package dev.delusional.sync.core.style;

import java.util.List;

import dev.delusional.sync.core.anim.AnimationStyle;
import dev.delusional.sync.core.settings.ModSettings;

/** The presets of the menu, in the order of the "Show the Lyrics" video. */
public final class Presets {
	public static final String DEFAULT = "clean";
	public static final String MC = "minecraft:default";
	public static final String SERIF = "delusional_sync:lora";
	public static final String SERIF_ITALIC = "delusional_sync:lora_italic";

	public static final List<LyricPreset> ALL = List.of(
			new LyricPreset("clean", "Clean", 0xE4EEFA, 0x8C9AB0, 0xFFFFFF, TextEffect.PLAIN, MC, false, false, false, false, true,
					AnimationStyle.SIMPLE),
			new LyricPreset("neon", "Neon", 0xFF86EA, 0x9A3D8C, 0xFF2FD8, TextEffect.GLOW, MC, false, false, false, false, false,
					AnimationStyle.STANDARD),
			new LyricPreset("music_video", "Music Video", 0xFFF4DF, 0xB8AE9C, 0xFFE6B0, TextEffect.GLOW, MC, true, false, true, false, true,
					AnimationStyle.STANDARD),
			new LyricPreset("rainbow_wave", "Rainbow Wave", 0xFFFFFF, 0xB0B0B0, 0xFFFFFF, TextEffect.RAINBOW, MC, false, false, false, true,
					true, AnimationStyle.SIMPLE),
			new LyricPreset("karaoke", "Karaoke", 0xFFE45C, 0xD9822B, 0xFFD36B, TextEffect.KARAOKE, MC, false, false, false, false, true,
					AnimationStyle.SIMPLE),
			new LyricPreset("sunset", "Sunset", 0xFFB04A, 0xA8603A, 0xFF4D6D, TextEffect.GRADIENT, MC, false, false, true, false, true,
					AnimationStyle.STANDARD),
			new LyricPreset("retro", "Retro", 0x7FF0C6, 0x3E8F74, 0x7FF0C6, TextEffect.PLAIN, MC, true, false, false, false, true,
					AnimationStyle.SIMPLE),
			new LyricPreset("elegant", "Elegant", 0xF2E8D2, 0x9C927E, 0xFFF1D0, TextEffect.GLOW, SERIF, false, false, false, false, false,
					AnimationStyle.SPICY),
			new LyricPreset("dreamy", "Dreamy", 0xD2C2FF, 0x8574B8, 0xB49CFF, TextEffect.GLOW, SERIF_ITALIC, false, false, false, false, false,
					AnimationStyle.SPICY),
			new LyricPreset("poster", "Poster", 0xFFD23F, 0xB08A1E, 0xFF9F1C, TextEffect.PLAIN, MC, true, false, true, false, true,
					AnimationStyle.TOXI));

	private Presets() {
	}

	public static LyricPreset byId(String id) {
		for (LyricPreset p : ALL) {
			if (p.id().equals(id)) {
				return p;
			}
		}
		return null;
	}

	public static void apply(LyricPreset p, ModSettings s) {
		s.presetId = p.id();
		s.sungColor = p.sung();
		s.unsungColor = p.unsung();
		s.inactiveColor = p.unsung();
		s.glowColor = p.glow();
		s.textEffect = p.effect();
		s.fontId = p.fontId();
		s.uppercase = p.uppercase();
		s.italic = p.italic();
		s.bold = p.bold();
		s.wave = p.wave();
		s.textShadow = p.shadow();
		s.animationStyle = p.animation();
		s.letterSpacing = 0f;
		s.paletteId = "custom";
	}
}
