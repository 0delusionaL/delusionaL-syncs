package dev.delusional.sync.client.hud;

import java.util.List;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import dev.delusional.sync.client.SyncClient;
import dev.delusional.sync.core.anim.LineFocus;
import dev.delusional.sync.core.anim.Phrases;
import dev.delusional.sync.core.color.Colors;
import dev.delusional.sync.core.lyrics.LyricLine;
import dev.delusional.sync.core.lyrics.Lyrics;
import dev.delusional.sync.core.lyrics.SyncType;
import dev.delusional.sync.core.playback.PlaybackState;
import dev.delusional.sync.core.settings.ModSettings;

/**
 * The strip at the top of the screen from the videos: song time, the whole current line with the word
 * being sung on a coloured pill (sung words white, coming words grey) and a small equaliser. Long lines
 * scroll so the current word stays in view.
 */
public final class LyricsStripHud {
	private static final int TOP = 4;
	private static final int HEIGHT = 14;
	private static final int MAX_WIDTH = 300;
	/** Room left free on the right for the cover and title in the corner. */
	private static final int CORNER_RESERVE = 168;

	private final SyncClient mod;
	private float scroll;
	private long lastNanos;

	public LyricsStripHud(SyncClient mod) {
		this.mod = mod;
	}

	public void extract(GuiGraphicsExtractor graphics, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		ModSettings s = mod.settings();
		if (!s.enabled || !s.showTopStrip || mc.gui.hud.isHidden() || mc.player == null) {
			return;
		}
		Lyrics lyrics = mod.nowPlaying().lyrics();
		PlaybackState state = mod.nowPlaying().state();
		if (lyrics == null || state == null || lyrics.lines().isEmpty() || lyrics.type() == SyncType.STATIC) {
			return;
		}
		boolean playing = mod.nowPlaying().isPlaying();
		if (s.hideWhenPaused && !playing) {
			return;
		}
		long now = System.currentTimeMillis();
		long t = mod.nowPlaying().positionMs(now);
		LineFocus.Focus focus = LineFocus.at(lyrics, t, state.durationMs());
		if (!focus.visible()) {
			return;
		}
		LyricLine line = lyrics.lines().get(focus.index());
		boolean wordSync = lyrics.type() == SyncType.WORD;
		List<Phrases.Word> words = Phrases.words(line.lead().isEmpty() ? line.background() : line.lead());
		if (words.isEmpty()) {
			return;
		}

		Font font = mc.font;
		int guiWidth = graphics.guiWidth();
		boolean card = s.hudEnabled;
		int areaLeft = card && s.widgetLeft ? CORNER_RESERVE : 6;
		int areaRight = guiWidth - (card && !s.widgetLeft ? CORNER_RESERVE : 6);
		int width = Math.min(MAX_WIDTH, Math.max(120, areaRight - areaLeft));
		int x = Math.max(areaLeft, areaLeft + (areaRight - areaLeft - width) / 2);
		int y = TOP;

		int accent = Colors.scale(s.sungColor, 0.8f);
		roundRect(graphics, x, y, width, HEIGHT, 0xD9121018);

		// song time
		String time = time(t);
		float small = 0.75f;
		graphics.pose().pushMatrix();
		graphics.pose().translate(x + 5, y + 4);
		graphics.pose().scale(small, small);
		graphics.text(font, time, 0, 0, 0xFFB8B8C8, false);
		graphics.pose().popMatrix();
		int iconX = x + 5 + Math.round(font.width(time) * small) + 4;
		graphics.fill(iconX + 1, y + 3, iconX + 7, y + 11, 0xFF000000 | accent);
		graphics.fill(iconX, y + 4, iconX + 8, y + 10, 0xFF000000 | accent);
		graphics.fill(iconX + 3, y + 6, iconX + 5, y + 8, 0xFF121018);

		int barsW = 11;
		int textLeft = iconX + 12;
		int textRight = x + width - barsW - 8;
		int textWidth = textRight - textLeft;

		// word positions
		int space = font.width(" ");
		int[] wordX = new int[words.size()];
		int[] wordW = new int[words.size()];
		int total = 0;
		for (int i = 0; i < words.size(); i++) {
			wordX[i] = total;
			wordW[i] = font.width(words.get(i).text());
			total += wordW[i] + (i + 1 < words.size() ? space : 0);
		}
		int current = -1;
		if (wordSync) {
			for (int i = 0; i < words.size(); i++) {
				if (words.get(i).startMs() <= t) {
					current = i;
				}
			}
			if (current >= 0 && t >= line.endMs()) {
				current = -1;
			}
		}

		float target = 0f;
		if (total > textWidth) {
			int focusX = current >= 0 ? wordX[current] + wordW[current] / 2 : 0;
			target = Math.max(0, Math.min(total - textWidth, focusX - textWidth * 0.4f));
		}
		long nanos = System.nanoTime();
		float dt = lastNanos == 0 ? 1f : Math.min(0.1f, (nanos - lastNanos) / 1_000_000_000f);
		lastNanos = nanos;
		scroll += (target - scroll) * (1f - (float) Math.exp(-dt / 0.15f));
		if (Math.abs(target - scroll) > total) {
			scroll = target;
		}

		graphics.enableScissor(textLeft, y, textRight, y + HEIGHT);
		int textY = y + 3;
		for (int i = 0; i < words.size(); i++) {
			int wx = Math.round(textLeft + wordX[i] - scroll);
			if (wx + wordW[i] < textLeft || wx > textRight) {
				continue;
			}
			int color;
			if (!wordSync) {
				color = t >= line.startMs() ? 0xFFFFFFFF : 0xFF8C8A99;
			} else if (i == current) {
				graphics.fill(wx - 2, y + 2, wx + wordW[i] + 2, y + HEIGHT - 2, 0xF0000000 | accent);
				color = 0xFFFFFFFF;
			} else {
				color = current >= 0 && i < current || t >= line.endMs() ? 0xFFFFFFFF : 0xFF8C8A99;
			}
			graphics.text(font, words.get(i).text(), wx, textY, color, false);
		}
		graphics.disableScissor();

		// equaliser
		int barsX = x + width - barsW - 5;
		for (int i = 0; i < 4; i++) {
			float level = playing ? 0.5f + 0.5f * (float) Math.sin(now / 130.0 + i * 1.7) : 0.15f;
			int h = 2 + Math.round(6 * level);
			int bx = barsX + i * 3;
			graphics.fill(bx, y + HEIGHT / 2 + 4 - h, bx + 2, y + HEIGHT / 2 + 4, 0xFF000000 | accent);
		}
	}

	private static void roundRect(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int color) {
		graphics.fill(x + 2, y, x + w - 2, y + h, color);
		graphics.fill(x + 1, y + 1, x + 2, y + h - 1, color);
		graphics.fill(x + w - 2, y + 1, x + w - 1, y + h - 1, color);
		graphics.fill(x, y + 2, x + 1, y + h - 2, color);
		graphics.fill(x + w - 1, y + 2, x + w, y + h - 2, color);
	}

	private static String time(long ms) {
		long total = Math.max(0, ms / 1000);
		return total / 60 + ":" + String.format("%02d", total % 60);
	}
}
