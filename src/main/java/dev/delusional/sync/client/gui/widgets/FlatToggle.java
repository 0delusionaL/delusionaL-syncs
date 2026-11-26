package dev.delusional.sync.client.gui.widgets;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import dev.delusional.sync.client.gui.Theme;

/** A row with a label on the left and a small switch on the right. */
public final class FlatToggle extends AbstractWidget {
	private final BooleanSupplier get;
	private final Consumer<Boolean> set;

	public FlatToggle(int x, int y, int width, String label, BooleanSupplier get, Consumer<Boolean> set) {
		super(x, y, width, 16, Component.literal(label));
		this.get = get;
		this.set = set;
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		Font font = Minecraft.getInstance().font;
		int x = getX();
		int y = getY();
		boolean on = get.getAsBoolean();
		if (isHoveredOrFocused()) {
			Theme.round(g, x - 2, y, width + 4, height, Theme.TAB_HOVER_BG);
		}
		int switchW = 18;
		int switchX = x + width - switchW;
		int labelRoom = switchX - x - 4;
		Theme.fitText(g, font, getMessage().getString(), x, y + 4, labelRoom, Theme.TEXT);
		Theme.round(g, switchX, y + 4, switchW, 9, on ? Theme.TRACK_FILL : 0xFF3A3D55);
		int knobX = on ? switchX + switchW - 8 : switchX + 1;
		Theme.round(g, knobX, y + 5, 7, 7, on ? 0xFFFFFFFF : 0xFFA9ADC4);
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean doubleClick) {
		set.accept(!get.getAsBoolean());
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		defaultButtonNarrationText(output);
	}
}
