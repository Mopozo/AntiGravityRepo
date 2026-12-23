package com.mopo.essentials.client.feature.vault;

import com.mopo.essentials.client.feature.editor.EditorContext;
import com.mopo.essentials.client.net.ItemSyncService;
import com.mopo.fabriclib.client.gui.widget.VaultTreeWidget;
import com.mopo.fabriclib.client.preset.VaultStorage;
import com.mopo.fabriclib.client.util.SafeItemRenderHelper;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Handles Vault & player inventory slot clicks, cursor stack manipulation, even-split/one-per-slot drag math, and safe cursor return.
 */
final class VaultSlotController {
	private final EditorContext ctx;
	private final VaultState st;
	private VaultTrashController trashController;
	private VaultContextMenuBuilder contextMenuBuilder;

	VaultSlotController(EditorContext ctx, VaultState st) {
		this.ctx = ctx;
		this.st = st;
	}

	void wire(VaultTrashController trashController, VaultContextMenuBuilder contextMenuBuilder) {
		this.trashController = trashController;
		this.contextMenuBuilder = contextMenuBuilder;
	}

	void handleContainerSlotMouseDown(VaultState.SlotRef ref, int button, boolean doubleClick,
	                                  boolean shiftDown, boolean ctrlDown, boolean altDown,
	                                  double mx, double my, Font font) {
		st.contextMenu.close();
		st.justPickedUpOnMouseDown = false;
		st.cursorDragMode = VaultState.CursorDragMode.NONE;
		st.singleClickCandidate = null;
		st.didDragMultipleSlots = false;

		if (!ref.inventory() && ctrlDown && !altDown && button == InputConstants.MOUSE_BUTTON_LEFT && st.cursorStack.isEmpty()) {
			st.selectedSlot = ref.slot();
			st.multiSelectedSlots.clear();
			if (st.gridWidget != null) {
				st.gridWidget.setSelectedSlot(st.selectedSlot);
				st.gridWidget.setMultiSelectedSlots(st.multiSelectedSlots);
			}
			st.updateMultiSelectButtons();
			ItemStack selStack = readSlot(ref);
			ctx.showStatus("Selected slot #" + (ref.slot() + 1)
					+ (selStack.isEmpty() ? " (empty)" : " (" + selStack.getHoverName().getString() + ")")
					+ " for actions.", false);
			return;
		}

		if (!ref.inventory() && altDown && button == InputConstants.MOUSE_BUTTON_LEFT && st.cursorStack.isEmpty()) {
			int slot = ref.slot();
			if (st.multiSelectedSlots.isEmpty() && st.selectedSlot >= 0 && st.selectedSlot != slot) {
				st.multiSelectedSlots.add(st.selectedSlot);
			}
			if (st.multiSelectedSlots.contains(slot)) {
				st.multiSelectedSlots.remove(slot);
				if (st.selectedSlot == slot) {
					st.selectedSlot = st.multiSelectedSlots.isEmpty() ? -1 : st.multiSelectedSlots.iterator().next();
				}
			} else {
				st.multiSelectedSlots.add(slot);
				st.selectedSlot = slot;
			}
			if (st.gridWidget != null) {
				st.gridWidget.setSelectedSlot(st.selectedSlot);
				st.gridWidget.setMultiSelectedSlots(st.multiSelectedSlots);
			}
			st.updateMultiSelectButtons();
			int itemCnt = st.countNonEmptyMultiSelected(VaultStorage.getActivePage());
			ctx.showStatus(st.multiSelectedSlots.isEmpty()
					? "Cleared multi-selection."
					: "Selected " + st.multiSelectedSlots.size() + " slot(s) (" + itemCnt + " item(s)) — click Grab to give all.", false);
			return;
		}

		if (!ref.inventory()) {
			if (button == InputConstants.MOUSE_BUTTON_LEFT && st.cursorStack.isEmpty() && !shiftDown
					&& st.multiSelectedSlots.size() > 1 && st.multiSelectedSlots.contains(ref.slot())) {
				ItemStack anchorStack = readSlot(ref);
				if (!anchorStack.isEmpty()) {
					st.multiDragPending = true;
					st.multiDragActive = false;
					st.multiDragCopy = ctrlDown;
					st.multiDragAnchor = ref;
					st.multiDragStartX = mx;
					st.multiDragStartY = my;
					st.multiDragIcon = anchorStack.copy();
					return;
				}
			}
			if (button == InputConstants.MOUSE_BUTTON_LEFT && !st.multiSelectedSlots.isEmpty()) {
				st.clearMultiSelection();
			}
		}

		if (button == InputConstants.MOUSE_BUTTON_MIDDLE) {
			ItemStack clicked = readSlot(ref);
			if (!clicked.isEmpty()) {
				st.cursorStack = clicked.copyWithCount(Math.max(1, clicked.getMaxStackSize()));
				st.cursorOrigin = null;
				st.cursorFromCopy = true;
				st.cursorFromTrash = false;
				ctx.showStatus("Copied full stack (" + st.cursorStack.getCount() + "x " + st.cursorStack.getHoverName().getString() + ") to cursor.", false);
			}
			return;
		}

		if (button == InputConstants.MOUSE_BUTTON_RIGHT) {
			if (st.cursorStack.isEmpty()) {
				if (ref.inventory()) {
					contextMenuBuilder.openInventorySlotContextMenu(ref.slot(), mx, my, font);
				} else {
					contextMenuBuilder.openVaultSlotContextMenu(ref.slot(), mx, my, font);
				}
				return;
			}
			ItemStack cur = readSlot(ref);
			boolean eligible = cur.isEmpty() || (ItemStack.isSameItemSameComponents(cur, st.cursorStack) && cur.getCount() < cur.getMaxStackSize());
			if (!eligible) {
				if (writeSlot(ref, st.cursorStack.copy())) {
					st.cursorStack = cur.copy();
					st.cursorOrigin = null;
					st.cursorFromCopy = false;
					st.cursorFromTrash = false;
				}
				return;
			}
			st.cursorDragMode = VaultState.CursorDragMode.ONE_PER_SLOT;
			st.dragVisitedSlots.clear();
			st.dragPreSlotSnapshots.clear();
			placeOneFromCursorInto(ref);
			updateDragHighlights();
			return;
		}

		if (button != InputConstants.MOUSE_BUTTON_LEFT) return;

		ItemStack existing = readSlot(ref);
		if (shiftDown && !existing.isEmpty()) {
			handleShiftQuickMove(ref, existing);
			return;
		}

		if (doubleClick && !st.cursorStack.isEmpty()) {
			gatherMatchingIntoCursor(st.cursorStack);
			return;
		}

		if (st.cursorStack.isEmpty()) {
			if (existing.isEmpty()) return;
			if (ref.inventory()) {
				st.cursorStack = existing.copy();
				st.cursorOrigin = ref;
				st.cursorFromCopy = true;
				st.cursorFromTrash = false;
				st.justPickedUpOnMouseDown = true;
				st.itemDragStartX = mx;
				st.itemDragStartY = my;
				st.itemDragMoved = false;
				return;
			}
			if (writeSlot(ref, ItemStack.EMPTY)) {
				st.cursorStack = existing.copy();
				st.cursorOrigin = ref;
				st.cursorFromCopy = false;
				st.cursorFromTrash = false;
				st.justPickedUpOnMouseDown = true;
				st.itemDragStartX = mx;
				st.itemDragStartY = my;
				st.itemDragMoved = false;
			}
			return;
		}

		st.cursorDragMode = VaultState.CursorDragMode.EVEN_SPLIT;
		st.dragStartCursor = st.cursorStack.copy();
		st.dragVisitedSlots.clear();
		st.dragPreSlotSnapshots.clear();
		st.singleClickCandidate = ref;
		if (isEligibleForEvenSplit(existing, st.dragStartCursor)) {
			st.dragPreSlotSnapshots.put(ref, existing.copy());
			st.dragVisitedSlots.add(ref);
		}
		updateDragHighlights();
	}

