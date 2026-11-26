package dev.delusional.sync.client;

import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.loader.api.FabricLoader;

import dev.delusional.sync.client.gui.PauseMenuButton;
import dev.delusional.sync.client.gui.SettingsScreen;
import dev.delusional.sync.client.hud.CoverTextures;
import dev.delusional.sync.client.hud.LyricsStripHud;
import dev.delusional.sync.client.hud.NowPlayingHud;
import dev.delusional.sync.client.render.LyricsWorldRenderer;
import dev.delusional.sync.core.bridge.BridgeServer;
import dev.delusional.sync.core.provider.AmllDbProvider;
import dev.delusional.sync.core.provider.JdkHttpTransport;
import dev.delusional.sync.core.provider.LrcLibProvider;
import dev.delusional.sync.core.provider.LyricsProvider;
import dev.delusional.sync.core.provider.LyricsService;
import dev.delusional.sync.core.provider.SpicyLyricsProvider;
import dev.delusional.sync.core.provider.SpotifyPluginProvider;
import dev.delusional.sync.core.settings.ModSettings;
import dev.delusional.sync.core.settings.SettingsStore;
import dev.delusional.sync.core.spotify.SpotifyAccount;

/** Client entrypoint: wires the core services into Minecraft. */
public final class SyncClient implements ClientModInitializer {
	public static final String MOD_ID = "delusional_sync";
	public static final Logger LOGGER = LoggerFactory.getLogger("Delusional Sync");

	private static SyncClient instance;

	private final ExecutorService io = Executors.newSingleThreadExecutor(runnable -> {
		Thread thread = new Thread(runnable, "DelusionalSync-IO");
		thread.setDaemon(true);
		return thread;
	});

	private Path configFile;
	private volatile ModSettings settings = new ModSettings();
	private LyricsService lyricsService;
	private SpotifyAccount spotifyAccount;
	private NowPlaying nowPlaying;
	private volatile BridgeServer bridge;
	private volatile String bridgeError;
	private CoverTextures covers;
	private LyricsWorldRenderer worldRenderer;
	private KeyMapping toggleKey;
	private KeyMapping settingsKey;

	public static SyncClient get() {
		return instance;
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	@Override
	public void onInitializeClient() {
		instance = this;
		configFile = FabricLoader.getInstance().getConfigDir().resolve("delusional_sync.json");
		settings = SettingsStore.load(configFile);

		JdkHttpTransport http = JdkHttpTransport.get();
		LyricsProvider spicy = new SpicyLyricsProvider(http, () -> settings.spicyApiKey);
		LyricsProvider amll = new AmllDbProvider(http);
		LyricsProvider lrclib = new LrcLibProvider(http);
		LyricsProvider spotify = new SpotifyPluginProvider(trackId -> bridge == null ? null : bridge.requestSpotifyLyrics(trackId), 8000);
		lyricsService = new LyricsService(providerId -> switch (providerId) {
			case SpicyLyricsProvider.ID -> spicy;
			case AmllDbProvider.ID -> amll;
			case LrcLibProvider.ID -> lrclib;
			case SpotifyPluginProvider.ID -> spotify;
			default -> null;
		}, () -> settings);
		spotifyAccount = new SpotifyAccount(http, () -> settings, s -> saveSettings());
		nowPlaying = new NowPlaying(this);
		covers = new CoverTextures();
		startBridge();

		worldRenderer = new LyricsWorldRenderer(this);
		LevelRenderEvents.COLLECT_SUBMITS.register(worldRenderer::collect);
		NowPlayingHud hud = new NowPlayingHud(this);
		HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, id("now_playing"), hud::extract);
		LyricsStripHud strip = new LyricsStripHud(this);
		HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, id("lyrics_strip"), strip::extract);
		PauseMenuButton.register();

