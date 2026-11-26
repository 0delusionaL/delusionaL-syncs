package dev.delusional.sync.core.anim;

import java.util.ArrayList;
import java.util.List;

import dev.delusional.sync.core.lyrics.Syllable;

/**
 * Lays a line out letter by letter (needed for letter spacing and per-letter animation) and wraps it at
 * word boundaries. X positions are relative to the start of each row; the renderer centres rows.
 */
public final class LineLayout {
	/**
	 * @param syllable index into the syllable list, -1 for spaces
	 * @param letter   index of this letter inside its syllable
	 * @param letters  number of letters in the syllable
	 */
	public record Glyph(String text, float x, int row, float advance, int syllable, int letter, int letters, boolean space) {
	}

	private final List<Glyph> glyphs;
	private final float[] rowWidths;

	private LineLayout(List<Glyph> glyphs, float[] rowWidths) {
		this.glyphs = List.copyOf(glyphs);
		this.rowWidths = rowWidths;
	}

	public List<Glyph> glyphs() {
		return glyphs;
	}

	public int rows() {
		return rowWidths.length;
	}

	public float rowWidth(int row) {
		return rowWidths[row];
	}

	public float width() {
		float max = 0;
		for (float w : rowWidths) {
			max = Math.max(max, w);
		}
		return max;
	}

	private record Letter(String text, float advance, int syllable, int letter, int letters) {
	}

	public static LineLayout layout(List<Syllable> syllables, WidthMeasurer measurer, float spacing, float maxWidth) {
		// 1) group syllables into words
		List<List<Letter>> words = new ArrayList<>();
		List<Letter> current = new ArrayList<>();
		for (int s = 0; s < syllables.size(); s++) {
			Syllable syllable = syllables.get(s);
			List<String> letters = codePoints(syllable.text().strip());
			for (int i = 0; i < letters.size(); i++) {
				String ch = letters.get(i);
				current.add(new Letter(ch, measurer.width(ch), s, i, letters.size()));
			}
			if (!syllable.joinsNext() || s == syllables.size() - 1) {
				if (!current.isEmpty()) {
					words.add(current);
				}
				current = new ArrayList<>();
			}
		}

		// 2) place words into rows
		float spaceAdvance = measurer.width(" ");
		List<Glyph> glyphs = new ArrayList<>();
		List<Float> rows = new ArrayList<>();
		int row = 0;
		float x = 0;
		boolean rowHasContent = false;
		for (List<Letter> word : words) {
			float wordWidth = 0;
			for (int i = 0; i < word.size(); i++) {
				wordWidth += word.get(i).advance() + (i < word.size() - 1 ? spacing : 0);
			}
			float needed = rowHasContent ? x + spaceAdvance + spacing + wordWidth : wordWidth;
			if (rowHasContent && needed > maxWidth) {
				rows.add(x - spacing);
				row++;
				x = 0;
				rowHasContent = false;
			}
			if (rowHasContent) {
				glyphs.add(new Glyph(" ", x, row, spaceAdvance, -1, 0, 1, true));
				x += spaceAdvance + spacing;
			}
			for (Letter letter : word) {
				if (rowHasContent && x + letter.advance() > maxWidth && wordWidth > maxWidth) {
					// a single word longer than the row (CJK line without spaces): break inside it
					rows.add(x - spacing);
					row++;
					x = 0;
				}
				glyphs.add(new Glyph(letter.text(), x, row, letter.advance(), letter.syllable(), letter.letter(), letter.letters(), false));
				x += letter.advance() + spacing;
				rowHasContent = true;
			}
		}
		rows.add(Math.max(0, x - (rowHasContent ? spacing : 0)));
		float[] widths = new float[rows.size()];
		for (int i = 0; i < widths.length; i++) {
			widths[i] = rows.get(i);
		}
		return new LineLayout(glyphs, widths);
	}

	private static List<String> codePoints(String text) {
		List<String> out = new ArrayList<>(text.length());
		text.codePoints().forEach(cp -> out.add(new String(Character.toChars(cp))));
		return out;
	}
}
