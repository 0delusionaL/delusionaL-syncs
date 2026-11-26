package dev.delusional.sync.core.color;

import dev.delusional.sync.core.anim.Curves;

/**
 * Sky lighting for the lyrics: daylight, twilight (sunrise/sunset), night, and a tint colour.
 *
 * @param sunAngle Iris-style sun angle in degrees: 0 = sunrise (east), 90 = noon, 180 = sunset, 270 = midnight
 */
public record SkyModel(float sunAngle, float daylight, float twilight, float night, int tintColor, float sunStrength,
		float sunX, float sunY, float sunZ) {
	private static final int DAY = 0xFFFFFF;
	private static final int NIGHT = 0x8EA6FF;
	private static final int SUNRISE = 0xFFB07A;
	private static final int SUNSET = 0xFF8A6A;
	private static final int RAIN = 0xA9B4C4;

	public static SkyModel compute(float sunAngleDeg, float rainLevel, float thunderLevel) {
		float angle = ((sunAngleDeg % 360f) + 360f) % 360f;
		double rad = Math.toRadians(angle);
		float elevation = (float) Math.sin(rad);
		float daylight = Curves.smoothstep(-0.12f, 0.25f, elevation);
		float twilight = (float) Math.exp(-(elevation / 0.18f) * (elevation / 0.18f));
		float night = 1f - daylight;

		int tint = Colors.lerpRgb(DAY, NIGHT, night);
		boolean morning = angle < 90f || angle > 270f;
		tint = Colors.lerpRgb(tint, morning ? SUNRISE : SUNSET, twilight * 0.9f);
		float rain = Curves.clamp01(rainLevel);
		tint = Colors.lerpRgb(tint, RAIN, rain * 0.5f);

		float sunStrength = daylight * (1f - rain * 0.85f) * (1f - Curves.clamp01(thunderLevel) * 0.5f);
		float sx = (float) Math.cos(rad);
		float sy = elevation;
		return new SkyModel(angle, daylight, twilight, night, tint, sunStrength, sx, sy, 0f);
	}
}
