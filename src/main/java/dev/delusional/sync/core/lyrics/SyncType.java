package dev.delusional.sync.core.lyrics;

/** How precisely lyrics are timed. Order matters: higher ordinal = less precise. */
public enum SyncType {
	/** Every word or syllable has its own timing ("пословный синк"). */
	WORD,
	/** Only whole lines are timed ("построчный синк"). */
	LINE,
	/** No timing at all. */
	STATIC
}
