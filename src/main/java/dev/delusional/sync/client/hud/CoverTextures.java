package dev.delusional.sync.client.hud;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import javax.imageio.ImageIO;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import dev.delusional.sync.client.SyncClient;
import dev.delusional.sync.core.provider.JdkHttpTransport;

/** Downloads album covers once and keeps a few of them as GPU textures. */
public final class CoverTextures {
	private static final int SIZE = 64;
	private static final int KEEP = 6;

	private enum Status { LOADING, READY, FAILED }

	private static final class Entry {
		volatile Status status = Status.LOADING;
		volatile int[] pixels;
		Identifier texture;
	}

	private final Map<String, Entry> entries = new LinkedHashMap<>(16, 0.75f, true);
	private int counter;

	/** Returns the texture for a cover URL, or {@code null} while it is still loading. Render thread only. */
	public Identifier texture(String url) {
		if (url == null || !url.startsWith("https://")) {
			return null;
		}
		Entry entry = entries.get(url);
		if (entry == null) {
			entry = new Entry();
			entries.put(url, entry);
			load(url, entry);
			evict();
			return null;
		}
		if (entry.status == Status.READY && entry.texture == null && entry.pixels != null) {
			entry.texture = upload(entry.pixels);
			entry.pixels = null;
		}
		return entry.texture;
	}

	private void load(String url, Entry entry) {
		CompletableFuture.runAsync(() -> {
			try {
				byte[] bytes = JdkHttpTransport.get().download(url, 4 * 1024 * 1024);
				BufferedImage source = ImageIO.read(new ByteArrayInputStream(bytes));
				if (source == null) {
					entry.status = Status.FAILED;
					return;
				}
				BufferedImage scaled = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
				Graphics2D g = scaled.createGraphics();
				g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
				g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
				g.drawImage(source, 0, 0, SIZE, SIZE, null);
				g.dispose();
				int[] pixels = new int[SIZE * SIZE];
				scaled.getRGB(0, 0, SIZE, SIZE, pixels, 0, SIZE);
				entry.pixels = pixels;
				entry.status = Status.READY;
			} catch (Exception e) {
				entry.status = Status.FAILED;
				SyncClient.LOGGER.debug("Cover download failed: {}", e.getMessage());
			}
		}, SyncClient.get().io());
	}

	private Identifier upload(int[] pixels) {
		NativeImage image = new NativeImage(SIZE, SIZE, false);
		for (int y = 0; y < SIZE; y++) {
			for (int x = 0; x < SIZE; x++) {
				image.setPixel(x, y, pixels[y * SIZE + x] | 0xFF000000);
			}
		}
		Identifier id = SyncClient.id("cover/" + (counter++));
		DynamicTexture texture = new DynamicTexture(id::toString, image);
		Minecraft.getInstance().getTextureManager().register(id, texture);
		return id;
	}

	private void evict() {
		while (entries.size() > KEEP) {
			Map.Entry<String, Entry> eldest = entries.entrySet().iterator().next();
			entries.remove(eldest.getKey());
			if (eldest.getValue().texture != null) {
				Minecraft.getInstance().getTextureManager().release(eldest.getValue().texture);
			}
		}
	}
}
