package dev.delusional.sync.core.anim;

import java.util.List;

/**
 * Look of one phrase over time, in the "Show the Lyrics" style: a word pops into place (from slightly
 * bigger and lower) at the moment it is sung, shows in the fresh colour while it is sung and then cools
 * down to the normal colour. Every word sits at its own small tilt and height, like hand-placed letters.
 * Used by the world renderer and the settings preview alike.
 *
 * <p>All outputs are per word, in font pixels relative to the centre of the phrase; {@code +y} is down.
 */
public final class PhrasePresenter {
	public static final long POP_MS = 320;
	public static final long COOL_MS = 1400;
	public static final long EXIT_MS = 650;
	static final float POP_SCALE = 0.32f;
	static final float POP_RISE = 3.5f;
	static final float EXIT_RISE = 3f;
	static final float MAX_TILT = 0.07f;
	static final float MAX_DY = 1.2f;

	private final Phrases.Phrase phrase;
	private final LineLayout layout;
	private final long[] wordStart;
	private final long[] wordEnd;
	/** First and one-past-last glyph of each word. */
	public final int[] firstGlyph;
	public final int[] endGlyph;
	/** Fixed per word: centre x, left x, width, tilt (radians), height offset. */
	public final float[] centerX;
	public final float[] leftX;
	public final float[] width;
	public final float[] tilt;
	private final float[] dy;
	/** Per frame, per word. */
	public final float[] y;
	public final float[] scale;
	public final float[] alpha;
	/** 1 = fresh colour (just sung), 0 = settled colour. */
	public final float[] fresh;
	private long exitAt = -1;

	public PhrasePresenter(Phrases.Phrase phrase, LineLayout layout, long seed) {
		this.phrase = phrase;
		this.layout = layout;
		int words = phrase.words().size();
		wordStart = new long[words];
		wordEnd = new long[words];
		firstGlyph = new int[words];
		endGlyph = new int[words];
		centerX = new float[words];
		leftX = new float[words];
		width = new float[words];
		tilt = new float[words];
		dy = new float[words];
		y = new float[words];
		scale = new float[words];
		alpha = new float[words];
		fresh = new float[words];

		// glyph -> word: syllable indices of the phrase map to words in order
		int[] syllableWord = new int[phrase.syllables().size()];
		int s = 0;
		for (int w = 0; w < words; w++) {
			Phrases.Word word = phrase.words().get(w);
			wordStart[w] = word.startMs();
			wordEnd[w] = Math.max(word.endMs(), word.startMs());
			for (int k = 0; k < word.syllables().size() && s < syllableWord.length; k++) {
				syllableWord[s++] = w;
			}
		}
		java.util.Arrays.fill(firstGlyph, -1);
		List<LineLayout.Glyph> glyphs = layout.glyphs();
		float rowHalf = layout.rows() > 0 ? layout.rowWidth(0) / 2f : 0f;
		for (int i = 0; i < glyphs.size(); i++) {
			LineLayout.Glyph g = glyphs.get(i);
			if (g.space() || g.syllable() < 0 || g.syllable() >= syllableWord.length) {
				continue;
			}
			int w = syllableWord[g.syllable()];
			if (firstGlyph[w] < 0) {
				firstGlyph[w] = i;
				leftX[w] = g.x() - rowHalf;
			}
			endGlyph[w] = i + 1;
			width[w] = g.x() + g.advance() - rowHalf - leftX[w];
		}
		java.util.Random random = new java.util.Random(seed);
		for (int w = 0; w < words; w++) {
			if (firstGlyph[w] < 0) {
				firstGlyph[w] = 0;
				endGlyph[w] = 0;
			}
			centerX[w] = leftX[w] + width[w] / 2f;
			tilt[w] = (random.nextFloat() * 2f - 1f) * MAX_TILT;
			dy[w] = (random.nextFloat() * 2f - 1f) * MAX_DY;
		}
	}

	public Phrases.Phrase phrase() {
		return phrase;
	}

	public LineLayout layout() {
		return layout;
	}

	public int words() {
		return wordStart.length;
	}

	public float widthPx() {
		return layout.width();
	}

	public float heightPx() {
		return layout.rows() * LinePresenter.ROW_HEIGHT;
	}

	public void beginExit(long nowMs) {
		if (exitAt < 0) {
			exitAt = nowMs;
		}
	}

	public boolean exiting() {
		return exitAt >= 0;
	}

	public boolean finished(long nowMs) {
		return exitAt >= 0 && nowMs - exitAt >= EXIT_MS;
	}

	/**
	 * @param songMs playback position (drives the word pops)
	 * @param nowMs  wall clock (drives the fade-out)
	 */
	public void update(long songMs, long nowMs, float intensity) {
		float exitP = exitAt < 0 ? 0f : Curves.clamp01((nowMs - exitAt) / (float) EXIT_MS);
		float exitAlpha = 1f - Curves.smoothstep(exitP);
		float exitRise = -EXIT_RISE * Curves.easeOutCubic(exitP);
		float rowCenter = -heightPx() / 2f + 4.5f;
		for (int w = 0; w < wordStart.length; w++) {
			if (songMs < wordStart[w]) {
				alpha[w] = 0f;
				scale[w] = 1f + POP_SCALE * intensity;
				y[w] = rowCenter + dy[w] + POP_RISE;
				fresh[w] = 1f;
				continue;
			}
			float pop = Curves.easeOutCubic(Curves.clamp01((songMs - wordStart[w]) / (float) POP_MS));
			alpha[w] = Curves.smoothstep(Curves.clamp01((songMs - wordStart[w]) / (POP_MS * 0.6f))) * exitAlpha;
			scale[w] = 1f + POP_SCALE * intensity * (1f - pop);
			y[w] = rowCenter + dy[w] + POP_RISE * (1f - pop) + exitRise;
			fresh[w] = songMs < wordEnd[w] ? 1f : 1f - Curves.clamp01((songMs - wordEnd[w]) / (float) COOL_MS);
		}
	}

	/** {@code true} once the first word has started. */
	public boolean started(long songMs) {
		return wordStart.length > 0 && songMs >= wordStart[0];
	}
}
