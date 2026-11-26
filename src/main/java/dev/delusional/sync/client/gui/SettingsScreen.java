package dev.delusional.sync.client.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;
import java.util.function.Supplier;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

import net.fabricmc.loader.api.FabricLoader;

import dev.delusional.sync.client.McFonts;
import dev.delusional.sync.client.ShaderCompat;
import dev.delusional.sync.client.SyncClient;
import dev.delusional.sync.client.gui.widgets.ColorSwatch;
import dev.delusional.sync.client.gui.widgets.FlatButton;
import dev.delusional.sync.client.gui.widgets.FlatCycle;
import dev.delusional.sync.client.gui.widgets.FlatSlider;
import dev.delusional.sync.client.gui.widgets.FlatToggle;
import dev.delusional.sync.client.gui.widgets.HsvPicker;
import dev.delusional.sync.client.gui.widgets.PresetCard;
import dev.delusional.sync.client.gui.widgets.TabEntry;
import dev.delusional.sync.core.anim.LineFocus;
import dev.delusional.sync.core.color.Colors;
import dev.delusional.sync.core.color.Palettes;
import dev.delusional.sync.core.lyrics.LyricLine;
import dev.delusional.sync.core.lyrics.Lyrics;
import dev.delusional.sync.core.lyrics.SyncType;
import dev.delusional.sync.core.playback.PlaybackState;
import dev.delusional.sync.core.provider.Providers;
import dev.delusional.sync.core.settings.LyricsLayout;
import dev.delusional.sync.core.settings.LyricsPlacement;
import dev.delusional.sync.core.settings.ModSettings;
import dev.delusional.sync.core.settings.ShaderMode;
import dev.delusional.sync.core.style.LyricPreset;
import dev.delusional.sync.core.style.Presets;

/**
 * The settings panel, laid out like the menu in the "Show the Lyrics" video: a dark panel over the left
 * (or right) side of the game, title bar, a column of tabs with icons, the tab's content, a live preview
 * of the lyrics style at the bottom and "Reset Tab" / "Done" in the footer. The world stays visible and
 * sharp next to the panel. The settings key (B) or Esc closes it.
 */
public final class SettingsScreen extends Screen {
	private enum Tab {
		GENERAL("≡", "general"),
		PRESETS("★", "presets"),
		STYLE("T", "style"),
		ANIMATION("⚡", "animation"),
		LAYOUT("▤", "layout"),
		POSITION("✛", "position"),
		WIDGET("▣", "widget"),
		SOURCES("♫", "sources"),
		ATMOSPHERE("☀", "atmosphere");

		final String icon;
		final String key;

		Tab(String icon, String key) {
			this.icon = icon;
			this.key = key;
		}
	}

	private enum ColorTarget {
		SUNG, UNSUNG, GLOW
	}

	private record Label(int x, int y, String text, int color) {
	}

	private static final int TITLE_H = 18;
	private static final int FOOTER_H = 20;
	private static final int PREVIEW_H = 36;
	private static final int TABS_W = 72;
	private static final int TAB_STEP = 16;
	private static final long OPEN_MS = 160;

	private static Tab tab = Tab.PRESETS;
	private static ColorTarget colorTarget = ColorTarget.SUNG;

	private final Screen parent;
	private final SyncClient mod = SyncClient.get();
	private int previousPort;
	private final long openedAt = System.currentTimeMillis();
	private final List<Label> labels = new ArrayList<>();
	private int scroll;
	private int contentHeight;
	private int panelX;
	private int panelY;
	private int panelW;
	private int panelH;
	private int contentX;
	private int contentWidth;
	private int contentTop;
	private int contentBottom;
	private int previewY;
	private int footerY;
	private int cursorY;
	private int swatchX = -1;
	private int swatchY;
	private boolean dirtyLyrics;

	public SettingsScreen(Screen parent) {
		super(Component.literal("Delusional Sync"));
		this.parent = parent;
		this.previousPort = mod.settings().bridgePort;
	}

	private ModSettings s() {
		return mod.settings();
	}

