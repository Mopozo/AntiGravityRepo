package com.mopo.essentials.client.feature.vault;

import com.mopo.essentials.client.feature.editor.EditorContext;
import com.mopo.essentials.client.net.ItemSyncService;
import com.mopo.fabriclib.client.gui.ScreenColorSampler;
import com.mopo.fabriclib.client.gui.StudioThemeRenderer;
import com.mopo.fabriclib.client.gui.StudioViewport;
import com.mopo.fabriclib.client.gui.widget.VaultTreeWidget;
import com.mopo.fabriclib.client.preset.VaultStorage;
import com.mopo.fabriclib.client.util.SafeItemRenderHelper;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Manages the interactive Vault trash can slot with 1-item undo cache and cached tooltip lines.
 */
final class VaultTrashController {
	static final List<Component> EMPTY_TRASH_TOOLTIP = List.of(
			Component.literal("Trash Can Slot").withStyle(ChatFormatting.RED),
			Component.literal("Drop or click held items here to delete").withStyle(ChatFormatting.GRAY),
			Component.literal("Drag Folders, Categories, or Pages here to delete").withStyle(ChatFormatting.DARK_GRAY)
	);

	private final EditorContext ctx;
	private final VaultState st;
	private VaultSlotController slotController;
	private VaultDialogViews dialogViews;

	VaultTrashController(EditorContext ctx, VaultState st) {
		this.ctx = ctx;
		this.st = st;
	}

	void wire(VaultSlotController slotController, VaultDialogViews dialogViews) {
		this.slotController = slotController;
		this.dialogViews = dialogViews;
	}

	void setLastTrashedItem(ItemStack stack) {
		if (stack == null || stack.isEmpty()) {
			st.lastTrashedItem = ItemStack.EMPTY;
			st.lastTrashedDisplay = ItemStack.EMPTY;
			st.cachedTrashTooltip = EMPTY_TRASH_TOOLTIP;
			return;
		}
		st.lastTrashedItem = stack.copy();
		st.lastTrashedDisplay = SafeItemRenderHelper.forDisplay(st.lastTrashedItem);
		Component itemLine = Component.literal("Last: ").withStyle(ChatFormatting.GRAY)
				.append(st.lastTrashedItem.getHoverName().copy().withStyle(ChatFormatting.WHITE));
		if (st.lastTrashedItem.getCount() > 1) {
			itemLine = itemLine.copy().append(Component.literal(" x" + st.lastTrashedItem.getCount()).withStyle(ChatFormatting.YELLOW));
		}
		st.cachedTrashTooltip = List.of(
				Component.literal("Trash Can (1-Item Undo)").withStyle(ChatFormatting.RED),
				itemLine,
				Component.literal("L-Click: Recover to Cursor • Shift+Click: Restore").withStyle(ChatFormatting.GREEN),
				Component.literal("Drop/Click item: Trash & Overwrite • R-Click: Menu").withStyle(ChatFormatting.DARK_GRAY)
		);
	}

	boolean isOverTrashSlot(double mx, double my) {
		return st.formMode == VaultState.PageFormMode.NONE && st.confirmAction == null
				&& st.trashW > 0 && st.trashH > 0
				&& mx >= st.trashX && mx < st.trashX + st.trashW
				&& my >= st.trashY && my < st.trashY + st.trashH;
	}

	void trashTreeNode(VaultTreeWidget.TreeNode node) {
		if (node == null) return;
		switch (node.type()) {
			case PAGE -> dialogViews.requestDeletePage(node.folderId(), node.page());
			case CATEGORY -> dialogViews.requestDeleteCategory(node.folderId(), node.category());
			case FOLDER -> dialogViews.ungroupFolderAction(node.folderId(), node.label());
		}
	}

