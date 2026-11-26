package dev.delusional.sync.client.gui;

import java.util.Locale;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;

import dev.delusional.sync.client.McFonts;
import dev.delusional.sync.core.color.Colors;
import dev.delusional.sync.core.settings.ModSettings;
import dev.delusional.sync.core.style.LyricPreset;
import dev.delusional.sync.core.style.TextEffect;
import dev.delusional.sync.core.style.TextLook;

/** Draws text in the menu with a lyrics look (effect colours, halo, wave, font), like it appears in the world. */
public final class StyledText {
	/** Everything that decides how a text looks. */
	public record Look(TextEffect effect, int sung, int unsung, int glow, Style style, boolean uppercase, boolean wave, boolean shadow,
			float glowStrength) {
		public static Look of(ModSettings s) {
			return new Look(s.textEffect, s.sungColor, s.unsungColor, s.glowColor, McFonts.style(s), s.uppercase, s.wave, s.textShadow,
					s.glowStrength);
		}

		public static Look of(LyricPreset p) {
			return new Look(p.effect(), p.sung(), p.unsung(), p.glow(), McFonts.style(p.fontId(), p.italic(), p.bold()), p.uppercase(),
					p.wave(), p.shadow(), 0.7f);
		}
	}

	private StyledText() {
	}

	public static float width(Font font, String text, Look look) {
		String shown = look.uppercase() ? text.toUpperCase(Locale.ROOT) : text;
		return font.width(Component.literal(shown).setStyle(look.style()));
	}

	/**
	 * @param cx    centre x
	 * @param cy    centre y
	 * @param fill  karaoke progress over the whole text, 0..1
	 * @param alpha overall opacity
	 */
	public static void draw(GuiGraphicsExtractor g, Font font, String text, float cx, float cy, float scale, Look look, float fill, long now,
			float alpha) {
		String shown = look.uppercase() ? text.toUpperCase(Locale.ROOT) : text;
		int[] cps = shown.codePoints().toArray();
		if (cps.length == 0) {
			return;
		}
		float[] advance = new float[cps.length];
		float total = 0f;
		for (int i = 0; i < cps.length; i++) {
			advance[i] = font.width(Component.literal(Character.toString(cps[i])).setStyle(look.style()));
			total += advance[i];
		}
		float left = cx - total * scale / 2f;
		boolean halo = TextLook.halo(look.effect());
		int haloColor = Colors.argb(Math.min(1f, alpha * (0.16f + 0.2f * look.glowStrength())), look.glow());
		int letters = 0;
		float x = 0f;
		for (int i = 0; i < cps.length; i++) {
			if (Character.isWhitespace(cps[i])) {
				x += advance[i];
				continue;
			}
			float along = total <= 0 ? 0f : (x + advance[i] / 2f) / total;
			float letterFill = Math.max(0f, Math.min(1f, fill * cps.length - i));
			int color = TextLook.color(look.effect(), look.sung(), look.unsung(), look.glow(), letterFill, letters, along, now);
			float wave = look.wave() ? TextLook.wave(letters, now) : 0f;
			var seq = McFonts.glyph(Character.toString(cps[i]), look.style());
			g.pose().pushMatrix();
			g.pose().translate(left + x * scale, cy - 4f * scale + wave * scale);
			g.pose().scale(scale, scale);
			if (halo) {
				for (int dx = -1; dx <= 1; dx++) {
					for (int dy = -1; dy <= 1; dy++) {
						if (dx != 0 || dy != 0) {
							g.text(font, seq, dx, dy, haloColor, false);
						}
					}
				}
			}
			g.text(font, seq, 0, 0, Colors.argb(alpha, color), look.shadow());
			g.pose().popMatrix();
			x += advance[i];
			letters++;
		}
	}
}
