package dev.delusional.sync.client.gui.widgets;

import java.util.function.Supplier;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import dev.delusional.sync.client.gui.Theme;

/** A row "Label ‹ value ›": clicking switches to the next value. */
public final class FlatCycle extends AbstractWidget {
	private final Supplier<String> value;
	private final Runnable next;

	public FlatCycle(int x, int y, int width, String label, Supplier<String> value, Runnable next) {
		super(x, y, width, 16, Component.literal(label));
		this.value = value;
		this.next = next;
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		Font font = Minecraft.getInstance().font;
		int x = getX();
		int y = getY();
		boolean hover = isHoveredOrFocused();
		if (hover) {
			Theme.round(g, x - 2, y, width + 4, height, Theme.TAB_HOVER_BG);
		}
		String shown = "‹ " + value.get() + " ›";
		int valueWidth = font.width(shown);
		Theme.fitText(g, font, getMessage().getString(), x, y + 4, width - valueWidth - 4, Theme.TEXT);
		g.text(font, shown, x + width - valueWidth, y + 4, hover ? 0xFFFFFFFF : Theme.SELECTED, false);
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean doubleClick) {
		next.run();
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		defaultButtonNarrationText(output);
	}
}
