package dev.delusional.sync.client.render;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;

import dev.delusional.sync.client.McFonts;
import dev.delusional.sync.client.SyncClient;
import dev.delusional.sync.core.anim.LineFocus;
import dev.delusional.sync.core.anim.LineLayout;
import dev.delusional.sync.core.anim.LinePresenter;
import dev.delusional.sync.core.anim.WidthMeasurer;
import dev.delusional.sync.core.color.Colors;
import dev.delusional.sync.core.lyrics.LyricLine;
import dev.delusional.sync.core.lyrics.Lyrics;
import dev.delusional.sync.core.place.BlockView;
import dev.delusional.sync.core.place.LyricPlacer;
import dev.delusional.sync.core.place.MotionTracker;
import dev.delusional.sync.core.place.SkyFlight;
import dev.delusional.sync.core.lyrics.Syllable;
import dev.delusional.sync.core.style.TextEffect;
import dev.delusional.sync.core.style.TextLook;
import dev.delusional.sync.core.lyrics.SyncType;
import dev.delusional.sync.core.settings.LyricsLayout;
import dev.delusional.sync.core.settings.LyricsPlacement;
import dev.delusional.sync.core.settings.ModSettings;

/**
 * Draws the current lyric line as text standing in the world. Only the line being sung is shown; every line
 * appears on its own (letters fade in one after another) and the previous one floats away.
 *
 * <p>Where the line stands is chosen by {@link LyricPlacer}: distance, height and size are automatic, the
 * text never overlaps blocks and it stands left or right of the path (the side is random, with a
 * tendency to alternate), so walking forward passes beside it. Once placed, a line keeps its position and
 * orientation. In the "camera" placement, or when the player moves faster than a minecart (elytra, fast
 * horse, creative flight, see {@link MotionTracker}), lines travel in front of the camera instead, again
 * left or right of the centre.
 *
 * <p>Text goes through vanilla's {@link SubmitNodeCollector#submitText}, the same path as name tags and
 * signs, so shader packs light it like any other world text. Letters that currently look the same are
 * submitted together as one piece of text, which keeps the cost low.
 */
public final class LyricsWorldRenderer {
	private static final float MAX_ROW_WIDTH = 170f;
	private static final float BG_SCALE = 0.72f;
	private static final float BG_GAP = 2f;
	private static final long LOST_LIMIT_MS = 1200;
	private static final double FOLLOW_DISTANCE = 4.0;
	private static final String DROP = "•";

	private final SyncClient mod;
	private final RainDrops rain = new RainDrops();
	private final MotionTracker motion = new MotionTracker();
	private final ScatterRenderer scatter = new ScatterRenderer(this);

	/** Where a line lives in the world. */
	record Anchor(Vec3 pos, Quaternionf rotation, Vec3 normal, float scale, float viewYaw, float viewPitch, boolean follow) {
	}

	/** A line on screen: its animation state, text pieces and position. */
	private static final class Shown {
		final int index;
		final LinePresenter lead;
		final FormattedCharSequence[] leadText;
		final LinePresenter background;
		final FormattedCharSequence[] backgroundText;
		final float widthPx;
		final float heightPx;
		/** Random placement choices made once per line. */
		final int side;
		final float jitterA;
		final float jitterB;
		final float pitchJitter;
		/** Sky layout: where the line flies (null in the other layouts). */
		SkyFlight.Flight flight;
		float skyOffset;
		Anchor anchor;

		Shown(int index, LinePresenter lead, FormattedCharSequence[] leadText, LinePresenter background,
				FormattedCharSequence[] backgroundText, int side, float jitterA, float jitterB, float pitchJitter) {
			this.index = index;
			this.side = side;
			this.jitterA = jitterA;
			this.jitterB = jitterB;
			this.pitchJitter = pitchJitter;
			this.lead = lead;
			this.leadText = leadText;
			this.background = background;
			this.backgroundText = backgroundText;
			float w = lead.layout().width();
			float h = lead.height();
			if (background != null) {
				w = Math.max(w, background.layout().width() * BG_SCALE);
				h += BG_GAP + background.height() * BG_SCALE;
			}
			this.widthPx = w;
			this.heightPx = h;
		}

		void beginExit(long now) {
			lead.beginExit(now);
			if (background != null) {
				background.beginExit(now);
			}
		}

