package com.mopo.replace.gui;

import com.mopo.fabriclib.client.gui.StudioTab;
import com.mopo.fabriclib.client.gui.StudioThemeRenderer;
import com.mopo.fabriclib.client.gui.widget.StudioButton;
import com.mopo.fabriclib.client.gui.widget.StudioSlider;
import com.mopo.fabriclib.client.gui.widget.StudioToggle;
import com.mopo.replace.ReplaceController;
import com.mopo.replace.config.ReplaceConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.function.BiConsumer;

public class GeneralSettingsTab extends StudioTab {
	private final Runnable rebuildCallback;
	private final BiConsumer<String, Boolean> statusCallback;

	public GeneralSettingsTab(Runnable rebuildCallback, BiConsumer<String, Boolean> statusCallback) {
		this.rebuildCallback = rebuildCallback;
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

		// Left column: Core & Timing
		int ly = y + 24;
		adder.add(new StudioToggle(leftX + innerPad, ly, cw, 20, "Replace Mode", cfg.enabled, v -> {
			ReplaceController.get().setEnabled(Minecraft.getInstance(), v);
			statusCallback.accept("Replace Mode: " + (v ? "ON" : "OFF"), false);
			rebuildCallback.run();
		}));
		ly += 26;
		adder.add(new StudioToggle(leftX + innerPad, ly, cw, 20, "Continuous Replace", cfg.continuousReplace, v -> {
			cfg.continuousReplace = v;
			cfg.save();
			statusCallback.accept("Continuous Replace: " + (v ? "ON" : "OFF"), false);
		}));
		ly += 26;
		adder.add(new StudioToggle(leftX + innerPad, ly, cw, 20, "Survival Auto-Mine", cfg.survivalAutoMine, v -> {
			cfg.survivalAutoMine = v;
			cfg.save();
			statusCallback.accept("Survival Auto-Mine: " + (v ? "ON" : "OFF"), false);
		}));
		ly += 28;
		adder.add(new StudioSlider(leftX + innerPad, ly, cw, 20, "Place Delay (ticks): ", 0, 5, cfg.placeDelayTicks, 1, true, v -> {
			cfg.placeDelayTicks = (int) Math.round(v);
			cfg.save();
		}));
		ly += 26;
		adder.add(new StudioSlider(leftX + innerPad, ly, cw, 20, "Cooldown (ticks): ", 0, 10, cfg.replaceCooldownTicks, 1, true, v -> {
			cfg.replaceCooldownTicks = (int) Math.round(v);
			cfg.save();
		}));

		// Right column: Safety & Controls
		int ry = y + 24;
		adder.add(new StudioToggle(rightX + innerPad, ry, cw, 20, "Skip Identical Block", cfg.skipIdenticalBlock, v -> {
			cfg.skipIdenticalBlock = v;
			cfg.save();
		}));
		ry += 26;
		adder.add(new StudioToggle(rightX + innerPad, ry, cw, 20, "Protect Block Entities", cfg.protectBlockEntities, v -> {
			cfg.protectBlockEntities = v;
			cfg.save();
		}));
		ry += 26;
		adder.add(new StudioToggle(rightX + innerPad, ry, cw, 20, "Allow Offhand Block", cfg.allowOffhandBlock, v -> {
			cfg.allowOffhandBlock = v;
			cfg.save();
		}));
		ry += 26;
		adder.add(new StudioToggle(rightX + innerPad, ry, cw, 20, "Match Orientation", cfg.matchBlockOrientation, v -> {
			cfg.matchBlockOrientation = v;
			cfg.save();
		}));
		ry += 26;
		adder.add(new StudioToggle(rightX + innerPad, ry, cw, 20, "Action Bar Feedback", cfg.showActionBarFeedback, v -> {
			cfg.showActionBarFeedback = v;
			cfg.save();
		}));

		// Reset button aligned at bottom right
		int btnW = 104;
		int btnH = 20;
		adder.add(new StudioButton(
				x + width - btnW - innerPad,
				y + height - btnH - innerPad,
				btnW,
				btnH,
				"Reset Defaults",
				StudioButton.Variant.DANGER,
				btn -> {
					cfg.resetDefaults();
					statusCallback.accept("Reset MopoReplace settings to defaults", false);
					rebuildCallback.run();
				}
		));
	}

	@Override
	public void renderOverlay(GuiGraphicsExtractor g, Font font, int mouseX, int mouseY) {
		int gap = 8;
		int colW = (width - gap) / 2;
		int leftX = x;
		int rightX = x + colW + gap;
		int panelH = height - 34;

		StudioThemeRenderer.drawPanel(g, leftX, y, colW, panelH, StudioThemeRenderer.cardBg(), StudioThemeRenderer.borderSubtle());
		StudioThemeRenderer.drawSectionHeader(g, font, "Replace Behavior", leftX + 8, y + 6, colW - 16);

		StudioThemeRenderer.drawPanel(g, rightX, y, colW, panelH, StudioThemeRenderer.cardBg(), StudioThemeRenderer.borderSubtle());
		StudioThemeRenderer.drawSectionHeader(g, font, "Safety & Feedback", rightX + 8, y + 6, colW - 16);

		String tip = "Tip: Creative & insta-mine replace immediately; Survival auto-mines then places.";
		g.text(font, tip, x + 4, y + height - 20, StudioThemeRenderer.textMuted(), false);
	}
}
