package dev.delusional.sync.client.gui.widgets;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import dev.delusional.sync.client.gui.Theme;

/** An entry of the tab column: icon and name, the selected one on a purple-grey background. */
public final class TabEntry extends AbstractWidget {
	private final String icon;
	private final boolean selected;
	private final Runnable onPick;

	public TabEntry(int x, int y, int width, String icon, String label, boolean selected, Runnable onPick) {
		super(x, y, width, 15, Component.literal(label));
		this.icon = icon;
		this.selected = selected;
		this.onPick = onPick;
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		Font font = Minecraft.getInstance().font;
		int x = getX();
		int y = getY();
		if (selected) {
			Theme.round(g, x, y, width, height, Theme.TAB_SELECTED_BG);
		} else if (isHoveredOrFocused()) {
			Theme.round(g, x, y, width, height, Theme.TAB_HOVER_BG);
		}
		int color = selected ? 0xFFFFFFFF : Theme.TAB_TEXT;
		g.text(font, icon, x + 4, y + 4, color, false);
		Theme.fitText(g, font, getMessage().getString(), x + 14, y + 4, width - 16, color);
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean doubleClick) {
		onPick.run();
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		defaultButtonNarrationText(output);
	}
}
