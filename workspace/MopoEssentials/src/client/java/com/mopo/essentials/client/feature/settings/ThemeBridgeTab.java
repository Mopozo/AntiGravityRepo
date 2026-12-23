package com.mopo.essentials.client.feature.settings;

import com.mopo.essentials.client.config.EditorConfig;
import com.mopo.essentials.client.feature.editor.AbstractEditorTab;
import com.mopo.essentials.client.feature.editor.EditorContext;
import com.mopo.fabriclib.client.config.StudioThemeConfig;
import com.mopo.fabriclib.client.config.ThemePalette;
import com.mopo.fabriclib.client.gui.StudioThemeRenderer;
import com.mopo.fabriclib.client.gui.widget.StudioButton;
import com.mopo.fabriclib.client.gui.widget.StudioColorPicker;
import com.mopo.fabriclib.client.gui.widget.StudioListWidget;
import com.mopo.fabriclib.client.gui.widget.StudioSlider;
import com.mopo.fabriclib.client.gui.widget.StudioTextBox;
import com.mopo.fabriclib.client.gui.widget.StudioToggle;
import com.mopo.fabriclib.client.text.GradientEngine;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Settings tab hosting Studio theme color/style customization and plugin bridge presets.
 */
public class ThemeBridgeTab extends AbstractEditorTab {
	private enum SubView {
		COLORS_STYLE("Colors & Style"),
		PRESETS_BRIDGE("Custom Presets & Bridge");

		final String label;

		SubView(String label) {
			this.label = label;
		}
	}

	private SubView subView = SubView.COLORS_STYLE;
	private ThemePalette.ColorRole selectedRole = ThemePalette.ColorRole.WINDOW_BG;
	private StudioListWidget<ThemePalette.ColorRole> roleList;
	private StudioColorPicker colorPicker;
	private StudioTextBox hexBox;
	private final ThemePresetsBridgeView presetsBridgeView;

	public ThemeBridgeTab(EditorContext ctx) {
		super(ctx);
		this.presetsBridgeView = new ThemePresetsBridgeView(ctx);
	}

	@Override
	protected void build(Font font, WidgetAdder adder) {
		int subW = (width - 6) / 2;
		StudioButton csBtn = new StudioButton(x, y, subW, 18, SubView.COLORS_STYLE.label, StudioButton.Variant.CHIP, b -> {
			subView = SubView.COLORS_STYLE;
			ctx.rebuildActiveTab();
		});
		csBtn.setSelected(subView == SubView.COLORS_STYLE);
		adder.add(csBtn);

		StudioButton pbBtn = new StudioButton(x + subW + 6, y, width - subW - 6, 18, SubView.PRESETS_BRIDGE.label, StudioButton.Variant.CHIP, b -> {
			subView = SubView.PRESETS_BRIDGE;
			ctx.rebuildActiveTab();
		});
		pbBtn.setSelected(subView == SubView.PRESETS_BRIDGE);
		adder.add(pbBtn);

		if (subView == SubView.COLORS_STYLE) {
			buildColorsAndStyle(font, adder);
		} else {
			presetsBridgeView.buildPresetsAndBridge(x, y, width, height, font, adder);
		}
	}

