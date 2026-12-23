package com.mopo.essentials.client.feature.cratestudio;

import com.mojang.blaze3d.platform.InputConstants;
import com.mopo.essentials.client.feature.cratestudio.CrateStudioModels.AnimationData;
import com.mopo.essentials.client.feature.cratestudio.CrateStudioModels.CrateData;
import com.mopo.essentials.client.feature.cratestudio.CrateStudioModels.EffectData;
import com.mopo.essentials.client.feature.cratestudio.CrateStudioModels.ModelData;
import com.mopo.fabriclib.client.config.StudioThemeConfig;
import com.mopo.fabriclib.client.gui.StudioThemeRenderer;
import com.mopo.fabriclib.client.gui.TabbedStudioScreen;
import com.mopo.fabriclib.client.gui.ThemeCustomizerTab;
import com.mopo.fabriclib.client.gui.widget.StudioButton;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * MopoEssentials Crate Studio Screen.
 * Always keeps the main "Crates" tab visible so you can switch crates at any time;
 * reveals all crate-specific editing tabs once a crate is selected.
 *
 * <p>All editing is client-side: data loads once on open (or when pressing Reload),
 * pushes to the server only when Save is clicked, and closing with unsaved changes
 * prompts Save / Save Locally / Discard.</p>
 */
public class CrateStudioScreen extends TabbedStudioScreen {
	private final CrateStudioState state = new CrateStudioState();
	private final CratesBrowserTab browserTab;
	private final CrateOverviewTab overviewTab;
	private final CrateRewardsTab rewardsTab;
	private final ModelStudioTab modelTab;
	private final EffectStudioTab effectTab;
	private final AnimationStudioTab animationTab;
	private final ThemeCustomizerTab themeTab;

	private boolean initialLoadTriggered = false;
	private boolean showingClosePrompt = false;
	private final List<StudioButton> promptButtons = new ArrayList<>();
	private int dialogX, dialogY, dialogW, dialogH;

	public CrateStudioScreen(Screen parent) {
		super(parent, "Mopo Crate Studio", "crates");
		this.browserTab = new CratesBrowserTab(state, this::switchTab, this::rebuildWidgets, this::reloadFromServer, this::showStatus);
		this.overviewTab = new CrateOverviewTab(state, this::switchTab, this::rebuildWidgets, this::saveAllToServer, this::showStatus);
		this.rewardsTab = new CrateRewardsTab(state, this::rebuildWidgets, this::saveAllToServer, this::showStatus);
		this.modelTab = new ModelStudioTab(state, this::rebuildWidgets, this::saveAllToServer, this::showStatus);
		this.effectTab = new EffectStudioTab(state, this::rebuildWidgets, this::saveAllToServer, this::showStatus);
		this.animationTab = new AnimationStudioTab(state, this::rebuildWidgets, this::saveAllToServer, this::showStatus);
		this.themeTab = new ThemeCustomizerTab(this::rebuildWidgets, this::showStatus);
	}

	@Override
	protected void init() {
		CrateStudioBridgeClient.bind(
				state,
				this::rebuildWidgets,
				crate -> {
					state.selectedCrate = crate;
					rebuildWidgets();
				},
				model -> {
					state.activeModel = model;
					state.selectedPartIndex = 0;
					rebuildWidgets();
				},
				effect -> {
					state.activeEffect = effect;
					state.selectedLayerIndex = 0;
					state.selectedSoundIndex = 0;
					rebuildWidgets();
				},
				anim -> {
					state.activeAnimation = anim;
					state.selectedKeyframeIndex = 0;
					rebuildWidgets();
				},
				this::showStatus
		);
		if (!initialLoadTriggered) {
			initialLoadTriggered = true;
			CrateStudioStorage.DraftSnapshot drafts = CrateStudioStorage.loadDrafts();
			boolean restored = state.applyDraftSnapshot(drafts);
			boolean sent = CrateStudioBridgeClient.requestListAll(true);
			if (restored) {
				showStatus(sent ? "Restored local draft changes. Loading server list..." : "Restored local draft changes.", false);
			}
		}
		super.init();
		if (showingClosePrompt) {
			buildClosePrompt();
		} else {
			promptButtons.clear();
		}
	}

