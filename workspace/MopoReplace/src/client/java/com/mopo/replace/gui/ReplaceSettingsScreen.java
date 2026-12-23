package com.mopo.replace.gui;

import com.mopo.fabriclib.client.gui.TabbedStudioScreen;
import com.mopo.fabriclib.client.gui.ThemeCustomizerTab;
import com.mopo.fabriclib.client.gui.widget.StudioButton;
import com.mopo.replace.ReplaceController;
import com.mopo.replace.config.ReplaceConfig;
import net.minecraft.client.gui.screens.Screen;

import java.util.List;

public class ReplaceSettingsScreen extends TabbedStudioScreen {
	private final GeneralSettingsTab generalTab;
	private final PreviewUiSettingsTab previewTab;
	private final ThemeCustomizerTab themeTab;

	public ReplaceSettingsScreen(Screen parent) {
		super(parent, "MopoReplace Settings", "general");
		this.generalTab = new GeneralSettingsTab(this::rebuildWidgets, this::showStatus);
		this.previewTab = new PreviewUiSettingsTab(this::showStatus);
		this.themeTab = new ThemeCustomizerTab(this::rebuildWidgets, this::showStatus);
	}

	@Override
	protected List<TabEntry> collectVisibleTabs() {
		return List.of(
				new TabEntry("general", "General", "Behavior & safety", generalTab),
				new TabEntry("preview", "Preview & UI", "Ghost & inventory btn", previewTab),
				new TabEntry("theme", "Theme", "Customize Studio colors", themeTab)
		);
	}

	@Override
	protected int addCustomToolbarButtons(int rightEdgeX, int tbY) {
		boolean enabled = ReplaceConfig.get().enabled;
		int bw = 64;
		int bx = rightEdgeX - bw - 4;
		StudioButton toggleBtn = new StudioButton(
				bx,
				tbY,
				bw,
				18,
				enabled ? "Mode: ON" : "Mode: OFF",
				enabled ? StudioButton.Variant.PRIMARY : StudioButton.Variant.DEFAULT,
				btn -> {
					ReplaceController.get().toggleEnabled(minecraft);
					rebuildWidgets();
				}
		);
		toggleBtn.setTooltipText("Quickly toggle Block Replace Mode");
		addRenderableWidget(toggleBtn);
		return bx;
	}

	@Override
	protected String headerBadgeLabel() {
		return ReplaceConfig.get().enabled ? "Replace: ON" : "Replace: OFF";
	}

	@Override
	protected int headerBadgeColor() {
		return ReplaceConfig.get().enabled ? 0x38D39F : 0x6B738A;
	}

	@Override
	public void onClose() {
		ReplaceConfig.get().save();
		super.onClose();
	}
}
