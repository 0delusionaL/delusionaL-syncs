package dev.delusional.sync.core.anim;

/**
 * Per-letter animation maths for the four display styles. Everything is a pure function of time, so the
 * renderer needs no per-letter state.
 *
 * <p>Offsets are in font pixels (a Minecraft text line is 9 px tall); negative {@code yOffset} moves up.
 */
public final class GlyphAnimator {
	/** Words held at least this long animate letter by letter in the Spicy style. */
	public static final long HELD_WORD_MS = 1500;

	public enum LineState { ACTIVE, PAST, FUTURE }

	/**
	 * @param fill   0 = unsung colour, 1 = sung colour
	 * @param glow   0..1 extra brightness/halo
	 * @param alpha  opacity multiplier
	 */
	public record Visual(float fill, float scale, float yOffset, float glow, float alpha) {
		public static final Visual REST = new Visual(0, 1, 0, 0, 1);
		public static final Visual DONE = new Visual(1, 1, 0, 0, 1);
	}

	private GlyphAnimator() {
	}

	/** Font pixels a sung word stays lifted in the Spicy and Standard styles. */
	public static final float SUNG_LIFT = 1.1f;
	/** Font pixels a word waiting to be sung sits lower. */
	public static final float UNSUNG_DROP = 0.35f;

	/**
	 * Target look of one letter. In the moving styles the renderer eases towards it with springs (see
	 * {@link LinePresenter}), so the targets may change abruptly.
	 */
	public static Visual compute(AnimationStyle style, float intensity, boolean wordSync, long start, long end, int letter,
			int letters, long t, LineState state) {
		boolean lifts = style == AnimationStyle.SPICY || style == AnimationStyle.STANDARD;
		if (state == LineState.FUTURE) {
			return new Visual(0, 1, lifts && wordSync ? UNSUNG_DROP * intensity : 0, 0, 1);
		}
		if (state == LineState.PAST) {
			return new Visual(1, 1, lifts && wordSync ? -SUNG_LIFT * intensity : 0, 0, 1);
		}
		if (!wordSync) {
			return lineSynced(style, intensity, start, t);
		}
		long duration = Math.max(1, end - start);
		if (t < start) {
			return new Visual(0, 1, lifts ? UNSUNG_DROP * intensity : 0, 0, 1);
		}
		float p = Curves.clamp01((t - start) / (float) duration);
		int count = Math.max(1, letters);
		return switch (style) {
			case SIMPLE -> new Visual(wipe(p, letter, count, 0.35f), 1, 0, 0, 1);
			case SPICY -> spicy(intensity, duration, start, letter, count, t, p);
			case TOXI -> toxi(intensity, start, end, letter, count, t, p);
			case STANDARD -> standard(intensity, start, end, t);
		};
	}

	/** Line-synced lyrics have no word timing: the whole line lights up together, with a short glow. */
	private static Visual lineSynced(AnimationStyle style, float intensity, long start, long t) {
		float since = Math.max(0, t - start);
		return switch (style) {
			case SIMPLE -> Visual.DONE;
			case TOXI -> new Visual(1, 1, 0, Math.max(0, 1 - since / 500f) * 0.7f, 1);
			case STANDARD, SPICY -> new Visual(1, 1, 0, Math.max(0, 1 - since / 900f) * 0.5f * intensity, 1);
		};
	}

	/**
	 * Spicy Lyrics: the word rises gradually over the whole time it is sung (not in a quick hop), glows
	 * while it is sung and then stays slightly lifted. Long held words rise letter by letter.
	 */
	private static Visual spicy(float intensity, long duration, long start, int letter, int letters, long t, float p) {
		if (p >= 1f) {
			return new Visual(1, 1, -SUNG_LIFT * intensity, 0, 1);
		}
		boolean held = duration >= HELD_WORD_MS && letters >= 2 && letters <= 14;
		if (held) {
			float slot = duration / (float) letters;
			float lp = Curves.clamp01((t - (start + letter * slot)) / (slot * 1.6f));
			float y = Curves.lerp(UNSUNG_DROP, -2.4f, Curves.sineInOut(lp));
			float scale = Curves.keyframes(lp, 0f, 1f, 0.7f, 1.06f, 1f, 1.03f);
			float glow = Curves.keyframes(lp, 0f, 0f, 0.3f, 1f, 1f, 0.8f);
			float fill = Curves.smoothstep(-0.1f, 0.6f, lp);
			return new Visual(fill, scaleWithIntensity(scale, intensity), y * intensity, glow * intensity, 1);
		}
		float y = Curves.lerp(UNSUNG_DROP, -1.9f, Curves.sineInOut(p));
		float scale = Curves.keyframes(p, 0f, 1f, 0.65f, 1.035f, 1f, 1f);
		float glow = Curves.keyframes(p, 0f, 0f, 0.2f, 1f, 0.75f, 1f, 1f, 0.35f);
		return new Visual(wipe(p, letter, letters, 0.4f), scaleWithIntensity(scale, intensity), y * intensity, glow * 0.6f * intensity, 1);
	}

	private static Visual toxi(float intensity, long start, long end, int letter, int letters, long t, float p) {
		float u = Curves.clamp01((t - start) / 450f);
		float eased = Curves.cubicBezier(0.34f, 1.56f, 0.64f, 1f, u);
		float tri = eased < 0.35f ? eased / 0.35f : 1f - (eased - 0.35f) / 0.65f;
		float y = 2.0f * intensity * tri;
		if (t >= end) {
			float bloom = Math.max(0, 1 - (t - end) / 400f) * 0.7f;
			return new Visual(1, 1, u < 1 ? y : 0, bloom, 1);
		}
		return new Visual(wipe(p, letter, letters, 0.5f), 1, y, 0.8f * intensity, 1);
	}

	private static Visual standard(float intensity, long start, long end, long t) {
		float since = t - start;
		if (t >= end) {
			return new Visual(1, 1, -SUNG_LIFT * 0.6f * intensity, 0, 1);
		}
		float lit = Curves.clamp01(since / 200f);
		float grow = Curves.cubicBezier(0.34f, 1.56f, 0.64f, 1f, Curves.clamp01(since / 600f));
		float scale = 1 + 0.03f * intensity * grow;
		return new Visual(lit, scale, -SUNG_LIFT * 0.8f * intensity * Curves.clamp01(grow), 0.6f * intensity, 1);
	}

	private static float scaleWithIntensity(float scale, float intensity) {
		return 1 + (scale - 1) * intensity;
	}

	/** Left-to-right wipe across a syllable with a soft edge {@code soft} (fraction of the syllable). */
	public static float wipe(float p, int letter, int letters, float soft) {
		if (p <= 0) {
			return 0;
		}
		if (p >= 1) {
			return 1;
		}
		float position = -soft + (1 + 2 * soft) * p;
		float center = (letter + 0.5f) / letters;
		return Curves.clamp01((position - center) / soft + 0.5f);
	}
}