	private void buildClosePrompt() {
		promptButtons.clear();
		dialogW = 320;
		dialogH = 112;
		dialogX = panelX + (panelW - dialogW) / 2;
		dialogY = panelY + (panelH - dialogH) / 2;

		int pad = 12;
		int gap = 6;
		int btnY = dialogY + dialogH - 30;
		int btnH = 20;
		int saveW = 68;
		int localW = 86;
		int discardW = 68;
		int cancelW = 60;
		int totalW = saveW + localW + discardW + cancelW + gap * 3;
		int bx = dialogX + (dialogW - totalW) / 2;

		promptButtons.add(new StudioButton(bx, btnY, saveW, btnH, "Save", StudioButton.Variant.PRIMARY, b -> {
			if (saveAllToServer()) {
				forceClose();
			} else {
				showingClosePrompt = false;
				rebuildWidgets();
			}
		}));
		bx += saveW + gap;
		promptButtons.add(new StudioButton(bx, btnY, localW, btnH, "Save Locally", StudioButton.Variant.DEFAULT, b -> {
			saveLocally();
			forceClose();
		}));
		bx += localW + gap;
		promptButtons.add(new StudioButton(bx, btnY, discardW, btnH, "Discard", StudioButton.Variant.DANGER, b -> {
			discardChanges();
			forceClose();
		}));
		bx += discardW + gap;
		promptButtons.add(new StudioButton(bx, btnY, cancelW, btnH, "Cancel", StudioButton.Variant.GHOST, b -> {
			showingClosePrompt = false;
			rebuildWidgets();
		}));
	}

	@Override
	protected List<TabEntry> collectVisibleTabs() {
		List<TabEntry> tabs = new ArrayList<>();
		tabs.add(new TabEntry("crates", "Crates", "Browse & Switch Crates", browserTab));
		if (state.selectedCrate != null) {
			tabs.add(new TabEntry("overview", "Crate Setup", "Editing: " + state.selectedCrate.id, overviewTab));
			tabs.add(new TabEntry("rewards", "Rewards", "Loot Table & Weights", rewardsTab));
		}
		tabs.add(new TabEntry("model", "Model Studio", "Display Entity 3D Builder", modelTab));
		tabs.add(new TabEntry("effects", "Effect Studio", "Particles & Sounds", effectTab));
		tabs.add(new TabEntry("animation", "Anim Studio", "Keyframe Timeline", animationTab));
		tabs.add(new TabEntry("themes", "Themes", "Studio Colors & Styles", themeTab));
		return tabs;
	}

	@Override
	protected int addCustomToolbarButtons(int rightEdgeX, int tbY) {
		int bx = rightEdgeX - 52;
		addRenderableWidget(new StudioButton(bx, tbY, 48, 18, "Reload", StudioButton.Variant.CHIP, b -> reloadFromServer())
				.setTooltipText("Reload fresh data from MopoCrates server"));

		bx -= 56;
		String saveLabel = state.hasUnsavedChanges() ? "Save*" : "Save";
		addRenderableWidget(new StudioButton(bx, tbY, 52, 18, saveLabel, StudioButton.Variant.PRIMARY, b -> saveAllToServer())
				.setTooltipText("Save all changes to MopoCrates server"));
		return bx;
	}

	private boolean saveAllToServer() {
		if (!state.hasUnsavedChanges()) {
			showStatus("No unsaved changes.", false);
			return true;
		}
		if (!CrateStudioBridgeClient.isConnected()) {
			CrateStudioStorage.saveDrafts(state);
			showStatus("Bridge not connected — saved changes locally instead.", true);
			return false;
		}

		for (String id : state.deletedCrates) {
			CrateStudioBridgeClient.deleteCrate(id);
		}
		for (String id : state.deletedModels) {
			CrateStudioBridgeClient.deleteModel(id);
		}
		for (String id : state.deletedEffects) {
			CrateStudioBridgeClient.deleteEffect(id);
		}
		for (String id : state.deletedAnimations) {
			CrateStudioBridgeClient.deleteAnimation(id);
		}
		for (String id : state.dirtyCrates) {
			CrateData c = state.cratesById.get(id);
			if (c != null) CrateStudioBridgeClient.saveCrate(c);
		}
		for (String id : state.dirtyModels) {
			ModelData m = state.modelsById.get(id);
			if (m != null) CrateStudioBridgeClient.saveModel(m);
		}
		for (String id : state.dirtyEffects) {
			EffectData e = state.effectsById.get(id);
			if (e != null) CrateStudioBridgeClient.saveEffect(e);
		}
		for (String id : state.dirtyAnimations) {
			AnimationData a = state.animationsById.get(id);
			if (a != null) CrateStudioBridgeClient.saveAnimation(a);
		}

		String summary = state.unsavedSummary();
		state.clearDirtyFlags();
		CrateStudioStorage.clearDrafts();
		showStatus("Saved to server (" + summary + ")!", false);
		rebuildWidgets();
		return true;
	}

