package com.mopo.fabriclib.client.gui;

import com.mopo.fabriclib.client.config.StudioThemeConfig;
import com.mopo.fabriclib.client.config.ThemePalette;
import com.mopo.fabriclib.client.config.ThemePresetManager;
import com.mopo.fabriclib.client.gui.widget.StudioButton;
import com.mopo.fabriclib.client.gui.widget.StudioColorPicker;
import com.mopo.fabriclib.client.gui.widget.StudioListWidget;
import com.mopo.fabriclib.client.gui.widget.StudioSlider;
import com.mopo.fabriclib.client.gui.widget.StudioTextBox;
import com.mopo.fabriclib.client.gui.widget.StudioToggle;
import com.mopo.fabriclib.client.text.GradientEngine;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

/**
 * Drop-in reusable Theme, Palette & Preset customizer tab for any TabbedStudioScreen mod.
 */
public class ThemeCustomizerTab extends StudioTab {
	private enum SubView {
		COLORS_STYLE("Colors & Style"),
		PRESETS("Custom Presets");

		final String label;

		SubView(String label) {
			this.label = label;
		}
	}

	private final Runnable rebuildCallback;
	private final BiConsumer<String, Boolean> statusCallback;

	private SubView subView = SubView.COLORS_STYLE;
	private ThemePalette.ColorRole selectedRole = ThemePalette.ColorRole.WINDOW_BG;
	private StudioListWidget<ThemePalette.ColorRole> roleList;
	private StudioColorPicker colorPicker;
	private StudioTextBox hexBox;

	private StudioTextBox presetNameBox;
	private StudioListWidget<ThemePresetManager.CustomThemePreset> presetList;
	private String selectedPresetId = null;

	public ThemeCustomizerTab(Runnable rebuildCallback, BiConsumer<String, Boolean> statusCallback) {
		this.rebuildCallback = rebuildCallback;
		this.statusCallback = statusCallback;
	}

	@Override
	protected void build(Font font, WidgetAdder adder) {
		int subW = (width - 6) / 2;
		StudioButton csBtn = new StudioButton(x, y, subW, 18, SubView.COLORS_STYLE.label, StudioButton.Variant.CHIP, b -> {
			subView = SubView.COLORS_STYLE;
			rebuildCallback.run();
		});
		csBtn.setSelected(subView == SubView.COLORS_STYLE);
		adder.add(csBtn);

		StudioButton pbBtn = new StudioButton(x + subW + 6, y, width - subW - 6, 18, SubView.PRESETS.label, StudioButton.Variant.CHIP, b -> {
			subView = SubView.PRESETS;
			rebuildCallback.run();
		});
		pbBtn.setSelected(subView == SubView.PRESETS);
		adder.add(pbBtn);

		if (subView == SubView.COLORS_STYLE) {
			buildColorsAndStyle(font, adder);
		} else {
			buildPresets(font, adder);
		}
	}

