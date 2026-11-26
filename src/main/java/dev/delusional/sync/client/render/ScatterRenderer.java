package dev.delusional.sync.client.render;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.phys.Vec3;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;

import dev.delusional.sync.client.McFonts;
import dev.delusional.sync.core.anim.LineLayout;
import dev.delusional.sync.core.anim.PhrasePresenter;
import dev.delusional.sync.core.anim.Phrases;
import dev.delusional.sync.core.color.Colors;
import dev.delusional.sync.core.lyrics.Lyrics;
import dev.delusional.sync.core.place.LyricPlacer;
import dev.delusional.sync.core.settings.ModSettings;
import dev.delusional.sync.core.style.TextEffect;
import dev.delusional.sync.core.style.TextLook;

/**
 * The "Show the Lyrics" look: lines are cut into short phrases, each phrase gets its own place in the world
 * (next to the previous one, above or below, or a fresh spot beside your path), and its words pop in one by
 * one as they are sung. The last few phrases stay visible around you and fade out as new ones come.
 *
 * <p>When lyrics follow the camera (camera placement or fast movement), phrases float in front of the view
 * in alternating slots left and right of the centre.
 */
final class ScatterRenderer {
	static final int MAX_VISIBLE = 3;
	static final long LINGER_MS = 4000;
	static final long LEAD_MS = 60;
	private static final float MAX_ROW_WIDTH = 260f;
	private static final float[] FOLLOW_PITCH_DEG = {-1f, -9f, 7f};

	private final LyricsWorldRenderer host;

	private static final class Shown {
		final int index;
		final PhrasePresenter presenter;
		final FormattedCharSequence[] wordText;
		final FormattedCharSequence[] glyphText;
		final int side;
		final float sideFactor;
		final int slot;
		LyricsWorldRenderer.Anchor anchor;

		Shown(int index, PhrasePresenter presenter, FormattedCharSequence[] wordText, FormattedCharSequence[] glyphText, int side,
				float sideFactor, int slot) {
			this.index = index;
			this.presenter = presenter;
			this.wordText = wordText;
			this.glyphText = glyphText;
			this.side = side;
			this.sideFactor = sideFactor;
			this.slot = slot;
		}
	}

	private final List<Shown> shown = new ArrayList<>();
	private List<Phrases.Phrase> phrases = List.of();
	private Lyrics builtFor;
	private String signature;
	private int lastSide = -1;
	private int slotCounter;

	ScatterRenderer(LyricsWorldRenderer host) {
		this.host = host;
	}

	void frame(LevelRenderContext context, Minecraft mc, ClientLevel level, LocalPlayer player, Vec3 cam, float camYaw, float camPitch,
			boolean follow, boolean teleported, long t, long now, boolean show, Lyrics lyrics, ModSettings s, Font font, Style style) {
		String sig = s.effectiveFontId() + "|" + s.italic + "|" + s.bold + "|" + s.uppercase + "|" + s.letterSpacing + "|" + s.textScale;
		if (lyrics != builtFor || !sig.equals(signature)) {
			builtFor = lyrics;
			signature = sig;
			phrases = Phrases.all(lyrics);
			shown.clear();
		}
		if (teleported) {
			shown.clear();
		}

		if (show) {
			List<Integer> wanted = wanted(t);
			for (Iterator<Shown> it = shown.iterator(); it.hasNext();) {
				Shown sh = it.next();
				Phrases.Phrase p = phrases.get(sh.index);
				if (p.startMs() - LEAD_MS > t + 500) {
					it.remove(); // seeked backwards
				} else if (!wanted.contains(sh.index)) {
					sh.presenter.beginExit(now);
				}
			}
			for (int index : wanted) {
				if (find(index) == null) {
					Shown created = create(index, font, style, s);
					created.anchor = follow ? followAnchor(created, cam, level, player, s)
							: placeNear(created, cam, camYaw, camPitch, level, player, s);
					shown.add(created);
				}
			}
		} else {
			for (Shown sh : shown) {
				sh.presenter.beginExit(now);
			}
		}

		for (Iterator<Shown> it = shown.iterator(); it.hasNext();) {
			Shown sh = it.next();
			if (sh.presenter.finished(now)) {
				it.remove();
				continue;
			}
			if (follow && !sh.presenter.exiting()) {
				sh.anchor = followAnchor(sh, cam, level, player, s);
			}
			sh.presenter.update(t, now, s.animationIntensity);
			draw(context, cam, sh, now, s, mc, level, style);
		}
	}

	/** Indices of the phrases to show now: started, not long over, newest {@link #MAX_VISIBLE}. */
	private List<Integer> wanted(long t) {
		List<Integer> out = new ArrayList<>(MAX_VISIBLE);
		int newest = -1;
		for (int i = 0; i < phrases.size(); i++) {
			if (phrases.get(i).startMs() - LEAD_MS <= t) {
				newest = i;
			}
		}
		for (int i = newest; i >= 0 && out.size() < MAX_VISIBLE; i--) {
			if (t < phrases.get(i).endMs() + LINGER_MS) {
				out.add(i);
			} else {
				break;
			}
		}
		return out;
	}

