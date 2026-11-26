package dev.delusional.sync.core.style;

/** How the letters of a line are coloured. */
public enum TextEffect {
	/** One colour for the whole line (the "Clean" look of the field video). */
	PLAIN,
	/** Sung part in one colour, the rest in another, filling word by word. */
	KARAOKE,
	/** One colour with a soft halo around the letters. */
	GLOW,
	/** Every letter its own colour, the colours slowly running along the line. */
	RAINBOW,
	/** Colour running from the first to the last letter (sung colour to glow colour). */
	GRADIENT;

	public String key() {
		return "effect." + name().toLowerCase(java.util.Locale.ROOT);
	}

	public TextEffect next() {
		TextEffect[] all = values();
		return all[(ordinal() + 1) % all.length];
	}
}
