package com.mopo.essentials.client.feature.vault;

import com.mopo.essentials.client.feature.editor.AbstractEditorTab;
import com.mopo.essentials.client.feature.editor.EditorContext;
import com.mopo.fabriclib.client.config.StudioThemeConfig;
import com.mopo.fabriclib.client.gui.StudioThemeRenderer;
import com.mopo.fabriclib.client.gui.widget.PlayerInventoryGridWidget;
import com.mopo.fabriclib.client.gui.widget.StudioButton;
import com.mopo.fabriclib.client.gui.widget.StudioTextBox;
import com.mopo.fabriclib.client.gui.widget.VaultGridWidget;
import com.mopo.fabriclib.client.gui.widget.VaultTreeWidget;
import com.mopo.fabriclib.client.preset.VaultStorage;
import com.mopo.fabriclib.client.util.SafeItemRenderHelper;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * Orchestrates the Item Vault UI (explorer tree, custom item grid, optional player inventory drawer, trash slot, and drag/drop).
 */
public class VaultTab extends AbstractEditorTab {
	private final VaultState st = new VaultState();
	private final VaultTrashController trashController;
	private final VaultDialogViews dialogViews;
	private final VaultSlotController slotController;
	private final VaultContextMenuBuilder contextMenuBuilder;
	private final VaultDragDropController dragDropController;

	public VaultTab(EditorContext ctx) {
		super(ctx);
		this.trashController = new VaultTrashController(ctx, st);
		this.dialogViews = new VaultDialogViews(ctx, st);
		this.slotController = new VaultSlotController(ctx, st);
		this.contextMenuBuilder = new VaultContextMenuBuilder(ctx, st, slotController, dialogViews);
		this.dragDropController = new VaultDragDropController(ctx, st, slotController, trashController);
		this.trashController.wire(slotController, dialogViews);
		this.dialogViews.wire(slotController);
		this.slotController.wire(trashController, contextMenuBuilder);
	}

	public int getSelectedSlot() {
		return st.selectedSlot;
	}

	public void refreshAfterExternalInsert() {
		if (st.treeWidget != null) st.treeWidget.rebuildTree();
		if (st.gridWidget != null) st.gridWidget.setPage(VaultStorage.getActivePage());
		st.updateMultiSelectButtons();
	}

	@Override
	public void onDeactivated() {
		st.contextMenu.close();
		dialogViews.clearConfirmation();
		slotController.clearCursorDragHighlights();
		st.draggingTreeNode = null;
		st.treeDragActive = false;
		st.multiDragPending = false;
		st.multiDragActive = false;
		st.itemDragMoved = false;
		st.dragActionPreview = "";
		st.hoverExpandKey = null;
		st.cursorDragMode = VaultState.CursorDragMode.NONE;
		st.trashDropHover = false;
		slotController.returnCursorStackSafely();
		trashController.setLastTrashedItem(ItemStack.EMPTY);
		st.cursorFromTrash = false;
	}

