package dev.delusional.sync.core.anim;

import java.util.List;

import dev.delusional.sync.core.lyrics.LyricLine;
import dev.delusional.sync.core.lyrics.Syllable;
import dev.delusional.sync.core.lyrics.SyncType;

/**
 * Everything about how one shown line looks at a moment: per-letter position, size, opacity, glow and
 * colour mix. The world renderer and the settings preview both draw from it, so the preview shows exactly
 * what appears in the world.
 *
 * <p>A line has its own life: letters appear one after another when the line is shown, rise slowly as
 * they are sung (springs ease every move), and the line fades out upwards when the next one comes.
 *
 * <p>Units are font pixels relative to the centre of the line block; {@code +y} is down.
 */
public final class LinePresenter {
	public static final float ROW_HEIGHT = 10f;
	public static final long ENTER_MS = 450;
	public static final long STAGGER_MS = 14;
	public static final long MAX_STAGGER_MS = 280;
	public static final long EXIT_MS = 380;
	static final float ENTER_RISE = 3.5f;
	static final float EXIT_RISE = 2.5f;

	private final LyricLine line;
	private final List<Syllable> syllables;
	private final LineLayout layout;
	private final boolean wordSync;
	private final boolean staticLyrics;
	private final long enteredAt;
	private long exitAt = -1;
	private final Springs lift;
	private final Springs size;
	private final Springs shine;
	private final int[] order;
	private final boolean staggered;
	private boolean primed;

	/** Glyph centre X (fixed), and per-frame outputs. */
	public final float[] x;
	public final float[] y;
	public final float[] scale;
	public final float[] alpha;
	public final float[] glow;
	/** 0 = unsung colour, 1 = sung colour. */
	public final float[] fill;

	public LinePresenter(LyricLine line, List<Syllable> syllables, LineLayout layout, SyncType type, long nowMs) {
		this(line, syllables, layout, type, nowMs, true);
	}

	/**
	 * @param staggered {@code true}: letters appear one after another and rise into place; {@code false}: the
	 *                  whole line fades in at once (the sky layout of the field video)
	 */
	public LinePresenter(LyricLine line, List<Syllable> syllables, LineLayout layout, SyncType type, long nowMs, boolean staggered) {
		this.staggered = staggered;
		this.line = line;
		this.syllables = syllables;
		this.layout = layout;
		this.wordSync = type == SyncType.WORD;
		this.staticLyrics = type == SyncType.STATIC;
		this.enteredAt = nowMs;
		int n = layout.glyphs().size();
		lift = new Springs(n);
		size = new Springs(n);
		shine = new Springs(n);
		order = new int[n];
		x = new float[n];
		y = new float[n];
		scale = new float[n];
		alpha = new float[n];
		glow = new float[n];
		fill = new float[n];
		int visible = 0;
		for (int i = 0; i < n; i++) {
			LineLayout.Glyph g = layout.glyphs().get(i);
			x[i] = g.x() - layout.rowWidth(g.row()) / 2f + g.advance() / 2f;
			order[i] = g.space() ? visible : visible++;
		}
	}

	public LyricLine line() {
		return line;
	}

	public LineLayout layout() {
		return layout;
	}