		boolean finished(long now) {
			return lead.finished(now);
		}
	}

	private Shown current;
	private final List<Shown> leaving = new ArrayList<>();
	private Lyrics shownFor;
	private String signature;
	private long lastFrameNanos;
	private long lostSinceMs = -1;
	private boolean followPrimed;
	private float followYaw;
	private float followPitch;
	private int lastSide = -1;

	public LyricsWorldRenderer(SyncClient mod) {
		this.mod = mod;
	}

	/** Client tick: measures how fast the camera entity moves. */
	public void tick(Minecraft mc) {
		Entity entity = mc.getCameraEntity();
		if (entity == null || mc.level == null) {
			motion.reset();
			return;
		}
		Vec3 p = entity.position();
		motion.tick(p.x, p.y, p.z, 0.05);
	}

	// ------------------------------------------------------------------ frame entry

	public void collect(LevelRenderContext context) {
		Minecraft mc = Minecraft.getInstance();
		ClientLevel level = mc.level;
		LocalPlayer player = mc.player;
		if (level == null || player == null) {
			return;
		}
		try {
			render(context, mc, level, player);
		} catch (RuntimeException e) {
			// Never break the frame because of lyrics.
			SyncClient.LOGGER.debug("Lyrics render failed", e);
		}
	}

	private void render(LevelRenderContext context, Minecraft mc, ClientLevel level, LocalPlayer player) {
		long nowNanos = System.nanoTime();
		float dt = lastFrameNanos == 0 ? 0f : Math.min(0.1f, (nowNanos - lastFrameNanos) / 1_000_000_000f);
		lastFrameNanos = nowNanos;
		long now = System.currentTimeMillis();

		ModSettings s = mod.settings();
		Lyrics lyrics = mod.nowPlaying().lyrics();
		boolean show = s.enabled && lyrics != null && !lyrics.lines().isEmpty() && mod.nowPlaying().state() != null;
		if (show && s.hideWhenPaused && !mod.nowPlaying().isPlaying()) {
			show = false;
		}
		if (lyrics != shownFor) {
			shownFor = lyrics;
			current = null;
			leaving.clear();
			rain.clear();
		}
		Font font = mc.font;
		Style style = McFonts.style(s);
		String sig = s.effectiveFontId() + "|" + s.italic + "|" + s.bold + "|" + s.uppercase + "|" + s.letterSpacing + "|"
				+ s.showBackgroundVocals + "|" + s.textScale + "|" + s.rowWidth + "|" + s.layout;
		if (!sig.equals(signature)) {
			signature = sig;
			current = null;
			leaving.clear();
		}

		Vec3 cam = context.levelState().cameraRenderState.pos;
		Vector3fc forward = mc.gameRenderer.mainCamera().forwardVector();
		float camYaw = (float) Math.atan2(-forward.x(), forward.z());
		float camPitch = (float) Math.asin(Math.max(-1, Math.min(1, -forward.y())));
		boolean follow = s.placement == LyricsPlacement.CAMERA || (s.followWhenFast && motion.following());
		boolean teleported = motion.consumeTeleport();
		updateFollow(camYaw, camPitch, dt, follow);

		long t = mod.nowPlaying().positionMs(now);
		boolean scatterMode = s.layout == LyricsLayout.SCATTER && lyrics != null && lyrics.type() != SyncType.STATIC;
		scatter.frame(context, mc, level, player, cam, camYaw, camPitch, follow, teleported, t, now, show && scatterMode, lyrics, s,
				font, style);
		if (scatterMode) {
			show = false;
		}
		boolean sky = s.layout == LyricsLayout.SKY;
		long duration = show ? mod.nowPlaying().state().durationMs() : 0;
		LineFocus.Focus focus = show ? LineFocus.at(lyrics, t, duration) : null;

		if (focus == null || !focus.visible()) {
			retire(current, now);
			current = null;
		} else {
			int index = focus.index();
			boolean newLine = current == null || current.index != index;
			boolean modeChanged = !sky && current != null && current.anchor.follow() != follow;
			if (newLine || modeChanged || teleported) {
				Shown next = build(lyrics, index, font, style, s, now);
				if (sky) {
					next.skyOffset = (float) Math.toRadians(next.side * (2.0 + 4.0 * next.jitterA));
					next.flight = SkyFlight.plan(follow ? followYaw : camYaw, follow ? followPitch : camPitch, next.skyOffset);
					next.anchor = skyAnchor(next, cam, t, level, player, s, follow);
				} else {
					next.anchor = follow ? followAnchor(cam, level, player, s, next)
							: place(level, player, cam, camYaw, camPitch, next, s);
				}
				retire(current, now);
				current = next;
				lostSinceMs = -1;
				rain.clear();
			} else if (sky) {
				lostSinceMs = -1;
			} else if (follow) {
				current.anchor = followAnchor(cam, level, player, s, current);
			} else if (isLost(current.anchor, cam, forward)) {
				if (lostSinceMs < 0) {
					lostSinceMs = now;
				} else if (now - lostSinceMs > LOST_LIMIT_MS) {
					Shown again = build(lyrics, index, font, style, s, now);
					again.anchor = place(level, player, cam, camYaw, camPitch, again, s);
					retire(current, now);
					current = again;
					lostSinceMs = -1;
					rain.clear();
				}
			} else {
				lostSinceMs = -1;
			}
		}

		Iterator<Shown> it = leaving.iterator();
		while (it.hasNext()) {
			Shown old = it.next();
			if (old.finished(now)) {
				it.remove();
				continue;
			}
			if (old.flight != null) {
				old.anchor = skyAnchor(old, cam, t, level, player, s, follow);
			}
			drawShown(context, cam, old, t, now, dt, s, mc, level, false);
		}
		if (current != null) {
			if (current.flight != null) {
				current.anchor = skyAnchor(current, cam, t, level, player, s, follow);
			}
			drawShown(context, cam, current, t, now, dt, s, mc, level, true);
		}
	}

