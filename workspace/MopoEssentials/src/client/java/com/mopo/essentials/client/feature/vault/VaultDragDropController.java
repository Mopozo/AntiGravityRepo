package com.mopo.essentials.client.feature.vault;

import com.mopo.essentials.client.feature.editor.EditorContext;
import com.mopo.essentials.client.net.ItemSyncService;
import com.mopo.fabriclib.client.gui.widget.VaultTreeWidget;
import com.mopo.fabriclib.client.preset.VaultStorage;
import com.mopo.fabriclib.client.util.SafeItemRenderHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Handles drag-and-drop interactions for tree nodes, single items, multi-selected items, and cursor drag modes.
 */
final class VaultDragDropController {
	private final EditorContext ctx;
	private final VaultState st;
	private final VaultSlotController slotController;
	private final VaultTrashController trashController;

	VaultDragDropController(EditorContext ctx, VaultState st,
	                        VaultSlotController slotController, VaultTrashController trashController) {
		this.ctx = ctx;
		this.st = st;
		this.slotController = slotController;
		this.trashController = trashController;
	}

	boolean handleMouseDragged(MouseButtonEvent event) {
		if (st.formMode != VaultState.PageFormMode.NONE || st.confirmAction != null) return false;
		double mx = event.x();
		double my = event.y();

		if (st.draggingTreeNode != null) {
			st.treeDragCurX = mx;
			st.treeDragCurY = my;
			if (!st.treeDragActive && Math.hypot(mx - st.treeDragStartX, my - st.treeDragStartY) >= 5.0) {
				st.treeDragActive = true;
				if (st.treeWidget != null) st.treeWidget.cancelPendingActivation();
			}
			if (st.treeDragActive && st.treeWidget != null) {
				updateTreeDragHover(st.draggingTreeNode, mx, my);
			}
			return true;
		}

		if (st.multiDragPending) {
			if (!st.multiDragActive && Math.hypot(mx - st.multiDragStartX, my - st.multiDragStartY) >= 5.0) {
				st.multiDragActive = true;
			}
			if (st.multiDragActive) {
				int itemCount = st.countNonEmptyMultiSelected(VaultStorage.getActivePage());
				updateItemDragHover(mx, my, itemCount, st.multiDragCopy);
			}
			return true;
		}

		if (st.justPickedUpOnMouseDown && !st.cursorStack.isEmpty()) {
			if (!st.itemDragMoved && Math.hypot(mx - st.itemDragStartX, my - st.itemDragStartY) >= 5.0) {
				st.itemDragMoved = true;
			}
			if (st.itemDragMoved) {
				updateItemDragHover(mx, my, 1, st.cursorFromCopy);
				return true;
			}
		}

		if (st.cursorDragMode == VaultState.CursorDragMode.ONE_PER_SLOT && !st.cursorStack.isEmpty()) {
			VaultState.SlotRef ref = slotController.slotRefAt(mx, my);
			if (ref != null && slotController.placeOneFromCursorInto(ref)) {
				st.didDragMultipleSlots = true;
				slotController.updateDragHighlights();
			}
			return true;
		}

		if (st.cursorDragMode == VaultState.CursorDragMode.EVEN_SPLIT && !st.dragStartCursor.isEmpty()) {
			VaultState.SlotRef ref = slotController.slotRefAt(mx, my);
			if (ref != null && !st.dragVisitedSlots.contains(ref) && st.dragVisitedSlots.size() < st.dragStartCursor.getCount()) {
				ItemStack cur = slotController.readSlot(ref);
				if (slotController.isEligibleForEvenSplit(cur, st.dragStartCursor)) {
					st.dragPreSlotSnapshots.put(ref, cur.copy());
					st.dragVisitedSlots.add(ref);
					st.didDragMultipleSlots = st.dragVisitedSlots.size() > 1;
					if (st.didDragMultipleSlots) slotController.recomputeEvenSplit();
					slotController.updateDragHighlights();
				}
			}
			return true;
		}

		return false;
	}

