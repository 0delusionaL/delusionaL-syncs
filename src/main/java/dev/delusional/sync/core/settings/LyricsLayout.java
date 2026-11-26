package dev.delusional.sync.core.settings;

/** How lyrics are laid out in the world. */
public enum LyricsLayout {
	/** Each line appears far away in the sky and slowly flies towards you (the field video). */
	SKY("Небо"),
	/** Lines cut into short phrases scattered around you, words pop in as they are sung. */
	SCATTER("Россыпь фраз"),
	/** One whole line at a time. */
	LINE("Одна строка");

	private final String label;

	LyricsLayout(String label) {
		this.label = label;
	}

	public String label() {
		return label;
	}

	public String key() {
		return "layout." + name().toLowerCase(java.util.Locale.ROOT);
	}

	public LyricsLayout next() {
		LyricsLayout[] all = values();
		return all[(ordinal() + 1) % all.length];
	}
}