	private void buildColorsAndStyle(Font font, WidgetAdder adder) {
		StudioThemeConfig cfg = StudioThemeConfig.get();
		int leftW = Math.min(205, Math.max(158, (int) (width * 0.44)));
		int rightX = x + leftW + 10;
		int rightW = width - leftW - 10;

		int topY = y + 23;
		int pickerH = height >= 350 ? 96 : 82;
		int listY = topY + 11;
		int listH = Math.max(58, (y + height - pickerH - 28) - listY);

		roleList = adder.add(new StudioListWidget<>(x, listY, leftW, listH, 16, entry -> {
			if (entry != null && entry.data() != null) {
				selectedRole = entry.data();
				int rgb = cfg.getColor(selectedRole);
				if (colorPicker != null) colorPicker.setRgb(rgb, false);
				if (hexBox != null) hexBox.setValue(GradientEngine.formatHex(rgb));
			}
		}));
		refreshRoleEntries();

		int pickerY = listY + listH + 4;
		int activeRgb = cfg.getColor(selectedRole);
		colorPicker = adder.add(new StudioColorPicker(x, pickerY, leftW, pickerH, activeRgb, rgb -> {
			cfg.setColor(selectedRole, rgb);
			StudioThemeConfig.save();
			refreshRoleEntries();
			if (hexBox != null && !hexBox.isFocused()) {
				hexBox.setValue(GradientEngine.formatHex(rgb));
			}
		}));

		int hexY = pickerY + pickerH + 4;
		int setW = 32;
		int rstW = 42;
		int hexW = Math.max(46, leftW - setW - rstW - 6);
		hexBox = adder.add(new StudioTextBox(font, x, hexY, hexW, 18, "#RRGGBB"));
		hexBox.setValue(GradientEngine.formatHex(activeRgb));
		hexBox.setResponder(s -> {
			Integer parsed = GradientEngine.tryParseHex(s);
			if (parsed != null) {
				cfg.setColor(selectedRole, parsed);
				StudioThemeConfig.save();
				if (colorPicker != null) colorPicker.setRgb(parsed, false);
				refreshRoleEntries();
			}
		});

		adder.add(new StudioButton(x + hexW + 3, hexY, setW, 18, "Set", StudioButton.Variant.DEFAULT, b -> {
			Integer parsed = GradientEngine.tryParseHex(hexBox.getValue());
			if (parsed != null) {
				cfg.setColor(selectedRole, parsed);
				StudioThemeConfig.save();
				if (colorPicker != null) colorPicker.setRgb(parsed, false);
				refreshRoleEntries();
				statusCallback.accept("Updated " + selectedRole.label() + " to " + GradientEngine.formatHex(parsed), false);
			} else {
				statusCallback.accept("Invalid hex color (#RRGGBB).", true);
			}
		}));

		adder.add(new StudioButton(x + hexW + setW + 6, hexY, rstW, 18, "Reset", StudioButton.Variant.CHIP, b -> {
			cfg.resetColorRole(selectedRole);
			int def = cfg.getColor(selectedRole);
			if (colorPicker != null) colorPicker.setRgb(def, false);
			if (hexBox != null) hexBox.setValue(GradientEngine.formatHex(def));
			refreshRoleEntries();
			statusCallback.accept("Reset " + selectedRole.label() + " to theme default.", false);
		}));

		int ry = topY + 11;
		StudioThemeConfig.UiTheme[] themes = StudioThemeConfig.UiTheme.values();
		int thGap = 3;
		int thColW = Math.max(24, (rightW - thGap * (themes.length - 1)) / themes.length);
		for (int i = 0; i < themes.length; i++) {
			StudioThemeConfig.UiTheme t = themes[i];
			int bx = rightX + i * (thColW + thGap);
			int bw = (i == themes.length - 1) ? Math.max(thColW, (rightX + rightW) - bx) : thColW;
			StudioButton tb = new StudioButton(bx, ry, bw, 17, t.shortLabel(), StudioButton.Variant.CHIP, b -> {
				cfg.applyUiTheme(t, false);
				statusCallback.accept("Switched frame theme to " + t.label(), false);
				rebuildCallback.run();
			});
			tb.setBadgeColor(t.defaultAccent1());
			tb.setSelected(cfg.uiTheme == t);
			tb.setTooltipText(t.styleSummary());
			adder.add(tb);
		}
		ry += 31;

		StudioThemeConfig.ButtonStyle[] btnStyles = StudioThemeConfig.ButtonStyle.values();
		int bsGap = 4;
		int bsColW = (rightW - bsGap) / 2;
		for (int i = 0; i < btnStyles.length; i++) {
			StudioThemeConfig.ButtonStyle bs = btnStyles[i];
			int bx = rightX + (i % 2) * (bsColW + bsGap);
			int bw = (i % 2 == 1) ? Math.max(bsColW, (rightX + rightW) - bx) : bsColW;
			int by = ry + (i / 2) * 18;
			StudioButton bb = new StudioButton(bx, by, bw, 16, bs.shortLabel(), StudioButton.Variant.DEFAULT, b -> {
				cfg.buttonStyle = bs;
				StudioThemeConfig.save();
				statusCallback.accept("Button design: " + bs.label(), false);
				rebuildCallback.run();
			});
			bb.setStyleOverride(bs);
			bb.setSelected(cfg.buttonStyle == bs);
			bb.setTooltipText(bs.label() + " — " + bs.summary());
			adder.add(bb);
		}
		ry += ((btnStyles.length + 1) / 2) * 18 + 4;

		int gap3 = 3;
		int col3W = Math.max(36, (rightW - gap3 * 2) / 3);
		int last3W = Math.max(36, rightW - (col3W + gap3) * 2);
		adder.add(new StudioButton(rightX, ry, col3W, 18, "Accent: " + cfg.accentMode.label(), StudioButton.Variant.PRIMARY, b -> {
			cfg.accentMode = cfg.accentMode.next();
			StudioThemeConfig.save();
			rebuildCallback.run();
		}).setTooltipText("Cycle Accent Color Mode (Solid / Gradient / Animated)"));
		StudioThemeConfig.AnimationLevel animLvl = cfg.effectiveAnimationLevel();
		adder.add(new StudioButton(rightX + col3W + gap3, ry, col3W, 18, "FX: " + animLvl.label(), StudioButton.Variant.DEFAULT, b -> {
			StudioThemeConfig.AnimationLevel next = animLvl.next();
			cfg.setAnimationLevel(next);
			statusCallback.accept("Animation FX: " + next.label(), false);
			rebuildCallback.run();
		}).setTooltipText("Cycle Animation & Particle Intensity (Off / Subtle / Full / Overdrive)"));
		adder.add(new StudioButton(rightX + (col3W + gap3) * 2, ry, last3W, 18, "Size: " + cfg.guiSize.label(), StudioButton.Variant.DEFAULT, b -> {
			cfg.guiSize = cfg.guiSize.next();
			StudioThemeConfig.save();
			rebuildCallback.run();
		}));
		ry += 21;

		adder.add(new StudioSlider(rightX, ry, rightW, 18, "Panel Opacity", 0.60, 0.98, cfg.panelOpacity, 0.01, false, v -> {
			cfg.panelOpacity = v.floatValue();
			StudioThemeConfig.save();
		}));
		ry += 21;

		int halfR = (rightW - 4) / 2;
		adder.add(new StudioButton(rightX, ry, halfR, 18, "Reset Theme", StudioButton.Variant.DANGER, b -> {
			cfg.resetActivePalette();
			statusCallback.accept("Restored default palette for " + cfg.uiTheme.label(), false);
			rebuildCallback.run();
		}));
		adder.add(new StudioButton(rightX + halfR + 4, ry, rightW - halfR - 4, 18, "Save as Preset...", StudioButton.Variant.DEFAULT, b -> {
			subView = SubView.PRESETS;
			rebuildCallback.run();
		}));
	}