	boolean handleMouseReleased(MouseButtonEvent event) {
		double mx = event.x();
		double my = event.y();
		st.hoverExpandKey = null;

		if (st.draggingTreeNode != null) {
			VaultTreeWidget.TreeNode src = st.draggingTreeNode;
			boolean activeDrag = st.treeDragActive;
			VaultTreeWidget.DropPosition dropPos = st.treeDropPos;
			st.draggingTreeNode = null;
			st.treeDragActive = false;
			st.treeDropPos = VaultTreeWidget.DropPosition.NONE;
			slotController.clearCursorDragHighlights();
			if (activeDrag) {
				handleTreeNodeDrop(src, mx, my, dropPos);
				return true;
			}
			if (st.treeWidget != null) st.treeWidget.completePendingActivation();
			return false;
		}

		if (st.multiDragPending) {
			boolean wasDragged = st.multiDragActive;
			boolean copyMode = st.multiDragCopy;
			VaultState.SlotRef anchor = st.multiDragAnchor;
			st.multiDragPending = false;
			st.multiDragActive = false;
			st.multiDragAnchor = null;
			st.multiDragIcon = ItemStack.EMPTY;
			slotController.clearCursorDragHighlights();

			if (wasDragged) {
				handleMultiItemsDrop(mx, my, copyMode);
				return true;
			}
			if (anchor != null) {
				st.clearMultiSelection();
				st.selectedSlot = anchor.slot();
				if (st.gridWidget != null) st.gridWidget.setSelectedSlot(st.selectedSlot);
				ItemStack existing = slotController.readSlot(anchor);
				if (!existing.isEmpty()) {
					if (copyMode) {
						st.cursorStack = existing.copy();
						st.cursorOrigin = null;
						st.cursorFromCopy = true;
					} else if (slotController.writeSlot(anchor, ItemStack.EMPTY)) {
						st.cursorStack = existing.copy();
						st.cursorOrigin = anchor;
						st.cursorFromCopy = false;
					}
				}
			}
			return true;
		}

		if (st.justPickedUpOnMouseDown) {
			st.justPickedUpOnMouseDown = false;
			boolean dragged = st.itemDragMoved;
			st.itemDragMoved = false;
			slotController.clearCursorDragHighlights();
			if (dragged && !st.cursorStack.isEmpty()) {
				handleSingleItemDirectDrop(mx, my);
				return true;
			}
		}

		if (st.cursorDragMode != VaultState.CursorDragMode.NONE) {
			VaultState.CursorDragMode mode = st.cursorDragMode;
			st.cursorDragMode = VaultState.CursorDragMode.NONE;
			boolean singleTargetLeftClick = mode == VaultState.CursorDragMode.EVEN_SPLIT && !st.didDragMultipleSlots && st.singleClickCandidate != null;
			VaultState.SlotRef targetRef = st.singleClickCandidate;
			st.dragStartCursor = ItemStack.EMPTY;
			st.dragVisitedSlots.clear();
			st.dragPreSlotSnapshots.clear();
			st.singleClickCandidate = null;
			st.didDragMultipleSlots = false;
			slotController.clearCursorDragHighlights();

			if (singleTargetLeftClick) slotController.performSingleLeftDrop(targetRef);
			return true;
		}

		return false;
	}

