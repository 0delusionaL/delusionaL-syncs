package dev.delusional.sync.client.gui.widgets;

import java.util.function.Consumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import dev.delusional.sync.client.gui.StyledText;
import dev.delusional.sync.client.gui.Theme;
import dev.delusional.sync.core.color.Colors;
import dev.delusional.sync.core.style.LyricPreset;

/** A wide dark card showing the preset's name in the preset's own look; click to use it. */
public final class PresetCard extends AbstractWidget {
	private final LyricPreset preset;
	private final boolean selected;
	private final Consumer<LyricPreset> onPick;
	private final StyledText.Look look;

	public PresetCard(int x, int y, int width, int height, LyricPreset preset, boolean selected, Consumer<LyricPreset> onPick) {
		super(x, y, width, height, Component.literal(preset.name()));
		this.preset = preset;
		this.selected = selected;
		this.onPick = onPick;
		this.look = StyledText.Look.of(preset);
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		Font font = Minecraft.getInstance().font;
		int x = getX();
		int y = getY();
		boolean hover = isHoveredOrFocused();
		int border = selected ? Theme.SELECTED : hover ? Theme.CARD_BORDER_HOVER : Theme.CARD_BORDER;
		Theme.frame(g, x, y, width, height, hover ? Theme.CARD_HOVER : Theme.CARD, border);
		long now = System.currentTimeMillis();
		float fill = (now % 2600L) / 2000f;
		float cx = x + width / 2f;
		float cy = y + height / 2f;
		g.enableScissor(x + 1, y + 1, x + width - 1, y + height - 1);
		if ("music_video".equals(preset.id())) {
			StyledText.draw(g, font, "Music", cx, cy - 3f, 1.45f, look, fill, now, 1f);
			StyledText.draw(g, font, "Video", cx, cy + 7f, 0.75f, look, fill, now, 1f);
		} else {
			float scale = Math.min(1.45f, (width - 12) / Math.max(1f, StyledText.width(font, preset.name(), look)));
			StyledText.draw(g, font, preset.name(), cx, cy, scale, look, fill, now, 1f);
			if ("dreamy".equals(preset.id())) {
				float sparkle = 0.5f + 0.5f * (float) Math.sin(now / 300.0);
				float right = cx + StyledText.width(font, preset.name(), look) * scale / 2f + 3f;
				g.text(font, "✦", Math.round(right), Math.round(cy - 9f), Colors.argb(sparkle, preset.glow()), false);
			}
		}
		g.disableScissor();
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean doubleClick) {
		onPick.accept(preset);
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		defaultButtonNarrationText(output);
	}
}
