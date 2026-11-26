package dev.delusional.sync.client;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;

import dev.delusional.sync.core.anim.WidthMeasurer;
import dev.delusional.sync.core.settings.ModSettings;

/**
 * Font choices, cached styles and text pieces. Several styles can be in use at once (the preset cards of the
 * menu each use their own), so the caches are keyed by style and text.
 */
public final class McFonts {
	public record Choice(String id, String label) {
	}

	public static final List<Choice> CHOICES = List.of(
			new Choice("minecraft:default", "Minecraft"),
			new Choice("minecraft:uniform", "Minecraft Uniform"),
			new Choice("delusional_sync:lora", "DS Serif"),
			new Choice("delusional_sync:lora_italic", "DS Serif Italic"),
			new Choice("delusional_sync:fira_sans_bold", "Fira Sans Bold"),
			new Choice("delusional_sync:fira_sans", "Fira Sans"),
			new Choice("delusional_sync:montserrat_bold", "Montserrat Bold"),
			new Choice("delusional_sync:comic_relief", "Comic Relief"),
			new Choice("delusional_sync:dejavu_serif", "DejaVu Serif"),
			new Choice("delusional_sync:dejavu_sans_mono", "DejaVu Sans Mono"),
			new Choice("custom", "Custom"));

	private record Key(Style style, String text) {
	}

	private static final Map<String, Style> STYLES = new HashMap<>();
	private static final Map<Key, FormattedCharSequence> SEQUENCES = new HashMap<>();
	private static final Map<Key, Float> WIDTHS = new HashMap<>();

	private McFonts() {
	}

	public static String label(String id) {
		for (Choice c : CHOICES) {
			if (c.id().equals(id)) {
				return c.label();
			}
		}
		return id;
	}

	public static String next(String id) {
		for (int i = 0; i < CHOICES.size(); i++) {
			if (CHOICES.get(i).id().equals(id)) {
				return CHOICES.get((i + 1) % CHOICES.size()).id();
			}
		}
		return CHOICES.get(0).id();
	}

	/** {@code true} for the TrueType fonts shipped with the mod (they cost a bit more to draw). */
	public static boolean trueType(String id) {
		return id.startsWith("delusional_sync:");
	}

	public static Style style(String fontId) {
		return style(fontId, false, false);
	}

	/** The lyrics style from the settings: font, italic and bold. */
	public static Style style(ModSettings s) {
		return style(s.effectiveFontId(), s.italic, s.bold);
	}

	/** Cached style with this font; the same arguments always give the same instance. Render thread only. */
	public static Style style(String fontId, boolean italic, boolean bold) {
		String key = fontId + "|" + italic + "|" + bold;
		Style cached = STYLES.get(key);
		if (cached == null) {
			Identifier id = Identifier.tryParse(fontId);
			Style s = id == null ? Style.EMPTY : Style.EMPTY.withFont(new FontDescription.Resource(id));
			cached = s.withItalic(italic).withBold(bold);
			STYLES.put(key, cached);
		}
		return cached;
	}

	public static FormattedCharSequence glyph(String text, Style style) {
		Key key = new Key(style, text);
		FormattedCharSequence seq = SEQUENCES.get(key);
		if (seq == null) {
			seq = Component.literal(text).setStyle(style).getVisualOrderText();
			if (SEQUENCES.size() > 8192) {
				SEQUENCES.clear();
			}
			SEQUENCES.put(key, seq);
		}
		return seq;
	}

	public static WidthMeasurer measurer(Font font, Style style) {
		return text -> {
			Key key = new Key(style, text);
			Float cached = WIDTHS.get(key);
			if (cached == null) {
				cached = (float) font.width(Component.literal(text).setStyle(style));
				if (WIDTHS.size() > 8192) {
					WIDTHS.clear();
				}
				WIDTHS.put(key, cached);
			}
			return cached;
		};
	}
}
