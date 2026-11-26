package dev.delusional.sync.client.gui.widgets;

import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;

import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.network.chat.Component;

/** Slider over a real-valued range with a step and a formatted label. */
public final class ValueSlider extends AbstractSliderButton {
	private final String label;
	private final double min;
	private final double max;
	private final double step;
	private final DoubleFunction<String> format;
	private final DoubleConsumer setter;

	public ValueSlider(int x, int y, int width, int height, String label, double min, double max, double step, double current,
			DoubleFunction<String> format, DoubleConsumer setter) {
		super(x, y, width, height, Component.empty(), clamp01((current - min) / (max - min)));
		this.label = label;
		this.min = min;
		this.max = max;
		this.step = step;
		this.format = format;
		this.setter = setter;
		updateMessage();
	}

	private double actual() {
		double v = min + (max - min) * value;
		if (step > 0) {
			v = Math.round(v / step) * step;
		}
		return Math.max(min, Math.min(max, v));
	}

	@Override
	protected void updateMessage() {
		if (format == null) {
			return;
		}
		setMessage(Component.literal(label + ": " + format.apply(actual())));
	}

	@Override
	protected void applyValue() {
		if (setter != null) {
			setter.accept(actual());
		}
	}

	private static double clamp01(double v) {
		return v < 0 ? 0 : (v > 1 ? 1 : v);
	}
}