	private void updateTreeHoverAutoExpandAndScroll(double mx, double my, VaultTreeWidget.TreeNode target) {
		if (st.treeWidget == null || !st.treeWidget.isMouseOver(mx, my)) {
			st.hoverExpandKey = null;
			return;
		}
		if (my < st.treeWidget.getY() + 12) st.treeWidget.scrollByPixels(-3.5);
		else if (my > st.treeWidget.getY() + st.treeWidget.getHeight() - 12) st.treeWidget.scrollByPixels(3.5);
		if (target == null) {
			st.hoverExpandKey = null;
			return;
		}
		String key = null;
		boolean collapsed = false;
		if (target.type() == VaultTreeWidget.NodeType.FOLDER) {
			key = "F:" + target.folderId();
			collapsed = !st.treeWidget.isFolderExpanded(target.folderId());
		} else if (target.type() == VaultTreeWidget.NodeType.CATEGORY) {
			key = "C:" + target.folderId() + "::" + target.category().toLowerCase();
			collapsed = !st.treeWidget.isCategoryExpanded(target.folderId(), target.category());
		}
		if (!collapsed || key == null) {
			st.hoverExpandKey = null;
			return;
		}
		long now = System.currentTimeMillis();
		if (!key.equals(st.hoverExpandKey)) {
			st.hoverExpandKey = key;
			st.hoverExpandStartMs = now;
		} else if (now - st.hoverExpandStartMs >= 450L) {
			if (target.type() == VaultTreeWidget.NodeType.FOLDER) st.treeWidget.ensureFolderExpanded(target.folderId());
			else st.treeWidget.ensureCategoryExpanded(target.folderId(), target.category());
			st.treeWidget.rebuildTree();
			st.hoverExpandKey = null;
		}
	}

	private void updateTreeDragHover(VaultTreeWidget.TreeNode src, double mx, double my) {
		st.treeDropPos = VaultTreeWidget.DropPosition.NONE;
		st.dragActionPreview = "";
		st.trashDropHover = false;
		st.treeWidget.setDropHighlight(null, VaultTreeWidget.DropPosition.NONE, false);
		if (trashController.isOverTrashSlot(mx, my)) {
			st.hoverExpandKey = null;
			st.trashDropHover = true;
			st.dragActionPreview = switch (src.type()) {
				case FOLDER -> "Ungroup / Delete " + src.label();
				case CATEGORY -> "Delete Category " + src.label();
				case PAGE -> "Delete Page " + src.label();
			};
			return;
		}
		if (!st.treeWidget.isMouseOver(mx, my)) {
			st.hoverExpandKey = null;
			return;
		}
		var target = st.treeWidget.getNodeAt(mx, my);
		updateTreeHoverAutoExpandAndScroll(mx, my, target);

		if (target == null) {
			if (src.type() == VaultTreeWidget.NodeType.FOLDER) {
				var f = VaultStorage.findFolderById(src.folderId());
				if (f != null && f.parentId != null) {
					st.treeWidget.setDropHighlight(null, VaultTreeWidget.DropPosition.NONE, true);
					st.dragActionPreview = "Move to Root";
				}
			}
			return;
		}

		VaultTreeWidget.DropPosition rawPos = st.treeWidget.getDropPositionAt(my, target);
		switch (src.type()) {
			case FOLDER -> {
				if (target.folderId().equals(src.folderId()) || VaultStorage.isDescendantFolder(src.folderId(), target.folderId())) {
					st.dragActionPreview = "Invalid target";
					return;
				}
				if (target.type() == VaultTreeWidget.NodeType.FOLDER) {
					st.treeDropPos = rawPos;
					st.treeWidget.setDropHighlight(target, rawPos, false);
					st.dragActionPreview = switch (rawPos) {
						case BEFORE -> "Move above " + target.label();
						case AFTER -> "Move below " + target.label();
						default -> "Move into " + target.label();
					};
				} else {
					st.treeDropPos = VaultTreeWidget.DropPosition.INTO;
					st.treeWidget.setDropHighlight(target, VaultTreeWidget.DropPosition.INTO, false);
					var f = VaultStorage.findFolderById(target.folderId());
					st.dragActionPreview = "Move into " + (f != null ? f.name : "folder");
				}
			}
			case CATEGORY -> {
				if (target.type() == VaultTreeWidget.NodeType.CATEGORY) {
					if (src.folderId().equals(target.folderId()) && src.category().equalsIgnoreCase(target.category())) return;
					st.treeDropPos = rawPos;
					st.treeWidget.setDropHighlight(target, rawPos, false);
					st.dragActionPreview = switch (rawPos) {
						case BEFORE -> "Move above " + target.label();
						case AFTER -> "Move below " + target.label();
						default -> "Merge into " + target.label();
					};
				} else {
					if (src.folderId().equals(target.folderId())) return;
					st.treeDropPos = VaultTreeWidget.DropPosition.INTO;
					st.treeWidget.setDropHighlight(target, VaultTreeWidget.DropPosition.INTO, false);
					var f = VaultStorage.findFolderById(target.folderId());
					st.dragActionPreview = "Move into " + (f != null ? f.name : "folder");
				}
			}
			case PAGE -> {
				if (target.type() == VaultTreeWidget.NodeType.PAGE) {
					if (target.page() != null && src.page() != null && target.page().id.equals(src.page().id)) return;
					VaultTreeWidget.DropPosition pPos = rawPos == VaultTreeWidget.DropPosition.BEFORE
							? VaultTreeWidget.DropPosition.BEFORE : VaultTreeWidget.DropPosition.AFTER;
					st.treeDropPos = pPos;
					st.treeWidget.setDropHighlight(target, pPos, false);
					st.dragActionPreview = (pPos == VaultTreeWidget.DropPosition.BEFORE ? "Move above " : "Move below ") + target.label();
				} else {
					st.treeDropPos = VaultTreeWidget.DropPosition.INTO;
					st.treeWidget.setDropHighlight(target, VaultTreeWidget.DropPosition.INTO, false);
					st.dragActionPreview = "Move into " + target.label();
				}
			}
		}
	}