	private static String tr(String key, Object... args) {
		return Theme.tr(key, args);
	}

	// ------------------------------------------------------------------ layout

	@Override
	protected void init() {
		labels.clear();
		swatchX = -1;
		panelW = Math.min(width - 12, Math.max(250, Math.min(320, Math.round(width * 0.4f))));
		panelX = s().menuRight ? width - panelW - 6 : 6;
		panelY = 6;
		panelH = height - 12;
		footerY = panelY + panelH - FOOTER_H;
		previewY = footerY - PREVIEW_H - 4;
		contentTop = panelY + TITLE_H + 5;
		contentBottom = previewY - 4;
		int tabsX = panelX + 5;
		contentX = tabsX + TABS_W + 7;
		contentWidth = panelX + panelW - 10 - contentX;

		int ty = contentTop;
		for (Tab t : Tab.values()) {
			addRenderableWidget(new TabEntry(tabsX, ty, TABS_W, t.icon, tr("tab." + t.key), t == tab, () -> {
				tab = t;
				scroll = 0;
				rebuild();
			}));
			ty += TAB_STEP;
		}
		addRenderableWidget(new FlatButton(panelX + panelW - 15, panelY + 4, 11, 11, "✕", FlatButton.Kind.ICON, this::onClose));
		addRenderableWidget(new FlatButton(panelX + panelW - 30, panelY + 4, 13, 11, "⇆", FlatButton.Kind.ICON, () -> {
			s().menuRight = !s().menuRight;
			rebuild();
		}));
		addRenderableWidget(new FlatButton(panelX + 5, footerY + 3, 58, 14, tr("footer.reset"), FlatButton.Kind.CARD, this::resetTab));
		addRenderableWidget(new FlatButton(panelX + panelW - 5 - 46, footerY + 3, 46, 14, tr("footer.done"), FlatButton.Kind.ACCENT,
				this::onClose));

		cursorY = contentTop - scroll;
		switch (tab) {
			case GENERAL -> buildGeneral();
			case PRESETS -> buildPresets();
			case STYLE -> buildStyle();
			case ANIMATION -> buildAnimation();
			case LAYOUT -> buildLayout();
			case POSITION -> buildPosition();
			case WIDGET -> buildWidget();
			case SOURCES -> buildSources();
			case ATMOSPHERE -> buildAtmosphere();
		}
		contentHeight = cursorY + scroll - contentTop;
		int maxScroll = Math.max(0, contentHeight - (contentBottom - contentTop));
		if (scroll > maxScroll) {
			scroll = maxScroll;
			rebuild();
		}
	}

	private void rebuild() {
		clearWidgets();
		init();
	}

	private boolean visible(int y, int h) {
		return y >= contentTop && y + h <= contentBottom;
	}

	private void place(AbstractWidget widget) {
		if (visible(widget.getY(), widget.getHeight())) {
			addRenderableWidget(widget);
		}
	}

	/** Small grey section title, like "PREVIEW" in the video. */
	private void header(String key) {
		cursorY += 3;
		if (visible(cursorY, 9)) {
			labels.add(new Label(contentX, cursorY, tr(key).toUpperCase(Locale.ROOT), Theme.HEADER));
		}
		cursorY += 12;
	}

	/** Text wrapped to the content width. */
	private void note(String text, int color) {
		for (String line : wrap(text, contentWidth)) {
			if (visible(cursorY, 9)) {
				labels.add(new Label(contentX, cursorY, line, color));
			}
			cursorY += 10;
		}
	}

	private List<String> wrap(String text, int maxWidth) {
		List<String> out = new ArrayList<>();
		StringBuilder line = new StringBuilder();
		for (String word : text.split(" ")) {
			String candidate = line.isEmpty() ? word : line + " " + word;
			if (font.width(candidate) > maxWidth && !line.isEmpty()) {
				out.add(line.toString());
				line = new StringBuilder(word);
			} else {
				line = new StringBuilder(candidate);
			}
		}
		if (!line.isEmpty()) {
			out.add(line.toString());
		}
		return out;
	}

