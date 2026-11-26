package dev.delusional.sync.client.gui.widgets;

import java.util.function.IntConsumer;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import dev.delusional.sync.core.color.Colors;

/** A clickable preset colour. */
public final class ColorSwatch extends AbstractWidget {
	private final int color;
	private final boolean selected;
	private final IntConsumer onPick;

	public ColorSwatch(int x, int y, int size, int color, boolean selected, IntConsumer onPick) {
		super(x, y, size, size, Component.literal(Colors.toHex(color)));
		this.color = color;
		this.selected = selected;
		this.onPick = onPick;
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		int border = selected ? 0xFFFFFFFF : isHovered() ? 0xFFBBBBBB : 0xFF202020;
		graphics.fill(getX(), getY(), getX() + width, getY() + height, border);
		graphics.fill(getX() + 1, getY() + 1, getX() + width - 1, getY() + height - 1, 0xFF000000 | color);
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean doubleClick) {
		onPick.accept(color);
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		output.add(NarratedElementType.TITLE, getMessage());
	}
}
