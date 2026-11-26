package dev.delusional.sync.client.render;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

import dev.delusional.sync.core.color.Colors;
import dev.delusional.sync.core.settings.ModSettings;

/** Water drops that run down the letters while it rains and drip off as vanilla particles. */
final class RainDrops {
	private static final int MAX_DROPS = 24;
	private static final long MIN_PARTICLE_GAP_MS = 140;

	@FunctionalInterface
	interface DripSpawner {
		void spawn(float x, float y);
	}

	private record Drop(int glyph, float jitter, long startMs, long durationMs, float size) {
	}

	private final List<Drop> drops = new ArrayList<>();
	private float spawnBudget;
	private long lastParticleMs;
	private FormattedCharSequence dropText;

	void clear() {
		drops.clear();
		spawnBudget = 0;
	}

	void update(long now, float dt, float rainLevel, float density, int glyphCount) {
		if (glyphCount <= 0) {
			return;
		}
		spawnBudget += dt * (0.8f + 7f * density) * Math.min(1f, rainLevel * 1.4f);
		ThreadLocalRandom random = ThreadLocalRandom.current();
		while (spawnBudget >= 1f && drops.size() < MAX_DROPS) {
			spawnBudget -= 1f;
			drops.add(new Drop(random.nextInt(glyphCount), (float) random.nextGaussian() * 0.6f, now,
					700 + random.nextInt(800), 0.33f + random.nextFloat() * 0.2f));
		}
		if (spawnBudget > 3f) {
			spawnBudget = 3f;
		}
	}

	void draw(PoseStack poses, SubmitNodeCollector out, float[] glyphX, float[] glyphTop, float alpha, Environment env,
			ModSettings s, long now, String dropChar, DripSpawner spawner) {
		if (drops.isEmpty()) {
			return;
		}
		if (dropText == null) {
			dropText = Component.literal(dropChar).setStyle(Style.EMPTY).getVisualOrderText();
		}
		Font.DisplayMode mode = s.seeThroughWalls ? Font.DisplayMode.SEE_THROUGH : Font.DisplayMode.NORMAL;
		Iterator<Drop> it = drops.iterator();
		while (it.hasNext()) {
			Drop d = it.next();
			if (d.glyph() >= glyphX.length) {
				it.remove();
				continue;
			}
			float p = (now - d.startMs()) / (float) d.durationMs();
			float x = glyphX[d.glyph()] + d.jitter();
			float top = glyphTop[d.glyph()];
			if (p >= 1f) {
				it.remove();
				if (now - lastParticleMs > MIN_PARTICLE_GAP_MS) {
					lastParticleMs = now;
					spawner.spawn(x, top + 9.5f);
				}
				continue;
			}
			// accelerate like a drop that starts sticking and then runs
			float y = top + 0.5f + (float) Math.pow(p, 1.7) * 8.5f;
			float a = alpha * (0.55f + 0.35f * (1f - p));
			int color = Colors.argb(a, Colors.tint(0xD6ECFF, env.sky().tintColor(), 0.4f));
			poses.pushPose();
			poses.translate(x, y, 0.05f);
			poses.scale(d.size(), d.size() * 1.35f, 1f);
			out.submitText(poses, -2.5f, -4f, dropText, false, mode, env.packedLight(), color, 0, 0);
			poses.popPose();
		}
	}
}