	private void toggle(String key, BooleanSupplier get, Consumer<Boolean> set) {
		place(new FlatToggle(contentX, cursorY, contentWidth, tr(key), get, set));
		cursorY += 18;
	}

	private void slider(String key, double min, double max, double step, double current, DoubleFunction<String> format, DoubleConsumer setter) {
		place(new FlatSlider(contentX, cursorY, contentWidth, tr(key), min, max, step, current, format, setter));
		cursorY += 24;
	}

	private void cycle(String key, Supplier<String> value, Runnable next) {
		place(new FlatCycle(contentX, cursorY, contentWidth, tr(key), value, () -> {
			next.run();
			rebuild();
		}));
		cursorY += 18;
	}

	private void button(String text, Runnable onPress) {
		place(new FlatButton(contentX, cursorY, contentWidth, 16, text, FlatButton.Kind.CARD, onPress));
		cursorY += 20;
	}

	private static String pct(double v) {
		return Math.round(v * 100) + "%";
	}

	// ------------------------------------------------------------------ tabs

	private void buildGeneral() {
		header("general.lyrics");
		toggle("general.enabled", () -> s().enabled, v -> s().enabled = v);
		cycle("general.layout", () -> tr(s().layout.key()), () -> s().layout = s().layout.next());
		toggle("general.hide_paused", () -> s().hideWhenPaused, v -> s().hideWhenPaused = v);
		slider("general.offset", -1000, 1000, 10, s().syncOffsetMs, v -> (v > 0 ? "+" : "") + Math.round(v) + " ms",
				v -> s().syncOffsetMs = (int) Math.round(v));

		header("general.status");
		boolean plugin = mod.nowPlaying().pluginConnected();
		String bridgeError = mod.bridgeError();
		if (bridgeError != null) {
			note(tr("general.bridge_error", bridgeError), Theme.BAD);
		} else if (plugin) {
			note(tr("general.plugin_on") + versionSuffix(), Theme.GOOD);
		} else {
			note(tr("general.plugin_off", s().bridgePort), Theme.WARN);
		}
		PlaybackState state = mod.nowPlaying().state();
		note(state == null || state.title() == null ? tr("general.nothing") : tr("general.playing", state.title() + " — " + state.artist()),
				Theme.TEXT);
		note(tr("general.lyrics_status", mod.nowPlaying().lyricsStatus()), Theme.MUTED);
		Lyrics current = mod.nowPlaying().lyrics();
		if (current != null && !current.creditText().isBlank()) {
			note(current.creditText(), Theme.MUTED);
		}
		button(tr("general.refetch"), () -> {
			mod.saveSettings();
			mod.nowPlaying().refetch();
			dirtyLyrics = false;
		});

		header("general.premium");
		button(tr(s().premiumUnlocked ? "general.premium_open" : "general.premium_locked"),
				() -> minecraft.gui.setScreen(s().premiumUnlocked ? new PremiumScreen(this) : new PasswordScreen(this)));
	}

	private void buildPresets() {
		int cardH = 26;
		for (LyricPreset preset : Presets.ALL) {
			place(new PresetCard(contentX, cursorY, contentWidth, cardH, preset, preset.id().equals(s().presetId), picked -> {
				Presets.apply(picked, s());
				rebuild();
			}));
			cursorY += cardH + 4;
		}
	}

