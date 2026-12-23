package com.mopo.essentials.client.feature.settings;

import com.mopo.essentials.client.feature.editor.AbstractEditorTab;
import com.mopo.essentials.client.feature.editor.EditorContext;
import com.mopo.essentials.client.net.ItemSyncService;
import com.mopo.fabriclib.client.config.StudioThemeConfig;
import com.mopo.fabriclib.client.config.ThemePalette;
import com.mopo.fabriclib.client.config.ThemePresetManager;
import com.mopo.fabriclib.client.gui.StudioThemeRenderer;
import com.mopo.fabriclib.client.gui.widget.StudioButton;
import com.mopo.fabriclib.client.gui.widget.StudioListWidget;
import com.mopo.fabriclib.client.gui.widget.StudioTextBox;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Renders and manages custom theme presets and plugin bridge diagnostic controls.
 */
final class ThemePresetsBridgeView {
	private final EditorContext ctx;
	private StudioTextBox presetNameBox;
	private StudioListWidget<ThemePresetManager.CustomThemePreset> presetList;
	private String selectedPresetId = null;

	ThemePresetsBridgeView(EditorContext ctx) {
		this.ctx = ctx;
	}

	void buildPresetsAndBridge(int x, int y, int width, int height, Font font, AbstractEditorTab.WidgetAdder adder) {
		StudioThemeConfig cfg = StudioThemeConfig.get();
		int leftW = Math.min(220, Math.max(166, (int) (width * 0.48)));
		int rightX = x + leftW + 10;
		int rightW = width - leftW - 10;

		int topY = y + 23;
		int saveW = 54;
		int nameW = Math.max(60, leftW - saveW - 4);
		presetNameBox = adder.add(new StudioTextBox(font, x, topY + 11, nameW, 18, "Preset name..."));

		adder.add(new StudioButton(x + nameW + 4, topY + 11, saveW, 18, "Save", StudioButton.Variant.PRIMARY, b -> {
			String name = presetNameBox.getValue().trim();
			ThemePresetManager.CustomThemePreset saved = ThemePresetManager.savePreset(name, cfg);
			selectedPresetId = saved.id;
			presetNameBox.setValue("");
			refreshPresetEntries();
			ctx.showStatus("Saved custom theme preset: " + saved.name, false);
		}).setTooltipText("Save current style & all 17 colors as a custom theme preset"));

		int listY = topY + 33;
		int listH = Math.max(64, (y + height - 24) - listY);
		presetList = adder.add(new StudioListWidget<>(x, listY, leftW, listH, 26, entry -> {
			if (entry != null && entry.data() != null) {
				selectedPresetId = entry.data().id;
			}
		}));
		refreshPresetEntries();

		int botY = y + height - 20;
		int b3 = (leftW - 6) / 3;
		adder.add(new StudioButton(x, botY, b3, 19, "Apply", StudioButton.Variant.PRIMARY, b -> applySelectedPreset()));
		adder.add(new StudioButton(x + b3 + 3, botY, b3, 19, "Rename", StudioButton.Variant.DEFAULT, b -> renameSelectedPreset()));
		adder.add(new StudioButton(x + (b3 + 3) * 2, botY, leftW - (b3 + 3) * 2, 19, "Delete", StudioButton.Variant.DANGER, b -> deleteSelectedPreset()));

		int ry = topY + 11;
		int halfR = (rightW - 4) / 2;
		adder.add(new StudioButton(rightX, ry, halfR, 19, "Ping Bridge", StudioButton.Variant.DEFAULT, b -> {
			ItemSyncService.sendBridgePing();
			var mode = ItemSyncService.getSyncMode(Minecraft.getInstance());
			ctx.showStatus("Sync mode: " + mode.label(), false);
		}));
		adder.add(new StudioButton(rightX + halfR + 4, ry, halfR, 19, "Copy Channel ID", StudioButton.Variant.DEFAULT, b -> {
			Minecraft.getInstance().keyboardHandler.setClipboard("mopoessentials:plugin_bridge");
			ctx.showStatus("Copied channel ID: mopoessentials:plugin_bridge", false);
		}).setTooltipText("Copy Plugin Bridge Channel ID"));
	}

	void refreshPresetEntries() {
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
		if (selIdx >= 0) {
			presetList.setSelectedIndex(selIdx);
		} else if (!entries.isEmpty()) {
			presetList.setSelectedIndex(0);
			selectedPresetId = entries.get(0).data().id;
		}
	}

	private ThemePresetManager.CustomThemePreset getSelectedPreset() {
		if (presetList == null || presetList.getSelected() == null) return null;
		return presetList.getSelected().data();
	}

	void applySelectedPreset() {
		ThemePresetManager.CustomThemePreset p = getSelectedPreset();
		if (p == null) {
			ctx.showStatus("Select a custom preset first.", true);
			return;
		}
		ThemePresetManager.applyPreset(p, StudioThemeConfig.get());
		ctx.showStatus("Applied custom theme preset: " + p.name, false);
		ctx.rebuildActiveTab();
	}