	@Override
	protected void build(Font font, WidgetAdder adder) {
		st.x = x;
		st.y = y;
		st.width = width;
		st.height = height;

		VaultStorage.VaultFolder folder = VaultStorage.getActiveFolder();
		VaultStorage.VaultPage currentPage = VaultStorage.getActivePage();

		if (st.treeWidget == null) {
			st.treeWidget = new VaultTreeWidget(x, y, 140, 120, node -> {
				st.lastFocusPane = VaultState.FocusPane.TREE;
				st.selectedSlot = -1;
				st.multiSelectedSlots.clear();
				if (node.type() == VaultTreeWidget.NodeType.PAGE && st.gridWidget != null) {
					st.gridWidget.setPage(VaultStorage.getActivePage());
					st.gridWidget.setSelectedSlot(-1);
					st.gridWidget.setMultiSelectedSlots(st.multiSelectedSlots);
				}
				ctx.rebuildActiveTab();
			});
			st.treeWidget.setContextMenuListener((node, mx, my) -> {
				st.lastFocusPane = VaultState.FocusPane.TREE;
				contextMenuBuilder.openTreeContextMenu(node, mx, my, font);
			});
			st.treeWidget.setDragStartListener((node, mx, my) -> {
				st.lastFocusPane = VaultState.FocusPane.TREE;
				st.draggingTreeNode = node;
				st.treeDragStartX = mx;
				st.treeDragStartY = my;
				st.treeDragCurX = mx;
				st.treeDragCurY = my;
				st.treeDragActive = false;
			});
		}

		if (st.confirmAction != null) {
			st.contextMenu.close();
			st.trashW = 0;
			st.trashH = 0;
			dialogViews.buildConfirmView(adder);
			return;
		}

		if (st.formMode != VaultState.PageFormMode.NONE) {
			st.contextMenu.close();
			st.trashW = 0;
			st.trashH = 0;
			slotController.returnCursorStackSafely();
			dialogViews.buildPageForm(font, adder, folder, currentPage);
			return;
		}

		int treeW = st.computeTreeWidth();
		int rx = x + treeW + 8;
		int rw = Math.max(80, width - treeW - 8);

		if (st.renameTarget != VaultState.RenameTarget.NONE) {
			int okW = 28;
			int xW = 22;
			int rBoxW = Math.max(40, treeW - okW - xW - 4);
			st.renameBox = adder.add(new StudioTextBox(font, x, y, rBoxW, 18, "New name..."));
			st.renameBox.setValue(st.draftRenameText);
			st.renameBox.setResponder(s -> st.draftRenameText = s);
			st.renameBox.setFocused(true);
			ctx.focusWidget(st.renameBox);
			adder.add(new StudioButton(x + rBoxW + 2, y, okW, 18, "OK", StudioButton.Variant.PRIMARY, b -> dialogViews.commitRename()));
			adder.add(new StudioButton(x + rBoxW + okW + 4, y, xW, 18, "X", StudioButton.Variant.DANGER, b -> dialogViews.cancelRename()));
		} else {
			int plusW = 20;
			int renW = 28;
			int delW = 26;
			int fBoxW = Math.max(44, treeW - (plusW + renW + delW + 4) - 4);
			st.folderNameBox = adder.add(new StudioTextBox(font, x, y, fBoxW, 18, "Folder..."));

			int fbx = x + fBoxW + 2;
			adder.add(new StudioButton(fbx, y, plusW, 18, "+", StudioButton.Variant.PRIMARY, b -> {
				var created = VaultStorage.createFolder(st.folderNameBox.getValue());
				st.treeWidget.ensureFolderExpanded(created.id);
				st.selectedSlot = -1;
				ctx.showStatus("Created folder \"" + created.name + "\"", false);
				ctx.rebuildActiveTab();
			}).setTooltipText("Create New Folder"));
			adder.add(new StudioButton(fbx + plusW + 2, y, renW, 18, "Ren", StudioButton.Variant.DEFAULT, b -> {
				if (folder != null && !st.folderNameBox.getValue().isBlank()) {
					VaultStorage.renameFolder(folder.id, st.folderNameBox.getValue());
					ctx.showStatus("Renamed folder to \"" + st.folderNameBox.getValue().trim() + "\"", false);
					ctx.rebuildActiveTab();
				} else if (folder != null) {
					dialogViews.startRename(VaultState.RenameTarget.FOLDER, folder.id, null, null, folder.name);
				}
			}).setTooltipText("Rename Active Folder (or right-click tree)"));
			StudioButton delFld = new StudioButton(fbx + plusW + renW + 4, y, delW, 18, "Del", StudioButton.Variant.DANGER, b -> {
				if (folder != null) dialogViews.ungroupFolderAction(folder.id, folder.name);
			}).setTooltipText("Delete / Ungroup Active Folder (preserves child folders & pages)");
			delFld.active = VaultStorage.get().folders.size() > 1;
			adder.add(delFld);
		}

		int treeY = y + 21;
		st.treeWidget.setX(x);
		st.treeWidget.setY(treeY);
		st.treeWidget.setWidth(treeW);
		st.treeWidget.setHeight(Math.max(60, height - 45));
		st.treeWidget.rebuildTree();
		adder.add(st.treeWidget);

		int pActY = y + height - 20;
		int editW = 34;
		int delPageW = 32;
		int newPageW = Math.max(54, treeW - editW - delPageW - 4);
		adder.add(new StudioButton(x, pActY, newPageW, 20, "+ Page", StudioButton.Variant.PRIMARY, b -> {
			st.formMode = VaultState.PageFormMode.CREATE;
			st.draftPageName = "Page " + (folder != null ? folder.pages.size() + 1 : 1);
			st.draftCategory = folder != null ? st.treeWidget.getSelectedCategoryForFolder(folder.id) : "General";
			st.draftSlots = "27";
			st.draftCols = "9";
			st.draftRows = "3";
			ctx.rebuildActiveTab();
		}));
		StudioButton editPageBtn = new StudioButton(x + newPageW + 2, pActY, editW, 20, "Edit", StudioButton.Variant.DEFAULT, b -> {
			if (currentPage != null) {
				st.formMode = VaultState.PageFormMode.EDIT;
				st.draftPageName = currentPage.name;
				st.draftCategory = currentPage.category;
				st.draftSlots = Integer.toString(currentPage.totalSlots);
				st.draftCols = Integer.toString(currentPage.gridCols);
				st.draftRows = Integer.toString(currentPage.gridRows);
				ctx.rebuildActiveTab();
			}
		});
		editPageBtn.active = currentPage != null;
		adder.add(editPageBtn);

		StudioButton delPageBtn = new StudioButton(x + newPageW + editW + 4, pActY, delPageW, 20, "Del", StudioButton.Variant.DANGER, b -> {
			if (folder != null && currentPage != null) dialogViews.requestDeletePage(folder.id, currentPage);
		});
		delPageBtn.active = currentPage != null;
		adder.add(delPageBtn);

		int gridY = y + 21;
		int availRightH = Math.max(60, height - 21 - 54);
		int gridH;
		if (st.showInventory) {
			int invH = Math.clamp(availRightH * 42 / 100, 66, 96);
			gridH = Math.max(48, availRightH - invH - 13);
			st.invLabelY = gridY + gridH + 3;
			st.invWidget = adder.add(new PlayerInventoryGridWidget(rx, gridY + gridH + 13, rw, invH, null));
			st.invWidget.setPointerListener((invSlot, button, dblClick, shift, ctrl, mx, my) ->
					slotController.handleContainerSlotMouseDown(new VaultState.SlotRef(true, invSlot), button, dblClick, shift, ctrl, false, mx, my, font));
		} else {
			st.invWidget = null;
			st.invLabelY = -1;
			gridH = availRightH;
		}
		if (currentPage != null) {
			st.multiSelectedSlots.removeIf(s -> s < 0 || s >= currentPage.totalSlots);
		} else {
			st.multiSelectedSlots.clear();
		}
		st.gridWidget = adder.add(new VaultGridWidget(rx, gridY, rw, gridH, ctx::registries, null));
		st.gridWidget.setExtendedPointerListener((slot, button, dblClick, shift, ctrl, alt, mx, my) -> {
			st.lastFocusPane = VaultState.FocusPane.GRID;
			slotController.handleContainerSlotMouseDown(new VaultState.SlotRef(false, slot), button, dblClick, shift, ctrl, alt, mx, my, font);
		});
		st.gridWidget.setPage(currentPage);
		st.gridWidget.setSelectedSlot(st.selectedSlot);
		st.gridWidget.setMultiSelectedSlots(st.multiSelectedSlots);

		int row1Y = y + height - 41;
		int row2Y = y + height - 19;
		int b3 = (rw - 8) / 3;
		int b3Last = rw - (b3 + 4) * 2;
		st.grabBtn = adder.add(new StudioButton(rx, row1Y, b3, 19, "Grab Item", StudioButton.Variant.PRIMARY, b ->
				slotController.grabSelectedItems())
				.setTooltipText("Give selected item(s) to inventory (Ctrl+Click to select, Alt+Click to multi-select)"));
		adder.add(new StudioButton(rx + b3 + 4, row1Y, b3, 19, "Load Editor", StudioButton.Variant.DEFAULT, b -> {
			VaultStorage.VaultPage page = VaultStorage.getActivePage();
			if (page == null || st.selectedSlot < 0) {
				ctx.showStatus("Ctrl+Click a vault slot to select it first.", true);
				return;
			}
			ItemStack item = VaultStorage.getSlotItem(page, st.selectedSlot, ctx.registries());
			if (item.isEmpty()) {
				ctx.showStatus("Selected slot is empty.", true);
				return;
			}
			ctx.replaceStack(item, true);
			ctx.showStatus("Loaded item into Item Editor.", false);
		}).setTooltipText("Load Ctrl-selected Vault item into Item Editor"));
		StudioButton invToggleBtn = new StudioButton(rx + (b3 + 4) * 2, row1Y, b3Last, 19,
				st.showInventory ? "Hide Inv" : "Inventory", StudioButton.Variant.CHIP, b -> {
					slotController.returnCursorStackSafely();
					st.showInventory = !st.showInventory;
					ctx.rebuildActiveTab();
				});
		invToggleBtn.setSelected(st.showInventory);
		invToggleBtn.setTooltipText("Open / Close Your Inventory for Vanilla Chest Interactions");
		adder.add(invToggleBtn);

		StudioButton saveEditedBtn = new StudioButton(rx, row2Y, b3, 19, "Save Edited", StudioButton.Variant.DEFAULT, b -> {
			ItemStack working = ctx.getWorkingStack();
			if (working == null || working.isEmpty()) {
				ctx.showStatus("No active Item Editor item.", true);
				return;
			}
			VaultStorage.VaultPage page = VaultStorage.getActivePage();
			if (page == null) {
				ctx.showStatus("Create a page first.", true);
				return;
			}
			int target = st.selectedSlot >= 0 ? st.selectedSlot : VaultStorage.findFirstEmptySlot(page);
			if (target < 0) {
				ctx.showStatus("Page is full — select a slot to overwrite.", true);
				return;
			}
			slotController.saveIntoSlot(page, target, working);
		}).setTooltipText("Save currently edited item into Vault (open Vault from Item Editor)");
		saveEditedBtn.active = !ctx.getWorkingStack().isEmpty();
		adder.add(saveEditedBtn);
		adder.add(new StudioButton(rx + b3 + 4, row2Y, b3, 19, "Save Held", StudioButton.Variant.DEFAULT, b -> {
			VaultStorage.VaultPage page = VaultStorage.getActivePage();
			Minecraft mc = Minecraft.getInstance();
			if (page == null || mc.player == null) return;
			ItemStack held = mc.player.getMainHandItem();
			if (held.isEmpty()) {
				ctx.showStatus("Your main hand is empty.", true);
				return;
			}
			int target = st.selectedSlot >= 0 ? st.selectedSlot : VaultStorage.findFirstEmptySlot(page);
			if (target < 0) {
				ctx.showStatus("Page is full — select a slot to overwrite.", true);
				return;
			}
			slotController.saveIntoSlot(page, target, held);
		}));
		st.trashX = rx + (b3 + 4) * 2;
		st.trashY = row2Y;
		st.trashW = b3Last;
		st.trashH = 19;
		st.updateMultiSelectButtons();
	}

