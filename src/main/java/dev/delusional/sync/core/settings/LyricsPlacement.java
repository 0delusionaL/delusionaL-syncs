package dev.delusional.sync.core.settings;

/** Where the lyrics live while the player walks around. */
public enum LyricsPlacement {
	/** Each line stands in the world, beside the player's path, and stays there. */
	WORLD("В мире"),
	/** Lines travel in front of the camera, left or right of the centre. */
	CAMERA("На камере");

	private final String label;

	LyricsPlacement(String label) {
		this.label = label;
	}

	public String label() {
		return label;
	}

	public LyricsPlacement next() {
		LyricsPlacement[] all = values();
		return all[(ordinal() + 1) % all.length];
	}
}
