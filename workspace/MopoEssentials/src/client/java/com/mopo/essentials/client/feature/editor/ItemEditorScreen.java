package com.mopo.essentials.client.feature.editor;

import com.mopo.essentials.client.feature.armorset.ArmorSetTab;
import com.mopo.essentials.client.feature.headeditor.HeadEditorTab;
import com.mopo.essentials.client.feature.itemtabs.AttributesTab;
import com.mopo.essentials.client.feature.itemtabs.EnchantmentsTab;
import com.mopo.essentials.client.feature.itemtabs.NameLoreTab;
import com.mopo.essentials.client.feature.itemtabs.OverviewTab;
import com.mopo.essentials.client.feature.itemtabs.PresetsTab;
import com.mopo.essentials.client.feature.itemtabs.RawComponentsTab;
import com.mopo.essentials.client.feature.itemtabs.VisualsTab;
import com.mopo.essentials.client.feature.rgb.RgbStudioTab;
import com.mopo.essentials.client.feature.settings.ThemeBridgeTab;
import com.mopo.essentials.client.feature.vault.VaultScreen;
import com.mopo.essentials.client.net.ItemSyncService;
import com.mopo.fabriclib.client.config.StudioThemeConfig;
import com.mopo.fabriclib.client.gui.ScreenColorSampler;
import com.mopo.fabriclib.client.gui.StudioAnimFx;
import com.mopo.fabriclib.client.gui.StudioThemeRenderer;
import com.mopo.fabriclib.client.gui.StudioViewport;
import com.mopo.fabriclib.client.gui.widget.StudioButton;
import com.mopo.fabriclib.client.head.HeadDatabaseService;
import com.mopo.fabriclib.client.text.GradientEngine;
import com.mopo.fabriclib.client.util.SafeItemRenderHelper;
import com.mopo.fabriclib.util.ItemSnbtHelper;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

public class ItemEditorScreen extends Screen implements EditorContext {
	private final Screen parent;
	private final EditorSessionState session = new EditorSessionState();

	private EditorTab activeTab;
	private final Map<EditorTab, AbstractEditorTab> tabs = new EnumMap<>(EditorTab.class);

	private final StudioViewport viewport = new StudioViewport();
	private int panelX, panelY, panelW, panelH;
	private int headerH = 30;
	private int sidebarX, sidebarW;
	private int contentX, contentY, contentW, contentH;
	private int previewX, previewY, previewW, previewH;
	private int tabDockX, tabDockY, tabDockW, tabDockH;
	private boolean hasSidebarTabs = true;
	private boolean previewSlotInsideDock = false;
	private int toolbarLeftX;

	private final long openAnimStartMs = System.currentTimeMillis();
	private long itemMutatedMs = 0L;
	private long applySuccessMs = 0L;
	private float previewHoverAnim = 0.0f;
	private long lastRenderMs = 0L;
	private int prevTabIndicatorX = -1;
	private int targetTabIndicatorX = -1;
	private int prevTabIndicatorY = -1;
	private int targetTabIndicatorY = -1;
	private int activeTabWidth = 40;
	private int activeTabHeight = 18;
	private long tabSwitchMs = 0L;

	public ItemEditorScreen(Screen parent, EditorTab initialTab) {
		this(parent, initialTab, null);
	}

	public ItemEditorScreen(Screen parent, EditorTab initialTab, ItemStack initialStack) {
		super(Component.literal("Mopo Essentials"));
		this.parent = parent;
		this.activeTab = initialTab == null ? EditorTab.OVERVIEW : initialTab;

		if (initialStack != null && !initialStack.isEmpty()) {
			session.setOriginalStack(initialStack.copy());
			session.setWorkingStackDirect(initialStack.copy());
			session.setRgbDraftText(session.getWorkingStack().getHoverName().getString());
		} else {
			loadSlotItem(EditorSessionState.TargetSlot.MAINHAND, false);
		}
		loadEquippedArmorSet();

		tabs.put(EditorTab.OVERVIEW, new OverviewTab(this));
		tabs.put(EditorTab.NAME_LORE, new NameLoreTab(this));
		tabs.put(EditorTab.RGB_STUDIO, new RgbStudioTab(this));
		tabs.put(EditorTab.ENCHANTMENTS, new EnchantmentsTab(this));
		tabs.put(EditorTab.ATTRIBUTES, new AttributesTab(this));
		tabs.put(EditorTab.VISUALS, new VisualsTab(this));
		tabs.put(EditorTab.HEAD_EDITOR, new HeadEditorTab(this));
		tabs.put(EditorTab.RAW_COMPONENTS, new RawComponentsTab(this));
		tabs.put(EditorTab.ARMOR_SET, new ArmorSetTab(this));
		tabs.put(EditorTab.PRESETS, new PresetsTab(this));
		tabs.put(EditorTab.THEME_BRIDGE, new ThemeBridgeTab(this));
	}

