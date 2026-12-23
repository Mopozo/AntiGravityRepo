package com.mopo.essentials.client.feature.vault;

import com.mopo.fabriclib.client.gui.widget.PlayerInventoryGridWidget;
import com.mopo.fabriclib.client.gui.widget.StudioButton;
import com.mopo.fabriclib.client.gui.widget.StudioContextMenu;
import com.mopo.fabriclib.client.gui.widget.StudioTextBox;
import com.mopo.fabriclib.client.gui.widget.VaultGridWidget;
import com.mopo.fabriclib.client.gui.widget.VaultTreeWidget;
import com.mopo.fabriclib.client.preset.VaultStorage;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Shared mutable state, enums, widget references, and small selection helpers for the Vault feature package.
 */
final class VaultState {
	enum PageFormMode {
		NONE,
		CREATE,
		EDIT
	}

	enum FocusPane {
		TREE,
		GRID
	}

	enum RenameTarget {
		NONE,
		FOLDER,
		CATEGORY,
		PAGE
	}

	enum CursorDragMode {
		NONE,
		EVEN_SPLIT,
		ONE_PER_SLOT
	}

	record SlotRef(boolean inventory, int slot) {
	}

	int selectedSlot = -1;
	final Set<Integer> multiSelectedSlots = new LinkedHashSet<>();
	FocusPane lastFocusPane = FocusPane.GRID;
	boolean showInventory = false;
	int invLabelY = -1;

	String confirmTitle = null;
	String confirmMessage = null;
	Runnable confirmAction = null;

	PageFormMode formMode = PageFormMode.NONE;
	String draftPageName = "New Page";
	String draftCategory = "General";
	String draftSlots = "27";
	String draftCols = "9";
	String draftRows = "3";

	RenameTarget renameTarget = RenameTarget.NONE;
	String renameFolderId = null;
	String renameOldCategory = null;
	VaultStorage.VaultPage renamePage = null;
	String draftRenameText = "";

	final StudioContextMenu contextMenu = new StudioContextMenu();

	// Tree drag state (folders / categories / pages)
	VaultTreeWidget.TreeNode draggingTreeNode = null;
	double treeDragStartX, treeDragStartY, treeDragCurX, treeDragCurY;
	boolean treeDragActive = false;
	VaultTreeWidget.DropPosition treeDropPos = VaultTreeWidget.DropPosition.NONE;
	String dragActionPreview = "";
	String hoverExpandKey = null;
	long hoverExpandStartMs = 0L;

	// Direct File-Explorer item drag state (single & multi-selected items)
	double itemDragStartX, itemDragStartY;
	boolean itemDragMoved = false;
	boolean multiDragPending = false;
	boolean multiDragActive = false;
	boolean multiDragCopy = false;
	SlotRef multiDragAnchor = null;
	double multiDragStartX, multiDragStartY;
	ItemStack multiDragIcon = ItemStack.EMPTY;

	// Vanilla cursor stack & chest drag-distribute state
	ItemStack cursorStack = ItemStack.EMPTY;
	SlotRef cursorOrigin = null;
	boolean cursorFromCopy = false;
	boolean justPickedUpOnMouseDown = false;
	CursorDragMode cursorDragMode = CursorDragMode.NONE;
	ItemStack dragStartCursor = ItemStack.EMPTY;
	final Set<SlotRef> dragVisitedSlots = new LinkedHashSet<>();
	final Map<SlotRef, ItemStack> dragPreSlotSnapshots = new HashMap<>();
	SlotRef singleClickCandidate = null;
	boolean didDragMultipleSlots = false;

	StudioTextBox folderNameBox;
	StudioTextBox renameBox;
	StudioTextBox formNameBox;
	StudioTextBox formCatBox;
	StudioTextBox formSlotsBox;
	StudioTextBox formColsBox;
	StudioTextBox formRowsBox;
	VaultTreeWidget treeWidget;
	VaultGridWidget gridWidget;
	PlayerInventoryGridWidget invWidget;
	StudioButton grabBtn;

	// Trash slot bounds & state
	int trashX, trashY, trashW, trashH;
	boolean trashDropHover = false;
	ItemStack lastTrashedItem = ItemStack.EMPTY;
	ItemStack lastTrashedDisplay = ItemStack.EMPTY;
	boolean cursorFromTrash = false;
	List<Component> cachedTrashTooltip = VaultTrashController.EMPTY_TRASH_TOOLTIP;

	// Current tab viewport bounds (updated in VaultTab.build)
	int x, y, width, height;

	int computeTreeWidth() {
		int minTree = Math.min(116, Math.max(84, width / 3));
		return Math.clamp((int) (width * 0.34f), minTree, 220);
	}

	void clearMultiSelection() {
		multiSelectedSlots.clear();
		if (gridWidget != null) {
			gridWidget.setMultiSelectedSlots(multiSelectedSlots);
		}
		updateMultiSelectButtons();
	}

	void updateMultiSelectButtons() {
		int selCount = multiSelectedSlots.size();
		if (grabBtn != null) {
			if (selCount > 1) {
				int itemCount = countNonEmptyMultiSelected(VaultStorage.getActivePage());
				grabBtn.setMessage(Component.literal("Grab (" + itemCount + ")"));
			} else {
				grabBtn.setMessage(Component.literal("Grab Item"));
			}
		}
	}

	int countNonEmptyMultiSelected(VaultStorage.VaultPage page) {
		if (page == null || multiSelectedSlots.isEmpty()) return 0;
		int count = 0;
		for (int s : multiSelectedSlots) {
			if (page.items.containsKey(s)) count++;
		}
		return count;
	}
}
