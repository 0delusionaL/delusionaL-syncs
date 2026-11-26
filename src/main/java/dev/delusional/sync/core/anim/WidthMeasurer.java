package dev.delusional.sync.core.anim;

/** Measures the advance width of a single character (one code point) in font pixels. */
@FunctionalInterface
public interface WidthMeasurer {
	float width(String glyph);
}