	boolean isEligibleForEvenSplit(ItemStack existing, ItemStack holding) {
		if (holding.isEmpty()) return false;
		if (existing.isEmpty()) return true;
		return ItemStack.isSameItemSameComponents(existing, holding) && existing.getCount() < existing.getMaxStackSize();
	}

	boolean placeOneFromCursorInto(VaultState.SlotRef ref) {
		if (st.cursorStack.isEmpty() || st.dragVisitedSlots.contains(ref)) return false;
		ItemStack cur = readSlot(ref);
		if (cur.isEmpty()) {
			ItemStack one = st.cursorStack.copyWithCount(1);
			if (!writeSlot(ref, one)) return false;
			st.dragVisitedSlots.add(ref);
			shrinkCursor(1);
			return true;
		}
		if (ItemStack.isSameItemSameComponents(cur, st.cursorStack) && cur.getCount() < cur.getMaxStackSize()) {
			ItemStack next = cur.copyWithCount(cur.getCount() + 1);
			if (!writeSlot(ref, next)) return false;
			st.dragVisitedSlots.add(ref);
			shrinkCursor(1);
			return true;
		}
		return false;
	}

	private void shrinkCursor(int amount) {
		int rem = st.cursorStack.getCount() - amount;
		if (rem <= 0) {
			st.cursorStack = ItemStack.EMPTY;
			st.cursorOrigin = null;
			st.cursorFromCopy = false;
			st.cursorFromTrash = false;
		} else {
			st.cursorStack.setCount(rem);
		}
	}