	private void buildStyle() {
		header("style.colors");
		int targetW = (contentWidth - 2 * 3) / 3;
		ColorTarget[] targets = ColorTarget.values();
		for (int i = 0; i < targets.length; i++) {
			ColorTarget target = targets[i];
			FlatButton.Kind kind = target == colorTarget ? FlatButton.Kind.SELECTED : FlatButton.Kind.CARD;
			place(new FlatButton(contentX + i * (targetW + 3), cursorY, targetW, 14, tr("style.target." + target.name().toLowerCase(Locale.ROOT)),
					kind, () -> {
						colorTarget = target;
						rebuild();
					}));
		}
		cursorY += 18;
		note(tr("style.target_hint." + colorTarget.name().toLowerCase(Locale.ROOT)), Theme.MUTED);

		int pickerW = Math.min(contentWidth, 150);
		int pickerH = 60;
		place(new HsvPicker(contentX + 1, cursorY + 1, pickerW - 2, pickerH, currentColor(), this::setColor));
		cursorY += pickerH + 6;
		EditBox hex = new EditBox(font, contentX + 22, cursorY, 64, 16, Component.literal("HEX"));
		hex.setMaxLength(7);
		hex.setValue(Colors.toHex(currentColor()));
		hex.setResponder(text -> {
			int parsed = Colors.parseHex(text, -1);
			if (parsed >= 0) {
				setColor(parsed);
			}
		});
		place(hex);
		if (visible(cursorY, 16)) {
			swatchX = contentX;
			swatchY = cursorY;
		}
		cursorY += 20;
		int sw = 11;
		int perRow = Math.max(4, (contentWidth + 2) / (sw + 2));
		for (int i = 0; i < Palettes.PRESETS.length; i++) {
			int color = Palettes.PRESETS[i];
			int x = contentX + (i % perRow) * (sw + 2);
			int y = cursorY + (i / perRow) * (sw + 2);
			place(new ColorSwatch(x, y, sw, color, color == currentColor(), c -> {
				setColor(c);
				rebuild();
			}));
		}
		cursorY += ((Palettes.PRESETS.length + perRow - 1) / perRow) * (sw + 2) + 4;

		header("style.text");
		cycle("style.effect", () -> tr(s().textEffect.key()), () -> {
			s().textEffect = s().textEffect.next();
			s().presetId = "custom";
		});
		cycle("style.font", () -> McFonts.label(s().fontId), () -> {
			s().fontId = McFonts.next(s().fontId);
			s().presetId = "custom";
		});
		if ("custom".equals(s().fontId)) {
			EditBox fontBox = new EditBox(font, contentX, cursorY, contentWidth, 16, Component.literal("namespace:font"));
			fontBox.setMaxLength(120);
			fontBox.setValue(s().customFontId);
			fontBox.setResponder(text -> s().customFontId = text.trim());
			place(fontBox);
			cursorY += 20;
			note(tr("style.custom_font"), Theme.MUTED);
		}
		if (McFonts.trueType(s().effectiveFontId())) {
			note(tr("style.truetype"), Theme.MUTED);
		}
		toggle("style.uppercase", () -> s().uppercase, v -> s().uppercase = v);
		toggle("style.italic", () -> s().italic, v -> s().italic = v);
		toggle("style.bold", () -> s().bold, v -> s().bold = v);
		toggle("style.shadow", () -> s().textShadow, v -> s().textShadow = v);
		slider("style.spacing", -1, 4, 0.25, s().letterSpacing, v -> String.format(Locale.ROOT, "%.2f px", v), v -> s().letterSpacing = (float) v);
		slider("style.glow", 0, 1, 0.05, s().glowStrength, SettingsScreen::pct, v -> s().glowStrength = (float) v);
		slider("style.plate", 0, 1, 0.05, s().backgroundOpacity, SettingsScreen::pct, v -> s().backgroundOpacity = (float) v);
	}

	private void buildAnimation() {
		header("animation.words");
		cycle("animation.style", () -> tr("animation.style." + s().animationStyle.name().toLowerCase(Locale.ROOT)),
				() -> s().animationStyle = s().animationStyle.next());
		note(tr("animation.style_hint"), Theme.MUTED);
		slider("animation.intensity", 0, 2, 0.05, s().animationIntensity, SettingsScreen::pct, v -> s().animationIntensity = (float) v);
		toggle("animation.wave", () -> s().wave, v -> s().wave = v);
		toggle("animation.background", () -> s().showBackgroundVocals, v -> s().showBackgroundVocals = v);
	}