	/**
	 * Sky layout: the line flies from far away towards the camera while it is sung, rising as it comes (see
	 * {@link SkyFlight}). Positions follow the camera like the sky does; a block in the way pulls the line in
	 * front of it at the same apparent size.
	 */
	private Anchor skyAnchor(Shown shown, Vec3 cam, long t, ClientLevel level, LocalPlayer player, ModSettings s, boolean follow) {
		LyricLine line = shown.lead.line();
		float p = SkyFlight.progress(t, line.startMs(), line.endMs());
		SkyFlight.Flight f = follow ? SkyFlight.plan(followYaw, followPitch, shown.skyOffset) : shown.flight;
		double wanted = SkyFlight.distance(p);
		double elevation = SkyFlight.elevation(f, p);
		Vec3 dir = direction(f.yaw(), -elevation);
		double distance = clearDistance(cam, dir, wanted, level, player);
		float scale = (float) (SkyFlight.SCALE * s.textScale * distance / wanted);
		return anchor(cam.add(dir.scale(distance)), f.yaw(), (float) -elevation, scale, follow);
	}

	private void retire(Shown shown, long now) {
		if (shown != null) {
			shown.beginExit(now);
			leaving.add(shown);
		}
	}

	private Shown build(Lyrics lyrics, int index, Font font, Style style, ModSettings s, long now) {
		LyricLine line = lyrics.lines().get(index);
		boolean sky = s.layout == LyricsLayout.SKY;
		float rowWidth = sky ? s.rowWidth : MAX_ROW_WIDTH;
		WidthMeasurer measurer = McFonts.measurer(font, style);
		List<Syllable> leadSyllables = TextLook.transform(line.lead(), s.uppercase);
		LineLayout leadLayout = LineLayout.layout(leadSyllables, measurer, s.letterSpacing, rowWidth);
		LinePresenter lead = new LinePresenter(line, leadSyllables, leadLayout, lyrics.type(), now, !sky);
		LinePresenter background = null;
		FormattedCharSequence[] backgroundText = null;
		if (s.showBackgroundVocals && !line.background().isEmpty()) {
			List<Syllable> bgSyllables = TextLook.transform(line.background(), s.uppercase);
			LineLayout bgLayout = LineLayout.layout(bgSyllables, measurer, s.letterSpacing, rowWidth);
			background = new LinePresenter(line, bgSyllables, bgLayout, lyrics.type(), now, !sky);
			backgroundText = texts(bgLayout, style);
		}
		ThreadLocalRandom random = ThreadLocalRandom.current();
		int side = random.nextFloat() < 0.65f ? -lastSide : lastSide;
		lastSide = side;
		return new Shown(index, lead, texts(leadLayout, style), background, backgroundText, side, random.nextFloat(),
				random.nextFloat(), random.nextFloat());
	}