	private void updateItemDragHover(double mx, double my, int itemCount, boolean copyMode) {
		slotController.clearCursorDragHighlights();
		String verb = copyMode ? "Copy" : "Move";
		String qty = itemCount > 1 ? (" " + itemCount + " items") : "";

		if (trashController.isOverTrashSlot(mx, my)) {
			st.hoverExpandKey = null;
			st.trashDropHover = true;
			st.dragActionPreview = itemCount > 1 ? ("Trash " + itemCount + " items") : "Drop to Trash";
			return;
		}
		if (st.treeWidget != null && st.treeWidget.isMouseOver(mx, my)) {
			var target = st.treeWidget.getNodeAt(mx, my);
			updateTreeHoverAutoExpandAndScroll(mx, my, target);
			if (target != null) {
				st.treeWidget.setDropHighlight(target, VaultTreeWidget.DropPosition.INTO, false);
				st.dragActionPreview = verb + qty + " -> " + target.label();
			}
			return;
		}
		st.hoverExpandKey = null;

		if (st.gridWidget != null && st.gridWidget.isMouseOver(mx, my)) {
			int s = st.gridWidget.getSlotAt(mx, my);
			if (s >= 0) {
				st.gridWidget.setDropHighlightSlot(s);
				if (itemCount > 1) {
					st.dragActionPreview = verb + qty + " -> Slot #" + (s + 1);
				} else if (st.cursorOrigin != null && (st.cursorOrigin.inventory() || st.cursorOrigin.slot() != s)) {
					ItemStack dest = slotController.readSlot(new VaultState.SlotRef(false, s));
					if (!dest.isEmpty() && !ItemStack.isSameItemSameComponents(dest, st.cursorStack)) {
						st.dragActionPreview = copyMode ? "Replace Slot #" + (s + 1) : "Swap with Slot #" + (s + 1);
					} else {
						st.dragActionPreview = verb + " -> Slot #" + (s + 1);
					}
				}
			}
			return;
		}

		if (st.invWidget != null && st.invWidget.isMouseOver(mx, my)) {
			int s = st.invWidget.getSlotAt(mx, my);
			if (s >= 0) {
				st.invWidget.setDropHighlightSlot(s);
				st.dragActionPreview = verb + qty + " -> Inventory";
			}
		}
	}

