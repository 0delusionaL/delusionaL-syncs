package dev.delusional.sync.core.color;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ColorsTest {
	@Test
	void hsvRoundTripAndHex() {
		int rgb = 0x3A7FD5;
		float[] hsv = Colors.rgbToHsv(rgb);
		assertEquals(rgb, Colors.hsvToRgb(hsv[0], hsv[1], hsv[2]));
		assertEquals("#3A7FD5", Colors.toHex(rgb));
		assertEquals(rgb, Colors.parseHex("3a7fd5", 0));
		assertEquals(0xFFAA00, Colors.parseHex("#fa0", 0));
		assertEquals(7, Colors.parseHex("zzz", 7));
	}

	@Test
	void lerpAndArgb() {
		assertEquals(0x808080, Colors.lerpRgb(0x000000, 0xFFFFFF, 0.5f) & 0xFEFEFE, 1);
		assertEquals(0x80FF0000, Colors.argb(0.5f, 0xFF0000) & 0xFFFFFFFF, 0x01000000);
	}
}