		KeyMapping.Category category = KeyMapping.Category.register(id("main"));
		toggleKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.delusional_sync.toggle", InputConstants.Type.KEYBOARD, InputConstants.KEY_K, category));
		// B opens and closes the settings panel, like in the video
		settingsKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.delusional_sync.settings", InputConstants.Type.KEYBOARD, InputConstants.KEY_B, category));

		ClientTickEvents.END_CLIENT_TICK.register(this::tick);
		ClientLifecycleEvents.CLIENT_STOPPING.register(client -> shutdown());
		ClientLifecycleEvents.CLIENT_STARTED.register(this::bindSettingsKeyOnce);
		LOGGER.info("Delusional Sync ready (bridge port {})", settings.bridgePort);
	}

	private void tick(Minecraft client) {
		while (toggleKey.consumeClick()) {
			settings.enabled = !settings.enabled;
			saveSettings();
			client.gui.toastManager().addToast(new SystemToast(SystemToast.SystemToastId.NARRATOR_TOGGLE,
					Component.literal("Delusional Sync"), Component.translatable(settings.enabled ? "delusional_sync.toast.on" : "delusional_sync.toast.off")));
		}
		while (settingsKey.consumeClick()) {
			if (!(client.gui.screen() instanceof SettingsScreen)) {
				client.gui.setScreen(new SettingsScreen(client.gui.screen()));
			}
		}
		nowPlaying.tick(System.currentTimeMillis());
		worldRenderer.tick(client);
	}

	// ------------------------------------------------------------------ services

	/**
	 * Older versions left the settings key unbound, and Minecraft keeps that saved choice, so the new default
	 * (B, like in the video) is applied once here. A key the player sets later is never touched.
	 */
	private void bindSettingsKeyOnce(Minecraft client) {
		if (settings.settingsKeyBound) {
			return;
		}
		if (settingsKey.isUnbound()) {
			settingsKey.setKey(settingsKey.getDefaultKey());
			KeyMapping.resetMapping();
			client.options.save();
		}
		settings.settingsKeyBound = true;
		saveSettings();
	}

	/** Key that opens (and, inside the panel, closes) the settings. */
	public KeyMapping settingsKey() {
		return settingsKey;
	}

	public ModSettings settings() {
		return settings;
	}

	public NowPlaying nowPlaying() {
		return nowPlaying;
	}

	public LyricsService lyricsService() {
		return lyricsService;
	}

	public SpotifyAccount spotifyAccount() {
		return spotifyAccount;
	}

	public CoverTextures covers() {
		return covers;
	}

	public ExecutorService io() {
		return io;
	}

	public BridgeServer bridge() {
		return bridge;
	}

	public String bridgeError() {
		return bridgeError;
	}

	/** Persists settings on a background thread. */
	public void saveSettings() {
		ModSettings snapshot = settings.copy();
		io.execute(() -> {
			try {
				SettingsStore.save(configFile, snapshot);
			} catch (IOException e) {
				LOGGER.warn("Could not save settings", e);
			}
		});
	}

	/** Called by the settings screen after edits; restarts the bridge if the port changed. */
	public void applySettings(int previousPort) {
		settings.sanitize();
		saveSettings();
		if (previousPort != settings.bridgePort) {
			startBridge();
		}
	}

	private synchronized void startBridge() {
		if (bridge != null) {
			bridge.close();
			bridge = null;
		}
		BridgeServer server = new BridgeServer(settings.bridgePort, nowPlaying, message -> LOGGER.info("[bridge] {}", message));
		try {
			server.start();
			bridge = server;
			bridgeError = null;
		} catch (IOException e) {
			bridgeError = "порт " + settings.bridgePort + " занят";
			LOGGER.warn("Bridge could not start on port {}: {}", settings.bridgePort, e.getMessage());
		}
	}

	private void shutdown() {
		if (bridge != null) {
			bridge.close();
		}
		lyricsService.close();
		try {
			SettingsStore.save(configFile, settings.copy());
		} catch (IOException e) {
			LOGGER.warn("Could not save settings", e);
		}
		io.shutdown();
	}
}
