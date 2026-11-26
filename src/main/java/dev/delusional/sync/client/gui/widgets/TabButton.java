package dev.delusional.sync.client.gui.widgets;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Flat vertical tab for the settings sidebar. */
public final class TabButton extends AbstractWidget {
	private final boolean selected;
	private final Runnable action;

	public TabButton(int x, int y, int width, int height, Component label, boolean selected, Runnable action) {
		super(x, y, width, height, label);
		this.selected = selected;
		this.action = action;
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		int background = selected ? 0xD0262438 : isHovered() ? 0xA0302E44 : 0x70121018;
		graphics.fill(getX(), getY(), getX() + width, getY() + height, background);
		if (selected) {
			graphics.fill(getX(), getY(), getX() + 2, getY() + height, 0xFFFFC27A);
		}
		int color = selected ? 0xFFFFFFFF : isHovered() ? 0xFFE6E6E6 : 0xFFAAAAAA;
		graphics.text(Minecraft.getInstance().font, getMessage(), getX() + 9, getY() + (height - 8) / 2, color, false);
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean doubleClick) {
		action.run();
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		output.add(NarratedElementType.TITLE, getMessage());
	}
}
