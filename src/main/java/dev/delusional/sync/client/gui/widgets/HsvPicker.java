package dev.delusional.sync.client.gui.widgets;

import java.util.function.IntConsumer;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import dev.delusional.sync.core.color.Colors;

/** Saturation/brightness square with a hue bar underneath. */
public final class HsvPicker extends AbstractWidget {
	private static final int HUE_HEIGHT = 8;
	private static final int GAP = 4;
	private static final int STEP = 2;

	private final IntConsumer onChange;
	private float hue;
	private float saturation;
	private float value;
	private boolean draggingHue;

	public HsvPicker(int x, int y, int width, int height, int rgb, IntConsumer onChange) {
		super(x, y, width, height, Component.literal("Цвет"));
		this.onChange = onChange;
		float[] hsv = Colors.rgbToHsv(rgb);
		hue = hsv[0];
		saturation = hsv[1];
		value = hsv[2];
	}

	private int squareHeight() {
		return height - HUE_HEIGHT - GAP;
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		int x = getX();
		int y = getY();
		int sq = squareHeight();
		graphics.fill(x - 1, y - 1, x + width + 1, y + sq + 1, 0xFF000000);
		for (int i = 0; i < width; i += STEP) {
			float s = (i + STEP / 2f) / width;
			int top = 0xFF000000 | Colors.hsvToRgb(hue, s, 1f);
			graphics.fillGradient(x + i, y, Math.min(x + width, x + i + STEP), y + sq, top, 0xFF000000);
		}
		int mx = x + Math.round(saturation * (width - 1));
		int my = y + Math.round((1f - value) * (sq - 1));
		graphics.outline(mx - 2, my - 2, 5, 5, 0xFFFFFFFF);
		graphics.outline(mx - 3, my - 3, 7, 7, 0xFF000000);

		int hy = y + sq + GAP;
		graphics.fill(x - 1, hy - 1, x + width + 1, hy + HUE_HEIGHT + 1, 0xFF000000);
		for (int i = 0; i < width; i += STEP) {
			int c = 0xFF000000 | Colors.hsvToRgb((i + STEP / 2f) / width, 1f, 1f);
			graphics.fill(x + i, hy, Math.min(x + width, x + i + STEP), hy + HUE_HEIGHT, c);
		}
		int hx = x + Math.round(hue * (width - 1));
		graphics.fill(hx - 1, hy - 2, hx + 2, hy + HUE_HEIGHT + 2, 0xFFFFFFFF);
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean doubleClick) {
		draggingHue = event.y() >= getY() + squareHeight() + GAP / 2.0;
		pick(event.x(), event.y());
	}

	@Override
	protected void onDrag(MouseButtonEvent event, double dragX, double dragY) {
		pick(event.x(), event.y());
	}

	private void pick(double mouseX, double mouseY) {
		float fx = (float) ((mouseX - getX()) / Math.max(1, width - 1));
		fx = Math.max(0f, Math.min(1f, fx));
		if (draggingHue) {
			hue = Math.min(0.999f, fx);
		} else {
			saturation = fx;
			float fy = (float) ((mouseY - getY()) / Math.max(1, squareHeight() - 1));
			value = 1f - Math.max(0f, Math.min(1f, fy));
		}
		onChange.accept(Colors.hsvToRgb(hue, saturation, value));
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		output.add(NarratedElementType.TITLE, getMessage());
	}
}