	void restoreLastTrashedItem() {
		if (st.lastTrashedItem.isEmpty()) return;
		ItemStack toRestore = st.lastTrashedItem.copy();
		VaultStorage.VaultPage page = VaultStorage.getActivePage();
		if (page != null) {
			ItemStack rem = slotController.mergeIntoVaultPage(page, toRestore);
			if (rem.getCount() < toRestore.getCount()) {
				setLastTrashedItem(rem);
				if (st.treeWidget != null) st.treeWidget.rebuildTree();
				ctx.showStatus("Restored " + toRestore.getHoverName().getString() + " to \"" + page.name + "\".", false);
				return;
			}
		}
		var res = ItemSyncService.grabItem(Minecraft.getInstance(), toRestore, true);
		if (res.success()) {
			setLastTrashedItem(ItemStack.EMPTY);
			ctx.showStatus("Restored " + toRestore.getHoverName().getString() + " to your inventory.", false);
		} else {
			ctx.showStatus("Vault page is full — Left-Click Trash slot to pick item onto cursor.", true);
		}
	}

	boolean handleTrashSlotClick(MouseButtonEvent event, Font font) {
		int button = event.button();
		if (!st.cursorStack.isEmpty()) {
			if (button == InputConstants.MOUSE_BUTTON_RIGHT && st.cursorStack.getCount() > 1) {
				ItemStack one = st.cursorStack.copyWithCount(1);
				st.cursorStack.shrink(1);
				setLastTrashedItem(one);
				ctx.showStatus("Trashed 1x " + one.getHoverName().getString() + " (click Trash slot to undo).", false);
			} else if (button == InputConstants.MOUSE_BUTTON_LEFT || button == InputConstants.MOUSE_BUTTON_RIGHT) {
				ItemStack trashed = st.cursorStack.copy();
				setLastTrashedItem(trashed);
				st.cursorStack = ItemStack.EMPTY;
				st.cursorOrigin = null;
				st.cursorFromCopy = false;
				st.cursorFromTrash = false;
				ctx.showStatus("Trashed " + trashed.getHoverName().getString()
						+ (trashed.getCount() > 1 ? " x" + trashed.getCount() : "")
						+ " (click Trash slot to undo).", false);
			}
			if (st.treeWidget != null) st.treeWidget.rebuildTree();
			return true;
		}

		if (!st.lastTrashedItem.isEmpty()) {
			if (button == InputConstants.MOUSE_BUTTON_RIGHT) {
				st.contextMenu.close();
				st.contextMenu.add("Recover to Cursor", () -> {
					if (!st.lastTrashedItem.isEmpty()) {
						st.cursorStack = st.lastTrashedItem.copy();
						st.cursorOrigin = null;
						st.cursorFromCopy = false;
						st.cursorFromTrash = true;
						setLastTrashedItem(ItemStack.EMPTY);
					}
				});
				st.contextMenu.add("Restore to Vault / Inv", this::restoreLastTrashedItem);
				st.contextMenu.addSeparator();
				st.contextMenu.addDanger("Empty Trash Slot", () -> {
					setLastTrashedItem(ItemStack.EMPTY);
					ctx.showStatus("Emptied Trash slot.", false);
				});
				st.contextMenu.openAt(event.x(), event.y(), st.x, st.y, st.x + st.width, st.y + st.height, font);
				return true;
			}
			if (button == InputConstants.MOUSE_BUTTON_LEFT) {
				if (event.hasShiftDown()) {
					restoreLastTrashedItem();
				} else {
					st.cursorStack = st.lastTrashedItem.copy();
					st.cursorOrigin = null;
					st.cursorFromCopy = false;
					st.cursorFromTrash = true;
					setLastTrashedItem(ItemStack.EMPTY);
					st.justPickedUpOnMouseDown = true;
					st.itemDragStartX = event.x();
					st.itemDragStartY = event.y();
					st.itemDragMoved = false;
					ctx.showStatus("Recovered " + st.cursorStack.getHoverName().getString() + " from Trash.", false);
				}
				return true;
			}
		} else if (button == InputConstants.MOUSE_BUTTON_LEFT) {
			ctx.showStatus("Drop or click an item, folder, category, or page here to trash it.", false);
			return true;
		}
		return true;
	}

