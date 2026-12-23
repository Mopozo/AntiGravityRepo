package com.mopo.replace.gui;

import com.mopo.fabriclib.client.gui.StudioTab;
import com.mopo.fabriclib.client.gui.StudioThemeRenderer;
import com.mopo.fabriclib.client.gui.widget.StudioToggle;
import com.mopo.fabriclib.client.gui.widget.StudioSlider;
import com.mopo.replace.config.ReplaceConfig;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.function.BiConsumer;

public class PreviewUiSettingsTab extends StudioTab {
	private final BiConsumer<String, Boolean> statusCallback;

	public PreviewUiSettingsTab(BiConsumer<String, Boolean> statusCallback) {
		this.statusCallback = statusCallback;
	}

	@Override
	protected void build(Font font, WidgetAdder adder) {
		ReplaceConfig cfg = ReplaceConfig.get();
		int gap = 8;
		int colW = (width - gap) / 2;
		int leftX = x;
		int rightX = x + colW + gap;
		int innerPad = 8;
		int cw = colW - innerPad * 2;

		// Left column: Ghost Block Preview
		int ly = y + 24;
		adder.add(new StudioToggle(leftX + innerPad, ly, cw, 20, "Show Ghost Preview", cfg.showGhostPreview, v -> {
			cfg.showGhostPreview = v;
			cfg.save();
			statusCallback.accept("Ghost Preview: " + (v ? "ON" : "OFF"), false);
		}));
		ly += 26;
		adder.add(new StudioSlider(leftX + innerPad, ly, cw, 20, "Opacity: ", 0.15, 0.95, cfg.previewOpacity, 0.05, false, v -> {
			cfg.previewOpacity = v;
			cfg.save();
		}));
		ly += 26;
		adder.add(new StudioSlider(leftX + innerPad, ly, cw, 20, "Brightness: ", 0.70, 1.50, cfg.previewBrightness, 0.05, false, v -> {
			cfg.previewBrightness = v;
			cfg.save();
		}));
		ly += 26;
		adder.add(new StudioToggle(leftX + innerPad, ly, cw, 20, "Fullbright Preview", cfg.fullBrightPreview, v -> {
			cfg.fullBrightPreview = v;
			cfg.save();
		}));
		ly += 26;
		adder.add(new StudioToggle(leftX + innerPad, ly, cw, 20, "Show Block Outline", cfg.showOutline, v -> {
			cfg.showOutline = v;
			cfg.save();
		}));
		ly += 26;
		adder.add(new StudioSlider(leftX + innerPad, ly, cw, 20, "Outline Alpha: ", 0.10, 1.00, cfg.outlineAlpha, 0.05, false, v -> {
			cfg.outlineAlpha = v;
			cfg.save();
		}));

		// Right column: Inventory Button
		int ry = y + 24;
		adder.add(new StudioToggle(rightX + innerPad, ry, cw, 20, "Inventory Toggle Btn", cfg.showInventoryButton, v -> {
			cfg.showInventoryButton = v;
			cfg.save();
			statusCallback.accept("Inventory Button: " + (v ? "ON" : "OFF"), false);
		}));
		ry += 26;
		adder.add(new StudioToggle(rightX + innerPad, ry, cw, 20, "Settings Btn in Inv", cfg.showSettingsGearInInventory, v -> {
			cfg.showSettingsGearInInventory = v;
			cfg.save();
		}));
		ry += 28;
		adder.add(new StudioSlider(rightX + innerPad, ry, cw, 20, "Inv Offset X: ", 0, 40, cfg.inventoryOffsetX, 1, true, v -> {
			cfg.inventoryOffsetX = (int) Math.round(v);
			cfg.save();
		}));
		ry += 26;
		adder.add(new StudioSlider(rightX + innerPad, ry, cw, 20, "Inv Offset Y: ", -20, 120, cfg.inventoryOffsetY, 1, true, v -> {
			cfg.inventoryOffsetY = (int) Math.round(v);
			cfg.save();
		}));
	}

	@Override
	public void renderOverlay(GuiGraphicsExtractor g, Font font, int mouseX, int mouseY) {
		int gap = 8;
		int colW = (width - gap) / 2;
		int leftX = x;
		int rightX = x + colW + gap;

		StudioThemeRenderer.drawPanel(g, leftX, y, colW, height - 4, StudioThemeRenderer.cardBg(), StudioThemeRenderer.borderSubtle());
		StudioThemeRenderer.drawSectionHeader(g, font, "Ghost Highlight", leftX + 8, y + 6, colW - 16);

		StudioThemeRenderer.drawPanel(g, rightX, y, colW, height - 4, StudioThemeRenderer.cardBg(), StudioThemeRenderer.borderSubtle());
		StudioThemeRenderer.drawSectionHeader(g, font, "Inventory Button", rightX + 8, y + 6, colW - 16);
	}
}