	public float height() {
		return layout.rows() * ROW_HEIGHT;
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

	static Springs.Tuning liftTuning(AnimationStyle style) {
		return switch (style) {
			case SPICY -> new Springs.Tuning(1.25f, 0.8f);
			case STANDARD -> new Springs.Tuning(2.2f, 0.85f);
			case TOXI -> new Springs.Tuning(6.5f, 0.5f);
			case SIMPLE -> Springs.Tuning.INSTANT;
		};
	}

	private static Springs.Tuning sizeTuning(AnimationStyle style) {
		return switch (style) {
			case SPICY -> new Springs.Tuning(2.0f, 0.7f);
			case STANDARD -> new Springs.Tuning(2.6f, 0.75f);
			case TOXI -> new Springs.Tuning(6f, 0.6f);
			case SIMPLE -> Springs.Tuning.INSTANT;
		};
	}

	private static Springs.Tuning glowTuning(AnimationStyle style) {
		return switch (style) {
			case SPICY -> new Springs.Tuning(1.5f, 1f);
			case STANDARD -> new Springs.Tuning(2.2f, 1f);
			case TOXI -> new Springs.Tuning(4f, 1f);
			case SIMPLE -> Springs.Tuning.INSTANT;
		};
	}

	/**
	 * @param songMs playback position
	 * @param nowMs  wall clock, drives the appear/disappear animation
	 * @param dt     seconds since the previous update (drives the springs)
	 */
	public void update(long songMs, long nowMs, float dt, AnimationStyle style, float intensity) {
		// Word-synced lines are judged word by word (a word before its start looks unsung), so only the end
		// of the line matters; line-synced lines light up when the line starts.
		GlyphAnimator.LineState state;
		if (staticLyrics) {
			state = GlyphAnimator.LineState.ACTIVE;
		} else if (songMs >= line.endMs()) {
			state = GlyphAnimator.LineState.PAST;
		} else if (!wordSync && songMs < line.startMs()) {
			state = GlyphAnimator.LineState.FUTURE;
		} else {
			state = GlyphAnimator.LineState.ACTIVE;
		}
		Springs.Tuning liftT = liftTuning(style);
		Springs.Tuning sizeT = sizeTuning(style);
		Springs.Tuning glowT = glowTuning(style);
		float totalHeight = height();
		float exitP = exitAt < 0 ? 0f : Curves.clamp01((nowMs - exitAt) / (float) EXIT_MS);
		float exitAlpha = 1f - Curves.smoothstep(exitP);
		float exitRise = -EXIT_RISE * Curves.easeOutCubic(exitP);

		List<LineLayout.Glyph> glyphs = layout.glyphs();
		for (int i = 0; i < glyphs.size(); i++) {
			LineLayout.Glyph g = glyphs.get(i);
			float rowCenter = -totalHeight / 2f + g.row() * ROW_HEIGHT + 4.5f;
			if (g.space() || g.syllable() < 0 || g.syllable() >= syllables.size()) {
				y[i] = rowCenter;
				scale[i] = 1f;
				alpha[i] = 0f;
				glow[i] = 0f;
				fill[i] = 0f;
				continue;
			}
			Syllable syllable = syllables.get(g.syllable());
			GlyphAnimator.Visual target = GlyphAnimator.compute(style, intensity, wordSync, syllable.startMs(), syllable.endMs(),
					g.letter(), g.letters(), songMs, state);
			float ly;
			float ls;
			float lg;
			if (!primed) {
				lift.snap(i, target.yOffset());
				size.snap(i, target.scale());
				shine.snap(i, target.glow());
				ly = target.yOffset();
				ls = target.scale();
				lg = target.glow();
			} else {
				ly = lift.step(i, target.yOffset(), dt, liftT);
				ls = size.step(i, target.scale(), dt, sizeT);
				lg = Math.max(0f, shine.step(i, target.glow(), dt, glowT));
			}

			long delay = staggered ? Math.min(order[i] * STAGGER_MS, MAX_STAGGER_MS) : 0;
			float enterP = Curves.clamp01((nowMs - enteredAt - delay) / (float) (staggered ? ENTER_MS : ENTER_MS * 3 / 4));
			float enterEase = Curves.easeOutCubic(enterP);

			y[i] = rowCenter + ly + (staggered ? (1f - enterEase) * ENTER_RISE + exitRise : 0f);
			scale[i] = ls * (staggered ? 0.94f + 0.06f * enterEase : 1f);
			alpha[i] = target.alpha() * Curves.smoothstep(enterP) * exitAlpha;
			glow[i] = lg;
			fill[i] = target.fill();
		}
		primed = true;
	}
}
