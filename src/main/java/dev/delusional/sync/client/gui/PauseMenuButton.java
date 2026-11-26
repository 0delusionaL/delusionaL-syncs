package dev.delusional.sync.client.gui;

import java.util.List;

import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.network.chat.Component;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;

/** Adds the "♪" settings button to the bottom-right corner of the pause menu. */
public final class PauseMenuButton {
	private static final int SIZE = 20;
	private static final int MARGIN = 6;

	private PauseMenuButton() {
	}

	public static void register() {
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			if (!(screen instanceof PauseScreen)) {
				return;
			}
			List<AbstractWidget> widgets = Screens.getWidgets(screen);
			if (widgets.isEmpty()) {
				return; // paused without a menu (F3 + Esc)
			}
			Button button = Button.builder(Component.literal("♪"), b -> client.gui.setScreen(new SettingsScreen(screen)))
					.bounds(width - SIZE - MARGIN, height - SIZE - MARGIN, SIZE, SIZE)
					.build();
			button.setTooltip(Tooltip.create(Component.translatable("delusional_sync.gui.pause.tooltip")));
			widgets.add(button);
		});
	}
}
