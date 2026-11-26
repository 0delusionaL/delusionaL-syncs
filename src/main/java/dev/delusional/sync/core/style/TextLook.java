package dev.delusional.sync.core.style;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import dev.delusional.sync.core.color.Colors;
import dev.delusional.sync.core.lyrics.Syllable;

/**
 * Colour and motion of single letters for the text effects; shared by the world, the preview and the preset
 * cards so they all look the same.
 */
public final class TextLook {
	/** Hue step between neighbouring letters of the rainbow (degrees). */
	static final float RAINBOW_STEP = 26f;
	/** How fast the rainbow runs along the line (degrees per second). */
	static final float RAINBOW_SPEED = 90f;
	static final float WAVE_AMPLITUDE = 1.3f;

	private TextLook() {
	}

	/**
	 * @param fill  0..1, how much of this letter is sung (used by {@link TextEffect#KARAOKE})
	 * @param index letter index in the line (rainbow)
	 * @param along 0..1 position of the letter from the left edge to the right edge (gradient)
	 */
	public static int color(TextEffect effect, int sung, int unsung, int glow, float fill, int index, float along, long nowMs) {
		return switch (effect) {
			case PLAIN, GLOW -> sung;
			case KARAOKE -> Colors.lerpRgb(unsung, sung, fill);
			case RAINBOW -> Colors.hsvToRgb(hue(index, nowMs), 0.62f, 1f);
			case GRADIENT -> Colors.lerpRgb(sung, glow, Math.max(0f, Math.min(1f, along)));
		};
	}

	static float hue(int index, long nowMs) {
		float h = (index * RAINBOW_STEP - (nowMs % 100_000L) / 1000f * RAINBOW_SPEED) % 360f;
		return (h < 0 ? h + 360f : h) / 360f;
	}

	/** Vertical offset (font pixels) of a letter in the wave. */
	public static float wave(int index, long nowMs) {
		return (float) Math.sin(nowMs / 170.0 + index * 0.55) * WAVE_AMPLITUDE;
	}

	/** Whether this effect draws a halo around the letters. */
	public static boolean halo(TextEffect effect) {
		return effect == TextEffect.GLOW || effect == TextEffect.GRADIENT;
	}

	/** The syllables as they are shown: in capitals when the style asks for it. */
	public static List<Syllable> transform(List<Syllable> syllables, boolean uppercase) {
		if (!uppercase) {
			return syllables;
		}
		List<Syllable> out = new ArrayList<>(syllables.size());
		for (Syllable s : syllables) {
			out.add(new Syllable(s.text().toUpperCase(Locale.ROOT), s.startMs(), s.endMs(), s.joinsNext()));
		}
		return out;
	}
}