	private void buildColorsAndStyle(Font font, WidgetAdder adder) {
		StudioThemeConfig cfg = StudioThemeConfig.get();
		int leftW = Math.min(205, Math.max(158, (int) (width * 0.44)));
		int rightX = x + leftW + 10;
		int rightW = width - leftW - 10;

		int topY = y + 23;
		int pickerH = height >= 350 ? 92 : 78;
		int listY = topY + 11;
		int listH = Math.max(58, (y + height - pickerH - 28) - listY);

		roleList = adder.add(new StudioListWidget<>(x, listY, leftW, listH, 16, entry -> {
			if (entry != null && entry.data() != null) {
				selectedRole = entry.data();
				int rgb = cfg.getColor(selectedRole);
				if (colorPicker != null) {
					colorPicker.setRgb(rgb, false);
				}
				if (hexBox != null) {
					hexBox.setValue(GradientEngine.formatHex(rgb));
				}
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
		}).setItemStackSupplier(ctx::getWorkingStack));

		int hexY = pickerY + pickerH + 4;
		int rstW = 46;
		int hexW = Math.max(46, leftW - rstW - 4);
		hexBox = adder.add(new StudioTextBox(font, x, hexY, hexW, 18, "#RRGGBB"));
		hexBox.setValue(GradientEngine.formatHex(activeRgb));
		hexBox.setResponder(s -> {
			Integer parsed = GradientEngine.tryParseHex(s);
			if (parsed != null) {
				cfg.setColor(selectedRole, parsed);
				StudioThemeConfig.save();
				if (colorPicker != null) {
					colorPicker.setRgb(parsed, false);
				}
				refreshRoleEntries();
			}
		});

		adder.add(new StudioButton(x + hexW + 4, hexY, rstW, 18, "Reset", StudioButton.Variant.CHIP, b -> {
			cfg.resetColorRole(selectedRole);
			int def = cfg.getColor(selectedRole);
			if (colorPicker != null) {
				colorPicker.setRgb(def, false);
			}
			if (hexBox != null) {
				hexBox.setValue(GradientEngine.formatHex(def));
			}
			refreshRoleEntries();
			ctx.showStatus("Reset " + selectedRole.label() + " to theme default.", false);
		}).setTooltipText("Reset selected color role to active theme default"));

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
				ctx.showStatus("Switched frame theme to " + t.label(), false);
				ctx.rebuildActiveTab();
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
				ctx.showStatus("Button design: " + bs.label(), false);
				ctx.rebuildActiveTab();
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
			ctx.rebuildActiveTab();
		}).setTooltipText("Cycle Accent Color Mode (Solid / Gradient / Animated)"));
		StudioThemeConfig.AnimationLevel animLvl = cfg.effectiveAnimationLevel();
		adder.add(new StudioButton(rightX + col3W + gap3, ry, col3W, 18, "FX: " + animLvl.label(), StudioButton.Variant.DEFAULT, b -> {
			StudioThemeConfig.AnimationLevel next = animLvl.next();
			cfg.setAnimationLevel(next);
			ctx.showStatus("Animation FX: " + next.label(), false);
			ctx.rebuildActiveTab();
		}).setTooltipText("Cycle Animation & Particle Intensity (Off / Subtle / Full / Overdrive)"));
		adder.add(new StudioButton(rightX + (col3W + gap3) * 2, ry, last3W, 18, "Scale: " + cfg.guiSize.label(), StudioButton.Variant.DEFAULT, b -> {
			cfg.guiSize = cfg.guiSize.next();
			StudioThemeConfig.save();
			ctx.rebuildActiveTab();
		}).setTooltipText("Cycle Studio Window Scale (Compact / Normal / Large / Max)"));
		ry += 21;

		adder.add(new StudioSlider(rightX, ry, rightW, 18, "Panel Opacity", 0.60, 0.98, cfg.panelOpacity, 0.01, false, v -> {
			cfg.panelOpacity = v.floatValue();
			StudioThemeConfig.save();
		}));
		ry += 21;

		int halfR = (rightW - 4) / 2;
		adder.add(new StudioToggle(rightX, ry, halfR, 18, "Inventory Button", EditorConfig.get().showInventoryButton, v -> {
			EditorConfig.get().showInventoryButton = v;
			EditorConfig.save();
		}));
		adder.add(new StudioToggle(rightX + halfR + 4, ry, rightW - halfR - 4, 18, "Auto-Reset Italic", EditorConfig.get().autoResetItalic, v -> {
			EditorConfig.get().autoResetItalic = v;
			EditorConfig.save();
		}));
		ry += 21;

		adder.add(new StudioButton(rightX, ry, halfR, 18, "Reset Palette", StudioButton.Variant.DANGER, b -> {
			cfg.resetActivePalette();
			ctx.showStatus("Restored default palette for " + cfg.uiTheme.label(), false);
			ctx.rebuildActiveTab();
		}).setTooltipText("Restore all colors back to active theme's default palette"));

		adder.add(new StudioButton(rightX + halfR + 4, ry, rightW - halfR - 4, 18, "Save as Preset...", StudioButton.Variant.DEFAULT, b -> {
			subView = SubView.PRESETS_BRIDGE;
			ctx.rebuildActiveTab();
		}).setTooltipText("Save all current theme colors, style & button design as a custom preset"));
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

	@Override
	public boolean onKeyPressed(KeyEvent event) {
		if (subView == SubView.PRESETS_BRIDGE && presetsBridgeView.onKeyPressed(event)) {
			return true;
		}
		return super.onKeyPressed(event);
	}

	@Override
	public void renderOverlay(GuiGraphicsExtractor g, Font font, int mouseX, int mouseY) {
		int topY = y + 23;
		if (subView == SubView.COLORS_STYLE) {
			int leftW = Math.min(205, Math.max(158, (int) (width * 0.44)));
			int rightX = x + leftW + 10;
			int rightW = width - leftW - 10;

			g.text(font, "Color Role (" + selectedRole.label() + ")", x, topY, StudioThemeRenderer.textSecondary(), false);
			g.text(font, "Frame Theme", rightX, topY, StudioThemeRenderer.textSecondary(), false);
			g.text(font, "Button Design (Live Preview)", rightX, topY + 32, StudioThemeRenderer.textSecondary(), false);

			int cardY = topY + 218;
			int cardH = (y + height) - cardY;
			if (cardH >= 38) {
				StudioThemeRenderer.drawPanel(g, rightX, cardY, rightW, cardH, StudioThemeRenderer.slotWellBg(), StudioThemeRenderer.borderSubtle());
				StudioThemeConfig cfg = StudioThemeConfig.get();
				String summary = cfg.uiTheme.shortLabel() + " • " + cfg.effectiveButtonStyle().label() + " • FX: " + cfg.effectiveAnimationLevel().label();
				g.text(font, font.plainSubstrByWidth(summary, rightW - 12),
						rightX + 6, cardY + 5, StudioThemeRenderer.textSecondary(), false);

				ThemePalette.ColorRole[] previewRoles = ThemePalette.ColorRole.values();
				int pad = 6;
				int avail = rightW - pad * 2;
				int gap = 2;
				int sw = Math.max(6, (avail - gap * (previewRoles.length - 1)) / previewRoles.length);
				int sy = cardY + 18;
				int sh = Math.max(10, Math.min(16, cardH - 23));
				for (int i = 0; i < previewRoles.length; i++) {
					int sx = rightX + pad + i * (sw + gap);
					if (sx + sw > rightX + rightW - 4) break;
					ThemePalette.ColorRole r = previewRoles[i];
					g.fill(sx, sy, sx + sw, sy + sh, 0xFF000000 | cfg.getColor(r));
					g.outline(sx, sy, sw, sh, r == selectedRole ? StudioThemeRenderer.borderBright() : StudioThemeRenderer.borderSubtle());
				}
			}
		} else {
			presetsBridgeView.renderOverlay(g, font, x, y, width, height);
		}
	}
}
