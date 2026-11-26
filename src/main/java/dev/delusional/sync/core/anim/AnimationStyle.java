package dev.delusional.sync.core.anim;

/** Lyric display styles, modelled after the previews in AMLL TTML Tool. */
public enum AnimationStyle {
	SPICY("Spicy Lyrics"),
	TOXI("Toxi"),
	STANDARD("Standard (как Apple Music)"),
	SIMPLE("Простой");

	private final String label;

	AnimationStyle(String label) {
		this.label = label;
	}

	public String label() {
		return label;
	}

	public AnimationStyle next() {
		AnimationStyle[] all = values();
		return all[(ordinal() + 1) % all.length];
	}
}
