package dev.delusional.sync.client.gui.widgets;

import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import dev.delusional.sync.client.gui.Theme;

/** Label and value on top, a thin track with a lavender fill below; click or drag to set. */
public final class FlatSlider extends AbstractWidget {
	private final double min;
	private final double max;
	private final double step;
	private final DoubleFunction<String> format;
	private final DoubleConsumer setter;
	private double value;

	public FlatSlider(int x, int y, int width, String label, double min, double max, double step, double current,
			DoubleFunction<String> format, DoubleConsumer setter) {
		super(x, y, width, 22, Component.literal(label));
		this.min = min;
		this.max = max;
		this.step = step;
		this.format = format;
		this.setter = setter;
		this.value = Math.max(min, Math.min(max, current));
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		Font font = Minecraft.getInstance().font;
		int x = getX();
		int y = getY();
		if (isHoveredOrFocused()) {
			Theme.round(g, x - 2, y, width + 4, height, Theme.TAB_HOVER_BG);
		}
		String shown = format.apply(value);
		int valueWidth = font.width(shown);
		Theme.fitText(g, font, getMessage().getString(), x, y + 2, width - valueWidth - 4, Theme.TEXT);
		g.text(font, shown, x + width - valueWidth, y + 2, Theme.MUTED, false);
		int trackY = y + 15;
		float t = (float) ((value - min) / (max - min));
		int filled = x + Math.round((width - 1) * t);
		g.fill(x, trackY, x + width, trackY + 2, Theme.TRACK);
		g.fill(x, trackY, filled, trackY + 2, Theme.TRACK_FILL);
		Theme.round(g, filled - 2, trackY - 3, 5, 8, 0xFFFFFFFF);
	}

	private void setFromMouse(double mouseX) {
		double t = Math.max(0, Math.min(1, (mouseX - getX()) / (double) (width - 1)));
		double v = min + (max - min) * t;
		if (step > 0) {
			v = Math.round(v / step) * step;
		}
		v = Math.max(min, Math.min(max, v));
		if (v != value) {
			value = v;
			setter.accept(v);
		}
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean doubleClick) {
		setFromMouse(event.x());
	}

	@Override
	protected void onDrag(MouseButtonEvent event, double dx, double dy) {
		setFromMouse(event.x());
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		defaultButtonNarrationText(output);
	}
}
