package com.mopo.essentials.client.feature.vault;

import com.mopo.essentials.client.feature.editor.AbstractEditorTab;
import com.mopo.essentials.client.feature.editor.EditorContext;
import com.mopo.fabriclib.client.gui.widget.StudioButton;
import com.mopo.fabriclib.client.gui.widget.StudioTextBox;
import com.mopo.fabriclib.client.gui.widget.VaultTreeWidget;
import com.mopo.fabriclib.client.preset.VaultStorage;
import net.minecraft.client.gui.Font;

import java.util.List;

/**
 * Manages Vault confirmation dialogs, page create/edit forms, inline rename, and folder/category/page deletion actions.
 */
final class VaultDialogViews {
	private final EditorContext ctx;
	private final VaultState st;
	private VaultSlotController slotController;

	VaultDialogViews(EditorContext ctx, VaultState st) {
		this.ctx = ctx;
		this.st = st;
	}

	void wire(VaultSlotController slotController) {
		this.slotController = slotController;
	}

	void clearConfirmation() {
		st.confirmTitle = null;
		st.confirmMessage = null;
		st.confirmAction = null;
	}

	void openConfirmation(String title, String message, Runnable onConfirm) {
		st.contextMenu.close();
		slotController.returnCursorStackSafely();
		st.confirmTitle = title;
		st.confirmMessage = message;
		st.confirmAction = onConfirm;
		ctx.rebuildActiveTab();
	}

	void startRename(VaultState.RenameTarget target, String folderId, String oldCat, VaultStorage.VaultPage page, String initial) {
		st.renameTarget = target;
		st.renameFolderId = folderId;
		st.renameOldCategory = oldCat;
		st.renamePage = page;
		st.draftRenameText = initial == null ? "" : initial;
		ctx.rebuildActiveTab();
	}

	void commitRename() {
		String val = st.renameBox != null ? st.renameBox.getValue().trim() : st.draftRenameText.trim();
		if (!val.isEmpty()) {
			switch (st.renameTarget) {
				case FOLDER -> {
					VaultStorage.renameFolder(st.renameFolderId, val);
					ctx.showStatus("Renamed folder to \"" + val + "\"", false);
				}
				case CATEGORY -> {
					VaultStorage.renameCategory(st.renameFolderId, st.renameOldCategory, val);
					st.treeWidget.ensureCategoryExpanded(st.renameFolderId, val);
					ctx.showStatus("Renamed category to \"" + val + "\"", false);
				}
				case PAGE -> {
					VaultStorage.renamePage(st.renamePage, val);
					ctx.showStatus("Renamed page to \"" + val + "\"", false);
				}
				case NONE -> {}
			}
		}
		cancelRename();
	}

	void cancelRename() {
		st.renameTarget = VaultState.RenameTarget.NONE;
		st.renameFolderId = null;
		st.renameOldCategory = null;
		st.renamePage = null;
		ctx.rebuildActiveTab();
	}

	void ungroupFolderAction(String folderId, String folderName) {
		if (VaultStorage.ungroupFolder(folderId)) {
			st.selectedSlot = -1;
			st.multiSelectedSlots.clear();
			ctx.showStatus("Ungrouped folder \"" + folderName + "\" (child folders & pages preserved).", false);
			ctx.rebuildActiveTab();
		} else {
			ctx.showStatus("Cannot delete or ungroup the last folder.", true);
		}
	}

	void ungroupCategoryAction(String folderId, String category) {
		int moved = VaultStorage.ungroupCategory(folderId, category);
		if (moved > 0) {
			if (st.treeWidget != null) {
				st.treeWidget.ensureFolderExpanded(folderId);
				st.treeWidget.ensureCategoryExpanded(folderId, "General");
			}
			ctx.showStatus("Ungrouped category \"" + category + "\" (" + moved + " page(s) moved to General).", false);
			ctx.rebuildActiveTab();
		} else {
			ctx.showStatus("Category is already ungrouped.", false);
		}
	}

	void requestDeletePage(String folderId, VaultStorage.VaultPage page) {
		if (folderId == null || page == null) return;
		int itemCount = VaultStorage.countItemsInPage(page);
		if (itemCount > 0) {
			openConfirmation(
					"Delete Vault Page?",
					"\"" + page.name + "\" contains " + itemCount + " item" + (itemCount == 1 ? "" : "s") + ". Delete permanently?",
					() -> performDeletePage(folderId, page)
			);
		} else {
			performDeletePage(folderId, page);
		}
	}