	void recomputeEvenSplit() {
		if (st.dragStartCursor.isEmpty() || st.dragVisitedSlots.isEmpty()) return;
		int count = st.dragVisitedSlots.size();
		int perSlot = Math.max(1, st.dragStartCursor.getCount() / count);
		int remaining = st.dragStartCursor.getCount();

		for (VaultState.SlotRef slot : st.dragVisitedSlots) {
			ItemStack orig = st.dragPreSlotSnapshots.getOrDefault(slot, ItemStack.EMPTY);
			int origCount = orig.isEmpty() ? 0 : orig.getCount();
			int maxAdd = orig.isEmpty() ? st.dragStartCursor.getMaxStackSize() : Math.max(0, orig.getMaxStackSize() - origCount);
			int add = Math.min(perSlot, Math.min(maxAdd, remaining));
			ItemStack next = orig.isEmpty()
					? (add > 0 ? st.dragStartCursor.copyWithCount(add) : ItemStack.EMPTY)
					: orig.copyWithCount(origCount + add);
			if (writeSlot(slot, next)) remaining -= add;
		}

		if (remaining <= 0) {
			st.cursorStack = ItemStack.EMPTY;
			st.cursorOrigin = null;
			st.cursorFromCopy = false;
			st.cursorFromTrash = false;
		} else {
			st.cursorStack = st.dragStartCursor.copyWithCount(remaining);
		}
	}

	void performSingleLeftDrop(VaultState.SlotRef ref) {
		if (st.cursorStack.isEmpty()) return;
		if (ref.inventory() && st.cursorOrigin != null && !st.cursorOrigin.inventory() && !st.cursorFromCopy) {
			writeSlot(st.cursorOrigin, st.cursorStack.copy());
			st.cursorOrigin = null;
			st.cursorFromCopy = true;
		}
		ItemStack target = readSlot(ref);
		if (target.isEmpty()) {
			if (writeSlot(ref, st.cursorStack.copy())) {
				st.cursorStack = ItemStack.EMPTY;
				st.cursorOrigin = null;
				st.cursorFromCopy = false;
				st.cursorFromTrash = false;
			}
			return;
		}
		if (ItemStack.isSameItemSameComponents(target, st.cursorStack)) {
			int max = target.getMaxStackSize();
			int space = max - target.getCount();
			if (space > 0) {
				int move = Math.min(space, st.cursorStack.getCount());
				if (writeSlot(ref, target.copyWithCount(target.getCount() + move))) shrinkCursor(move);
			}
			return;
		}
		if (writeSlot(ref, st.cursorStack.copy())) {
			st.cursorStack = target.copy();
			st.cursorOrigin = null;
			st.cursorFromCopy = false;
			st.cursorFromTrash = false;
		}
	}