	// ------------------------------------------------------------------ placement

	private Anchor place(ClientLevel level, LocalPlayer player, Vec3 cam, float camYaw, float camPitch, Shown shown, ModSettings s) {
		return place(level, player, cam, camYaw, camPitch, shown.widthPx, shown.heightPx, shown.side, shown.jitterA, shown.jitterB, s);
	}

	/**
	 * Finds a free spot for text of this size. When there is no room at all (standing right at a wall), the
	 * text goes between the camera and the wall, small and close, instead of into the blocks.
	 */
	Anchor place(ClientLevel level, LocalPlayer player, Vec3 cam, float camYaw, float camPitch, float widthPx, float heightPx, int side,
			float jitterA, float jitterB, ModSettings s) {
		Vec3 eye = player.getEyePosition();
		LyricPlacer.Request request = new LyricPlacer.Request(eye.x, eye.y, eye.z, cam.x, cam.y, cam.z, camYaw, camPitch,
				widthPx, heightPx, s.textScale, side, jitterA, jitterB);
		LyricPlacer.Spot spot = LyricPlacer.place(request, blocks(level));
		if (spot.fallback()) {
			return closeToCamera(cam, camYaw, camPitch, level, player, s);
		}
		return anchor(new Vec3(spot.x(), spot.y(), spot.z()), spot.viewYaw(), spot.viewPitch(), spot.scale(), false);
	}

	private static Anchor closeToCamera(Vec3 cam, float camYaw, float camPitch, ClientLevel level, LocalPlayer player, ModSettings s) {
		Vec3 dir = direction(camYaw, camPitch);
		double distance = clearDistance(cam, dir, 1.4, level, player);
		return anchor(cam.add(dir.scale(distance)), camYaw, camPitch, LyricPlacer.scaleFor(distance, s.textScale), false);
	}

	/** How far along {@code dir} text can stand before touching a block (at least 0.15). */
	static double clearDistance(Vec3 cam, Vec3 dir, double wanted, ClientLevel level, Entity viewer) {
		BlockHitResult hit = level.clip(new ClipContext(cam, cam.add(dir.scale(wanted)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
				viewer));
		if (hit != null && hit.getType() != HitResult.Type.MISS) {
			return Math.max(0.15, hit.getLocation().distanceTo(cam) - 0.12);
		}
		return wanted;
	}

	static BlockView blocks(ClientLevel level) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		return (x, y, z) -> {
			pos.set(x, y, z);
			return !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
		};
	}

	/** Smoothed camera direction that lines in front of the camera follow (a short lag feels natural). */
	private void updateFollow(float camYaw, float camPitch, float dt, boolean follow) {
		float pitch = Math.max(-1.0f, Math.min(1.0f, camPitch));
		if (!follow || !followPrimed) {
			followYaw = camYaw;
			followPitch = pitch;
			followPrimed = follow;
			return;
		}
		float k = 1f - (float) Math.exp(-dt / 0.12f);
		followYaw += wrap(camYaw - followYaw) * k;
		followPitch += (pitch - followPitch) * k;
	}

	/**
	 * Position in front of the camera, offset left or right of the centre (per line) so the text does not
	 * sit in the middle of the view. The offset leaves the whole line on screen.
	 */
	private Anchor followAnchor(Vec3 cam, ClientLevel level, LocalPlayer player, ModSettings s, Shown shown) {
		float sideYaw = (float) (shown.side * sideAngle(shown.widthPx, s));
		float sidePitch = (float) Math.toRadians(1.5 + (shown.pitchJitter - 0.5) * 6.0);
		return followAnchorAt(cam, level, player, s, sideYaw, sidePitch);
	}

	/** Largest sideways angle that keeps text of this width on screen (between 4° and 16°). */
	static double sideAngle(float widthPx, ModSettings s) {
		double halfAngle = Math.atan(widthPx * LyricPlacer.SCALE_PER_BLOCK * s.textScale / 2.0);
		return Math.max(Math.toRadians(4), Math.min(Math.toRadians(16), Math.toRadians(38) - halfAngle));
	}

