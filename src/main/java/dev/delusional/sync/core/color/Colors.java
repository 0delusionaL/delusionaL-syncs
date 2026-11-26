package dev.delusional.sync.core.color;

import java.util.Locale;

/** RGB/HSV helpers. Colours are {@code 0xRRGGBB} unless a method says ARGB. */
public final class Colors {
	private Colors() {
	}

	public static float[] rgbToHsv(int rgb) {
		double r = ((rgb >> 16) & 0xFF) / 255.0;
		double g = ((rgb >> 8) & 0xFF) / 255.0;
		double b = (rgb & 0xFF) / 255.0;
		double max = Math.max(r, Math.max(g, b));
		double min = Math.min(r, Math.min(g, b));
		double d = max - min;
		double h = 0;
		if (d > 0) {
			if (max == r) {
				h = ((g - b) / d) % 6;
			} else if (max == g) {
				h = (b - r) / d + 2;
			} else {
				h = (r - g) / d + 4;
			}
			h /= 6;
			if (h < 0) {
				h += 1;
			}
		}
		double s = max == 0 ? 0 : d / max;
		return new float[]{(float) h, (float) s, (float) max};
	}

	public static int hsvToRgb(float hue, float saturation, float value) {
		double h = ((hue % 1f) + 1f) % 1f * 6.0;
		double s = Math.max(0, Math.min(1, saturation));
		double v = Math.max(0, Math.min(1, value));
		int i = (int) Math.floor(h);
		double f = h - i;
		double p = v * (1 - s);
		double q = v * (1 - s * f);
		double t = v * (1 - s * (1 - f));
		double r;
		double g;
		double b;
		switch (i % 6) {
			case 0 -> { r = v; g = t; b = p; }
			case 1 -> { r = q; g = v; b = p; }
			case 2 -> { r = p; g = v; b = t; }
			case 3 -> { r = p; g = q; b = v; }
			case 4 -> { r = t; g = p; b = v; }
			default -> { r = v; g = p; b = q; }
		}
		return (int) Math.round(r * 255) << 16 | (int) Math.round(g * 255) << 8 | (int) Math.round(b * 255);
	}

	public static String toHex(int rgb) {
		return String.format(Locale.ROOT, "#%06X", rgb & 0xFFFFFF);
	}

	public static int parseHex(String text, int fallback) {
		if (text == null) {
			return fallback;
		}
		String s = text.trim();
		if (s.startsWith("#")) {
			s = s.substring(1);
		}
		if (s.length() == 3) {
			s = "" + s.charAt(0) + s.charAt(0) + s.charAt(1) + s.charAt(1) + s.charAt(2) + s.charAt(2);
		}
		if (s.length() != 6) {
			return fallback;
		}
		try {
			return Integer.parseInt(s, 16);
		} catch (NumberFormatException e) {
			return fallback;
		}
	}

	public static int lerpRgb(int a, int b, float t) {
		t = Math.max(0, Math.min(1, t));
		int r = Math.round(((a >> 16) & 0xFF) + (((b >> 16) & 0xFF) - ((a >> 16) & 0xFF)) * t);
		int g = Math.round(((a >> 8) & 0xFF) + (((b >> 8) & 0xFF) - ((a >> 8) & 0xFF)) * t);
		int bl = Math.round((a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * t);
		return r << 16 | g << 8 | bl;
	}

	/** Multiplies each channel (0..1 factors may exceed 1 for brightening, result is clamped). */
	public static int multiply(int rgb, float r, float g, float b) {
		int rr = clamp255(Math.round(((rgb >> 16) & 0xFF) * r));
		int gg = clamp255(Math.round(((rgb >> 8) & 0xFF) * g));
		int bb = clamp255(Math.round((rgb & 0xFF) * b));
		return rr << 16 | gg << 8 | bb;
	}

	public static int scale(int rgb, float factor) {
		return multiply(rgb, factor, factor, factor);
	}

	/** Tints {@code rgb} by {@code tint} (multiplicative, normalised so white tint = no change). */
	public static int tint(int rgb, int tint, float amount) {
		float tr = ((tint >> 16) & 0xFF) / 255f;
		float tg = ((tint >> 8) & 0xFF) / 255f;
		float tb = (tint & 0xFF) / 255f;
		int tinted = multiply(rgb, tr, tg, tb);
		return lerpRgb(rgb, tinted, amount);
	}

	public static int argb(float alpha, int rgb) {
		int a = clamp255(Math.round(Math.max(0, Math.min(1, alpha)) * 255));
		return a << 24 | (rgb & 0xFFFFFF);
	}

	public static float luminance(int rgb) {
		return (0.2126f * ((rgb >> 16) & 0xFF) + 0.7152f * ((rgb >> 8) & 0xFF) + 0.0722f * (rgb & 0xFF)) / 255f;
	}

	private static int clamp255(int v) {
		return v < 0 ? 0 : (v > 255 ? 255 : v);
	}
}