	private void handleShiftQuickMove(VaultState.SlotRef ref, ItemStack stack) {
		Minecraft mc = Minecraft.getInstance();
		if (ref.inventory()) {
			VaultStorage.VaultPage page = VaultStorage.getActivePage();
			if (page == null) {
				ctx.showStatus("Select or create a vault page first.", true);
				return;
			}
			ItemStack rem = mergeIntoVaultPage(page, stack.copy());
			int copied = stack.getCount() - rem.getCount();
			if (copied <= 0) {
				ctx.showStatus("Active vault page is full.", true);
				return;
			}
			ctx.showStatus("Copied " + stack.getHoverName().getString() + " to Vault.", false);
			if (st.treeWidget != null) st.treeWidget.rebuildTree();
			return;
		}

		if (!ItemSyncService.canGrabFromVault(mc)) {
			grabStack(stack, true);
			return;
		}
		if (mc.player == null) return;
		var inv = mc.player.getInventory();
		ItemStack safeCopy = SafeItemRenderHelper.forDisplay(stack).copy();
		ItemStack remaining = safeCopy.copy();
		for (int i = 0; i < 36 && !remaining.isEmpty(); i++) {
			ItemStack existing = inv.getItem(i);
			if (!existing.isEmpty() && ItemStack.isSameItemSameComponents(existing, remaining) && existing.getCount() < existing.getMaxStackSize()) {
				int add = Math.min(remaining.getCount(), existing.getMaxStackSize() - existing.getCount());
				var res = ItemSyncService.applyItem(mc, i, existing.copyWithCount(existing.getCount() + add));
				if (res.success()) remaining.shrink(add);
			}
		}
		for (int i = 0; i < 36 && !remaining.isEmpty(); i++) {
			if (inv.getItem(i).isEmpty()) {
				var res = ItemSyncService.applyItem(mc, i, remaining.copy());
				if (res.success()) remaining = ItemStack.EMPTY;
			}
		}
		if (remaining.getCount() < safeCopy.getCount()) {
			ctx.showStatus("Copied " + safeCopy.getHoverName().getString() + " to Inventory.", false);
		} else {
			ctx.showStatus("Player inventory is full.", true);
		}
	}

	ItemStack mergeIntoVaultPage(VaultStorage.VaultPage page, ItemStack incoming) {
		ItemStack remaining = incoming.copy();
		for (int i = 0; i < page.totalSlots && !remaining.isEmpty(); i++) {
			ItemStack existing = VaultStorage.getSlotItem(page, i, ctx.registries());
			if (!existing.isEmpty() && ItemStack.isSameItemSameComponents(existing, remaining) && existing.getCount() < existing.getMaxStackSize()) {
				int add = Math.min(remaining.getCount(), existing.getMaxStackSize() - existing.getCount());
				if (VaultStorage.setSlotItem(page, i, existing.copyWithCount(existing.getCount() + add), ctx.registries())) {
					remaining.shrink(add);
				}
			}
		}
		while (!remaining.isEmpty()) {
			int free = VaultStorage.findFirstEmptySlot(page);
			if (free < 0) break;
			if (!VaultStorage.setSlotItem(page, free, remaining.copy(), ctx.registries())) break;
			remaining = ItemStack.EMPTY;
		}
		return remaining;
	}

	private void gatherMatchingIntoCursor(ItemStack cursor) {
		if (cursor.isEmpty() || cursor.getCount() >= cursor.getMaxStackSize()) return;
		List<VaultState.SlotRef> refs = new ArrayList<>();
		VaultStorage.VaultPage page = VaultStorage.getActivePage();
		if (page != null) {
			for (int i = 0; i < page.totalSlots; i++) refs.add(new VaultState.SlotRef(false, i));
		}
		Minecraft mc = Minecraft.getInstance();
		if (st.showInventory && ItemSyncService.canGrabFromVault(mc) && mc.player != null) {
			for (int i = 0; i < 36; i++) refs.add(new VaultState.SlotRef(true, i));
		}
		int gathered = 0;
		for (int pass = 0; pass < 2 && cursor.getCount() < cursor.getMaxStackSize(); pass++) {
			for (VaultState.SlotRef ref : refs) {
				if (cursor.getCount() >= cursor.getMaxStackSize()) break;
				ItemStack existing = readSlot(ref);
				if (existing.isEmpty() || !ItemStack.isSameItemSameComponents(existing, cursor)) continue;
				boolean isPartial = existing.getCount() < existing.getMaxStackSize();
				if ((pass == 0 && !isPartial) || (pass == 1 && isPartial)) continue;

				int take = Math.min(existing.getCount(), cursor.getMaxStackSize() - cursor.getCount());
				ItemStack rem = existing.getCount() - take > 0 ? existing.copyWithCount(existing.getCount() - take) : ItemStack.EMPTY;
				if (writeSlot(ref, rem)) {
					cursor.grow(take);
					gathered += take;
				}
			}
		}
		if (gathered > 0) ctx.showStatus("Gathered +" + gathered + " matching items onto cursor.", false);
	}