	private void performDeletePage(String folderId, VaultStorage.VaultPage page) {
		if (VaultStorage.deletePage(folderId, page.id)) {
			st.selectedSlot = -1;
			st.multiSelectedSlots.clear();
			ctx.showStatus("Deleted page \"" + page.name + "\"", false);
			ctx.rebuildActiveTab();
		}
	}

	void requestDeleteCategory(String folderId, String category) {
		if (folderId == null || category == null) return;
		int itemCount = VaultStorage.countItemsInCategory(folderId, category);
		int pageCount = VaultStorage.countPagesInCategory(folderId, category);
		if (itemCount > 0) {
			openConfirmation(
					"Delete Vault Category?",
					"\"" + category + "\" contains " + pageCount + " page(s) with " + itemCount + " item(s). Delete permanently?",
					() -> performDeleteCategory(folderId, category)
			);
		} else {
			performDeleteCategory(folderId, category);
		}
	}

	private void performDeleteCategory(String folderId, String category) {
		int removed = VaultStorage.deleteCategory(folderId, category);
		st.selectedSlot = -1;
		st.multiSelectedSlots.clear();
		ctx.showStatus("Deleted category \"" + category + "\" (" + removed + " pages)", false);
		ctx.rebuildActiveTab();
	}

	void deleteSelectedTreeItem() {
		if (st.treeWidget == null) return;
		VaultTreeWidget.TreeNode node = st.treeWidget.getSelectedNode();
		if (node == null) return;
		switch (node.type()) {
			case PAGE -> requestDeletePage(node.folderId(), node.page());
			case CATEGORY -> requestDeleteCategory(node.folderId(), node.category());
			case FOLDER -> ungroupFolderAction(node.folderId(), node.label());
		}
	}

	void buildConfirmView(AbstractEditorTab.WidgetAdder adder) {
		int boxW = Math.min(280, Math.max(180, st.width - 24));
		int boxH = 88;
		int bx = st.x + (st.width - boxW) / 2;
		int by = st.y + (st.height - boxH) / 2;
		int btnW = (boxW - 24) / 2;
		int btnY = by + boxH - 26;

		adder.add(new StudioButton(bx + 8, btnY, btnW, 19, "Delete", StudioButton.Variant.DANGER, b -> {
			Runnable act = st.confirmAction;
			clearConfirmation();
			if (act != null) {
				act.run();
			} else {
				ctx.rebuildActiveTab();
			}
		}));
		adder.add(new StudioButton(bx + boxW - btnW - 8, btnY, btnW, 19, "Cancel", StudioButton.Variant.DEFAULT, b -> {
			clearConfirmation();
			ctx.rebuildActiveTab();
		}));
	}