	/**
	 * Anchor in front of the camera at the given offset from the (smoothed) view direction. In Minecraft's
	 * convention a larger yaw looks further right, so a positive {@code yawOffset} is right of the centre.
	 * The text never goes past a block in the way.
	 */
	Anchor followAnchorAt(Vec3 cam, ClientLevel level, LocalPlayer player, ModSettings s, float yawOffset, float pitchOffset) {
		Vec3 eye = player.getEyePosition();
		double camToEye = cam.distanceTo(eye);
		double wanted = FOLLOW_DISTANCE + (camToEye > 0.6 ? camToEye : 0);
		float yaw = followYaw + yawOffset;
		float pitch = followPitch + pitchOffset;
		Vec3 dir = direction(yaw, pitch);
		double distance = clearDistance(cam, dir, wanted, level, player);
		return anchor(cam.add(dir.scale(distance)), yaw, pitch, LyricPlacer.scaleFor(distance, s.textScale), true);
	}

	static Anchor anchor(Vec3 pos, float viewYaw, float viewPitch, float scale, boolean follow) {
		return anchor(pos, viewYaw, viewPitch, scale, follow, 0f);
	}

	/** {@code roll} tilts the whole text around its facing direction (radians). */
	static Anchor anchor(Vec3 pos, float viewYaw, float viewPitch, float scale, boolean follow, float roll) {
		Quaternionf rotation = new Quaternionf().rotationYXZ((float) (Math.PI - viewYaw), -viewPitch, roll);
		Vec3 normal = direction(viewYaw, viewPitch).scale(-1);
		return new Anchor(pos, rotation, normal, scale, viewYaw, viewPitch, follow);
	}

	static float wrap(float angle) {
		while (angle > Math.PI) {
			angle -= (float) (2 * Math.PI);
		}
		while (angle < -Math.PI) {
			angle += (float) (2 * Math.PI);
		}
		return angle;
	}

	/** Minecraft look-vector convention: yaw/pitch in radians, pitch positive = down. */
	static Vec3 direction(double yaw, double pitch) {
		double cp = Math.cos(pitch);
		return new Vec3(-Math.sin(yaw) * cp, -Math.sin(pitch), Math.cos(yaw) * cp);
	}

	private static boolean isLost(Anchor a, Vec3 cam, Vector3fc forward) {
		Vec3 to = a.pos().subtract(cam);
		return to.length() > 16 || angleTo(to, forward) > Math.toRadians(75);
	}

	private static double angleTo(Vec3 to, Vector3fc forward) {
		double len = to.length();
		if (len < 1e-4) {
			return 0;
		}
		double dot = (to.x * forward.x() + to.y * forward.y() + to.z * forward.z()) / len;
		return Math.acos(Math.max(-1, Math.min(1, dot)));
	}

	// ------------------------------------------------------------------ drawing

	private void drawShown(LevelRenderContext context, Vec3 cam, Shown shown, long t, long now, float dt, ModSettings s,
			Minecraft mc, ClientLevel level, boolean primary) {
		Anchor a = shown.anchor;
		shown.lead.update(t, now, dt, s.animationStyle, s.animationIntensity);
		if (shown.background != null) {
			shown.background.update(t, now, dt, s.animationStyle, s.animationIntensity);
		}
		Vec3 toCam = cam.subtract(a.pos());
		boolean behind = toCam.x * a.normal().x + toCam.y * a.normal().y + toCam.z * a.normal().z < 0;
		if (behind && !s.doubleSided) {
			return;
		}
		Environment env = Environment.sample(mc, level, a.pos(), s);
		PoseStack poses = context.poseStack();
		SubmitNodeCollector out = context.submitNodeCollector();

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
		float total = shown.heightPx;
		float leadCenter = -total / 2f + shown.lead.height() / 2f;
		if (s.backgroundOpacity > 0.01f && shown.lead.alpha.length > 0) {
			drawPlate(poses, out, shown.widthPx, total, s.backgroundOpacity * shown.lead.alpha[firstVisible(shown.lead)]);
		}
		drawPresenter(poses, out, shown.lead, shown.leadText, leadCenter, 1f, 1f, now, s, env, glint);
		if (shown.background != null) {
			float bgCenter = -total / 2f + shown.lead.height() + BG_GAP + shown.background.height() * BG_SCALE / 2f;
			drawPresenter(poses, out, shown.background, shown.backgroundText, bgCenter, BG_SCALE, 0.85f, now, s, env, glint);
		}

		if (primary) {
			if (s.rainDrops && env.rainHere()) {
				LinePresenter p = shown.lead;
				float[] xs = p.x.clone();
				float[] ys = new float[p.y.length];
				for (int i = 0; i < ys.length; i++) {
					ys[i] = leadCenter + p.y[i] - 4.5f;
				}
				rain.update(now, dt, env.rainLevel(), s.rainDropDensity, xs.length);
				rain.draw(poses, out, xs, ys, 1f, env, s, now, DROP, (x, y) -> spawnDrip(level, a, x, y, behind));
			} else {
				rain.clear();
			}
		}
		poses.popPose();
	}