	private void handleSingleItemDirectDrop(double mx, double my) {
		if (trashController.isOverTrashSlot(mx, my)) {
			ItemStack trashed = st.cursorStack.copy();
			trashController.setLastTrashedItem(trashed);
			st.cursorStack = ItemStack.EMPTY;
			st.cursorOrigin = null;
			st.cursorFromCopy = false;
			st.cursorFromTrash = false;
			if (st.treeWidget != null) st.treeWidget.rebuildTree();
			ctx.showStatus("Trashed " + trashed.getHoverName().getString()
					+ (trashed.getCount() > 1 ? " x" + trashed.getCount() : "")
					+ " (click Trash slot to undo).", false);
			return;
		}

		if (st.treeWidget != null && st.treeWidget.isMouseOver(mx, my)) {
			var targetNode = st.treeWidget.getNodeAt(mx, my);
			VaultStorage.VaultPage targetPage = targetNode != null ? resolveOrCreateDropPage(targetNode) : null;
			if (targetPage != null) {
				ItemStack moving = st.cursorStack.copy();
				ItemStack rem = slotController.mergeIntoVaultPage(targetPage, moving);
				if (rem.getCount() < moving.getCount()) {
					String verb = st.cursorFromCopy ? "Copied " : "Moved ";
					ctx.showStatus(verb + moving.getHoverName().getString() + " -> " + targetPage.name, false);
					st.cursorStack = rem;
					if (st.cursorStack.isEmpty()) {
						st.cursorOrigin = null;
						st.cursorFromCopy = false;
					} else {
						slotController.returnCursorStackSafely();
					}
					if (st.treeWidget != null) st.treeWidget.rebuildTree();
					return;
				}
				ctx.showStatus("Target page \"" + targetPage.name + "\" is full.", true);
			}
			slotController.returnCursorStackSafely();
			return;
		}

		VaultState.SlotRef targetRef = slotController.slotRefAt(mx, my);
		if (targetRef != null) {
			if (st.cursorOrigin != null && targetRef.equals(st.cursorOrigin)) {
				slotController.returnCursorStackSafely();
				return;
			}
			VaultState.SlotRef origin = st.cursorOrigin;
			boolean isCrossContainerCopy = (origin != null && origin.inventory() != targetRef.inventory()) || st.cursorFromCopy;
			ItemStack droppedItem = st.cursorStack.copy();
			slotController.performSingleLeftDrop(targetRef);
			if (!st.cursorStack.isEmpty() && !isCrossContainerCopy && origin != null) {
				ItemStack atOrigin = slotController.readSlot(origin);
				if (atOrigin.isEmpty() && slotController.writeSlot(origin, st.cursorStack.copy())) {
					st.cursorStack = ItemStack.EMPTY;
					st.cursorOrigin = null;
					st.cursorFromCopy = false;
				} else {
					slotController.returnCursorStackSafely();
				}
			}
			if (st.cursorStack.isEmpty()) {
				ctx.showStatus((isCrossContainerCopy ? "Copied " : "Moved ") + droppedItem.getHoverName().getString()
						+ (targetRef.inventory() ? " -> Inventory." : " -> Slot #" + (targetRef.slot() + 1) + "."), false);
			}
			return;
		}

		slotController.returnCursorStackSafely();
	}