	private void loadSlotItem(EditorSessionState.TargetSlot slot, boolean clearHistory) {
		session.loadSlotItem(slot, clearHistory);
		this.itemMutatedMs = System.currentTimeMillis();
		if (activeTab == EditorTab.HEAD_EDITOR && !session.getWorkingStack().is(Items.PLAYER_HEAD)) {
			activeTab = EditorTab.OVERVIEW;
		} else if (tabs.get(EditorTab.HEAD_EDITOR) instanceof HeadEditorTab headTab) {
			headTab.resetForNewItem();
		}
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
		int footerH = 18;
		int innerY = panelY + headerH + 6;
		int innerH = panelH - headerH - footerH - 12;

		previewW = Math.clamp(panelW / 4 - 4, Math.min(110, panelW / 4), 198);
		hasSidebarTabs = true;
		previewSlotInsideDock = false;
		tabDockX = 0;
		tabDockY = 0;
		tabDockW = 0;
		tabDockH = 0;

		sidebarW = Math.clamp(panelW / 7 + 4, Math.min(82, panelW / 5), 130);
		sidebarX = panelX + 8;
		previewX = panelX + panelW - previewW - 8;
		previewY = innerY;
		previewH = innerH;
		contentX = sidebarX + sidebarW + 10;
		contentW = previewX - contentX - 10;
		contentY = innerY + 20;
		contentH = innerH - 22;

		boolean ultraCompactTb = panelW < 470;
		boolean compactTb = panelW < 560;
		int tbGap = ultraCompactTb ? 2 : (compactTb ? 3 : 4);
		int closeW = ultraCompactTb ? 18 : 22;
		int applyW = ultraCompactTb ? 36 : (compactTb ? 44 : 52);
		int giveW = ultraCompactTb ? 42 : (compactTb ? 54 : 66);
		int resetW = ultraCompactTb ? 32 : (compactTb ? 38 : 42);
		int redoW = ultraCompactTb ? 30 : (compactTb ? 34 : 40);
		int undoW = ultraCompactTb ? 30 : (compactTb ? 34 : 40);
		int sizeW = ultraCompactTb ? 38 : (compactTb ? 46 : 56);
		int themeW = ultraCompactTb ? 48 : (compactTb ? 60 : 72);

		int bx = panelX + panelW - 8;
		int tbY = panelY + (headerH - 18) / 2;
		bx -= closeW;
		addRenderableWidget(new StudioButton(bx, tbY, closeW, 18, "X", StudioButton.Variant.DANGER, b -> onClose())
				.setTooltipText("Close Editor"));

		bx -= (applyW + tbGap);
		addRenderableWidget(new StudioButton(bx, tbY, applyW, 18, "Apply", StudioButton.Variant.PRIMARY, b -> applyEdits()));

		bx -= (giveW + tbGap);
		addRenderableWidget(new StudioButton(bx, tbY, giveW, 18, ultraCompactTb ? "/give" : "Copy /give", StudioButton.Variant.DEFAULT, b -> {
			String cmd = ItemSnbtHelper.buildGiveCommand(session.getWorkingStack(), registries());
			minecraft.keyboardHandler.setClipboard(cmd);
			showStatus("Copied /give command to clipboard!", false);
		}).setTooltipText("Copy /give Command to Clipboard"));

		bx -= (resetW + tbGap);
		addRenderableWidget(new StudioButton(bx, tbY, resetW, 18, "Reset", StudioButton.Variant.DEFAULT, b -> {
			replaceStack(session.getOriginalStack().copy(), true);
			showStatus("Reset item to original state.", false);
			rebuildActiveTab();
		}));

		bx -= (redoW + tbGap);
		StudioButton redoBtn = new StudioButton(bx, tbY, redoW, 18, "Redo", StudioButton.Variant.DEFAULT, b -> redo());
		redoBtn.active = session.canRedo();
		addRenderableWidget(redoBtn);

		bx -= (undoW + tbGap);
		StudioButton undoBtn = new StudioButton(bx, tbY, undoW, 18, "Undo", StudioButton.Variant.DEFAULT, b -> undo());
		undoBtn.active = session.canUndo();
		addRenderableWidget(undoBtn);

		bx -= (sizeW + tbGap);
		addRenderableWidget(new StudioButton(bx, tbY, sizeW, 18, gs.label(), StudioButton.Variant.CHIP, b -> {
			StudioThemeConfig c = StudioThemeConfig.get();
			c.guiSize = c.guiSize.next();
			StudioThemeConfig.save();
			showStatus("Studio Scale: " + c.guiSize.label(), false);
			rebuildWidgets();
		}).setTooltipText("Cycle Studio Window Scale (Compact / Normal / Large / Max)"));

		bx -= (themeW + tbGap);
		addRenderableWidget(new StudioButton(bx, tbY, themeW, 18, theme.shortLabel(), StudioButton.Variant.CHIP, b -> {
			StudioThemeConfig c = StudioThemeConfig.get();
			c.applyUiTheme(c.uiTheme.next(), false);
			showStatus("Style: " + c.uiTheme.label(), false);
			rebuildWidgets();
		}).setTooltipText("Cycle Frame Theme Style (keeps layout & colors)"));

		if (!compactTb) {
			StudioThemeConfig.ButtonStyle btnStyle = cfg.buttonStyle == null ? StudioThemeConfig.ButtonStyle.GLASS : cfg.buttonStyle;
			int btnStyleW = 64;
			bx -= (btnStyleW + tbGap);
			addRenderableWidget(new StudioButton(bx, tbY, btnStyleW, 18, "Btn: " + btnStyle.shortLabel(), StudioButton.Variant.CHIP, b -> {
				StudioThemeConfig c = StudioThemeConfig.get();
				c.buttonStyle = (c.buttonStyle == null ? StudioThemeConfig.ButtonStyle.GLASS : c.buttonStyle).next();
				StudioThemeConfig.save();
				showStatus("Button Design: " + c.buttonStyle.label(), false);
				rebuildWidgets();
			}).setStyleOverride(btnStyle).setTooltipText("Cycle Button Design (" + btnStyle.label() + ")"));
		}
		toolbarLeftX = bx;

		List<EditorTab> visibleTabs = new ArrayList<>();
		boolean isPlayerHead = session.getWorkingStack().is(Items.PLAYER_HEAD);
		for (EditorTab tab : EditorTab.values()) {
			if (tab == EditorTab.HEAD_EDITOR && !isPlayerHead && activeTab != EditorTab.HEAD_EDITOR) {
				continue;
			}
			visibleTabs.add(tab);
		}
		if (hasSidebarTabs) {
			int availSidebarH = (panelY + panelH - footerH - 30) - innerY;
			int tabStep = Math.min(22, Math.max(17, availSidebarH / visibleTabs.size()));
			int tabH = Math.max(15, tabStep - 2);
			activeTabHeight = tabH;
			activeTabWidth = sidebarW;
			int ty = innerY;
			for (EditorTab tab : visibleTabs) {
				StudioButton tb = new StudioButton(sidebarX, ty, sidebarW, tabH, tab.title(), StudioButton.Variant.CHIP, b -> switchTab(tab));
				if (tab == activeTab) {
					tb.setSelected(true);
					if (targetTabIndicatorY < 0) prevTabIndicatorY = ty;
					if (targetTabIndicatorX < 0) prevTabIndicatorX = sidebarX;
					targetTabIndicatorX = sidebarX;
					targetTabIndicatorY = ty;
				}
				addRenderableWidget(tb);
				ty += tabStep;
			}
		} else {
			int row1Count = (visibleTabs.size() + 1) / 2;
			int row2Count = visibleTabs.size() - row1Count;
			int padX = 3;
			int padY = 2;
			int rowGap = 2;
			int rowH = Math.max(14, (tabDockH - padY * 2 - rowGap) / 2);
			activeTabHeight = rowH;
			for (int i = 0; i < visibleTabs.size(); i++) {
				EditorTab tab = visibleTabs.get(i);
				boolean row2 = i >= row1Count;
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
				StudioButton tb = new StudioButton(bxTab, byTab, btnW, rowH, tab.title(), StudioButton.Variant.CHIP, b -> switchTab(tab));
				if (tab == activeTab) {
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

		int slotBtnX = previewSlotInsideDock ? previewX + 6 : sidebarX;
		int slotBtnY = previewSlotInsideDock ? (previewY + previewH - 24) : (panelY + panelH - footerH - 26);
		int slotBtnW = previewSlotInsideDock ? (previewW - 12) : sidebarW;
		int slotBtnH = previewSlotInsideDock ? 18 : 20;
		EditorSessionState.TargetSlot curTarget = session.getTargetSlot();
		addRenderableWidget(new StudioButton(slotBtnX, slotBtnY, slotBtnW, slotBtnH,
				"Slot: " + curTarget.label, StudioButton.Variant.DEFAULT, b -> {
			EditorSessionState.TargetSlot[] slots = EditorSessionState.TargetSlot.values();
			EditorSessionState.TargetSlot next = slots[(curTarget.ordinal() + 1) % slots.length];
			loadSlotItem(next, true);
			showStatus("Loaded item from " + next.label + " slot.", false);
			rebuildWidgets();
		}));

		int vbY = previewY + previewH - 24;
		int vbGap = 4;
		int vbTotalW = previewW - 12;
		int addVaultW = Math.max(46, (vbTotalW - vbGap) / 2);
		int openVaultW = vbTotalW - vbGap - addVaultW;
		addRenderableWidget(new StudioButton(previewX + 6, vbY, addVaultW, 18, "+ Vault", StudioButton.Variant.PRIMARY, b -> {
			ItemStack ws = session.getWorkingStack();
			openVaultInsert(List.of(ws.copy()), ws.getHoverName().getString());
		}).setTooltipText("Add current item to a Vault page"));
		addRenderableWidget(new StudioButton(previewX + 6 + addVaultW + vbGap, vbY, openVaultW, 18,
				previewW < 140 ? "Vault" : "Open Vault", StudioButton.Variant.DEFAULT, b -> openVault())
				.setTooltipText("Open Standalone Item Vault"));

		AbstractEditorTab current = tabs.get(activeTab);
		if (current != null) {
			current.init(contentX, contentY, contentW, contentH, font, this::addRenderableWidget);
		}
	}

	private void applyEdits() {
		int invSlot = session.getTargetSlot().invSlot;
		ItemSyncService.SyncResult result = ItemSyncService.applyItem(minecraft, invSlot, session.getWorkingStack());
		showStatus(result.message(), !result.success());
		if (result.success()) {
			session.setOriginalStack(session.getWorkingStack().copy());
			this.applySuccessMs = System.currentTimeMillis();
		}
	}

	private void undo() {
		if (session.undo()) {
			this.itemMutatedMs = System.currentTimeMillis();
			if (activeTab == EditorTab.HEAD_EDITOR && !session.getWorkingStack().is(Items.PLAYER_HEAD)) {
				activeTab = EditorTab.OVERVIEW;
			}
			showStatus("Undid last change.", false);
			rebuildWidgets();
		}
	}

	private void redo() {
		if (session.redo()) {
			this.itemMutatedMs = System.currentTimeMillis();
			if (activeTab == EditorTab.HEAD_EDITOR && !session.getWorkingStack().is(Items.PLAYER_HEAD)) {
				activeTab = EditorTab.OVERVIEW;
			}
			showStatus("Redid change.", false);
			rebuildWidgets();
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		long now = System.currentTimeMillis();
		float dt = lastRenderMs == 0L ? 0.016f : Math.clamp((now - lastRenderMs) / 1000.0f, 0.001f, 0.08f);
		lastRenderMs = now;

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

		var syncMode = ItemSyncService.getSyncMode(minecraft);
		StudioThemeRenderer.drawHeaderPlate(
				g, font, panelX, panelY, panelW, headerH,
				"Mopo Essentials", syncMode.label(), syncMode.color(), toolbarLeftX
		);

		if (!hasSidebarTabs && tabDockW > 0) {
			StudioThemeRenderer.drawPanel(g, tabDockX, tabDockY, tabDockW, tabDockH,
					StudioThemeRenderer.headerBg(), StudioThemeRenderer.borderSubtle());
			if (targetTabIndicatorX >= 0 && targetTabIndicatorY >= 0) {
				int curIndX = targetTabIndicatorX;
				if (StudioThemeRenderer.animEnabled() && prevTabIndicatorX >= 0 && prevTabIndicatorY >= 0 && now - tabSwitchMs < 180L) {
					float slideT = StudioAnimFx.easeOutExpo((now - tabSwitchMs) / 180.0f);
					if (prevTabIndicatorY == targetTabIndicatorY) {
						curIndX = Math.round(prevTabIndicatorX + (targetTabIndicatorX - prevTabIndicatorX) * slideT);
					}
				}
				StudioAnimFx.drawSoftGlow(g, curIndX + 2, targetTabIndicatorY + activeTabHeight, activeTabWidth - 4, 2, cfg.getAccentRgb(0.5f), 90, 1);
				StudioThemeRenderer.drawAccentBarHorizontal(g, curIndX + 2, targetTabIndicatorY + activeTabHeight, activeTabWidth - 4, 2, 250);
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

		StudioThemeRenderer.drawPanel(g, contentX - 4, contentY - 22, contentW + 8, contentH + 26, cardBg, StudioThemeRenderer.borderSubtle());
		StudioThemeRenderer.drawSectionHeader(g, font, activeTab.title() + " — " + activeTab.subtitle(), contentX, contentY - 17, contentW);
		if (StudioThemeRenderer.animEnabled() && tabSwitchMs > 0L && now - tabSwitchMs < 240L) {
			float flashT = (now - tabSwitchMs) / 240.0f;
			int flashA = Math.round((1.0f - flashT) * 80.0f);
			StudioThemeRenderer.drawAccentBarHorizontal(g, contentX - 3, contentY - 21, contentW + 6, 2, flashA);
		}

		StudioThemeRenderer.drawPanel(g, previewX, previewY, previewW, previewH, cardBg, StudioThemeRenderer.borderSubtle());
		StudioThemeRenderer.drawSectionHeader(g, font, "Live Preview", previewX + 6, previewY + 5, previewW - 12);

		ItemStack workingStack = session.getWorkingStack();
		float itemScale = previewH < 185 ? 2.0f : (previewW < 140 ? 2.5f : 3.0f);
		int showcaseSize = Math.round(16.0f * itemScale) + 6;
		int sx = previewX + (previewW - showcaseSize) / 2;
		int sy = previewY + 22;

		boolean overShowcase = vMouseX >= sx && vMouseX < sx + showcaseSize && vMouseY >= sy && vMouseY < sy + showcaseSize;
		if (StudioThemeRenderer.animEnabled()) {
			previewHoverAnim += ((overShowcase ? 1.0f : 0.0f) - previewHoverAnim) * Math.min(1.0f, dt * 12.0f);
		} else {
			previewHoverAnim = overShowcase ? 1.0f : 0.0f;
		}

		Rarity rarity = workingStack.getRarity();
		int auraRgb = switch (rarity) {
			case UNCOMMON -> 0xFFE866;
			case RARE -> 0x55FFFF;
			case EPIC -> 0xFF55FF;
			default -> cfg.activePalette().accent1;
		};
		StudioAnimFx.drawItemShowcasePedestal(g, sx, sy, showcaseSize, auraRgb, previewHoverAnim, itemMutatedMs, applySuccessMs);

		ItemStack displayWorking = SafeItemRenderHelper.forDisplay(workingStack);
		float floatBob = StudioThemeRenderer.animEnabled() ? (float) Math.sin(now / 420.0) * 1.5f : 0.0f;
		float breatheScale = StudioThemeRenderer.animEnabled() ? 1.0f + 0.025f * (float) Math.sin(now / 900.0) : 1.0f;
		float popScale = 0.0f;
		if (StudioThemeRenderer.animEnabled() && itemMutatedMs > 0L) {
			long mAge = now - itemMutatedMs;
			if (mAge >= 0L && mAge < 320L) {
				float mt = mAge / 320.0f;
				popScale = 0.09f * (1.0f - StudioAnimFx.easeOutBack(mt));
			}
		}
		float totalScale = itemScale * (breatheScale + popScale);
		float parallaxX = 0.0f;
		float parallaxY = 0.0f;
		if (StudioThemeRenderer.animEnabled() && previewHoverAnim > 0.05f) {
			float relX = Math.clamp((vMouseX - (sx + showcaseSize * 0.5f)) / (showcaseSize * 0.5f), -1.0f, 1.0f);
			float relY = Math.clamp((vMouseY - (sy + showcaseSize * 0.5f)) / (showcaseSize * 0.5f), -1.0f, 1.0f);
			parallaxX = relX * 2.0f * previewHoverAnim;
			parallaxY = relY * 2.0f * previewHoverAnim;
		}
		float itemCenterX = sx + showcaseSize * 0.5f + parallaxX;
		float itemCenterY = sy + showcaseSize * 0.5f + floatBob + parallaxY;
		g.pose().pushMatrix();
		g.pose().translate(itemCenterX, itemCenterY);
		g.pose().scale(totalScale, totalScale);
		g.item(displayWorking, -8, -8);
		g.pose().popMatrix();

		if (workingStack.getCount() > 1) {
			String cnt = "x" + workingStack.getCount();
			g.text(font, cnt, sx + showcaseSize - font.width(cnt) - 3, sy + showcaseSize - 10, 0xFFFFFFFF, true);
		}

		String itemIdStr = BuiltInRegistries.ITEM.getKey(workingStack.getItem()).toString();
		int metaY = sy + showcaseSize + 5;
		g.centeredText(font, Component.literal(font.plainSubstrByWidth(itemIdStr, previewW - 12)),
				previewX + previewW / 2, metaY, StudioThemeRenderer.textMuted());
		int patchCount = workingStack.getComponentsPatch().size();
		g.centeredText(font, Component.literal("Modified Components: " + patchCount),
				previewX + previewW / 2, metaY + 10, StudioThemeRenderer.textSecondary());

		int tipY = metaY + 24;
		int tipBottomLimit = previewY + previewH - 28;
		int tipAvailH = tipBottomLimit - tipY;
		if (tipAvailH >= 28 && minecraft.level != null) {
			StudioThemeRenderer.drawEmbeddedTooltip(g, font, session.getCachedTooltipLines(minecraft),
					previewX + 6, tipY, previewW - 12, tipAvailH);
		}

		int footerY = panelY + panelH - 18;
		String remote = ItemSyncService.getRecentRemoteMessage();
		String msg = !remote.isEmpty() ? remote : session.getStatusMessage();
		long msgTs = !remote.isEmpty() ? now : session.getStatusTimestamp();
		StudioAnimFx.drawAnimatedFooterBar(g, font, panelX + 2, footerY, panelW - 4, 16, msg, session.isStatusError(), msgTs);

		super.extractRenderState(g, vMouseX, vMouseY, partialTick);

		AbstractEditorTab current = tabs.get(activeTab);
		if (current != null) {
			current.renderOverlay(g, font, vMouseX, vMouseY);
		}

		g.pose().popMatrix();
		ScreenColorSampler.renderOverlay(g, font, width, height, mouseX, mouseY);
	}

	@Override
	public void tick() {
		super.tick();
		AbstractEditorTab current = tabs.get(activeTab);
		if (current != null) {
			current.tick();
		}
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (ScreenColorSampler.handleMouseClick(event, width, height)) {
			return true;
		}
		MouseButtonEvent vEvent = viewport.toVirtualEvent(event);
		AbstractEditorTab current = tabs.get(activeTab);
		if (current != null && current.onMouseClickedOverlay(vEvent, doubleClick)) {
			return true;
		}
		return super.mouseClicked(vEvent, doubleClick);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
		MouseButtonEvent vEvent = viewport.toVirtualEvent(event);
		double vDragX = viewport.toVirtualDelta(dragX);
		double vDragY = viewport.toVirtualDelta(dragY);
		AbstractEditorTab current = tabs.get(activeTab);
		if (current != null && current.onMouseDragged(vEvent, vDragX, vDragY)) {
			return true;
		}
		return super.mouseDragged(vEvent, vDragX, vDragY);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		MouseButtonEvent vEvent = viewport.toVirtualEvent(event);
		AbstractEditorTab current = tabs.get(activeTab);
		if (current != null && current.onMouseReleased(vEvent)) {
			return true;
		}
		return super.mouseReleased(vEvent);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		double vx = viewport.toVirtualX(mouseX);
		double vy = viewport.toVirtualY(mouseY);
		AbstractEditorTab current = tabs.get(activeTab);
		if (current != null && current.onMouseScrolled(vx, vy, scrollY)) {
			return true;
		}
		return super.mouseScrolled(vx, vy, scrollX, scrollY);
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
		AbstractEditorTab current = tabs.get(activeTab);
		if (current != null && current.onKeyPressed(event)) {
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean isTextInputFocused() {
		return getFocused() instanceof EditBox eb && eb.isFocused();
	}

	@Override
	public void focusWidget(AbstractWidget widget) {
		setFocused(widget);
	}

	@Override
	public void onClose() {
		ScreenColorSampler.cancel();
		AbstractEditorTab current = tabs.get(activeTab);
		if (current != null) {
			current.onDeactivated();
		}
		minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public ItemStack getWorkingStack() {
		return session.getWorkingStack();
	}

	@Override
	public void mutateStack(Consumer<ItemStack> mutator, boolean recordUndo) {
		session.mutateStack(mutator, recordUndo);
		this.itemMutatedMs = System.currentTimeMillis();
	}

	@Override
	public void replaceStack(ItemStack newStack, boolean recordUndo) {
		session.replaceStack(newStack, recordUndo);
		this.itemMutatedMs = System.currentTimeMillis();
		if (activeTab == EditorTab.HEAD_EDITOR && !session.getWorkingStack().is(Items.PLAYER_HEAD)) {
			activeTab = EditorTab.OVERVIEW;
		} else if (tabs.get(EditorTab.HEAD_EDITOR) instanceof HeadEditorTab headTab) {
			headTab.resetForNewItem();
		}
	}

	@Override
	public ItemStack getArmorPiece(EquipmentSlot slot) {
		return session.getArmorPiece(slot);
	}

	@Override
	public void setArmorPiece(EquipmentSlot slot, ItemStack stack) {
		session.setArmorPiece(slot, stack);
	}

	@Override
	public void loadEquippedArmorSet() {
		session.loadEquippedArmorSet();
	}

	@Override
	public void openArmorPieceInEditor(EquipmentSlot slot) {
		if (slot == null) return;
		session.setTargetSlot(EditorSessionState.toTargetSlot(slot));
		ItemStack piece = getArmorPiece(slot);
		if (piece.isEmpty()) {
			piece = switch (slot) {
				case HEAD -> new ItemStack(Items.PLAYER_HEAD);
				case CHEST -> new ItemStack(Items.DIAMOND_CHESTPLATE);
				case LEGS -> new ItemStack(Items.DIAMOND_LEGGINGS);
				case FEET -> new ItemStack(Items.DIAMOND_BOOTS);
				case OFFHAND -> new ItemStack(Items.SHIELD);
				default -> new ItemStack(Items.DIAMOND_SWORD);
			};
			session.putArmorPieceRaw(slot, piece);
		}
		session.setOriginalStack(piece.copy());
		session.setWorkingStackDirect(piece.copy());
		session.setRgbDraftText(session.getWorkingStack().getHoverName().getString());
		session.clearHistory();
		this.activeTab = EditorTab.OVERVIEW;
		if (tabs.get(EditorTab.HEAD_EDITOR) instanceof HeadEditorTab headTab) {
			headTab.resetForNewItem();
		}
		rebuildWidgets();
	}

	@Override
	public void openHeadEditorFor(EquipmentSlot sourceSlot, ItemStack headStack, HeadDatabaseService.HeadEntry entry) {
		if (sourceSlot != null) {
			session.setTargetSlot(EditorSessionState.toTargetSlot(sourceSlot));
		}
		ItemStack target;
		if (headStack != null && !headStack.isEmpty() && headStack.is(Items.PLAYER_HEAD)) {
			target = headStack.copy();
		} else if (sourceSlot != null && getArmorPiece(sourceSlot).is(Items.PLAYER_HEAD)) {
			target = getArmorPiece(sourceSlot).copy();
		} else if (session.getWorkingStack().is(Items.PLAYER_HEAD)) {
			target = session.getWorkingStack().copy();
		} else {
			target = new ItemStack(Items.PLAYER_HEAD);
		}
		if (sourceSlot != null) {
			session.putArmorPieceRaw(sourceSlot, target);
		}
		session.setOriginalStack(target.copy());
		session.setWorkingStackDirect(target.copy());
		session.setRgbDraftText(session.getWorkingStack().getHoverName().getString());
		session.clearHistory();
		if (tabs.get(EditorTab.HEAD_EDITOR) instanceof HeadEditorTab headTab) {
			headTab.loadHeadForEditing(session.getWorkingStack(), entry);
		}
		this.activeTab = EditorTab.HEAD_EDITOR;
		rebuildWidgets();
	}

	@Override
	public HolderLookup.Provider registries() {
		if (minecraft != null && minecraft.player != null) {
			return minecraft.player.registryAccess();
		}
		if (minecraft != null && minecraft.getConnection() != null) {
			return minecraft.getConnection().registryAccess();
		}
		return HolderLookup.Provider.create(java.util.stream.Stream.empty());
	}

	@Override
	public void showStatus(String message, boolean error) {
		session.showStatus(message, error);
	}

	@Override
	public void switchTab(EditorTab tab) {
		if (tab != null && tab != activeTab) {
			ScreenColorSampler.cancel();
			AbstractEditorTab prev = tabs.get(activeTab);
			if (prev != null) {
				prev.onDeactivated();
			}
			this.prevTabIndicatorX = this.targetTabIndicatorX;
			this.prevTabIndicatorY = this.targetTabIndicatorY;
			this.tabSwitchMs = System.currentTimeMillis();
			this.activeTab = tab;
			rebuildWidgets();
		}
	}

	@Override
	public void openRgbStudioFor(String initialText, int loreIndexTarget) {
		ScreenColorSampler.cancel();
		AbstractEditorTab prev = tabs.get(activeTab);
		if (prev != null && activeTab != EditorTab.RGB_STUDIO) {
			prev.onDeactivated();
		}
		session.setRgbDraftText(initialText);
		session.setRgbLoreTarget(loreIndexTarget);
		this.activeTab = EditorTab.RGB_STUDIO;
		rebuildWidgets();
	}

	@Override
	public int applyGradientToArmor(GradientEngine.GradientOptions options, boolean notifyStatus) {
		if (tabs.get(EditorTab.ARMOR_SET) instanceof ArmorSetTab armorTab) {
			return armorTab.applyArmorGradient(options, notifyStatus);
		}
		return 0;
	}

	@Override
	public void rebuildActiveTab() {
		rebuildWidgets();
	}

	@Override
	public int getRgbLoreTarget() {
		return session.getRgbLoreTarget();
	}

	@Override
	public void setRgbLoreTarget(int loreIndex) {
		session.setRgbLoreTarget(loreIndex);
	}

	@Override
	public String getRgbDraftText() {
		return session.getRgbDraftText();
	}

	@Override
	public void setRgbDraftText(String text) {
		session.setRgbDraftText(text);
	}

	@Override
	public void openVault() {
		ScreenColorSampler.cancel();
		AbstractEditorTab current = tabs.get(activeTab);
		if (current != null) {
			current.onDeactivated();
		}
		minecraft.gui.setScreen(new VaultScreen(this));
	}

	@Override
	public void openVaultInsert(List<ItemStack> items, String label) {
		ScreenColorSampler.cancel();
		AbstractEditorTab current = tabs.get(activeTab);
		if (current != null) {
			current.onDeactivated();
		}
		minecraft.gui.setScreen(VaultScreen.forInsert(this, items, label));
	}
}