	private static int firstVisible(LinePresenter p) {
		for (int i = 0; i < p.alpha.length; i++) {
			if (p.alpha[i] > 0f) {
				return i;
			}
		}
		return 0;
	}

	/**
	 * Draws one presenter. Neighbouring letters that look identical (same colour, height and size) are
	 * merged into a single text submission; only letters that are moving are drawn one by one.
	 */
	private void drawPresenter(PoseStack poses, SubmitNodeCollector out, LinePresenter p, FormattedCharSequence[] text,
			float centerY, float lineScale, float lineAlpha, long now, ModSettings s, Environment env, float glint) {
		List<LineLayout.Glyph> glyphs = p.layout().glyphs();
		Font.DisplayMode mode = s.seeThroughWalls ? Font.DisplayMode.SEE_THROUGH : Font.DisplayMode.NORMAL;
		float sweep = glintSweep(now, p.layout().width());
		boolean mergeable = Math.abs(s.letterSpacing) < 0.01f && !s.wave && s.textEffect != TextEffect.RAINBOW;
		Style style = McFonts.style(s);
		float width = Math.max(1f, p.layout().width());
		boolean effectHalo = TextLook.halo(s.textEffect);

		StringBuilder run = new StringBuilder();
		int runRow = -1;
		float runLeft = 0f;
		float runY = 0f;
		int runArgb = 0;
		int runOutline = 0;
		int pendingSpaces = 0;

		for (int g = 0; g < glyphs.size(); g++) {
			LineLayout.Glyph glyph = glyphs.get(g);
			if (glyph.space()) {
				if (run.length() > 0 && glyph.row() == runRow) {
					pendingSpaces++;
				}
				continue;
			}
			float a = p.alpha[g] * lineAlpha;
			if (a <= 0.01f) {
				flush(poses, out, run, runLeft, runY, lineScale, runArgb, runOutline, mode, env, s, style);
				run.setLength(0);
				pendingSpaces = 0;
				continue;
			}
			float along = (p.x[g] + width / 2f) / width;
			int color = TextLook.color(s.textEffect, s.sungColor, s.unsungColor, s.glowColor, p.fill[g], g, along, now);
			color = applyLight(color, p.x[g], sweep, glint, p.glow[g], env, s);
			int argb = Colors.argb(a, color);
			int outline = 0;
			float halo = Math.max(env.darkGlow() * env.ownEffects(), p.glow[g] * 0.6f * env.ownEffects());
			if (effectHalo && a > 0.15f) {
				outline = Colors.argb(Math.min(1f, a * (0.35f + 0.5f * s.glowStrength)), s.glowColor);
			} else if (halo > 0.3f && a > 0.2f) {
				outline = Colors.argb(Math.min(1f, halo) * a * 0.55f, Colors.scale(s.glowColor, 0.55f));
			}
			float y = centerY + (p.y[g] + (s.wave ? TextLook.wave(g, now) : 0f)) * lineScale;
			float glyphScale = p.scale[g];
			float left = (p.x[g] - glyph.advance() / 2f) * lineScale;

			boolean plain = mergeable && Math.abs(glyphScale - 1f) < 0.004f;
			if (plain && run.length() > 0 && glyph.row() == runRow && Math.abs(y - runY) < 0.04f
					&& argb == runArgb && outline == runOutline) {
				run.append(" ".repeat(pendingSpaces)).append(glyph.text());
				pendingSpaces = 0;
				continue;
			}
			flush(poses, out, run, runLeft, runY, lineScale, runArgb, runOutline, mode, env, s, style);
			run.setLength(0);
			pendingSpaces = 0;
			if (plain) {
				run.append(glyph.text());
				runRow = glyph.row();
				runLeft = left;
				runY = y;
				runArgb = argb;
				runOutline = outline;
				continue;
			}
			float scale = glyphScale * lineScale;
			poses.pushPose();
			poses.translate(p.x[g] * lineScale, y, 0f);
			poses.scale(scale, scale, 1f);
			out.submitText(poses, -glyph.advance() / 2f, -4.5f, text[g], s.textShadow, mode, env.packedLight(), argb, 0, outline);
			poses.popPose();
		}
		flush(poses, out, run, runLeft, runY, lineScale, runArgb, runOutline, mode, env, s, style);
	}