	private void buildLayout() {
		header("layout.title");
		cycle("general.layout", () -> tr(s().layout.key()), () -> s().layout = s().layout.next());
		note(tr(s().layout.key() + ".hint"), Theme.MUTED);
		if (s().layout != LyricsLayout.SCATTER) {
			slider("layout.row_width", 60, 220, 5, s().rowWidth, v -> Math.round(v) + " px", v -> s().rowWidth = (float) v);
		}
		slider("layout.size", ModSettings.MIN_SCALE, ModSettings.MAX_SCALE, 0.05, s().textScale, SettingsScreen::pct,
				v -> s().textScale = (float) v);
	}

	private void buildPosition() {
		header("position.title");
		cycle("position.placement", () -> tr("position.placement." + s().placement.name().toLowerCase(Locale.ROOT)),
				() -> s().placement = s().placement.next());
		note(tr("position.placement." + s().placement.name().toLowerCase(Locale.ROOT) + ".hint"), Theme.MUTED);
		if (s().placement == LyricsPlacement.WORLD) {
			toggle("position.follow_fast", () -> s().followWhenFast, v -> s().followWhenFast = v);
			note(tr("position.follow_fast.hint"), Theme.MUTED);
		}
		header("position.behaviour");
		toggle("position.see_through", () -> s().seeThroughWalls, v -> s().seeThroughWalls = v);
		toggle("position.double_sided", () -> s().doubleSided, v -> s().doubleSided = v);
	}

	private void buildWidget() {
		header("widget.card");
		toggle("widget.now_playing", () -> s().hudEnabled, v -> s().hudEnabled = v);
		cycle("widget.side", () -> tr(s().widgetLeft ? "widget.side.left" : "widget.side.right"), () -> s().widgetLeft = !s().widgetLeft);
		header("widget.strip");
		toggle("widget.top_strip", () -> s().showTopStrip, v -> s().showTopStrip = v);
		note(tr("widget.top_strip.hint"), Theme.MUTED);
		header("widget.menu");
		cycle("widget.menu_side", () -> tr(s().menuRight ? "widget.side.right" : "widget.side.left"), () -> s().menuRight = !s().menuRight);
	}

	private void buildSources() {
		header("sources.order");
		List<String> order = s().providerOrder;
		for (int i = 0; i < order.size(); i++) {
			String id = order.get(i);
			boolean enabled = !s().disabledProviders.contains(id);
			int right = contentX + contentWidth;
			if (visible(cursorY, 20)) {
				labels.add(new Label(contentX, cursorY + 1, (i + 1) + ". " + Providers.displayName(id), enabled ? Theme.TEXT : Theme.MUTED));
				String descKey = "provider." + id;
				String desc = tr(descKey);
				if (desc.endsWith(descKey)) {
					desc = Providers.description(id);
				}
				labels.add(new Label(contentX, cursorY + 11, font.plainSubstrByWidth(desc, contentWidth - 70), Theme.MUTED));
			}
			int index = i;
			FlatButton up = new FlatButton(right - 62, cursorY + 2, 14, 14, "▲", FlatButton.Kind.CARD, () -> move(index, -1));
			up.active = i > 0;
			FlatButton down = new FlatButton(right - 46, cursorY + 2, 14, 14, "▼", FlatButton.Kind.CARD, () -> move(index, 1));
			down.active = i < order.size() - 1;
			FlatButton onOff = new FlatButton(right - 30, cursorY + 2, 30, 14, tr(enabled ? "on" : "off"),
					enabled ? FlatButton.Kind.SELECTED : FlatButton.Kind.CARD, () -> {
						if (s().disabledProviders.contains(id)) {
							s().disabledProviders.remove(id);
						} else {
							s().disabledProviders.add(id);
						}
						dirtyLyrics = true;
						rebuild();
					});
			place(up);
			place(down);
			place(onOff);
			cursorY += 24;
		}
		toggle("sources.prefer_words", () -> s().preferWordSync, v -> {
			s().preferWordSync = v;
			dirtyLyrics = true;
		});
		toggle("sources.unsynced", () -> s().showUnsynced, v -> {
			s().showUnsynced = v;
			dirtyLyrics = true;
		});

		header("sources.spicy");
		note(tr("sources.key"), Theme.TEXT);
		EditBox key = new EditBox(font, contentX, cursorY, contentWidth, 16, Component.literal("Spicy Lyrics key"));
		key.setMaxLength(256);
		key.setValue(s().spicyApiKey);
		key.setResponder(text -> {
			s().spicyApiKey = text.trim();
			dirtyLyrics = true;
		});
		place(key);
		cursorY += 20;
		button(tr("sources.get_key"), () -> ConfirmLinkScreen.confirmLinkNow(this, java.net.URI.create("https://developers.spicylyrics.org"), true));

		header("sources.bridge");
		note(tr("sources.port"), Theme.TEXT);
		EditBox port = new EditBox(font, contentX, cursorY, 60, 16, Component.literal("Port"));
		port.setMaxLength(5);
		port.setValue(String.valueOf(s().bridgePort));
		port.setResponder(text -> {
			try {
				int value = Integer.parseInt(text.trim());
				if (value >= 1024 && value <= 65535) {
					s().bridgePort = value;
				}
			} catch (NumberFormatException ignored) {
				// keep the previous port
			}
		});
		place(port);
		cursorY += 20;
	}

