package com.mopo.fabriclib.client.gui;

import com.mopo.fabriclib.client.config.StudioThemeConfig;
import com.mopo.fabriclib.client.gui.widget.StudioButton;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * Reusable 4-theme Studio Screen framework with animated tab indicator,
 * Theme/GuiSize/Close toolbar buttons, optional side dock, and footer status bar.
 */
public abstract class TabbedStudioScreen extends Screen {
	public record TabEntry(String id, String title, String subtitle, StudioTab tab) {
	}

	protected final Screen parent;
	private final String windowTitle;
	private String activeTabId;

	private String statusMessage = "Ready.";
	private boolean statusError = false;
	private long statusTimestamp = 0L;

	protected final StudioViewport viewport = new StudioViewport();
	protected int panelX, panelY, panelW, panelH;
	protected int headerH = 30;
	protected int footerH = 18;
	protected int sidebarX, sidebarW;
	protected int contentX, contentY, contentW, contentH;
	protected int dockX, dockY, dockW, dockH;
	protected int tabDockX, tabDockY, tabDockW, tabDockH;
	protected boolean hasSidebarTabs = true;
	protected int toolbarLeftX;

	private final long openAnimStartMs = System.currentTimeMillis();
	private int prevTabIndicatorX = -1;
	private int targetTabIndicatorX = -1;
	private int prevTabIndicatorY = -1;
	private int targetTabIndicatorY = -1;
	private int activeTabWidth = 40;
	private int activeTabHeight = 18;
	private long tabSwitchMs = 0L;

	protected TabbedStudioScreen(Screen parent, String windowTitle, String initialTabId) {
		super(Component.literal(windowTitle));
		this.parent = parent;
		this.windowTitle = windowTitle;
		this.activeTabId = initialTabId;
	}

	protected abstract List<TabEntry> collectVisibleTabs();

	protected boolean hasSideDock() {
		return false;
	}

	protected int addCustomToolbarButtons(int rightEdgeX, int tbY) {
		return rightEdgeX;
	}

	protected void addSideDockWidgets(int dockX, int dockY, int dockW, int dockH) {
	}

	protected void renderSideDock(GuiGraphicsExtractor g, Font font, int mouseX, int mouseY) {
	}

	protected String headerBadgeLabel() {
		return "";
	}

	protected int headerBadgeColor() {
		return StudioThemeConfig.get().getAccentRgb(0.5f);
	}

	public void showStatus(String message, boolean error) {
		this.statusMessage = message == null ? "" : message;
		this.statusError = error;
		this.statusTimestamp = System.currentTimeMillis();
	}

	public void switchTab(String tabId) {
		if (tabId != null && !tabId.equals(activeTabId)) {
			this.prevTabIndicatorX = this.targetTabIndicatorX;
			this.prevTabIndicatorY = this.targetTabIndicatorY;
			this.tabSwitchMs = System.currentTimeMillis();
			this.activeTabId = tabId;
			rebuildWidgets();
		}
	}

	public String getActiveTabId() {
		return activeTabId;
	}