	private void handleMultiItemsDrop(double mx, double my, boolean copyMode) {
		VaultStorage.VaultPage activePage = VaultStorage.getActivePage();
		if (activePage == null || st.multiSelectedSlots.isEmpty()) return;

		List<Integer> sourceSlots = new ArrayList<>();
		for (int s : st.multiSelectedSlots) {
			if (activePage.items.containsKey(s)) sourceSlots.add(s);
		}
		if (sourceSlots.isEmpty()) return;

		if (trashController.isOverTrashSlot(mx, my)) {
			ItemStack last = ItemStack.EMPTY;
			int trashed = 0;
			for (int s : sourceSlots) {
				ItemStack item = VaultStorage.getSlotItem(activePage, s, ctx.registries());
				if (!item.isEmpty()) {
					last = item;
					if (!copyMode) VaultStorage.clearSlotItem(activePage, s);
					trashed++;
				}
			}
			if (!last.isEmpty()) trashController.setLastTrashedItem(last);
			st.clearMultiSelection();
			if (st.treeWidget != null) st.treeWidget.rebuildTree();
			ctx.showStatus("Trashed " + trashed + " item(s) (click Trash slot to recover last).", trashed == 0);
			return;
		}

		if (st.treeWidget != null && st.treeWidget.isMouseOver(mx, my)) {
			var targetNode = st.treeWidget.getNodeAt(mx, my);
			VaultStorage.VaultPage targetPage = targetNode != null ? resolveOrCreateDropPage(targetNode) : null;
			if (targetPage == null || targetPage == activePage) return;
			int moved = 0;
			int full = 0;
			for (int s : sourceSlots) {
				ItemStack item = VaultStorage.getSlotItem(activePage, s, ctx.registries());
				if (item.isEmpty()) continue;
				ItemStack rem = slotController.mergeIntoVaultPage(targetPage, item);
				if (rem.getCount() < item.getCount()) {
					moved++;
					if (!copyMode) {
						if (rem.isEmpty()) VaultStorage.clearSlotItem(activePage, s);
						else VaultStorage.setSlotItem(activePage, s, rem, ctx.registries());
					}
				} else {
					full++;
				}
			}
			st.clearMultiSelection();
			if (st.treeWidget != null) st.treeWidget.rebuildTree();
			ctx.showStatus((copyMode ? "Copied " : "Moved ") + moved + " item(s) -> " + targetPage.name
					+ (full > 0 ? " (" + full + " didn't fit)" : "!"), moved == 0);
			return;
		}

		if (st.invWidget != null && st.invWidget.isMouseOver(mx, my)) {
			Minecraft mc = Minecraft.getInstance();
			int startInvSlot = st.invWidget.getSlotAt(mx, my);
			int copied = 0;
			boolean canModifyInv = ItemSyncService.canGrabFromVault(mc) && mc.player != null;
			for (int i = 0; i < sourceSlots.size(); i++) {
				ItemStack item = VaultStorage.getSlotItem(activePage, sourceSlots.get(i), ctx.registries());
				if (item.isEmpty()) continue;
				ItemStack safeSt = SafeItemRenderHelper.forDisplay(item);
				boolean placed = false;
				if (canModifyInv && i == 0 && startInvSlot >= 0 && mc.player.getInventory().getItem(startInvSlot).isEmpty()) {
					placed = ItemSyncService.applyItem(mc, startInvSlot, safeSt).success();
				}
				if (!placed) placed = ItemSyncService.grabItem(mc, safeSt, true).success();
				if (placed) copied++;
			}
			st.clearMultiSelection();
			if (st.treeWidget != null) st.treeWidget.rebuildTree();
			ctx.showStatus("Copied " + copied + " item(s) -> Inventory!", copied == 0);
			return;
		}

		if (st.gridWidget != null && st.gridWidget.isMouseOver(mx, my)) {
			int dropSlot = st.gridWidget.getSlotAt(mx, my);
			if (dropSlot < 0 || st.multiSelectedSlots.contains(dropSlot)) return;
			List<ItemStack> payload = new ArrayList<>();
			for (int s : sourceSlots) {
				ItemStack item = VaultStorage.getSlotItem(activePage, s, ctx.registries());
				if (!item.isEmpty()) payload.add(item);
			}
			if (!copyMode) {
				for (int s : sourceSlots) VaultStorage.clearSlotItem(activePage, s);
			}
			Set<Integer> nextSelected = new LinkedHashSet<>();
			int placed = 0;
			int cursor = dropSlot;
			for (ItemStack item : payload) {
				int dst = -1;
				for (int probe = 0; probe < activePage.totalSlots; probe++) {
					int idx = (cursor + probe) % activePage.totalSlots;
					if (!activePage.items.containsKey(idx)) {
						dst = idx;
						cursor = (idx + 1) % activePage.totalSlots;
						break;
					}
				}
				if (dst >= 0 && VaultStorage.setSlotItem(activePage, dst, item, ctx.registries())) {
					nextSelected.add(dst);
					placed++;
				}
			}
			st.multiSelectedSlots.clear();
			st.multiSelectedSlots.addAll(nextSelected);
			st.selectedSlot = nextSelected.isEmpty() ? -1 : nextSelected.iterator().next();
			st.gridWidget.setSelectedSlot(st.selectedSlot);
			st.gridWidget.setMultiSelectedSlots(st.multiSelectedSlots);
			st.updateMultiSelectButtons();
			if (st.treeWidget != null) st.treeWidget.rebuildTree();
			ctx.showStatus((copyMode ? "Copied " : "Moved ") + placed + " item(s) -> Slot #" + (dropSlot + 1) + ".", placed == 0);
		}
	}