	private Shown find(int index) {
		for (Shown sh : shown) {
			if (sh.index == index) {
				return sh;
			}
		}
		return null;
	}

	private Shown create(int index, Font font, Style style, ModSettings s) {
		Phrases.Phrase phrase = phrases.get(index);
		LineLayout layout = LineLayout.layout(TextLook.transform(phrase.syllables(), s.uppercase), McFonts.measurer(font, style),
				s.letterSpacing, MAX_ROW_WIDTH);
		PhrasePresenter presenter = new PhrasePresenter(phrase, layout, phrase.startMs() * 31L + index);
		FormattedCharSequence[] words = new FormattedCharSequence[presenter.words()];
		for (int w = 0; w < words.length; w++) {
			StringBuilder sb = new StringBuilder();
			for (int g = presenter.firstGlyph[w]; g < presenter.endGlyph[w]; g++) {
				sb.append(layout.glyphs().get(g).text());
			}
			words[w] = McFonts.glyph(sb.toString(), style);
		}
		FormattedCharSequence[] glyphs = new FormattedCharSequence[layout.glyphs().size()];
		for (int g = 0; g < glyphs.length; g++) {
			glyphs[g] = McFonts.glyph(layout.glyphs().get(g).text(), style);
		}
		ThreadLocalRandom random = ThreadLocalRandom.current();
		int side = random.nextFloat() < 0.65f ? -lastSide : lastSide;
		lastSide = side;
		return new Shown(index, presenter, words, glyphs, side, 0.55f + 0.45f * random.nextFloat(), slotCounter++ % FOLLOW_PITCH_DEG.length);
	}

	// ------------------------------------------------------------------ placement

	private LyricsWorldRenderer.Anchor followAnchor(Shown sh, Vec3 cam, ClientLevel level, LocalPlayer player, ModSettings s) {
		float sideYaw = (float) (sh.side * LyricsWorldRenderer.sideAngle(sh.presenter.widthPx(), s) * sh.sideFactor);
		float pitch = (float) Math.toRadians(FOLLOW_PITCH_DEG[sh.slot]);
		return host.followAnchorAt(cam, level, player, s, sideYaw, pitch);
	}

	/**
	 * Next to the most recent phrase that is still in view (below it more often than above, shifted a little
	 * sideways), like the phrases gather in the videos; otherwise a fresh spot beside the path.
	 */
	private LyricsWorldRenderer.Anchor placeNear(Shown sh, Vec3 cam, float camYaw, float camPitch, ClientLevel level, LocalPlayer player,
			ModSettings s) {
		ThreadLocalRandom random = ThreadLocalRandom.current();
		float widthPx = sh.presenter.widthPx();
		float heightPx = sh.presenter.heightPx();
		Shown previous = latestInView(cam, camYaw);
		if (previous != null) {
			LyricsWorldRenderer.Anchor a = previous.anchor;
			double prevHeight = previous.presenter.heightPx() * a.scale();
			double height = heightPx * a.scale();
			double gap = (prevHeight + height) / 2.0 + 0.1;
			double rx = -Math.cos(a.viewYaw());
			double rz = -Math.sin(a.viewYaw());
			double shift = (0.3 + 0.7 * random.nextDouble()) * (random.nextBoolean() ? 1 : -1);
			int first = random.nextFloat() < 0.6f ? -1 : 1;
			for (int vertical : new int[]{first, -first}) {
				for (double lateral : new double[]{shift, -shift, 0}) {
					Vec3 pos = a.pos().add(rx * lateral, vertical * gap, rz * lateral);
					LyricPlacer.Spot spot = LyricPlacer.facing(pos.x, pos.y, pos.z, cam.x, cam.y, cam.z, s.textScale, false);
					if (spot != null && LyricPlacer.fits(spot, widthPx, heightPx, cam.x, cam.y, cam.z, LyricsWorldRenderer.blocks(level))) {
						return withJitter(pos, spot.viewYaw(), spot.viewPitch(), spot.scale(), random);
					}
				}
			}
		}
		LyricsWorldRenderer.Anchor fresh = host.place(level, player, cam, camYaw, camPitch, widthPx, heightPx, sh.side, random.nextFloat(),
				random.nextFloat(), s);
		return withJitter(fresh.pos(), fresh.viewYaw(), fresh.viewPitch(), fresh.scale(), random);
	}

	/** Each phrase is turned and tilted a little differently, so they look placed by hand. */
	private static LyricsWorldRenderer.Anchor withJitter(Vec3 pos, float viewYaw, float viewPitch, float scale, ThreadLocalRandom random) {
		float yaw = viewYaw + (random.nextFloat() * 2f - 1f) * 0.2f;
		float roll = (random.nextFloat() * 2f - 1f) * 0.05f;
		return LyricsWorldRenderer.anchor(pos, yaw, viewPitch, scale, false, roll);
	}