	private void refreshRoleEntries() {
		if (roleList == null) return;
		StudioThemeConfig cfg = StudioThemeConfig.get();
		List<StudioListWidget.Entry<ThemePalette.ColorRole>> entries = new ArrayList<>();
		int selIdx = 0;
		ThemePalette.ColorRole[] roles = ThemePalette.ColorRole.values();
		for (int i = 0; i < roles.length; i++) {
			ThemePalette.ColorRole role = roles[i];
			int rgb = cfg.getColor(role);
			if (role == selectedRole) selIdx = i;
			String text = role.label() + "  " + GradientEngine.formatHex(rgb);
			entries.add(new StudioListWidget.Entry<>(role, Component.literal(text), "", rgb, role == selectedRole));
		}
		roleList.setEntries(entries);
		roleList.setSelectedIndex(selIdx);
	}

	private void buildPresets(Font font, WidgetAdder adder) {
		StudioThemeConfig cfg = StudioThemeConfig.get();
		int topY = y + 23;
		int saveW = 68;
		int nameW = Math.max(80, width - saveW - 4);
		presetNameBox = adder.add(new StudioTextBox(font, x, topY + 11, nameW, 18, "Preset name..."));
		adder.add(new StudioButton(x + nameW + 4, topY + 11, saveW, 18, "Save Preset", StudioButton.Variant.PRIMARY, b -> {
			ThemePresetManager.CustomThemePreset saved = ThemePresetManager.savePreset(presetNameBox.getValue().trim(), cfg);
			selectedPresetId = saved.id;
			presetNameBox.setValue("");
			refreshPresetEntries();
			statusCallback.accept("Saved custom theme preset: " + saved.name, false);
		}));

		int listY = topY + 33;
		int listH = Math.max(64, (y + height - 24) - listY);
		presetList = adder.add(new StudioListWidget<>(x, listY, width, listH, 24, entry -> {
			if (entry != null && entry.data() != null) {
				selectedPresetId = entry.data().id;
			}
		}));
		refreshPresetEntries();

		int botY = y + height - 20;
		int b3 = (width - 8) / 3;
		adder.add(new StudioButton(x, botY, b3, 19, "Apply", StudioButton.Variant.PRIMARY, b -> applySelectedPreset()));
		adder.add(new StudioButton(x + b3 + 4, botY, b3, 19, "Rename", StudioButton.Variant.DEFAULT, b -> renameSelectedPreset()));
		adder.add(new StudioButton(x + (b3 + 4) * 2, botY, width - (b3 + 4) * 2, 19, "Delete", StudioButton.Variant.DANGER, b -> deleteSelectedPreset()));
	}