	void renameSelectedPreset() {
		ThemePresetManager.CustomThemePreset p = getSelectedPreset();
		if (p == null) {
			ctx.showStatus("Select a custom preset to rename.", true);
			return;
		}
		String next = presetNameBox == null ? "" : presetNameBox.getValue().trim();
		if (next.isEmpty()) {
			ctx.showStatus("Type the new name in the Preset Name box first.", true);
			return;
		}
		if (ThemePresetManager.renamePreset(p.id, next)) {
			presetNameBox.setValue("");
			refreshPresetEntries();
			ctx.showStatus("Renamed preset to " + next, false);
		}
	}

	void deleteSelectedPreset() {
		ThemePresetManager.CustomThemePreset p = getSelectedPreset();
		if (p == null) return;
		if (ThemePresetManager.deletePreset(p.id)) {
			selectedPresetId = null;
			refreshPresetEntries();
			ctx.showStatus("Deleted custom preset: " + p.name, false);
		}
	}

	boolean onKeyPressed(KeyEvent event) {
		if (presetNameBox == null || !presetNameBox.isFocused()) {
			if (event.key() == InputConstants.KEY_DELETE || event.key() == InputConstants.KEY_BACKSPACE) {
				if (getSelectedPreset() != null) {
					deleteSelectedPreset();
					return true;
				}
			}
		}
		return false;
	}

	void renderOverlay(GuiGraphicsExtractor g, Font font, int x, int y, int width, int height) {
		int topY = y + 23;
		int leftW = Math.min(220, Math.max(166, (int) (width * 0.48)));
		int rightX = x + leftW + 10;
		int rightW = width - leftW - 10;

		g.text(font, "Saved Custom Theme Presets", x, topY, StudioThemeRenderer.textSecondary(), false);
		g.text(font, "Preset Preview & Server Bridge", rightX, topY, StudioThemeRenderer.textSecondary(), false);

		int cardY = topY + 35;
		int cardH = Math.max(46, Math.min(82, (y + height - cardY) / 2 - 4));
		ThemePresetManager.CustomThemePreset sel = getSelectedPreset();
		if (cardH >= 42) {
			StudioThemeRenderer.drawPanel(g, rightX, cardY, rightW, cardH, StudioThemeRenderer.slotWellBg(), StudioThemeRenderer.borderSubtle());
			if (sel != null && sel.palette != null) {
				StudioThemeConfig.UiTheme st = ThemePresetManager.parseStyle(sel.style);
				g.text(font, font.plainSubstrByWidth(sel.name + " (" + st.shortLabel() + ")", rightW - 12),
						rightX + 6, cardY + 6, StudioThemeRenderer.textPrimary(), false);
				g.text(font, font.plainSubstrByWidth(st.styleSummary(), rightW - 12),
						rightX + 6, cardY + 17, StudioThemeRenderer.textMuted(), false);

				ThemePalette.ColorRole[] roles = ThemePalette.ColorRole.values();
				int pad = 6;
				int sw = Math.max(6, ((rightW - pad * 2) - (roles.length - 1) * 2) / roles.length);
				int sy = cardY + 30;
				int sh = Math.max(8, Math.min(14, cardH - 35));
				for (int i = 0; i < roles.length; i++) {
					int sx = rightX + pad + i * (sw + 2);
					if (sx + sw > rightX + rightW - 4) break;
					g.fill(sx, sy, sx + sw, sy + sh, 0xFF000000 | sel.palette.get(roles[i]));
					g.outline(sx, sy, sw, sh, StudioThemeRenderer.borderSubtle());
				}
			} else {
				g.text(font, "No custom presets saved yet", rightX + 6, cardY + 10, StudioThemeRenderer.textMuted(), false);
				g.text(font, "Name your theme & click Save", rightX + 6, cardY + 22, StudioThemeRenderer.textSecondary(), false);
			}
		}

		int infoY = cardY + cardH + 6;
		int infoH = (y + height) - infoY;
		if (infoH >= 48) {
			StudioThemeRenderer.drawPanel(g, rightX, infoY, rightW, infoH, StudioThemeRenderer.slotWellBg(), StudioThemeRenderer.borderSubtle());
			var mode = ItemSyncService.getSyncMode(Minecraft.getInstance());
			g.text(font, "Server Sync & Plugin Bridge", rightX + 6, infoY + 6, StudioThemeRenderer.textPrimary(), false);
			g.text(font, "Active Mode: " + mode.label(), rightX + 6, infoY + 18, 0xFF000000 | mode.color(), false);
			g.text(font, "Channel: mopoessentials:plugin_bridge", rightX + 6, infoY + 30, StudioThemeRenderer.textSecondary(), false);
			if (infoH >= 54) {
				g.text(font, "See PLUGIN_BRIDGE.md for Paper plugin setup", rightX + 6, infoY + 42, StudioThemeRenderer.textMuted(), false);
			}
		}
	}
}
