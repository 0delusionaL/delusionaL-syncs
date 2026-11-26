package dev.delusional.sync.client.gui.widgets;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import dev.delusional.sync.client.gui.Theme;

/** Flat button of the panel: dark card, lavender "accent" button (Done) or a bare icon. */
public final class FlatButton extends AbstractWidget {
	public enum Kind {
		CARD, ACCENT, ICON, SELECTED
	}

	private final Kind kind;
	private final Runnable onPress;

	public FlatButton(int x, int y, int width, int height, String label, Kind kind, Runnable onPress) {
		super(x, y, width, height, Component.literal(label));
		this.kind = kind;
		this.onPress = onPress;
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		Font font = Minecraft.getInstance().font;
		int x = getX();
		int y = getY();
		boolean hover = isHoveredOrFocused() && active;
		int textColor;
		switch (kind) {
			case ACCENT -> {
				Theme.round(g, x, y, width, height, hover ? 0xFFC9BBFA : Theme.ACCENT);
				textColor = Theme.ACCENT_TEXT;
			}
			case ICON -> textColor = hover ? 0xFFFFFFFF : Theme.MUTED;
			case SELECTED -> {
				Theme.frame(g, x, y, width, height, Theme.TAB_SELECTED_BG, Theme.SELECTED);
				textColor = 0xFFFFFFFF;
			}
			default -> {
				Theme.frame(g, x, y, width, height, hover ? Theme.CARD_HOVER : Theme.CARD, hover ? Theme.CARD_BORDER_HOVER : Theme.CARD_BORDER);
				textColor = active ? Theme.TEXT : Theme.MUTED;
			}
		}
		String text = getMessage().getString();
		int textWidth = font.width(text);
		int maxWidth = width - 6;
		if (textWidth > maxWidth && maxWidth > 0) {
			float scale = Math.max(0.6f, maxWidth / (float) textWidth);
			g.pose().pushMatrix();
			g.pose().translate(x + (width - textWidth * scale) / 2f, y + (height - 8 * scale) / 2f);
			g.pose().scale(scale, scale);
			g.text(font, text, 0, 0, textColor, false);
			g.pose().popMatrix();
		} else {
			g.text(font, text, x + (width - textWidth) / 2, y + (height - 8) / 2, textColor, false);
		}
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean doubleClick) {
		onPress.run();
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		defaultButtonNarrationText(output);
	}
}
