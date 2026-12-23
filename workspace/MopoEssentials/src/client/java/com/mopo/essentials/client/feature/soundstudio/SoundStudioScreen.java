package com.mopo.essentials.client.feature.soundstudio;

import com.mopo.essentials.client.net.ItemSyncService;
import com.mopo.fabriclib.client.config.StudioThemeConfig;
import com.mopo.fabriclib.client.gui.TabbedStudioScreen;
import com.mopo.fabriclib.client.gui.ThemeCustomizerTab;
import net.minecraft.client.gui.screens.Screen;

import java.util.List;

/**
 * Standalone Sound Studio screen containing only the Sound Studio and Themes tabs.
 */
public class SoundStudioScreen extends TabbedStudioScreen {
	private final SoundStudioTab studioTab;
	private final ThemeCustomizerTab themeTab;

	public SoundStudioScreen(Screen parent) {
		super(parent, "Mopo Sound Studio", "studio");
		this.studioTab = new SoundStudioTab(this::rebuildWidgets, this::showStatus);
		this.themeTab = new ThemeCustomizerTab(this::rebuildWidgets, this::showStatus);
	}

	@Override
	protected void init() {
		ItemSyncService.sendBridgePing();
		super.init();
	}

	@Override
	protected List<TabEntry> collectVisibleTabs() {
		return List.of(
				new TabEntry("studio", "Sound Studio", "Multi-Track Audio Maker", studioTab),
				new TabEntry("themes", "Themes", "Studio Colors, Styles & Presets", themeTab)
		);
	}

	@Override
	protected boolean hasSideDock() {
		return false;
	}

	@Override
	protected String headerBadgeLabel() {
		return SoundStudioBridgeClient.isConnected() ? "Server Bridge" : "Local Studio";
	}

	@Override
	protected int headerBadgeColor() {
		return SoundStudioBridgeClient.isConnected()
				? 0x5EE88A
				: StudioThemeConfig.get().getAccentRgb(0.5f);
	}

	@Override
	public void switchTab(String tabId) {
		if ("studio".equals(getActiveTabId()) && !"studio".equals(tabId)) {
			studioTab.onDeactivated();
		}
		super.switchTab(tabId);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if ("studio".equals(getActiveTabId())
				&& studioTab.onMouseScrolled(viewport.toVirtualX(mouseX), viewport.toVirtualY(mouseY), scrollY)) {
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
	}

	@Override
	public void onClose() {
		studioTab.onDeactivated();
		super.onClose();
	}
}