	@Override
	public boolean onMouseClickedOverlay(MouseButtonEvent event, boolean doubleClick) {
		if (st.contextMenu.isOpen()) return st.contextMenu.handleMouseClicked(event);
		if (trashController.isOverTrashSlot(event.x(), event.y())) {
			return trashController.handleTrashSlotClick(event, Minecraft.getInstance().font);
		}
		if (!st.cursorStack.isEmpty() && event.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
			boolean overGrid = st.gridWidget != null && st.gridWidget.isMouseOver(event.x(), event.y());
			boolean overInv = st.invWidget != null && st.invWidget.isMouseOver(event.x(), event.y());
			if (!overGrid && !overInv) {
				slotController.returnCursorStackSafely();
				return true;
			}
		}
		return false;
	}

	@Override
	public boolean onMouseDragged(MouseButtonEvent event, double dragX, double dragY) {
		return dragDropController.handleMouseDragged(event);
	}

	@Override
	public boolean onMouseReleased(MouseButtonEvent event) {
		return dragDropController.handleMouseReleased(event);
	}

	@Override
	public boolean onKeyPressed(KeyEvent event) {
		int key = event.key();
		if (st.confirmAction != null) {
			if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) {
				Runnable act = st.confirmAction;
				dialogViews.clearConfirmation();
				act.run();
				return true;
			}
			if (key == InputConstants.KEY_ESCAPE) {
				dialogViews.clearConfirmation();
				ctx.rebuildActiveTab();
				return true;
			}
			return true;
		}
		if (st.contextMenu.handleKeyPressed(event)) return true;
		if (!st.cursorStack.isEmpty() && key == InputConstants.KEY_ESCAPE) {
			slotController.returnCursorStackSafely();
			ctx.showStatus("Returned held item.", false);
			return true;
		}
		if (st.renameTarget != VaultState.RenameTarget.NONE) {
			if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) {
				dialogViews.commitRename();
				return true;
			}
			if (key == InputConstants.KEY_ESCAPE) {
				dialogViews.cancelRename();
				return true;
			}
			return false;
		}
		if (st.formMode == VaultState.PageFormMode.NONE && !ctx.isTextInputFocused()) {
			if (key == InputConstants.KEY_DELETE || key == InputConstants.KEY_BACKSPACE) {
				if (st.lastFocusPane == VaultState.FocusPane.GRID && st.selectedSlot >= 0) slotController.deleteSelectedGridSlot();
				else dialogViews.deleteSelectedTreeItem();
				return true;
			}
		}
		return false;
	}

	@Override
	public void renderOverlay(GuiGraphicsExtractor g, Font font, int mouseX, int mouseY) {
		if (st.confirmAction != null) {
			int boxW = Math.min(280, Math.max(180, width - 24));
			int boxH = 88;
			int bx = x + (width - boxW) / 2;
			int by = y + (height - boxH) / 2;
			g.fill(x, y, x + width, y + height, 0x88080A10);
			StudioThemeRenderer.drawPanel(g, bx, by, boxW, boxH, StudioThemeRenderer.slotWellBg(), StudioThemeRenderer.dangerColor());
			g.centeredText(font, Component.literal(st.confirmTitle == null ? "Confirm Delete" : st.confirmTitle),
					bx + boxW / 2, by + 10, StudioThemeRenderer.dangerColor());
			var lines = font.split(Component.literal(st.confirmMessage == null ? "" : st.confirmMessage), boxW - 20);
			for (int i = 0; i < Math.min(lines.size(), 3); i++) {
				g.centeredText(font, lines.get(i), bx + boxW / 2, by + 26 + i * 10, StudioThemeRenderer.textPrimary());
			}
			return;
		}

		if (st.formMode != VaultState.PageFormMode.NONE) {
			g.text(font, "Page Name", x, y + 3, StudioThemeRenderer.textSecondary(), false);
			g.text(font, "Category (Sub-folder)", x + (width - 8) / 2 + 8, y + 3, StudioThemeRenderer.textSecondary(), false);
			int col3 = (width - 12) / 3;
			g.text(font, "Total Slots (1-540)", x, y + 77, StudioThemeRenderer.textSecondary(), false);
			g.text(font, "Grid Cols (1-12)", x + col3 + 6, y + 77, StudioThemeRenderer.textSecondary(), false);
			g.text(font, "Grid Rows (1-8)", x + (col3 + 6) * 2, y + 77, StudioThemeRenderer.textSecondary(), false);
			int s = VaultDialogViews.parseIntClamped(st.draftSlots, 27, 1, 540);
			int c = VaultDialogViews.parseIntClamped(st.draftCols, 9, 1, 12);
			int r = VaultDialogViews.parseIntClamped(st.draftRows, 3, 1, 8);
			String info = "Preview: [" + (st.draftCategory.isBlank() ? "General" : st.draftCategory) + "] "
					+ (st.draftPageName.isBlank() ? "Page" : st.draftPageName)
					+ " — " + s + " slots in a " + c + "x" + r + " grid" + (s > c * r ? " (scrollable)" : "");
			g.centeredText(font, Component.literal(info), x + width / 2, y + height - 38, StudioThemeRenderer.textPrimary());
			return;
		}

		int treeW = st.computeTreeWidth();
		int rx = x + treeW + 8;
		int rw = Math.max(80, width - treeW - 8);

		StudioThemeRenderer.drawPanel(g, rx, y, rw, 18, StudioThemeRenderer.slotWellBg(), StudioThemeRenderer.borderSubtle());
		VaultStorage.VaultFolder folder = VaultStorage.getActiveFolder();
		VaultStorage.VaultPage page = VaultStorage.getActivePage();
		String crumb = folder == null ? "Vault" : folder.name;
		if (page != null) crumb += " / " + page.category + " / " + page.name;
		String stats = page == null ? "No page" : page.items.size() + "/" + page.totalSlots + " (" + page.gridCols + "x" + page.gridRows + ")";
		int statsW = font.width(stats);
		g.text(font, font.plainSubstrByWidth(crumb, Math.max(20, rw - statsW - 16)), rx + 6, y + 5, StudioThemeRenderer.textPrimary(), false);
		g.text(font, stats, rx + rw - statsW - 6, y + 5, StudioThemeRenderer.textSecondary(), false);

		if (st.showInventory && st.invLabelY >= 0) {
			g.text(font, "Your Inventory (Left/Right/Middle/Shift-Click Supported)", rx + 2, st.invLabelY, StudioThemeRenderer.textSecondary(), false);
		}

		String hint = st.cursorStack.isEmpty()
				? (st.multiSelectedSlots.size() > 1
					? "Selected " + st.multiSelectedSlots.size() + " slots • Drag to Trash or Click Grab • Alt+Click: Toggle"
					: "L-Click: Pick/Drag • Drag to Trash: Delete • Alt+Click: Multi-Select • R-Click: Menu")
				: "Holding " + st.cursorStack.getHoverName().getString() + " — Click Trash to Delete • L-Drag: Split • R-Drag: Place 1 • Esc: Cancel";
		g.text(font, font.plainSubstrByWidth(hint, rw), rx, y + height - 51, StudioThemeRenderer.textMuted(), false);

		trashController.renderTrashCanSlot(g, font, mouseX, mouseY);
		st.contextMenu.render(g, font, mouseX, mouseY);

		if (st.treeDragActive && st.draggingTreeNode != null) {
			String title = st.draggingTreeNode.label();
			String sub = st.dragActionPreview;
			int iconCol = switch (st.draggingTreeNode.type()) {
				case FOLDER -> 0xFFFFD166;
				case CATEGORY -> 0xFF5BC8FF;
				case PAGE -> StudioThemeConfig.get().getAccentArgb(0.5f, 255);
			};
			int pw = Math.min(180, Math.max(font.width(title) + 22, sub.isEmpty() ? 0 : font.width(sub) + 14));
			int ph = sub.isEmpty() ? 16 : 27;
			int gx = Math.min(x + width - pw - 2, mouseX + 10);
			int gy = Math.min(y + height - ph - 2, mouseY + 10);
			g.fill(gx, gy, gx + pw, gy + ph, 0xF0161C2B);
			g.outline(gx, gy, pw, ph, StudioThemeConfig.get().getAccentArgb(0.5f, 255));
			g.fill(gx + 4, gy + 4, gx + 10, gy + 10, iconCol);
			g.text(font, font.plainSubstrByWidth(title, pw - 18), gx + 14, gy + 4, StudioThemeRenderer.textPrimary(), false);
			if (!sub.isEmpty()) g.text(font, font.plainSubstrByWidth(sub, pw - 10), gx + 5, gy + 15, 0xFF99E2FF, false);
		}

		if (st.multiDragActive) {
			int count = st.countNonEmptyMultiSelected(VaultStorage.getActivePage());
			int ix = mouseX - 8;
			int iy = mouseY - 8;
			if (!st.multiDragIcon.isEmpty()) g.item(SafeItemRenderHelper.forDisplay(st.multiDragIcon), ix, iy);
			String badge = Integer.toString(count);
			int bw = Math.max(12, font.width(badge) + 6);
			g.fill(ix + 10, iy - 4, ix + 10 + bw, iy + 7, StudioThemeConfig.get().getAccentArgb(0.5f, 255));
			g.centeredText(font, Component.literal(badge), ix + 10 + bw / 2, iy - 2, 0xFFFFFFFF);
			if (!st.dragActionPreview.isEmpty()) {
				int pw = Math.min(176, font.width(st.dragActionPreview) + 10);
				int gx = Math.min(x + width - pw - 2, mouseX + 12);
				int gy = Math.min(y + height - 16, mouseY + 10);
				g.fill(gx, gy, gx + pw, gy + 14, 0xF0161C2B);
				g.outline(gx, gy, pw, 14, StudioThemeConfig.get().getAccentArgb(0.5f, 255));
				g.text(font, font.plainSubstrByWidth(st.dragActionPreview, pw - 8), gx + 4, gy + 3, 0xFF99E2FF, false);
			}
		}

		if (!st.cursorStack.isEmpty()) {
			int ix = mouseX - 8;
			int iy = mouseY - 8;
			ItemStack displayCursor = SafeItemRenderHelper.forDisplay(st.cursorStack);
			g.item(displayCursor, ix, iy);
			g.itemDecorations(font, displayCursor, ix, iy);
			if (st.itemDragMoved && !st.dragActionPreview.isEmpty()) {
				int pw = Math.min(176, font.width(st.dragActionPreview) + 10);
				int gx = Math.min(x + width - pw - 2, mouseX + 12);
				int gy = Math.min(y + height - 16, mouseY + 10);
				g.fill(gx, gy, gx + pw, gy + 14, 0xF0161C2B);
				g.outline(gx, gy, pw, 14, StudioThemeConfig.get().getAccentArgb(0.5f, 255));
				g.text(font, font.plainSubstrByWidth(st.dragActionPreview, pw - 8), gx + 4, gy + 3, 0xFF99E2FF, false);
			}
		}
	}
}