	private void buildAtmosphere() {
		header("atmosphere.light");
		slider("atmosphere.dark_glow", 0, 1, 0.05, s().glowStrength, SettingsScreen::pct, v -> s().glowStrength = (float) v);
		toggle("atmosphere.only_dark", () -> s().glowOnlyInDarkness, v -> s().glowOnlyInDarkness = v);
		slider("atmosphere.sun", 0, 1, 0.05, s().sunReflection, SettingsScreen::pct, v -> s().sunReflection = (float) v);
		slider("atmosphere.sky_tint", 0, 1, 0.05, s().skyTint, SettingsScreen::pct, v -> s().skyTint = (float) v);
		header("atmosphere.weather");
		toggle("atmosphere.rain", () -> s().rainDrops, v -> s().rainDrops = v);
		slider("atmosphere.rain_amount", 0, 1, 0.05, s().rainDropDensity, SettingsScreen::pct, v -> s().rainDropDensity = (float) v);
		header("atmosphere.shaders");
		cycle("atmosphere.shader_mode", () -> tr("atmosphere.shader_mode." + s().shaderMode.name().toLowerCase(Locale.ROOT)),
				() -> s().shaderMode = s().shaderMode.next());
		note(tr(ShaderCompat.shaderPackActive() ? "atmosphere.iris_on" : "atmosphere.iris_off"), Theme.MUTED);
	}

	// ------------------------------------------------------------------ actions

	/** "Reset Tab": puts the values of the open tab back to their defaults. */
	private void resetTab() {
		ModSettings d = new ModSettings();
		ModSettings s = s();
		switch (tab) {
			case GENERAL -> {
				s.enabled = d.enabled;
				s.layout = d.layout;
				s.hideWhenPaused = d.hideWhenPaused;
				s.syncOffsetMs = d.syncOffsetMs;
			}
			case PRESETS -> Presets.apply(Presets.byId(Presets.DEFAULT), s);
			case STYLE -> {
				LyricPreset preset = Presets.byId(s.presetId);
				Presets.apply(preset != null ? preset : Presets.byId(Presets.DEFAULT), s);
				s.glowStrength = d.glowStrength;
				s.backgroundOpacity = d.backgroundOpacity;
			}
			case ANIMATION -> {
				LyricPreset preset = Presets.byId(s.presetId);
				s.animationStyle = preset != null ? preset.animation() : d.animationStyle;
				s.wave = preset != null && preset.wave();
				s.animationIntensity = d.animationIntensity;
				s.showBackgroundVocals = d.showBackgroundVocals;
			}
			case LAYOUT -> {
				s.layout = d.layout;
				s.rowWidth = d.rowWidth;
				s.textScale = d.textScale;
			}
			case POSITION -> {
				s.placement = d.placement;
				s.followWhenFast = d.followWhenFast;
				s.seeThroughWalls = d.seeThroughWalls;
				s.doubleSided = d.doubleSided;
			}
			case WIDGET -> {
				s.hudEnabled = d.hudEnabled;
				s.widgetLeft = d.widgetLeft;
				s.showTopStrip = d.showTopStrip;
				s.menuRight = d.menuRight;
			}
			case SOURCES -> {
				s.providerOrder = new ArrayList<>(d.providerOrder);
				s.disabledProviders = new ArrayList<>(d.disabledProviders);
				s.preferWordSync = d.preferWordSync;
				s.showUnsynced = d.showUnsynced;
				dirtyLyrics = true;
			}
			case ATMOSPHERE -> {
				s.glowStrength = d.glowStrength;
				s.glowOnlyInDarkness = d.glowOnlyInDarkness;
				s.sunReflection = d.sunReflection;
				s.skyTint = d.skyTint;
				s.rainDrops = d.rainDrops;
				s.rainDropDensity = d.rainDropDensity;
				s.shaderMode = ShaderMode.AUTO;
			}
		}
		scroll = 0;
		rebuild();
	}