	@Override
	protected void init() {
		clearWidgets();

		StudioThemeConfig cfg = StudioThemeConfig.get();
		StudioThemeConfig.GuiSize gs = cfg.guiSize;
		StudioThemeConfig.UiTheme theme = cfg.uiTheme == null ? StudioThemeConfig.UiTheme.DARK_STUDIO : cfg.uiTheme;

		viewport.update(width, height, gs);
		panelW = viewport.panelW();
		panelH = viewport.panelH();
		panelX = viewport.panelX();
		panelY = viewport.panelY();

		headerH = 30;
		int innerY = panelY + headerH + 6;
		int innerH = panelH - headerH - footerH - 12;

		boolean showDock = hasSideDock();
		dockW = showDock ? Math.clamp(panelW / 4 - 4, Math.min(112, panelW / 4), 198) : 0;
		// Unified Dark Studio layout across all themes (themes only change button/panel textures & styles)
		hasSidebarTabs = true;
		tabDockX = 0;
		tabDockY = 0;
		tabDockW = 0;
		tabDockH = 0;

		sidebarW = Math.clamp(panelW / 7 + 4, Math.min(84, panelW / 5), 130);
		sidebarX = panelX + 8;
		dockX = panelX + panelW - dockW - 8;
		dockY = innerY;
		dockH = innerH;
		contentX = sidebarX + sidebarW + 10;
		contentW = showDock ? (dockX - contentX - 10) : (panelX + panelW - 12 - contentX);
		contentY = innerY + 20;
		contentH = innerH - 22;

		// Top Toolbar Buttons
		int bx = panelX + panelW - 8;
		int tbY = panelY + (headerH - 18) / 2;
		bx -= 22;
		addRenderableWidget(new StudioButton(bx, tbY, 22, 18, "X", StudioButton.Variant.DANGER, b -> onClose())
				.setTooltipText("Close"));

		bx = addCustomToolbarButtons(bx, tbY);

		bx -= 60;
		addRenderableWidget(new StudioButton(bx, tbY, 56, 18, gs.label(), StudioButton.Variant.CHIP, b -> {
			StudioThemeConfig c = StudioThemeConfig.get();
			c.guiSize = c.guiSize.next();
			StudioThemeConfig.save();
			showStatus("Studio Scale: " + c.guiSize.label(), false);
			rebuildWidgets();
		}).setTooltipText("Cycle Studio Window Scale (Compact / Normal / Large / Max)"));

		bx -= 76;
		addRenderableWidget(new StudioButton(bx, tbY, 72, 18, theme.shortLabel(), StudioButton.Variant.CHIP, b -> {
			StudioThemeConfig c = StudioThemeConfig.get();
			c.applyUiTheme(c.uiTheme.next(), false);
			showStatus("Theme: " + c.uiTheme.label(), false);
			rebuildWidgets();
		}).setTooltipText("Cycle Theme Style & Palette"));
		toolbarLeftX = bx;

		List<TabEntry> visibleTabs = collectVisibleTabs();
		TabEntry activeEntry = resolveActiveEntry(visibleTabs);

		if (hasSidebarTabs && !visibleTabs.isEmpty()) {
			int availSidebarH = (panelY + panelH - footerH - 30) - innerY;
			int tabStep = Math.min(22, Math.max(17, availSidebarH / visibleTabs.size()));
			int tabH = Math.max(15, tabStep - 2);
			activeTabHeight = tabH;
			activeTabWidth = sidebarW;
			int ty = innerY;
			for (TabEntry entry : visibleTabs) {
				StudioButton tb = new StudioButton(sidebarX, ty, sidebarW, tabH, entry.title(), StudioButton.Variant.CHIP, b -> switchTab(entry.id()));
				if (activeEntry != null && entry.id().equals(activeEntry.id())) {
					tb.setSelected(true);
					if (targetTabIndicatorY < 0) prevTabIndicatorY = ty;
					if (targetTabIndicatorX < 0) prevTabIndicatorX = sidebarX;
					targetTabIndicatorX = sidebarX;
					targetTabIndicatorY = ty;
				}
				addRenderableWidget(tb);
				ty += tabStep;
			}
		} else if (!visibleTabs.isEmpty()) {
			int row1Count = (visibleTabs.size() + 1) / 2;
			int row2Count = visibleTabs.size() - row1Count;
			int padX = 3;
			int padY = 2;
			int rowGap = 2;
			int rowH = row2Count == 0 ? (tabDockH - padY * 2) : Math.max(14, (tabDockH - padY * 2 - rowGap) / 2);
			activeTabHeight = rowH;
			for (int i = 0; i < visibleTabs.size(); i++) {
				TabEntry entry = visibleTabs.get(i);
				boolean row2 = row2Count > 0 && i >= row1Count;
				int countInRow = row2 ? row2Count : row1Count;
				int idxInRow = row2 ? (i - row1Count) : i;
				int rowAvailW = tabDockW - padX * 2;
				int gapX = 3;
				int btnW = Math.max(24, (rowAvailW - gapX * (countInRow - 1)) / countInRow);
				int bxTab = tabDockX + padX + idxInRow * (btnW + gapX);
				if (idxInRow == countInRow - 1) {
					btnW = Math.max(btnW, (tabDockX + tabDockW - padX) - bxTab);
				}
				int byTab = tabDockY + padY + (row2 ? rowH + rowGap : 0);
				StudioButton tb = new StudioButton(bxTab, byTab, btnW, rowH, entry.title(), StudioButton.Variant.CHIP, b -> switchTab(entry.id()));
				if (activeEntry != null && entry.id().equals(activeEntry.id())) {
					tb.setSelected(true);
					if (targetTabIndicatorY < 0) prevTabIndicatorY = byTab;
					if (targetTabIndicatorX < 0) prevTabIndicatorX = bxTab;
					targetTabIndicatorX = bxTab;
					targetTabIndicatorY = byTab;
					activeTabWidth = btnW;
				}
				addRenderableWidget(tb);
			}
		}

		if (showDock) {
			addSideDockWidgets(dockX, dockY, dockW, dockH);
		}
		if (activeEntry != null && activeEntry.tab() != null) {
			activeEntry.tab().init(contentX, contentY, contentW, contentH, font, this::addRenderableWidget);
		}
	}

