package dev.delusional.sync.client.gui;

import java.util.Arrays;
import java.util.concurrent.CompletableFuture;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

import dev.delusional.sync.client.SyncClient;
import dev.delusional.sync.core.security.PremiumLock;

/** Password gate in front of the Spotify Premium menu. Input is masked; paste works with Ctrl+V. */
public final class PasswordScreen extends Screen {
	private static final int MAX_LENGTH = 64;

	private final Screen parent;
	private final SyncClient mod = SyncClient.get();
	private final StringBuilder input = new StringBuilder();
	private String message = "";
	private boolean checking;
	private int failures;
	private long lockedUntil;

	public PasswordScreen(Screen parent) {
		super(Component.literal("Spotify Premium"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		int cx = width / 2;
		int cy = height / 2;
		addRenderableWidget(Button.builder(Component.literal("Открыть"), b -> submit()).bounds(cx - 102, cy + 22, 100, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Назад"), b -> onClose()).bounds(cx + 2, cy + 22, 100, 20).build());
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		if (checking) {
			return true;
		}
		append(event.codepointAsString());
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.key() == InputConstants.KEY_BACKSPACE) {
			if (!input.isEmpty()) {
				input.setLength(input.length() - 1);
			}
			return true;
		}
		if (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER) {
			submit();
			return true;
		}
		if (event.isPaste()) {
			append(minecraft.keyboardHandler.getClipboard());
			return true;
		}
		return super.keyPressed(event);
	}

	private void append(String text) {
		if (text == null) {
			return;
		}
		text.codePoints().forEach(cp -> {
			if (!Character.isISOControl(cp) && !Character.isWhitespace(cp) && input.length() < MAX_LENGTH) {
				input.appendCodePoint(cp);
			}
		});
	}

	private void submit() {
		if (checking || input.isEmpty()) {
			return;
		}
		long now = System.currentTimeMillis();
		if (now < lockedUntil) {
			message = "Подожди " + ((lockedUntil - now) / 1000 + 1) + " с";
			return;
		}
		checking = true;
		message = "Проверяю…";
		char[] password = input.toString().toCharArray();
		CompletableFuture.supplyAsync(() -> PremiumLock.verify(password), mod.io()).whenComplete((ok, error) -> minecraft.execute(() -> {
			Arrays.fill(password, '\0');
			checking = false;
			input.setLength(0);
			if (Boolean.TRUE.equals(ok)) {
				mod.settings().premiumUnlocked = true;
				mod.saveSettings();
				minecraft.gui.setScreen(new PremiumScreen(parent));
			} else {
				failures++;
				message = "Неверный пароль";
				if (failures >= 3) {
					lockedUntil = System.currentTimeMillis() + 5000L * (failures - 2);
				}
			}
		}));
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		super.extractRenderState(graphics, mouseX, mouseY, delta);
		int cx = width / 2;
		int cy = height / 2;
		graphics.centeredText(font, Component.literal("Spotify Premium"), cx, cy - 52, 0xFFFFC27A);
		graphics.centeredText(font, Component.literal("Это меню закрыто паролем (" + PremiumLock.PASSWORD_LENGTH + " символов)"), cx, cy - 38, 0xFFBBBBBB);
		graphics.fill(cx - 102, cy - 12, cx + 102, cy + 12, 0xFFA0A0A0);
		graphics.fill(cx - 101, cy - 11, cx + 101, cy + 11, 0xFF000000);
		String dots = "•".repeat(input.length());
		boolean caret = (System.currentTimeMillis() / 500) % 2 == 0;
		graphics.text(font, dots + (caret && !checking ? "_" : ""), cx - 96, cy - 4, 0xFFFFFFFF, false);
		if (!message.isEmpty()) {
			graphics.centeredText(font, Component.literal(message), cx, cy + 50, message.startsWith("Неверный") ? 0xFFFF7070 : 0xFFBBBBBB);
		}
	}
}