	private VaultStorage.VaultPage resolveOrCreateDropPage(VaultTreeWidget.TreeNode targetNode) {
		VaultStorage.VaultPage found = resolveDropPage(targetNode);
		if (found != null) return found;
		if (targetNode.type() == VaultTreeWidget.NodeType.FOLDER) {
			VaultStorage.VaultFolder f = VaultStorage.findFolderById(targetNode.folderId());
			if (f != null && f.pages.isEmpty()) {
				VaultStorage.VaultPage created = VaultStorage.createPage(f.id, "Main Stash", "General", 27, 9, 3);
				if (st.treeWidget != null) {
					st.treeWidget.ensureFolderExpanded(f.id);
					st.treeWidget.ensureCategoryExpanded(f.id, created.category);
				}
				return created;
			}
		}
		return null;
	}

	private VaultStorage.VaultPage resolveDropPage(VaultTreeWidget.TreeNode targetNode) {
		if (targetNode.type() == VaultTreeWidget.NodeType.PAGE) return targetNode.page();
		VaultStorage.VaultFolder f = VaultStorage.findFolderById(targetNode.folderId());
		if (f == null) return null;
		String catFilter = targetNode.type() == VaultTreeWidget.NodeType.CATEGORY ? targetNode.category() : null;
		List<VaultStorage.VaultPage> candidates = VaultStorage.getSortedPages(f, catFilter);
		for (var p : candidates) {
			if (VaultStorage.findFirstEmptySlot(p) >= 0) return p;
		}
		return candidates.isEmpty() ? null : candidates.get(0);
	}