	void renderTrashCanSlot(GuiGraphicsExtractor g, Font font, int mouseX, int mouseY) {
		if (st.trashW <= 0 || st.trashH <= 0) return;
		boolean hovered = !st.contextMenu.isOpen() && isOverTrashSlot(mouseX, mouseY);
		boolean activeDrop = st.trashDropHover || (hovered && !st.cursorStack.isEmpty());
		int danger = StudioThemeRenderer.dangerColor();

		int panelBg = activeDrop ? 0xEE4A1722 : (hovered ? 0xE032161E : StudioThemeRenderer.slotWellBg());
		int panelBorder = activeDrop ? danger : (hovered ? danger : (!st.lastTrashedItem.isEmpty() ? 0xCCA84858 : StudioThemeRenderer.borderSubtle()));
		StudioThemeRenderer.drawPanel(g, st.trashX, st.trashY, st.trashW, st.trashH, panelBg, panelBorder);

		int wellX = st.trashX + 1;
		int wellY = st.trashY;
		int wellW = Math.min(18, st.trashW - 2);
		int wellH = st.trashH;
		int wellBg = activeDrop ? 0xFF331018 : 0xFF13161F;
		int wellBorder = activeDrop ? danger : (hovered ? 0xFFE06C75 : StudioThemeRenderer.borderSubtle());
		g.fill(wellX, wellY + 1, wellX + wellW, wellY + wellH - 1, wellBg);
		g.outline(wellX, wellY + 1, wellW, wellH - 2, wellBorder);

		if (!st.lastTrashedDisplay.isEmpty()) {
			g.item(st.lastTrashedDisplay, wellX + 1, wellY + 1);
			g.itemDecorations(font, st.lastTrashedDisplay, wellX + 1, wellY + 1);
		} else {
			int ix = wellX + 4;
			int iy = wellY + 3;
			int iconCol = activeDrop ? 0xFFFF7A88 : (hovered ? 0xFFE57380 : 0xFFB8C0D0);
			int slatCol = activeDrop ? 0xFF331018 : 0xFF13161F;
			g.fill(ix + 3, iy, ix + 7, iy + 1, iconCol);
			g.fill(ix, iy + 1, ix + 10, iy + 3, iconCol);
			g.fill(ix + 1, iy + 4, ix + 9, iy + 12, iconCol);
			g.fill(ix + 3, iy + 5, ix + 4, iy + 11, slatCol);
			g.fill(ix + 6, iy + 5, ix + 7, iy + 11, slatCol);
		}

		int labelX = wellX + wellW + 4;
		int labelAvailW = (st.trashX + st.trashW - 3) - labelX;
		if (labelAvailW >= 18) {
			String label;
			if (activeDrop) {
				label = labelAvailW >= 64 ? "Drop to Trash" : "Trash!";
			} else if (!st.lastTrashedItem.isEmpty()) {
				label = labelAvailW >= 64 ? "Trash (Undo)" : "Undo";
			} else {
				label = labelAvailW >= 54 ? "Trash Slot" : "Trash";
			}
			String fitted = font.plainSubstrByWidth(label, labelAvailW);
			int tx = labelX + Math.max(0, (labelAvailW - font.width(fitted)) / 2);
			int ty = st.trashY + (st.trashH - 8) / 2;
			int textCol = activeDrop ? 0xFFFF8C98
					: (hovered ? 0xFFFFFFFF : (!st.lastTrashedItem.isEmpty() ? StudioThemeRenderer.textPrimary() : StudioThemeRenderer.textSecondary()));
			g.text(font, fitted, tx, ty, textCol, false);
		}

		if (hovered && !ScreenColorSampler.isActive() && !st.treeDragActive && !st.multiDragActive && !st.itemDragMoved) {
			g.setComponentTooltipForNextFrame(font, st.cachedTrashTooltip,
					StudioViewport.toScreenX(g, mouseX), StudioViewport.toScreenY(g, mouseY));
		}
	}
}
