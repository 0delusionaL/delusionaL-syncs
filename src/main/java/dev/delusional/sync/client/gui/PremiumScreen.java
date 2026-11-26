package dev.delusional.sync.client.gui;

import java.net.URI;

import com.mojang.blaze3d.Blaze3D;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import dev.delusional.sync.client.SyncClient;
import dev.delusional.sync.core.settings.ModSettings;
import dev.delusional.sync.core.spotify.SpotifyAuth;

/** "Spotify Premium": log in with a Spotify account through the official Web API. */
public final class PremiumScreen extends Screen {
	private final Screen parent;
	private final SyncClient mod = SyncClient.get();

	public PremiumScreen(Screen parent) {
		super(Component.literal("Spotify Premium"));
		this.parent = parent;
	}

	private ModSettings s() {
		return mod.settings();
	}

	@Override
	protected void init() {
		int w = Math.min(320, width - 20);
		int x = width / 2 - w / 2;
		int y = 74;
		EditBox clientId = new EditBox(font, x, y, w, 20, Component.literal("Client ID"));
		clientId.setMaxLength(64);
		clientId.setValue(s().spotifyClientId);
		clientId.setResponder(text -> s().spotifyClientId = text.trim());
		addRenderableWidget(clientId);
		y += 26;
		int half = (w - 4) / 2;
		addRenderableWidget(Button.builder(Component.literal("Панель Spotify"),
				b -> ConfirmLinkScreen.confirmLinkNow(this, java.net.URI.create("https://developer.spotify.com/dashboard"), true)).bounds(x, y, half, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Копировать Redirect URI"),
				b -> minecraft.keyboardHandler.setClipboard(SpotifyAuth.REDIRECT_URI)).bounds(x + half + 4, y, w - half - 4, 20).build());
		y += 24;
		addRenderableWidget(Button.builder(Component.literal("Войти в Spotify"), b -> {
			mod.saveSettings();
			mod.spotifyAccount().login(url -> minecraft.execute(() -> Blaze3D.openUri(URI.create(url))))
					.thenAccept(ok -> mod.saveSettings());
		}).bounds(x, y, half, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Выйти из аккаунта"), b -> mod.spotifyAccount().logout())
				.bounds(x + half + 4, y, w - half - 4, 20).build());
		y += 24;
		addRenderableWidget(Button.builder(useText(), b -> {
			s().useSpotifyAccount = !s().useSpotifyAccount;
			b.setMessage(useText());
			mod.saveSettings();
		}).bounds(x, y, w, 20).build());
		y += 24;
		addRenderableWidget(Button.builder(Component.literal("Закрыть меню на пароль"), b -> {
			s().premiumUnlocked = false;
			mod.saveSettings();
			minecraft.gui.setScreen(parent);
		}).bounds(x, y, half, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Назад"), b -> onClose()).bounds(x + half + 4, y, w - half - 4, 20).build());
	}

	private Component useText() {
		return Component.literal("Брать трек из аккаунта, если плагина нет: " + (s().useSpotifyAccount ? "Вкл" : "Выкл"));
	}

	@Override
	public void onClose() {
		mod.saveSettings();
		minecraft.gui.setScreen(parent);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		super.extractRenderState(graphics, mouseX, mouseY, delta);
		int cx = width / 2;
		graphics.centeredText(font, Component.literal("Spotify Premium — вход через аккаунт"), cx, 12, 0xFFFFC27A);
		graphics.centeredText(font, Component.literal("Нужно своё приложение на developer.spotify.com (у владельца — Premium, до 5 человек)."), cx, 28, 0xFFBBBBBB);
		graphics.centeredText(font, Component.literal("Redirect URI в приложении: " + SpotifyAuth.REDIRECT_URI), cx, 40, 0xFFBBBBBB);
		graphics.centeredText(font, Component.literal("Client ID приложения:"), cx, 62, 0xFFE8E8E8);
		String status = mod.spotifyAccount().status() + (mod.spotifyAccount().isLoggedIn() ? " · вход выполнен" : "");
		graphics.centeredText(font, Component.literal("Статус: " + status), cx, height - 20, 0xFF9A9AA6);
	}
}
