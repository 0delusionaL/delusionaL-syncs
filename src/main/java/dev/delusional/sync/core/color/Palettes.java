package dev.delusional.sync.core.color;

import java.util.List;

import dev.delusional.sync.core.settings.ModSettings;

/**
 * Built-in palettes and preset swatches. In the phrase layout "sung" is the settled colour of the words
 * and "glow" the fresh colour of the word being sung ("Сумерки": lavender with a mint-cyan fresh word).
 */
public final class Palettes {
	public static final List<Palette> ALL = List.of(
			new Palette("dusk", "Сумерки", 0xB3A3F5, 0x6E6496, 0x4A4466, 0x8FF0DC),
			new Palette("mono", "Монохром", 0xFFFFFF, 0x7C7C7C, 0x4E4E4E, 0xDADADA),
			new Palette("sunset", "Закат", 0xFFC27A, 0xB07A86, 0x7A5468, 0xFF8A5C),
			new Palette("ocean", "Океан", 0x8EF3FF, 0x4F86B8, 0x3A5F86, 0x3FD3FF),
			new Palette("aurora", "Сияние", 0xA8FFE0, 0x6A7BD8, 0x4A4F8F, 0x7CFFC4),
			new Palette("pastel", "Пастель", 0xFFE3EC, 0xB9C9FF, 0x9C8FB8, 0xFFD1DC),
			new Palette("forest", "Лес", 0xD4FFD9, 0x6FBF8A, 0x4C8061, 0x9CFFB0),
			new Palette("gold", "Золото", 0xFFE08A, 0xB08D45, 0x7D6534, 0xFFD24D),
			new Palette("cherry", "Вишня", 0xFF9EB3, 0xB0465F, 0x7A2C3F, 0xFF4D6D),
			new Palette("ice", "Лёд", 0x9EE4FF, 0x4E7FA6, 0x355A78, 0x7FD8FF));

	/** Quick colour swatches under the colour picker. */
	public static final int[] PRESETS = {
			0xFFFFFF, 0xD9D9D9, 0x9A9A9A, 0x4E4E4E, 0xFF5555, 0xFF9E3D, 0xFFD24D, 0xFFF1C9,
			0x55FF55, 0x39FF88, 0x3FD3FF, 0x5D8BFF, 0x7A55FF, 0xC86BFF, 0xFF5BE1, 0xFF9EB3};

	private Palettes() {
	}

	public static Palette byId(String id) {
		for (Palette p : ALL) {
			if (p.id().equals(id)) {
				return p;
			}
		}
		return null;
	}

	public static void apply(Palette palette, ModSettings settings) {
		settings.sungColor = palette.sung();
		settings.unsungColor = palette.unsung();
		settings.inactiveColor = palette.inactive();
		settings.glowColor = palette.glow();
		settings.paletteId = palette.id();
	}
}