	private TabEntry resolveActiveEntry(List<TabEntry> visibleTabs) {
		if (visibleTabs.isEmpty()) return null;
		for (TabEntry e : visibleTabs) {
			if (e.id().equals(activeTabId)) return e;
		}
		activeTabId = visibleTabs.getFirst().id();
		return visibleTabs.getFirst();
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		long now = System.currentTimeMillis();
		float openRaw = Math.clamp((now - openAnimStartMs) / 220.0f, 0.0f, 1.0f);
		float openT = StudioThemeRenderer.animEnabled() ? StudioAnimFx.easeOutCubic(openRaw) : 1.0f;
		float openScaleT = StudioThemeRenderer.animEnabled() ? StudioAnimFx.easeOutBack(openRaw) : 1.0f;
		StudioAnimFx.drawScreenBackdrop(g, width, height, openT);

		float yOffset = (1.0f - openT) * 10.0f;
		float microScale = 0.965f + 0.035f * openScaleT;
		int vMouseX = viewport.toVirtualIntX(mouseX);
		int vMouseY = viewport.toVirtualIntY(mouseY);

		g.pose().pushMatrix();
		g.pose().scale(viewport.scale(), viewport.scale());
		if (yOffset > 0.05f || Math.abs(microScale - 1.0f) > 0.002f) {
			float cx = panelX + panelW * 0.5f;
			float cy = panelY + panelH * 0.5f;
			g.pose().translate(cx, cy + yOffset);
			g.pose().scale(microScale, microScale);
			g.pose().translate(-cx, -cy);
		}

		StudioThemeConfig cfg = StudioThemeConfig.get();
		int bg = cfg.getPanelBgArgb();
		int cardBg = cfg.getCardBgArgb();

		StudioThemeRenderer.drawWindowFrame(g, panelX, panelY, panelW, panelH, bg);
		StudioThemeRenderer.drawAmbientEffects(g, panelX, panelY, panelW, panelH);

		StudioThemeRenderer.drawHeaderPlate(
				g, font, panelX, panelY, panelW, headerH,
				windowTitle, headerBadgeLabel(), headerBadgeColor(), toolbarLeftX
		);

		if (!hasSidebarTabs && tabDockW > 0) {
			StudioThemeRenderer.drawPanel(g, tabDockX, tabDockY, tabDockW, tabDockH,
					StudioThemeRenderer.headerBg(), StudioThemeRenderer.borderSubtle());
			if (targetTabIndicatorX >= 0 && targetTabIndicatorY >= 0) {
				int curIndX = targetTabIndicatorX;
				int curIndY = targetTabIndicatorY;
				if (StudioThemeRenderer.animEnabled() && prevTabIndicatorX >= 0 && prevTabIndicatorY >= 0 && now - tabSwitchMs < 180L) {
					float slideT = StudioAnimFx.easeOutExpo((now - tabSwitchMs) / 180.0f);
					if (prevTabIndicatorY == targetTabIndicatorY) {
						curIndX = Math.round(prevTabIndicatorX + (targetTabIndicatorX - prevTabIndicatorX) * slideT);
					}
				}
				StudioAnimFx.drawSoftGlow(g, curIndX + 2, curIndY + activeTabHeight, activeTabWidth - 4, 2, cfg.getAccentRgb(0.5f), 90, 1);
				StudioThemeRenderer.drawAccentBarHorizontal(g, curIndX + 2, curIndY + activeTabHeight, activeTabWidth - 4, 2, 250);
			}
		} else if (targetTabIndicatorY >= 0) {
			int curIndY = targetTabIndicatorY;
			if (StudioThemeRenderer.animEnabled() && prevTabIndicatorY >= 0 && now - tabSwitchMs < 180L) {
				float slideT = StudioAnimFx.easeOutExpo((now - tabSwitchMs) / 180.0f);
				curIndY = Math.round(prevTabIndicatorY + (targetTabIndicatorY - prevTabIndicatorY) * slideT);
			}
			StudioAnimFx.drawSoftGlow(g, sidebarX - 4, curIndY + 1, 2, activeTabHeight - 2, cfg.getAccentRgb(0.5f), 95, 1);
			g.fill(sidebarX - 4, curIndY + 1, sidebarX - 2, curIndY + activeTabHeight - 1, cfg.getAccentArgb(0.5f, 255));
		}

		TabEntry activeEntry = resolveActiveEntry(collectVisibleTabs());
		String headerText = activeEntry == null ? windowTitle
				: (activeEntry.subtitle().isBlank() ? activeEntry.title() : activeEntry.title() + " — " + activeEntry.subtitle());
		StudioThemeRenderer.drawPanel(g, contentX - 4, contentY - 22, contentW + 8, contentH + 26, cardBg, StudioThemeRenderer.borderSubtle());
		StudioThemeRenderer.drawSectionHeader(g, font, headerText, contentX, contentY - 17, contentW);
		if (StudioThemeRenderer.animEnabled() && tabSwitchMs > 0L && now - tabSwitchMs < 220L) {
			float flashT = (now - tabSwitchMs) / 220.0f;
			int flashA = Math.round((1.0f - flashT) * 75.0f);
			StudioThemeRenderer.drawAccentBarHorizontal(g, contentX - 3, contentY - 21, contentW + 6, 2, flashA);
		}

		if (hasSideDock()) {
			StudioThemeRenderer.drawPanel(g, dockX, dockY, dockW, dockH, cardBg, StudioThemeRenderer.borderSubtle());
			renderSideDock(g, font, vMouseX, vMouseY);
		}

		int footerY = panelY + panelH - footerH;
		StudioAnimFx.drawAnimatedFooterBar(g, font, panelX + 2, footerY, panelW - 4, footerH - 2, statusMessage, statusError, statusTimestamp);

		super.extractRenderState(g, vMouseX, vMouseY, partialTick);

		if (activeEntry != null && activeEntry.tab() != null) {
			activeEntry.tab().renderOverlay(g, font, vMouseX, vMouseY);
		}

		g.pose().popMatrix();
		ScreenColorSampler.renderOverlay(g, font, width, height, mouseX, mouseY);
	}

