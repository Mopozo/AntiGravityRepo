package com.mopo.essentials.client.feature.vault;

import com.mopo.essentials.client.feature.editor.EditorContext;
import com.mopo.essentials.client.feature.editor.EditorTab;
import com.mopo.essentials.client.feature.editor.ItemEditorScreen;

import com.mopo.essentials.client.net.ItemSyncService;
import com.mopo.fabriclib.client.config.StudioThemeConfig;
import com.mopo.fabriclib.client.gui.ScreenColorSampler;
import com.mopo.fabriclib.client.gui.StudioAnimFx;
import com.mopo.fabriclib.client.gui.StudioThemeRenderer;
import com.mopo.fabriclib.client.gui.StudioViewport;
import com.mopo.fabriclib.client.gui.widget.StudioButton;
import com.mopo.fabriclib.client.head.HeadDatabaseService;
import com.mopo.fabriclib.client.preset.VaultStorage;
import com.mopo.fabriclib.client.text.GradientEngine;
import com.mopo.fabriclib.client.util.SafeItemRenderHelper;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;

public class VaultScreen extends Screen implements EditorContext {
	private final Screen parent;
	private final VaultTab vaultTab;
	private final List<ItemStack> pendingInsertItems = new ArrayList<>();
	private String pendingInsertLabel = "";

	private final StudioViewport viewport = new StudioViewport();
	private int panelX, panelY, panelW, panelH;
	private int headerH = 30;
	private int contentX, contentY, contentW, contentH;
	private int bannerY, bannerH;
	private int toolbarLeftX;

	private String statusMessage = "Ready.";
	private boolean statusError = false;
	private long statusTimestamp = 0L;
	private final long openAnimStartMs = System.currentTimeMillis();

	public VaultScreen(Screen parent) {
		this(parent, List.of(), "");
	}

	private VaultScreen(Screen parent, List<ItemStack> items, String label) {
		super(Component.literal("Mopo Item Vault"));
		this.parent = parent;
		this.vaultTab = new VaultTab(this);
		if (items != null) {
			for (ItemStack s : items) {
				if (s != null && !s.isEmpty()) {
					this.pendingInsertItems.add(s.copy());
				}
			}
		}
		this.pendingInsertLabel = label == null ? "" : label;
		if (!this.pendingInsertItems.isEmpty()) {
			showStatus("Select any Vault page below, then click Insert Here.", false);
		}
	}

	public static VaultScreen forInsert(Screen parent, List<ItemStack> items, String label) {
		return new VaultScreen(parent, items, label);
	}