	private int currentColor() {
		return switch (colorTarget) {
			case SUNG -> s().sungColor;
			case UNSUNG -> s().unsungColor;
			case GLOW -> s().glowColor;
		};
	}

	private void setColor(int rgb) {
		switch (colorTarget) {
			case SUNG -> s().sungColor = rgb;
			case UNSUNG -> s().unsungColor = rgb;
			case GLOW -> s().glowColor = rgb;
		}
		s().presetId = "custom";
	}

	private String versionSuffix() {
		String v = mod.nowPlaying().pluginVersion();
		return v == null ? "" : " (v" + v + ")";
	}

	private void move(int index, int delta) {
		List<String> order = s().providerOrder;
		int target = index + delta;
		if (target < 0 || target >= order.size()) {
			return;
		}
		String id = order.remove(index);
		order.add(target, id);
		dirtyLyrics = true;
		rebuild();
	}

	// ------------------------------------------------------------------ input & lifecycle

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
		if (mouseX >= contentX - 4 && mouseX <= contentX + contentWidth + 6 && mouseY >= contentTop && mouseY <= contentBottom) {
			int maxScroll = Math.max(0, contentHeight - (contentBottom - contentTop));
			int next = (int) Math.max(0, Math.min(maxScroll, scroll - vertical * 16));
			if (next != scroll) {
				scroll = next;
				rebuild();
			}
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (getFocused() instanceof EditBox box && box.isFocused()) {
			return super.keyPressed(event);
		}
		if (mod.settingsKey() != null && mod.settingsKey().matches(event)) {
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}

	@Override
	public void removed() {
		mod.applySettings(previousPort);
		previousPort = s().bridgePort;
		if (dirtyLyrics) {
			dirtyLyrics = false;
			mod.nowPlaying().refetch();
		}
		super.removed();
	}

	@Override
	public boolean isPauseScreen() {
		return parent != null && parent.isPauseScreen();
	}

	// ------------------------------------------------------------------ drawing

	/** No blur and no dark overlay: the world stays visible next to the panel, like in the video. */
	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		float open = Math.min(1f, (System.currentTimeMillis() - openedAt) / (float) OPEN_MS);
		float slide = (1f - open) * (1f - open) * (s().menuRight ? 24f : -24f);
		graphics.pose().pushMatrix();
		graphics.pose().translate(slide, 0f);
		drawPanel(graphics);
		super.extractRenderState(graphics, mouseX, mouseY, delta);
		graphics.enableScissor(contentX - 2, contentTop, contentX + contentWidth + 4, contentBottom);
		for (Label l : labels) {
			graphics.text(font, l.text(), l.x(), l.y(), l.color(), false);
		}
		graphics.disableScissor();
		if (swatchX >= 0) {
			Theme.frame(graphics, swatchX, swatchY, 18, 16, 0xFF000000 | currentColor(), Theme.CARD_BORDER_HOVER);
		}
		drawScrollbar(graphics);
		drawPreview(graphics);
		String key = mod.settingsKey() == null ? "B" : mod.settingsKey().getTranslatedKeyMessage().getString();
		String closes = tr("footer.closes", key);
		int closesW = font.width(closes);
		graphics.text(font, closes, panelX + (panelW - closesW) / 2, footerY + 6, Theme.MUTED, false);
		graphics.pose().popMatrix();
	}