	@Override
	public void tick() {
		super.tick();
		TabEntry activeEntry = resolveActiveEntry(collectVisibleTabs());
		if (activeEntry != null && activeEntry.tab() != null) {
			activeEntry.tab().tick();
		}
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (ScreenColorSampler.handleMouseClick(event, width, height)) {
			return true;
		}
		MouseButtonEvent vEvent = viewport.toVirtualEvent(event);
		TabEntry activeEntry = resolveActiveEntry(collectVisibleTabs());
		if (activeEntry != null && activeEntry.tab() != null && activeEntry.tab().onMouseClickedOverlay(vEvent, doubleClick)) {
			return true;
		}
		return super.mouseClicked(vEvent, doubleClick);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
		MouseButtonEvent vEvent = viewport.toVirtualEvent(event);
		double vDragX = viewport.toVirtualDelta(dragX);
		double vDragY = viewport.toVirtualDelta(dragY);
		TabEntry activeEntry = resolveActiveEntry(collectVisibleTabs());
		if (activeEntry != null && activeEntry.tab() != null && activeEntry.tab().onMouseDragged(vEvent, vDragX, vDragY)) {
			return true;
		}
		return super.mouseDragged(vEvent, vDragX, vDragY);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		MouseButtonEvent vEvent = viewport.toVirtualEvent(event);
		TabEntry activeEntry = resolveActiveEntry(collectVisibleTabs());
		if (activeEntry != null && activeEntry.tab() != null && activeEntry.tab().onMouseReleased(vEvent)) {
			return true;
		}
		return super.mouseReleased(vEvent);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		return super.mouseScrolled(viewport.toVirtualX(mouseX), viewport.toVirtualY(mouseY), scrollX, scrollY);
	}

	@Override
	public void mouseMoved(double mouseX, double mouseY) {
		super.mouseMoved(viewport.toVirtualX(mouseX), viewport.toVirtualY(mouseY));
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (ScreenColorSampler.handleKeyPressed(event)) {
			return true;
		}
		TabEntry activeEntry = resolveActiveEntry(collectVisibleTabs());
		if (activeEntry != null && activeEntry.tab() != null && activeEntry.tab().onKeyPressed(event)) {
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void onClose() {
		ScreenColorSampler.cancel();
		minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