	@Override
	protected void init() {
		clearWidgets();
		com.mopo.essentials.client.net.ItemSyncService.sendBridgePing();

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

		// Top Toolbar Buttons (matches ItemEditorScreen)
		boolean ultraCompactTb = panelW < 470;
		boolean compactTb = panelW < 560;
		int tbGap = ultraCompactTb ? 2 : (compactTb ? 3 : 4);
		int closeW = ultraCompactTb ? 18 : 22;
		int editorW = parent instanceof ItemEditorScreen
				? (ultraCompactTb ? 62 : (compactTb ? 74 : 84))
				: (ultraCompactTb ? 56 : (compactTb ? 64 : 74));
		int sizeW = ultraCompactTb ? 38 : (compactTb ? 46 : 56);
		int themeW = ultraCompactTb ? 48 : (compactTb ? 60 : 72);

		int bx = panelX + panelW - 8;
		int tbY = panelY + (headerH - 18) / 2;

		bx -= closeW;
		addRenderableWidget(new StudioButton(bx, tbY, closeW, 18, "X", StudioButton.Variant.DANGER, b -> onClose())
				.setTooltipText("Close Item Vault"));

		bx -= (editorW + tbGap);
		if (parent instanceof ItemEditorScreen) {
			addRenderableWidget(new StudioButton(bx, tbY, editorW, 18,
					ultraCompactTb ? "Editor" : "Back to Editor",
					StudioButton.Variant.PRIMARY, b -> onClose())
					.setTooltipText("Return to Mopo Essentials"));
		} else {
			addRenderableWidget(new StudioButton(bx, tbY, editorW, 18,
					"Item Editor",
					StudioButton.Variant.DEFAULT, b -> {
						vaultTab.onDeactivated();
						minecraft.gui.setScreen(new ItemEditorScreen(this, EditorTab.OVERVIEW));
					}).setTooltipText("Open Mopo Essentials"));
		}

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
		}).setTooltipText("Cycle Button & Frame Texture Style (keeps layout & colors)"));
		toolbarLeftX = bx;

		// Optional Insert Mode Banner when opened from Item Editor or Armor Set Creator
		if (!pendingInsertItems.isEmpty()) {
			bannerY = innerY;
			bannerH = 26;
			int bannerX = panelX + 8;
			int bannerW = panelW - 16;
			int cancelW = 48;
			int insertW = 78;
			int bby = bannerY + (bannerH - 18) / 2;

			int cancelX = bannerX + bannerW - 4 - cancelW;
			int insertX = cancelX - 4 - insertW;

			addRenderableWidget(new StudioButton(insertX, bby, insertW, 18, "Insert Here", StudioButton.Variant.PRIMARY, b -> performPendingInsert())
					.setTooltipText("Insert pending item(s) into the currently open Vault page"));
			addRenderableWidget(new StudioButton(cancelX, bby, cancelW, 18, "Cancel", StudioButton.Variant.DANGER, b -> {
				pendingInsertItems.clear();
				pendingInsertLabel = "";
				if (parent instanceof ItemEditorScreen) {
					onClose();
				} else {
					showStatus("Cancelled insert.", false);
					rebuildWidgets();
				}
			}).setTooltipText("Cancel insert and return"));

			contentY = bannerY + bannerH + 6;
		} else {
			bannerY = 0;
			bannerH = 0;
			contentY = innerY;
		}

		contentX = panelX + 8;
		contentW = panelW - 16;
		contentH = Math.max(80, (panelY + panelH - footerH - 6) - contentY);

		vaultTab.init(contentX, contentY, contentW, contentH, font, this::addRenderableWidget);
	}

	private void performPendingInsert() {
		if (pendingInsertItems.isEmpty()) {
			return;
		}
		VaultStorage.VaultPage page = VaultStorage.getActivePage();
		if (page == null) {
			showStatus("Select or create a Vault page first.", true);
			return;
		}
		if (pendingInsertItems.size() == 1) {
			ItemStack item = pendingInsertItems.get(0);
			int sel = vaultTab.getSelectedSlot();
			int targetSlot = (sel >= 0 && sel < page.totalSlots && !page.items.containsKey(sel))
					? sel
					: VaultStorage.findFirstEmptySlot(page);
			if (targetSlot < 0) {
				showStatus("Page \"" + page.name + "\" is full — select another page or free a slot.", true);
				return;
			}
			if (VaultStorage.setSlotItem(page, targetSlot, item, registries())) {
				String itemName = item.getHoverName().getString();
				pendingInsertItems.clear();
				pendingInsertLabel = "";
				vaultTab.refreshAfterExternalInsert();
				showStatus("Added " + itemName + " to \"" + page.name + "\" (slot #" + (targetSlot + 1) + ")!", false);
				rebuildWidgets();
			} else {
				showStatus("Failed to save item into \"" + page.name + "\".", true);
			}
			return;
		}

		int inserted = 0;
		List<ItemStack> remaining = new ArrayList<>();
		for (ItemStack stack : pendingInsertItems) {
			int free = VaultStorage.findFirstEmptySlot(page);
			if (free < 0) {
				remaining.add(stack);
				continue;
			}
			if (VaultStorage.setSlotItem(page, free, stack, registries())) {
				inserted++;
			} else {
				remaining.add(stack);
			}
		}
		pendingInsertItems.clear();
		pendingInsertItems.addAll(remaining);
		vaultTab.refreshAfterExternalInsert();

		if (inserted == 0) {
			showStatus("Page \"" + page.name + "\" is full — pick another Vault page.", true);
		} else if (remaining.isEmpty()) {
			pendingInsertLabel = "";
			showStatus("Added " + inserted + " items to \"" + page.name + "\"!", false);
			rebuildWidgets();
		} else {
			showStatus("Added " + inserted + " items to \"" + page.name + "\" — " + remaining.size() + " remaining (page full, pick another page).", true);
			rebuildWidgets();
		}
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

		// Main Studio Window
		StudioThemeRenderer.drawWindowFrame(g, panelX, panelY, panelW, panelH, bg);
		StudioThemeRenderer.drawAmbientEffects(g, panelX, panelY, panelW, panelH);

		// Header Bar
		var syncMode = ItemSyncService.getSyncMode(minecraft);
		StudioThemeRenderer.drawHeaderPlate(
				g, font, panelX, panelY, panelW, headerH,
				"Mopo Item Vault", syncMode.label(), syncMode.color(), toolbarLeftX
		);

		// Insert Mode Banner
		if (!pendingInsertItems.isEmpty() && bannerH > 0) {
			int bannerX = panelX + 8;
			int bannerW = panelW - 16;
			StudioThemeRenderer.drawPanel(g, bannerX, bannerY, bannerW, bannerH,
					StudioThemeRenderer.slotWellBg(), cfg.getAccentArgb(0.5f, 235));

			int iconX = bannerX + 6;
			int maxIcons = Math.min(6, pendingInsertItems.size());
			for (int i = 0; i < maxIcons; i++) {
				ItemStack display = SafeItemRenderHelper.forDisplay(pendingInsertItems.get(i));
				g.item(display, iconX, bannerY + 5);
				iconX += 18;
			}
			int textX = iconX + 4;
			int buttonsReserve = 78 + 4 + 48 + 10;
			int maxTextW = Math.max(40, (bannerX + bannerW - buttonsReserve) - textX);
			String bannerText = "Insert into Vault: " + pendingInsertLabel
					+ " — Open any page below, then click Insert Here";
			g.text(font, font.plainSubstrByWidth(bannerText, maxTextW),
					textX, bannerY + 9, StudioThemeRenderer.textPrimary(), false);
		}

		// Footer Status Bar
		int footerY = panelY + panelH - 18;
		String remote = ItemSyncService.getRecentRemoteMessage();
		String msg = !remote.isEmpty() ? remote : statusMessage;
		long msgTs = !remote.isEmpty() ? now : statusTimestamp;
		StudioAnimFx.drawAnimatedFooterBar(g, font, panelX + 2, footerY, panelW - 4, 16, msg, statusError, msgTs);

		// Render child widgets + Vault overlay
		super.extractRenderState(g, vMouseX, vMouseY, partialTick);
		vaultTab.renderOverlay(g, font, vMouseX, vMouseY);

		g.pose().popMatrix();
		ScreenColorSampler.renderOverlay(g, font, width, height, mouseX, mouseY);
	}

	@Override
	public void tick() {
		super.tick();
		vaultTab.tick();
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (ScreenColorSampler.handleMouseClick(event, width, height)) {
			return true;
		}
		MouseButtonEvent vEvent = viewport.toVirtualEvent(event);
		if (vaultTab.onMouseClickedOverlay(vEvent, doubleClick)) {
			return true;
		}
		return super.mouseClicked(vEvent, doubleClick);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
		MouseButtonEvent vEvent = viewport.toVirtualEvent(event);
		double vDragX = viewport.toVirtualDelta(dragX);
		double vDragY = viewport.toVirtualDelta(dragY);
		if (vaultTab.onMouseDragged(vEvent, vDragX, vDragY)) {
			return true;
		}
		return super.mouseDragged(vEvent, vDragX, vDragY);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		MouseButtonEvent vEvent = viewport.toVirtualEvent(event);
		if (vaultTab.onMouseReleased(vEvent)) {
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
		if (vaultTab.onKeyPressed(event)) {
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void onClose() {
		ScreenColorSampler.cancel();
		vaultTab.onDeactivated();
		minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	// --- EditorContext Implementation ---

	@Override
	public ItemStack getWorkingStack() {
		return parent instanceof ItemEditorScreen editor ? editor.getWorkingStack() : ItemStack.EMPTY;
	}

	@Override
	public void mutateStack(Consumer<ItemStack> mutator, boolean recordUndo) {
	}

	@Override
	public void replaceStack(ItemStack newStack, boolean recordUndo) {
		vaultTab.onDeactivated();
		if (parent instanceof ItemEditorScreen editor) {
			editor.replaceStack(newStack, recordUndo);
			editor.showStatus("Loaded item from Vault.", false);
			minecraft.gui.setScreen(editor);
		} else {
			minecraft.gui.setScreen(new ItemEditorScreen(this, EditorTab.OVERVIEW, newStack));
		}
	}

	@Override
	public HolderLookup.Provider registries() {
		if (minecraft != null && minecraft.player != null) {
			return minecraft.player.registryAccess();
		}
		if (minecraft != null && minecraft.getConnection() != null) {
			return minecraft.getConnection().registryAccess();
		}
		return HolderLookup.Provider.create(Stream.empty());
	}

	@Override
	public void showStatus(String message, boolean error) {
		this.statusMessage = message;
		this.statusError = error;
		this.statusTimestamp = System.currentTimeMillis();
	}

	@Override
	public void switchTab(EditorTab tab) {
	}

	@Override
	public void openRgbStudioFor(String initialText, int loreIndexTarget) {
	}

	@Override
	public void rebuildActiveTab() {
		rebuildWidgets();
	}

	@Override
	public int getRgbLoreTarget() {
		return -1;
	}

	@Override
	public void setRgbLoreTarget(int loreIndex) {
	}

	@Override
	public String getRgbDraftText() {
		return "";
	}

	@Override
	public void setRgbDraftText(String text) {
	}

	@Override
	public ItemStack getArmorPiece(EquipmentSlot slot) {
		return ItemStack.EMPTY;
	}

	@Override
	public void setArmorPiece(EquipmentSlot slot, ItemStack stack) {
	}

	@Override
	public void loadEquippedArmorSet() {
	}

	@Override
	public void openArmorPieceInEditor(EquipmentSlot slot) {
	}

	@Override
	public void openHeadEditorFor(EquipmentSlot sourceSlot, ItemStack headStack, HeadDatabaseService.HeadEntry entry) {
		vaultTab.onDeactivated();
		if (parent instanceof ItemEditorScreen editor) {
			editor.openHeadEditorFor(sourceSlot, headStack, entry);
			minecraft.gui.setScreen(editor);
		} else {
			ItemEditorScreen editor = new ItemEditorScreen(this, EditorTab.OVERVIEW, headStack);
			editor.openHeadEditorFor(sourceSlot, headStack, entry);
			minecraft.gui.setScreen(editor);
		}
	}

	@Override
	public int applyGradientToArmor(GradientEngine.GradientOptions options, boolean notifyStatus) {
		return 0;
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
	public void openVault() {
	}

	@Override
	public void openVaultInsert(List<ItemStack> items, String label) {
	}
}
