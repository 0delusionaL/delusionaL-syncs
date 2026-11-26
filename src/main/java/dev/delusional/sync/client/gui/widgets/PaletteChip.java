package dev.delusional.sync.client.gui.widgets;

import java.util.function.Consumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import dev.delusional.sync.core.color.Palette;

/** Shows a palette as three colour stripes plus its name. */
public final class PaletteChip extends AbstractWidget {
	private final Palette palette;
	private final boolean selected;
	private final Consumer<Palette> onPick;

	public PaletteChip(int x, int y, int width, int height, Palette palette, boolean selected, Consumer<Palette> onPick) {
		super(x, y, width, height, Component.literal(palette.name()));
		this.palette = palette;
		this.selected = selected;
		this.onPick = onPick;
		setTooltip(Tooltip.create(Component.literal("Палитра «" + palette.name() + "»")));
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		int x = getX();
		int y = getY();
		int border = selected ? 0xFFFFFFFF : isHovered() ? 0xFFAAAAAA : 0xFF303030;
		graphics.fill(x, y, x + width, y + height, border);
		graphics.fill(x + 1, y + 1, x + width - 1, y + height - 1, 0xFF101014);
		int stripe = 2;
		graphics.fill(x + 2, y + 2, x + 2 + stripe, y + height - 2, 0xFF000000 | palette.sung());
		graphics.fill(x + 2 + stripe, y + 2, x + 2 + stripe * 2, y + height - 2, 0xFF000000 | palette.unsung());
		graphics.fill(x + 2 + stripe * 2, y + 2, x + 2 + stripe * 3, y + height - 2, 0xFF000000 | palette.glow());

		// the name always fits inside the chip: long names are drawn smaller
		Font font = Minecraft.getInstance().font;
		int textLeft = x + 4 + stripe * 3;
		float room = x + width - 3 - textLeft;
		int textWidth = font.width(palette.name());
		float scale = textWidth <= room ? 1f : Math.max(0.5f, room / textWidth);
		float textX = textLeft + (room - textWidth * scale) / 2f;
		float textY = y + (height - 8 * scale) / 2f;
		graphics.enableScissor(textLeft, y + 1, x + width - 2, y + height - 1);
		graphics.pose().pushMatrix();
		graphics.pose().translate(textX, textY);
		graphics.pose().scale(scale, scale);
		graphics.text(font, palette.name(), 0, 0, 0xFF000000 | palette.sung(), false);
		graphics.pose().popMatrix();
		graphics.disableScissor();
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean doubleClick) {
		onPick.accept(palette);
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		output.add(NarratedElementType.TITLE, getMessage());
	}
}
