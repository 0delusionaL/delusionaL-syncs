package dev.delusional.sync.core.style;

import dev.delusional.sync.core.anim.AnimationStyle;

/**
 * A complete look for the lyrics: colours, effect, font and letter style. Picking a preset in the menu
 * copies all of it into the settings, where every value can still be changed by hand.
 */
public record LyricPreset(String id, String name, int sung, int unsung, int glow, TextEffect effect, String fontId,
		boolean uppercase, boolean italic, boolean bold, boolean wave, boolean shadow, AnimationStyle animation) {
}