	private Shown latestInView(Vec3 cam, float camYaw) {
		for (int i = shown.size() - 1; i >= 0; i--) {
			Shown sh = shown.get(i);
			if (sh.anchor == null || sh.anchor.follow()) {
				continue;
			}
			Vec3 to = sh.anchor.pos().subtract(cam);
			double dist = to.length();
			double yawTo = Math.atan2(-to.x, to.z);
			if (dist < 14 && Math.abs(LyricsWorldRenderer.wrap((float) (yawTo - camYaw))) < Math.toRadians(55)) {
				return sh;
			}
		}
		return null;
	}

	// ------------------------------------------------------------------ drawing

	private void draw(LevelRenderContext context, Vec3 cam, Shown sh, long now, ModSettings s, Minecraft mc, ClientLevel level, Style style) {
		LyricsWorldRenderer.Anchor a = sh.anchor;
		PhrasePresenter p = sh.presenter;
		Vec3 toCam = cam.subtract(a.pos());
		boolean behind = toCam.x * a.normal().x + toCam.y * a.normal().y + toCam.z * a.normal().z < 0;
		if (behind && !s.doubleSided) {
			return;
		}
		Environment env = Environment.sample(mc, level, a.pos(), s);
		PoseStack poses = context.poseStack();
		SubmitNodeCollector out = context.submitNodeCollector();
		Font.DisplayMode mode = s.seeThroughWalls ? Font.DisplayMode.SEE_THROUGH : Font.DisplayMode.NORMAL;

		poses.pushPose();
		poses.translate(a.pos().x - cam.x, a.pos().y - cam.y, a.pos().z - cam.z);
		poses.rotate(a.rotation());
		if (behind) {
			poses.rotate(Axis.YP.rotationDegrees(180f));
		}
		poses.scale(a.scale(), -a.scale(), a.scale());

		float glint = 0f;
		if (env.skyExposed() && s.sunReflection > 0 && env.ownEffects() > 0) {
			double facing = a.normal().x * env.sky().sunX() + a.normal().y * env.sky().sunY();
			glint = (float) Math.max(0, facing) * env.sky().sunStrength() * s.sunReflection * env.ownEffects();
		}
		if (s.backgroundOpacity > 0.01f) {
			float visible = 0f;
			for (float alpha : p.alpha) {
				visible = Math.max(visible, alpha);
			}
			LyricsWorldRenderer.drawPlate(poses, out, p.widthPx(), p.heightPx(), s.backgroundOpacity * visible);
		}
		float sweep = LyricsWorldRenderer.glintSweep(now, p.widthPx());
		boolean wholeWords = Math.abs(s.letterSpacing) < 0.01f;
		List<LineLayout.Glyph> glyphs = p.layout().glyphs();
		float rowHalf = p.layout().rows() > 0 ? p.layout().rowWidth(0) / 2f : 0f;

		for (int w = 0; w < p.words(); w++) {
			float alpha = p.alpha[w];
			if (alpha <= 0.01f) {
				continue;
			}
			float along = (p.centerX[w] + p.widthPx() / 2f) / Math.max(1f, p.widthPx());
			int base = TextLook.color(s.textEffect, s.sungColor, s.unsungColor, s.glowColor, 1f, sh.index * 7 + w * 3, along, now);
			int color = s.textEffect == TextEffect.RAINBOW ? base : Colors.lerpRgb(base, s.glowColor, p.fresh[w]);
			color = LyricsWorldRenderer.applyLight(color, p.centerX[w], sweep, glint, 0f, env, s);
			int argb = Colors.argb(alpha, color);
			float halo = Math.max(env.darkGlow() * env.ownEffects(), p.fresh[w] * 0.45f * env.ownEffects());
			int outline = TextLook.halo(s.textEffect) && alpha > 0.15f
					? Colors.argb(Math.min(1f, alpha * (0.35f + 0.5f * s.glowStrength)), s.glowColor)
					: halo > 0.3f && alpha > 0.2f ? Colors.argb(Math.min(1f, halo) * alpha * 0.5f, Colors.scale(s.glowColor, 0.5f)) : 0;

			poses.pushPose();
			poses.translate(p.centerX[w], p.y[w] + (s.wave ? TextLook.wave(w, now) : 0f), 0f);
			poses.rotate(Axis.ZP.rotation(p.tilt[w]));
			poses.scale(p.scale[w], p.scale[w], 1f);
			if (wholeWords) {
				out.submitText(poses, -p.width[w] / 2f, -4.5f, sh.wordText[w], s.textShadow, mode, env.packedLight(), argb, 0, outline);
			} else {
				for (int g = p.firstGlyph[w]; g < p.endGlyph[w]; g++) {
					LineLayout.Glyph glyph = glyphs.get(g);
					float x = glyph.x() - rowHalf - p.centerX[w];
					out.submitText(poses, x, -4.5f, sh.glyphText[g], s.textShadow, mode, env.packedLight(), argb, 0, outline);
				}
			}
			poses.popPose();
		}
		poses.popPose();
	}
}