	void returnCursorStackSafely() {
		if (st.cursorStack.isEmpty()) {
			st.cursorOrigin = null;
			st.cursorFromCopy = false;
			st.cursorFromTrash = false;
			return;
		}
		if (st.cursorFromTrash) {
			trashController.setLastTrashedItem(st.cursorStack);
			st.cursorStack = ItemStack.EMPTY;
			st.cursorOrigin = null;
			st.cursorFromCopy = false;
			st.cursorFromTrash = false;
			return;
		}
		if (st.cursorFromCopy || st.cursorOrigin == null) {
			st.cursorStack = ItemStack.EMPTY;
			st.cursorOrigin = null;
			st.cursorFromCopy = false;
			return;
		}
		ItemStack atOrigin = readSlot(st.cursorOrigin);
		if (atOrigin.isEmpty() && writeSlot(st.cursorOrigin, st.cursorStack.copy())) {
			st.cursorStack = ItemStack.EMPTY;
			st.cursorOrigin = null;
			return;
		}
		VaultStorage.VaultPage page = VaultStorage.getActivePage();
		if (page != null) {
			st.cursorStack = mergeIntoVaultPage(page, st.cursorStack);
			if (st.treeWidget != null) st.treeWidget.rebuildTree();
		}
		if (!st.cursorStack.isEmpty()) {
			ItemSyncService.grabItem(Minecraft.getInstance(), st.cursorStack, true);
			st.cursorStack = ItemStack.EMPTY;
		}
		st.cursorOrigin = null;
	}

	ItemStack readSlot(VaultState.SlotRef ref) {
		if (ref.inventory()) {
			Minecraft mc = Minecraft.getInstance();
			if (mc.player == null || ref.slot() < 0 || ref.slot() >= 36) return ItemStack.EMPTY;
			return mc.player.getInventory().getItem(ref.slot()).copy();
		}
		VaultStorage.VaultPage page = VaultStorage.getActivePage();
		if (page == null) return ItemStack.EMPTY;
		return VaultStorage.getSlotItem(page, ref.slot(), ctx.registries());
	}

	boolean writeSlot(VaultState.SlotRef ref, ItemStack stack) {
		if (ref.inventory()) {
			Minecraft mc = Minecraft.getInstance();
			if (mc.player == null || ref.slot() < 0 || ref.slot() >= 36) return false;
			if (!ItemSyncService.canGrabFromVault(mc)) {
				ctx.showStatus("Modifying Inventory requires Creative mode or server bridge.", true);
				return false;
			}
			ItemStack toGive = stack.isEmpty() ? stack : SafeItemRenderHelper.forDisplay(stack);
			var res = ItemSyncService.applyItem(mc, ref.slot(), toGive);
			if (!res.success()) {
				ctx.showStatus(res.message(), true);
				return false;
			}
			return true;
		}
		VaultStorage.VaultPage page = VaultStorage.getActivePage();
		if (page == null) return false;
		boolean ok = stack.isEmpty()
				? VaultStorage.clearSlotItem(page, ref.slot())
				: VaultStorage.setSlotItem(page, ref.slot(), stack, ctx.registries());
		if (ok && st.treeWidget != null) st.treeWidget.rebuildTree();
		return ok;
	}

	VaultState.SlotRef slotRefAt(double mx, double my) {
		if (st.gridWidget != null && st.gridWidget.isMouseOver(mx, my)) {
			int s = st.gridWidget.getSlotAt(mx, my);
			if (s >= 0) return new VaultState.SlotRef(false, s);
		}
		if (st.invWidget != null && st.invWidget.isMouseOver(mx, my)) {
			int s = st.invWidget.getSlotAt(mx, my);
			if (s >= 0) return new VaultState.SlotRef(true, s);
		}
		return null;
	}