	private void refreshPresetEntries() {
		if (presetList == null) return;
		List<ThemePresetManager.CustomThemePreset> presets = ThemePresetManager.listPresets();
		List<StudioListWidget.Entry<ThemePresetManager.CustomThemePreset>> entries = new ArrayList<>();
		int selIdx = -1;
		for (int i = 0; i < presets.size(); i++) {
			ThemePresetManager.CustomThemePreset p = presets.get(i);
			StudioThemeConfig.UiTheme style = ThemePresetManager.parseStyle(p.style);
			StudioThemeConfig.ButtonStyle btnStyle = ThemePresetManager.parseButtonStyle(p.buttonStyle);
			String sec = style.shortLabel() + " • " + btnStyle.shortLabel() + " • " + (p.accentMode == null ? "Gradient" : p.accentMode);
			int badge = p.palette != null ? p.palette.accent1 : style.defaultAccent1();
			boolean isSel = p.id.equals(selectedPresetId);
			if (isSel) selIdx = i;
			entries.add(new StudioListWidget.Entry<>(p, Component.literal(p.name), sec, badge, isSel));
		}
		presetList.setEntries(entries);
		if (selIdx >= 0) presetList.setSelectedIndex(selIdx);
		else if (!entries.isEmpty()) {
			presetList.setSelectedIndex(0);
			selectedPresetId = entries.getFirst().data().id;
		}
	}

	private ThemePresetManager.CustomThemePreset getSelectedPreset() {
		if (presetList == null || presetList.getSelected() == null) return null;
		return presetList.getSelected().data();
	}

	private void applySelectedPreset() {
		ThemePresetManager.CustomThemePreset p = getSelectedPreset();
		if (p == null) {
			statusCallback.accept("Select a custom preset first.", true);
			return;
		}
		ThemePresetManager.applyPreset(p, StudioThemeConfig.get());
		statusCallback.accept("Applied custom theme preset: " + p.name, false);
		rebuildCallback.run();
	}

	private void renameSelectedPreset() {
		ThemePresetManager.CustomThemePreset p = getSelectedPreset();
		if (p == null) return;
		String next = presetNameBox == null ? "" : presetNameBox.getValue().trim();
		if (next.isEmpty()) {
			statusCallback.accept("Type the new name in the Preset Name box first.", true);
			return;
		}
		if (ThemePresetManager.renamePreset(p.id, next)) {
			presetNameBox.setValue("");
			refreshPresetEntries();
			statusCallback.accept("Renamed preset to " + next, false);
		}
	}

	private void deleteSelectedPreset() {
		ThemePresetManager.CustomThemePreset p = getSelectedPreset();
		if (p == null) return;
		if (ThemePresetManager.deletePreset(p.id)) {
			selectedPresetId = null;
			refreshPresetEntries();
			statusCallback.accept("Deleted custom preset: " + p.name, false);
		}
	}

	@Override
	public boolean onKeyPressed(KeyEvent event) {
		if (subView == SubView.PRESETS && (presetNameBox == null || !presetNameBox.isFocused())) {
			if (event.key() == InputConstants.KEY_DELETE || event.key() == InputConstants.KEY_BACKSPACE) {
				if (getSelectedPreset() != null) {
					deleteSelectedPreset();
					return true;
				}
			}
		}
		return super.onKeyPressed(event);
	}

	@Override
	public void renderOverlay(GuiGraphicsExtractor g, Font font, int mouseX, int mouseY) {
		int topY = y + 23;
		if (subView == SubView.COLORS_STYLE) {
			int leftW = Math.min(205, Math.max(158, (int) (width * 0.44)));
			int rightX = x + leftW + 10;
			g.text(font, "Color Role (" + selectedRole.label() + ")", x, topY, StudioThemeRenderer.textSecondary(), false);
			g.text(font, "Frame Theme", rightX, topY, StudioThemeRenderer.textSecondary(), false);
			g.text(font, "Button Design (Live Preview)", rightX, topY + 32, StudioThemeRenderer.textSecondary(), false);
		} else {
			g.text(font, "Saved Custom Theme Presets", x, topY, StudioThemeRenderer.textSecondary(), false);
		}
	}
}