	private static void flush(PoseStack poses, SubmitNodeCollector out, StringBuilder run, float left, float y, float lineScale,
			int argb, int outline, Font.DisplayMode mode, Environment env, ModSettings s, Style style) {
		if (run.length() == 0) {
			return;
		}
		poses.pushPose();
		poses.translate(left, y, 0f);
		poses.scale(lineScale, lineScale, 1f);
		out.submitText(poses, 0f, -4.5f, McFonts.glyph(run.toString(), style), s.textShadow, mode, env.packedLight(), argb, 0, outline);
		poses.popPose();
	}

	static int applyLight(int color, float glyphX, float sweep, float glint, float wordGlow, Environment env, ModSettings s) {
		float own = env.ownEffects();
		if (own <= 0f) {
			return color;
		}
		int c = Colors.tint(color, env.sky().tintColor(), s.skyTint * own);
		if (wordGlow > 0f) {
			c = Colors.lerpRgb(c, s.glowColor, Math.min(1f, wordGlow) * 0.3f);
		}
		if (glint > 0f) {
			float d = Math.abs(glyphX - sweep);
			float band = Math.max(0f, 1f - d / 22f);
			float g = band * band * glint * 0.9f + glint * 0.08f;
			c = Colors.lerpRgb(c, 0xFFF4D6, Math.min(1f, g));
		}
		return c;
	}

	/** X position (line-local) of the sun glint band sweeping across the line every few seconds. */
	static float glintSweep(long now, float width) {
		float period = 4200f;
		float p = (now % (long) period) / period;
		float span = width + 60f;
		return -span / 2f + p * 1.6f * span;
	}

	static void drawPlate(PoseStack poses, SubmitNodeCollector out, float widthPx, float heightPx, float alpha) {
		float w = widthPx / 2f + 4f;
		float top = -heightPx / 2f - 2f;
		float bottom = heightPx / 2f + 1f;
		int color = Colors.argb(alpha * 0.75f, 0x000000);
		out.submitCustomGeometry(poses, RenderTypes.debugFilledBox(), (pose, buffer) -> {
			buffer.addVertex(pose, -w, top, -0.6f).setColor(color);
			buffer.addVertex(pose, -w, bottom, -0.6f).setColor(color);
			buffer.addVertex(pose, w, bottom, -0.6f).setColor(color);
			buffer.addVertex(pose, w, top, -0.6f).setColor(color);
			buffer.addVertex(pose, w, top, -0.6f).setColor(color);
			buffer.addVertex(pose, w, bottom, -0.6f).setColor(color);
			buffer.addVertex(pose, -w, bottom, -0.6f).setColor(color);
			buffer.addVertex(pose, -w, top, -0.6f).setColor(color);
		});
	}

	private static FormattedCharSequence[] texts(LineLayout layout, Style style) {
		FormattedCharSequence[] out = new FormattedCharSequence[layout.glyphs().size()];
		for (int i = 0; i < out.length; i++) {
			out[i] = McFonts.glyph(layout.glyphs().get(i).text(), style);
		}
		return out;
	}

	// ------------------------------------------------------------------ rain

	private static void spawnDrip(ClientLevel level, Anchor a, float x, float y, boolean behind) {
		float lx = (behind ? -x : x) * a.scale();
		float ly = -y * a.scale();
		Vector3f offset = new Vector3f(lx, ly, 0f).rotate(a.rotation());
		level.addParticle(net.minecraft.core.particles.ParticleTypes.DRIPPING_WATER,
				a.pos().x + offset.x(), a.pos().y + offset.y(), a.pos().z + offset.z(), 0.0, 0.0, 0.0);
	}
}
