package dev.delusional.sync.client;

import java.lang.reflect.Method;

import net.fabricmc.loader.api.FabricLoader;

/** Detects an active Iris shader pack through Iris' public API, without depending on Iris at compile time. */
public final class ShaderCompat {
	private static final boolean IRIS = FabricLoader.getInstance().isModLoaded("iris");
	private static Method getInstance;
	private static Method isShaderPackInUse;
	private static boolean failed;
	private static boolean cached;
	private static long cachedAt;

	private ShaderCompat() {
	}

	public static boolean shaderPackActive() {
		if (!IRIS || failed) {
			return false;
		}
		long now = System.currentTimeMillis();
		if (now - cachedAt < 1000) {
			return cached;
		}
		cachedAt = now;
		try {
			if (getInstance == null) {
				Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
				getInstance = api.getMethod("getInstance");
				isShaderPackInUse = api.getMethod("isShaderPackInUse");
			}
			cached = (boolean) isShaderPackInUse.invoke(getInstance.invoke(null));
		} catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
			failed = true;
			cached = false;
		}
		return cached;
	}
}