	private void drawPanel(GuiGraphicsExtractor g) {
		Theme.frame(g, panelX, panelY, panelW, panelH, Theme.PANEL, Theme.PANEL_BORDER);
		g.fill(panelX + 1, panelY + TITLE_H, panelX + panelW - 1, panelY + TITLE_H + 1, Theme.SEPARATOR);
		String title = "♪ " + tr("title").toUpperCase(Locale.ROOT);
		g.text(font, title, panelX + 6, panelY + 5, 0xFFFFFFFF, false);
		String version = FabricLoader.getInstance().getModContainer(SyncClient.MOD_ID)
				.map(c -> "v" + c.getMetadata().getVersion().getFriendlyString()).orElse("");
		g.text(font, version, panelX + 10 + font.width(title), panelY + 5, Theme.HEADER, false);
		int lineX = contentX - 5;
		g.fill(lineX, panelY + TITLE_H + 1, lineX + 1, previewY - 2, Theme.SEPARATOR);
		g.fill(panelX + 1, footerY, panelX + panelW - 1, footerY + 1, Theme.SEPARATOR);
	}

	private void drawScrollbar(GuiGraphicsExtractor g) {
		int track = contentBottom - contentTop;
		if (contentHeight <= track) {
			return;
		}
		int thumb = Math.max(14, track * track / contentHeight);
		int maxScroll = contentHeight - track;
		int y = contentTop + (int) ((track - thumb) * (scroll / (float) Math.max(1, maxScroll)));
		int x = contentX + contentWidth + 3;
		g.fill(x, contentTop, x + 2, contentBottom, 0x40FFFFFF);
		g.fill(x, y, x + 2, y + thumb, 0xC0FFFFFF);
	}

	/** "PREVIEW": the line playing now (or a sample line) in the current lyrics style. */
	private void drawPreview(GuiGraphicsExtractor g) {
		int x = panelX + 5;
		int w = panelW - 10;
		Theme.frame(g, x, previewY, w, PREVIEW_H, Theme.CARD, Theme.CARD_BORDER);
		g.text(font, tr("preview").toUpperCase(Locale.ROOT), x + 4, previewY + 3, Theme.HEADER, false);

		long now = System.currentTimeMillis();
		String text = tr("preview.sample");
		float fill = (now % 3200L) / 2600f;
		Lyrics lyrics = mod.nowPlaying().lyrics();
		PlaybackState state = mod.nowPlaying().state();
		if (lyrics != null && state != null && !lyrics.lines().isEmpty() && lyrics.type() != SyncType.STATIC) {
			long t = mod.nowPlaying().positionMs(now);
			LineFocus.Focus focus = LineFocus.at(lyrics, t, state.durationMs());
			if (focus.visible()) {
				LyricLine line = lyrics.lines().get(focus.index());
				text = line.text();
				fill = (t - line.startMs()) / (float) Math.max(1, line.endMs() - line.startMs());
			}
		}
		StyledText.Look look = StyledText.Look.of(s());
		float natural = StyledText.width(font, text, look);
		float scale = Math.min(1.25f, (w - 12) / Math.max(1f, natural));
		g.enableScissor(x + 1, previewY + 12, x + w - 1, previewY + PREVIEW_H - 1);
		StyledText.draw(g, font, text, x + w / 2f, previewY + 12 + (PREVIEW_H - 12) / 2f, Math.max(0.5f, scale), look,
				Math.max(0f, Math.min(1f, fill)), now, 1f);
		g.disableScissor();
	}
}
