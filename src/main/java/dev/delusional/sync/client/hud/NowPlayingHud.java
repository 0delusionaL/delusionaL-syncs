package dev.delusional.sync.client.hud;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

import dev.delusional.sync.client.SyncClient;
import dev.delusional.sync.core.playback.PlaybackState;

/**
 * The now-playing card of the video, top-left by default: cover (or a pause / play mark), the title (it
 * scrolls in a loop when it does not fit), the artist and a thin progress bar between the elapsed time
 * and the length of the song.
 */
public final class NowPlayingHud {
	private static final int MARGIN = 6;
	private static final int WIDTH = 150;
	private static final int HEIGHT = 32;
	private static final int COVER = 24;
	private static final int GAP = 24;
	private static final float SPEED = 22f;
	private static final long PAUSE_MS = 1500;
	static final int BACKGROUND = 0xE6151826;
	static final int BORDER = 0xFF2A2E44;

	private final SyncClient mod;

	public NowPlayingHud(SyncClient mod) {
		this.mod = mod;
	}

	public void extract(GuiGraphicsExtractor graphics, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		if (!mod.settings().hudEnabled || mc.gui.hud.isHidden() || mc.player == null) {
			return;
		}
		PlaybackState state = mod.nowPlaying().state();
		if (state == null || state.title() == null || state.title().isBlank()) {
			return;
		}
		Font font = mc.font;
		int x = mod.settings().widgetLeft ? MARGIN : graphics.guiWidth() - MARGIN - WIDTH;
		int y = MARGIN;
		card(graphics, x, y, WIDTH, HEIGHT);

		int coverX = x + 4;
		int coverY = y + 4;
		Identifier cover = mod.covers().texture(state.coverUrl());
		if (cover != null) {
			graphics.blit(RenderPipelines.GUI_TEXTURED, cover, coverX, coverY, 0f, 0f, COVER, COVER, COVER, COVER);
		} else {
			graphics.fill(coverX, coverY, coverX + COVER, coverY + COVER, 0xFF34374A);
			if (state.playing()) {
				graphics.fill(coverX + 8, coverY + 7, coverX + 11, coverY + 17, 0xFFFFFFFF);
				graphics.fill(coverX + 13, coverY + 7, coverX + 16, coverY + 17, 0xFFFFFFFF);
			} else {
				graphics.text(font, "▶", coverX + 9, coverY + 8, 0xFFFFFFFF, false);
			}
		}

		int textX = coverX + COVER + 6;
		int textWidth = x + WIDTH - 5 - textX;
		marquee(graphics, font, state.title(), textX, y + 4, textWidth, 0xFFFFFFFF);
		String artist = state.artist() == null ? "" : state.artist();
		graphics.enableScissor(textX, y + 12, textX + textWidth, y + 22);
		graphics.text(font, artist, textX, y + 13, 0xFFA9AEC4, false);
		graphics.disableScissor();
		progress(graphics, font, state, textX, x + WIDTH - 5, y + 23);
	}

	static void card(GuiGraphicsExtractor graphics, int x, int y, int w, int h) {
		graphics.fill(x + 1, y, x + w - 1, y + h, BACKGROUND);
		graphics.fill(x, y + 1, x + 1, y + h - 1, BACKGROUND);
		graphics.fill(x + w - 1, y + 1, x + w, y + h - 1, BACKGROUND);
		graphics.fill(x + 1, y, x + w - 1, y + 1, BORDER);
		graphics.fill(x + 1, y + h - 1, x + w - 1, y + h, BORDER);
		graphics.fill(x, y + 1, x + 1, y + h - 1, BORDER);
		graphics.fill(x + w - 1, y + 1, x + w, y + h - 1, BORDER);
	}

	private void marquee(GuiGraphicsExtractor graphics, Font font, String title, int x, int y, int width, int color) {
		int textWidth = font.width(title);
		graphics.enableScissor(x, y - 1, x + width, y + font.lineHeight);
		if (textWidth <= width) {
			graphics.text(font, title, x, y, color, false);
		} else {
			int cycle = textWidth + GAP;
			long elapsed = Math.max(0, System.currentTimeMillis() - mod.nowPlaying().trackStartedAtMs());
			long loop = PAUSE_MS + (long) (cycle / SPEED * 1000f);
			long inLoop = elapsed % loop;
			int offset = inLoop < PAUSE_MS ? 0 : (int) ((inLoop - PAUSE_MS) / 1000f * SPEED);
			graphics.text(font, title, x - offset, y, color, false);
			graphics.text(font, title, x - offset + cycle, y, color, false);
		}
		graphics.disableScissor();
	}

	/** "2:43 ━━━━━━━━──── 3:33": elapsed time, bar, length of the song. */
	private void progress(GuiGraphicsExtractor graphics, Font font, PlaybackState state, int left, int right, int y) {
		long duration = state.durationMs();
		if (duration <= 0) {
			return;
		}
		long position = Math.min(duration, mod.nowPlaying().positionMs(System.currentTimeMillis()));
		String elapsed = time(position);
		String total = time(duration);
		float small = 0.75f;
		int elapsedW = Math.round(font.width(elapsed) * small);
		int totalW = Math.round(font.width(total) * small);
		graphics.pose().pushMatrix();
		graphics.pose().translate(left, y);
		graphics.pose().scale(small, small);
		graphics.text(font, elapsed, 0, 0, 0xFFD0D3E0, false);
		graphics.pose().popMatrix();
		graphics.pose().pushMatrix();
		graphics.pose().translate(right - totalW, y);
		graphics.pose().scale(small, small);
		graphics.text(font, total, 0, 0, 0xFFD0D3E0, false);
		graphics.pose().popMatrix();

		int barLeft = left + elapsedW + 4;
		int barRight = right - totalW - 4;
		if (barRight > barLeft) {
			int barY = y + 3;
			int filled = barLeft + Math.round((barRight - barLeft) * (position / (float) duration));
			graphics.fill(barLeft, barY, barRight, barY + 1, 0x40FFFFFF);
			graphics.fill(barLeft, barY, filled, barY + 1, 0xFFE6E8F0);
		}
	}

	private static String time(long ms) {
		long total = Math.max(0, ms / 1000);
		return total / 60 + ":" + String.format("%02d", total % 60);
	}
}