	private void handleTreeNodeDrop(VaultTreeWidget.TreeNode src, double mx, double my, VaultTreeWidget.DropPosition dropPos) {
		if (trashController.isOverTrashSlot(mx, my)) {
			trashController.trashTreeNode(src);
			return;
		}
		if (st.treeWidget == null || !st.treeWidget.isMouseOver(mx, my)) return;
		var target = st.treeWidget.getNodeAt(mx, my);

		if (src.type() == VaultTreeWidget.NodeType.PAGE && target != null) {
			if (target.type() == VaultTreeWidget.NodeType.PAGE && target.page() != null && src.page() != null) {
				boolean after = dropPos != VaultTreeWidget.DropPosition.BEFORE;
				if (VaultStorage.reorderPage(src.folderId(), src.page().id, target.folderId(), target.page().id, after)) {
					st.treeWidget.ensureFolderExpanded(target.folderId());
					st.treeWidget.ensureCategoryExpanded(target.folderId(), target.category());
					ctx.showStatus("Moved \"" + src.page().name + "\" " + (after ? "below " : "above ") + target.page().name, false);
					ctx.rebuildActiveTab();
				}
				return;
			}
			String dstFolderId = target.folderId();
			String dstCategory = target.type() == VaultTreeWidget.NodeType.CATEGORY ? target.category() : src.category();
			if (VaultStorage.movePage(src.folderId(), src.page().id, dstFolderId, dstCategory)) {
				st.treeWidget.ensureFolderExpanded(dstFolderId);
				st.treeWidget.ensureCategoryExpanded(dstFolderId, dstCategory);
				ctx.showStatus("Moved \"" + src.page().name + "\" into " + dstCategory, false);
				ctx.rebuildActiveTab();
			}
			return;
		}

		if (src.type() == VaultTreeWidget.NodeType.CATEGORY && target != null) {
			if (target.type() == VaultTreeWidget.NodeType.CATEGORY) {
				if (dropPos == VaultTreeWidget.DropPosition.INTO) {
					int count = VaultStorage.mergeOrMoveCategory(src.folderId(), src.category(), target.folderId(), target.category());
					if (count > 0) {
						st.treeWidget.ensureFolderExpanded(target.folderId());
						st.treeWidget.ensureCategoryExpanded(target.folderId(), target.category());
						ctx.showStatus("Merged \"" + src.category() + "\" (" + count + " pages) into " + target.category(), false);
						ctx.rebuildActiveTab();
					}
				} else {
					boolean after = dropPos == VaultTreeWidget.DropPosition.AFTER;
					int count = VaultStorage.reorderCategory(src.folderId(), src.category(), target.folderId(), target.category(), after);
					if (count > 0) {
						st.treeWidget.ensureFolderExpanded(target.folderId());
						st.treeWidget.ensureCategoryExpanded(target.folderId(), src.category());
						ctx.showStatus("Moved category \"" + src.category() + "\" " + (after ? "below " : "above ") + target.category(), false);
						ctx.rebuildActiveTab();
					}
				}
				return;
			}
			String dstFolderId = target.folderId();
			if (!src.folderId().equals(dstFolderId)) {
				int count = VaultStorage.moveCategory(src.folderId(), src.category(), dstFolderId);
				if (count > 0) {
					st.treeWidget.ensureFolderExpanded(dstFolderId);
					st.treeWidget.ensureCategoryExpanded(dstFolderId, src.category());
					ctx.showStatus("Moved category \"" + src.category() + "\" (" + count + " pages)", false);
					ctx.rebuildActiveTab();
				}
			}
			return;
		}

		if (src.type() == VaultTreeWidget.NodeType.FOLDER) {
			if (target == null) {
				if (VaultStorage.moveFolder(src.folderId(), null)) {
					ctx.showStatus("Moved \"" + src.label() + "\" to Root.", false);
					ctx.rebuildActiveTab();
				}
				return;
			}
			if (target.type() == VaultTreeWidget.NodeType.FOLDER
					&& (dropPos == VaultTreeWidget.DropPosition.BEFORE || dropPos == VaultTreeWidget.DropPosition.AFTER)) {
				boolean after = dropPos == VaultTreeWidget.DropPosition.AFTER;
				if (VaultStorage.reorderFolder(src.folderId(), target.folderId(), after)) {
					ctx.showStatus("Moved \"" + src.label() + "\" " + (after ? "below " : "above ") + target.label(), false);
					ctx.rebuildActiveTab();
				}
				return;
			}
			String dstParentId = target.folderId();
			if (dstParentId.equals(src.folderId())) return;
			if (VaultStorage.moveFolder(src.folderId(), dstParentId)) {
				st.treeWidget.ensureFolderExpanded(dstParentId);
				ctx.showStatus("Moved \"" + src.label() + "\" into " + target.label(), false);
				ctx.rebuildActiveTab();
			}
		}
	}
}