	void buildPageForm(Font font, AbstractEditorTab.WidgetAdder adder, VaultStorage.VaultFolder folder, VaultStorage.VaultPage editing) {
		int curY = st.y + 14;
		int halfW = (st.width - 8) / 2;

		st.formNameBox = adder.add(new StudioTextBox(font, st.x, curY, halfW, 20, "Page Name"));
		st.formNameBox.setValue(st.draftPageName);
		st.formNameBox.setResponder(s -> st.draftPageName = s);

		st.formCatBox = adder.add(new StudioTextBox(font, st.x + halfW + 8, curY, halfW, 20, "Category (e.g. Weapons)"));
		st.formCatBox.setValue(st.draftCategory);
		st.formCatBox.setResponder(s -> st.draftCategory = s);
		curY += 24;

		String[] quickCats = {"General", "Weapons", "Armor", "Tools", "Consumables", "Cosmetics"};
		int qcCols = 3;
		int qcW = (st.width - 8) / qcCols;
		for (int i = 0; i < quickCats.length; i++) {
			String cat = quickCats[i];
			adder.add(new StudioButton(st.x + (i % qcCols) * (qcW + 4), curY + (i / qcCols) * 19, qcW, 17, cat, StudioButton.Variant.CHIP, b -> {
				st.draftCategory = cat;
				st.formCatBox.setValue(cat);
			}));
		}
		curY += 50;

		int col3 = (st.width - 12) / 3;
		st.formSlotsBox = adder.add(new StudioTextBox(font, st.x, curY, col3, 20, "Total Slots (1-540)"));
		st.formSlotsBox.setValue(st.draftSlots);
		st.formSlotsBox.setResponder(s -> st.draftSlots = s);

		st.formColsBox = adder.add(new StudioTextBox(font, st.x + col3 + 6, curY, col3, 20, "Grid Width / Cols (1-12)"));
		st.formColsBox.setValue(st.draftCols);
		st.formColsBox.setResponder(s -> st.draftCols = s);

		st.formRowsBox = adder.add(new StudioTextBox(font, st.x + (col3 + 6) * 2, curY, col3, 20, "Grid Height / Rows (1-8)"));
		st.formRowsBox.setValue(st.draftRows);
		st.formRowsBox.setResponder(s -> st.draftRows = s);
		curY += 25;

		record GridPreset(String label, int slots, int cols, int rows) {}
		List<GridPreset> gPresets = List.of(
				new GridPreset("5x3 (15)", 15, 5, 3),
				new GridPreset("9x3 (27)", 27, 9, 3),
				new GridPreset("9x6 (54)", 54, 9, 6),
				new GridPreset("10x5 (50)", 50, 10, 5),
				new GridPreset("12x6 (72)", 72, 12, 6),
				new GridPreset("9x6 Scroll (180)", 180, 9, 6)
		);
		int gpCols = 3;
		int gpW = (st.width - 8) / gpCols;
		for (int i = 0; i < gPresets.size(); i++) {
			GridPreset gp = gPresets.get(i);
			adder.add(new StudioButton(st.x + (i % gpCols) * (gpW + 4), curY + (i / gpCols) * 20, gpW, 18, gp.label(), StudioButton.Variant.CHIP, b -> {
				st.draftSlots = Integer.toString(gp.slots());
				st.draftCols = Integer.toString(gp.cols());
				st.draftRows = Integer.toString(gp.rows());
				st.formSlotsBox.setValue(st.draftSlots);
				st.formColsBox.setValue(st.draftCols);
				st.formRowsBox.setValue(st.draftRows);
			}));
		}

		int btnY = st.y + st.height - 22;
		int bw = (st.width - 8) / 2;
		String submitLabel = st.formMode == VaultState.PageFormMode.CREATE ? "Create Page" : "Save Page Settings";
		adder.add(new StudioButton(st.x, btnY, bw, 20, submitLabel, StudioButton.Variant.PRIMARY, b -> {
			int totalSlots = parseIntClamped(st.formSlotsBox.getValue(), 27, 1, 540);
			int cols = parseIntClamped(st.formColsBox.getValue(), 9, 1, 12);
			int rows = parseIntClamped(st.formRowsBox.getValue(), 3, 1, 8);
			String name = st.formNameBox.getValue().trim();
			String cat = st.formCatBox.getValue().trim();

			if (st.formMode == VaultState.PageFormMode.CREATE && folder != null) {
				var created = VaultStorage.createPage(folder.id, name, cat, totalSlots, cols, rows);
				st.treeWidget.ensureFolderExpanded(folder.id);
				st.treeWidget.ensureCategoryExpanded(folder.id, created.category);
				st.selectedSlot = -1;
				ctx.showStatus("Created page \"" + created.name + "\" (" + totalSlots + " slots, " + cols + "x" + rows + ")", false);
			} else if (st.formMode == VaultState.PageFormMode.EDIT && editing != null) {
				VaultStorage.updatePage(editing, name, cat, totalSlots, cols, rows);
				if (folder != null) {
					st.treeWidget.ensureFolderExpanded(folder.id);
					st.treeWidget.ensureCategoryExpanded(folder.id, editing.category);
				}
				ctx.showStatus("Updated page \"" + editing.name + "\"", false);
			}
			st.formMode = VaultState.PageFormMode.NONE;
			ctx.rebuildActiveTab();
		}));

		adder.add(new StudioButton(st.x + bw + 8, btnY, bw, 20, "Cancel", StudioButton.Variant.DEFAULT, b -> {
			st.formMode = VaultState.PageFormMode.NONE;
			ctx.rebuildActiveTab();
		}));
	}

	static int parseIntClamped(String raw, int fallback, int min, int max) {
		try {
			return Math.clamp(Integer.parseInt(raw.trim()), min, max);
		} catch (Exception e) {
			return fallback;
		}
	}
}