	void updateDragHighlights() {
		Set<Integer> vaultSet = new HashSet<>();
		Set<Integer> invSet = new HashSet<>();
		for (VaultState.SlotRef ref : st.dragVisitedSlots) {
			if (ref.inventory()) invSet.add(ref.slot());
			else vaultSet.add(ref.slot());
		}
		if (st.gridWidget != null) st.gridWidget.setMultiHighlightSlots(vaultSet);
		if (st.invWidget != null) st.invWidget.setMultiHighlightSlots(invSet);
	}

	void clearCursorDragHighlights() {
		if (st.gridWidget != null) {
			st.gridWidget.setMultiHighlightSlots(null);
			st.gridWidget.setDropHighlightSlot(-1);
		}
		if (st.invWidget != null) {
			st.invWidget.setMultiHighlightSlots(null);
			st.invWidget.setDropHighlightSlot(-1);
		}
		if (st.treeWidget != null) {
			st.treeWidget.setDropHighlight(null, VaultTreeWidget.DropPosition.NONE, false);
		}
		st.trashDropHover = false;
		st.dragActionPreview = "";
	}

	void grabStack(ItemStack stack, boolean preferFree) {
		var result = ItemSyncService.grabItem(Minecraft.getInstance(), stack, preferFree);
		ctx.showStatus(result.message(), !result.success());
	}

	void saveIntoSlot(VaultStorage.VaultPage page, int slot, ItemStack stack) {
		if (VaultStorage.setSlotItem(page, slot, stack, ctx.registries())) {
			st.selectedSlot = slot;
			if (st.gridWidget != null) st.gridWidget.setSelectedSlot(slot);
			if (st.treeWidget != null) st.treeWidget.rebuildTree();
			ctx.showStatus("Saved " + stack.getHoverName().getString() + " to slot #" + (slot + 1), false);
		} else {
			ctx.showStatus("Could not save empty or invalid item.", true);
		}
	}

	void grabSelectedItems() {
		VaultStorage.VaultPage page = VaultStorage.getActivePage();
		if (page == null) {
			ctx.showStatus("Select a vault page first.", true);
			return;
		}
		if (st.multiSelectedSlots.size() > 1) {
			Minecraft mc = Minecraft.getInstance();
			int given = 0;
			int skippedEmpty = 0;
			String lastErr = null;
			for (int slot : st.multiSelectedSlots) {
				ItemStack item = VaultStorage.getSlotItem(page, slot, ctx.registries());
				if (item.isEmpty()) {
					skippedEmpty++;
					continue;
				}
				var res = ItemSyncService.grabItem(mc, item, true);
				if (res.success()) given++;
				else lastErr = res.message();
			}
			if (given > 0) {
				ctx.showStatus("Gave " + given + " selected item(s) to inventory!" + (lastErr != null ? " (" + lastErr + ")" : ""), false);
			} else if (lastErr != null) {
				ctx.showStatus(lastErr, true);
			} else if (skippedEmpty > 0) {
				ctx.showStatus("Selected slots are empty.", true);
			} else {
				ctx.showStatus("Select vault slots with items first.", true);
			}
			return;
		}
		if (st.selectedSlot < 0) {
			ctx.showStatus("Select a vault slot first.", true);
			return;
		}
		ItemStack item = VaultStorage.getSlotItem(page, st.selectedSlot, ctx.registries());
		grabStack(item, true);
	}

	void deleteSelectedGridSlot() {
		VaultStorage.VaultPage page = VaultStorage.getActivePage();
		if (page == null) return;
		if (st.multiSelectedSlots.size() > 1) {
			int cleared = 0;
			for (int s : st.multiSelectedSlots) {
				if (VaultStorage.clearSlotItem(page, s)) cleared++;
			}
			st.clearMultiSelection();
			if (st.treeWidget != null) st.treeWidget.rebuildTree();
			ctx.showStatus(cleared > 0 ? "Cleared " + cleared + " selected slot(s)." : "Selected slots were already empty.", cleared == 0);
			return;
		}
		if (st.selectedSlot >= 0 && VaultStorage.clearSlotItem(page, st.selectedSlot)) {
			if (st.treeWidget != null) st.treeWidget.rebuildTree();
			ctx.showStatus("Cleared slot #" + (st.selectedSlot + 1), false);
		}
	}
}
