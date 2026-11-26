package dev.delusional.sync.client.gui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.language.I18n;

/** Colours and drawing helpers of the settings panel (dark navy panel, lavender accent, flat cards). */
public final class Theme {
	public static final int PANEL = 0xF0121320;
	public static final int PANEL_BORDER = 0xFF2A2C40;
	public static final int SEPARATOR = 0xFF20223A;
	public static final int TAB_TEXT = 0xFFB9BDD2;
	public static final int TAB_SELECTED_BG = 0xFF2E2B4C;
	public static final int TAB_HOVER_BG = 0xFF1D1E31;
	public static final int CARD = 0xFF0E1020;
	public static final int CARD_HOVER = 0xFF141729;
	public static final int CARD_BORDER = 0xFF23263B;
	public static final int CARD_BORDER_HOVER = 0xFF4B4E70;
	public static final int SELECTED = 0xFFB9A8F2;
	public static final int TEXT = 0xFFE8EAF4;
	public static final int MUTED = 0xFF878BA6;
	public static final int HEADER = 0xFF6F7392;
	public static final int ACCENT = 0xFFB7A6F2;
	public static final int ACCENT_TEXT = 0xFF1B1530;
	public static final int TRACK = 0xFF2C2F45;
	public static final int TRACK_FILL = 0xFF8E7BE0;
	public static final int GOOD = 0xFF7CFFB0;
	public static final int WARN = 0xFFFFB070;
	public static final int BAD = 0xFFFF7070;

	private Theme() {
	}

	/** Translated text of the settings screen ({@code delusional_sync.gui.<key>} in the language files). */
	public static String tr(String key, Object... args) {
		return I18n.get("delusional_sync.gui." + key, args);
	}

	/** Rectangle with the corner pixels left out (looks rounded at GUI scale). */
	public static void round(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
		if (w < 3 || h < 3) {
			g.fill(x, y, x + w, y + h, color);
			return;
		}
		g.fill(x + 1, y, x + w - 1, y + h, color);
		g.fill(x, y + 1, x + 1, y + h - 1, color);
		g.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
	}

	/** Rounded rectangle with a 1 px border. */
	public static void frame(GuiGraphicsExtractor g, int x, int y, int w, int h, int fill, int border) {
		round(g, x, y, w, h, border);
		round(g, x + 1, y + 1, w - 2, h - 2, fill);
	}

	/** Draws text at (x, y), shrinking it (down to 70 %) when it is wider than {@code maxWidth}; cut beyond that. */
	public static void fitText(GuiGraphicsExtractor g, Font font, String text, int x, int y, int maxWidth, int color) {
		int w = font.width(text);
		if (w <= maxWidth || maxWidth <= 0) {
			g.text(font, text, x, y, color, false);
			return;
		}
		float scale = Math.max(0.7f, maxWidth / (float) w);
		g.enableScissor(x, y - 2, x + maxWidth, y + 10);
		g.pose().pushMatrix();
		g.pose().translate(x, y + (8 - 8 * scale) / 2f);
		g.pose().scale(scale, scale);
		g.text(font, text, 0, 0, color, false);
		g.pose().popMatrix();
		g.disableScissor();
	}
}
