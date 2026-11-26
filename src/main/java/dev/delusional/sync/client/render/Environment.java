package dev.delusional.sync.client.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.Vec3;

import dev.delusional.sync.client.ShaderCompat;
import dev.delusional.sync.core.anim.Curves;
import dev.delusional.sync.core.color.SkyModel;
import dev.delusional.sync.core.settings.ModSettings;
import dev.delusional.sync.core.settings.ShaderMode;

/**
 * Light, sky and weather around the lyrics, sampled once per frame at the anchor.
 *
 * @param packedLight  light value passed to the text renderer (raised by the glow setting in the dark)
 * @param darkGlow     0..1 how much the letters should glow right now
 * @param ownEffects   0..1 strength of the mod's own colour effects (reduced when a shader pack lights the text)
 * @param skyExposed   the anchor sees the sky
 * @param rainHere     it is raining (not snowing) on the anchor
 */
record Environment(SkyModel sky, int packedLight, float darkGlow, float ownEffects, boolean skyExposed, boolean rainHere,
		float rainLevel, boolean shaders) {

	static Environment sample(Minecraft mc, ClientLevel level, Vec3 at, ModSettings s) {
		float partialTick = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		BlockPos pos = BlockPos.containing(at.x, at.y, at.z);
		int block = level.getBrightness(LightLayer.BLOCK, pos);
		int sky = level.getBrightness(LightLayer.SKY, pos);
		float rain = level.getRainLevel(partialTick);
		float thunder = level.getThunderLevel(partialTick);
		SkyModel skyModel = SkyModel.compute(sunAngle(mc, level, partialTick), rain, thunder);
		boolean shaders = ShaderCompat.shaderPackActive();

		// Perceived brightness: sky light counts less at night.
		float skyPerceived = sky * (0.2f + 0.8f * skyModel.daylight());
		float ambient = Math.max(block, skyPerceived) / 15f;
		float darkness = 1f - ambient;
		float glow = s.glowStrength * (s.glowOnlyInDarkness ? Curves.smoothstep(0.2f, 0.85f, darkness) : 1f);
		int blockForText = Math.max(block, Math.round(glow * 15f));
		int packed = LightCoordsUtil.pack(Math.min(15, blockForText), sky);

		float own = 1f;
		if (shaders) {
			own = switch (s.shaderMode) {
				case AUTO -> 0.45f;
				case OWN -> 1f;
				case SHADER -> 0f;
			};
		}
		boolean exposed = sky >= 13;
		boolean raining = rain > 0.15f && exposed && precipitationIsRain(level, pos);
		return new Environment(skyModel, packed, glow, own, exposed, raining, rain, shaders);
	}

	boolean shaderOnly() {
		return shaders && ownEffects <= 0f;
	}

	static boolean shaderModeIsShaderOnly(ModSettings s) {
		return s.shaderMode == ShaderMode.SHADER && ShaderCompat.shaderPackActive();
	}

	/** Iris-style sun angle: 0 = sunrise, 90 = noon, 180 = sunset, 270 = midnight. */
	private static float sunAngle(Minecraft mc, ClientLevel level, float partialTick) {
		try {
			float angle = mc.gameRenderer.mainCamera().attributeProbe().getValue(EnvironmentAttributes.SUN_ANGLE, partialTick);
			return angle + 90f;
		} catch (RuntimeException | LinkageError e) {
			long time = level.getDefaultClockTime();
			return (time % 24000L) / 24000f * 360f;
		}
	}

	private static boolean precipitationIsRain(ClientLevel level, BlockPos pos) {
		try {
			return level.getBiome(pos).value().getPrecipitationAt(pos, level.getSeaLevel()) == Biome.Precipitation.RAIN;
		} catch (RuntimeException e) {
			return true;
		}
	}
}