	private void saveLocally() {
		CrateStudioStorage.saveDrafts(state);
		showStatus("Saved local draft (" + state.unsavedSummary() + ").", false);
	}

	private void discardChanges() {
		CrateStudioStorage.clearDrafts();
		state.clearDirtyFlags();
		showStatus("Discarded unsaved changes.", false);
	}

	private void reloadFromServer() {
		CrateStudioBridgeClient.clearInFlight();
		CrateStudioStorage.clearDrafts();
		state.clearAllCachesForReload();
		boolean sent = CrateStudioBridgeClient.requestListAll(true);
		showStatus(sent ? "Reloading data from MopoCrates server..." : "MopoCrates bridge not connected (local mode).", !sent);
		rebuildWidgets();
	}

	private void forceClose() {
		CrateStudioBridgeClient.unbind();
		super.onClose();
	}

	@Override
	public void onClose() {
		if (showingClosePrompt) {
			showingClosePrompt = false;
			rebuildWidgets();
			return;
		}
		if (state.hasUnsavedChanges()) {
			showingClosePrompt = true;
			rebuildWidgets();
			return;
		}
		forceClose();
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		if (showingClosePrompt) {
			super.extractRenderState(g, -1000, -1000, partialTick);
			g.fill(0, 0, width, height, 0xAA000000);

			int vMouseX = viewport.toVirtualIntX(mouseX);
			int vMouseY = viewport.toVirtualIntY(mouseY);
			g.pose().pushMatrix();
			g.pose().scale(viewport.scale(), viewport.scale());

			StudioThemeConfig cfg = StudioThemeConfig.get();
			int cardBg = 0xFF000000 | (cfg.getPanelBgArgb() & 0x00FFFFFF);
			StudioThemeRenderer.drawPanel(g, dialogX, dialogY, dialogW, dialogH, cardBg, StudioThemeRenderer.borderSubtle());
			g.text(font, "Unsaved Changes", dialogX + 12, dialogY + 12, StudioThemeRenderer.textPrimary(), false);
			g.text(font, "Pending: " + state.unsavedSummary(), dialogX + 12, dialogY + 28,
					StudioThemeConfig.get().getAccentRgb(0.5f), false);
			g.text(font, "Save pushes changes to the server.", dialogX + 12, dialogY + 44, StudioThemeRenderer.textMuted(), false);
			g.text(font, "Save Locally keeps them in the editor.", dialogX + 12, dialogY + 56, StudioThemeRenderer.textMuted(), false);

			for (StudioButton btn : promptButtons) {
				btn.extractRenderState(g, vMouseX, vMouseY, partialTick);
			}
			g.pose().popMatrix();
			return;
		}
		super.extractRenderState(g, mouseX, mouseY, partialTick);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (showingClosePrompt) {
			MouseButtonEvent vEvent = viewport.toVirtualEvent(event);
			for (StudioButton btn : promptButtons) {
				if (btn.mouseClicked(vEvent, doubleClick)) return true;
			}
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
		if (showingClosePrompt) return true;
		return super.mouseDragged(event, dragX, dragY);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (showingClosePrompt) return true;
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (showingClosePrompt) return true;
		double vx = viewport.toVirtualX(mouseX);
		double vy = viewport.toVirtualY(mouseY);
		String activeTab = getActiveTabId();
		if ("model".equals(activeTab)
				&& !modelTab.isModalOpen()
				&& modelTab.onMouseScrolled(vx, vy, scrollY)) {
			return true;
		}
		if ("effects".equals(activeTab)
				&& !effectTab.isModalOpen()
				&& effectTab.onMouseScrolled(vx, vy, scrollY)) {
			return true;
		}
		if ("animation".equals(activeTab)
				&& !animationTab.isModalOpen()
				&& animationTab.onMouseScrolled(vx, vy, scrollY)) {
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (showingClosePrompt) {
			if (event.key() == InputConstants.KEY_ESCAPE) {
				showingClosePrompt = false;
				rebuildWidgets();
			}
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	protected String headerBadgeLabel() {
		return CrateStudioBridgeClient.isConnected() ? "MopoCrates Bridge" : "Local Studio";
	}

	@Override
	protected int headerBadgeColor() {
		return CrateStudioBridgeClient.isConnected()
				? 0x5EE88A
				: StudioThemeConfig.get().getAccentRgb(0.5f);
	}
}
