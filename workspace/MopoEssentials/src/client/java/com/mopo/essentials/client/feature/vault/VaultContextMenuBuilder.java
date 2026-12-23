package com.mopo.essentials.client.feature.vault;

import com.mopo.essentials.client.feature.editor.EditorContext;
import com.mopo.essentials.client.net.ItemSyncService;
import com.mopo.fabriclib.client.gui.widget.VaultTreeWidget;
import com.mopo.fabriclib.client.preset.VaultStorage;
import com.mopo.fabriclib.util.ItemSnbtHelper;
import com.mojang.serialization.DataResult;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Builds right-click context menus for Vault grid slots, player inventory slots, and explorer tree nodes.
 */
final class VaultContextMenuBuilder {
	private final EditorContext ctx;
	private final VaultState st;
	private final VaultSlotController slotController;
	private final VaultDialogViews dialogViews;

	VaultContextMenuBuilder(EditorContext ctx, VaultState st,
	                        VaultSlotController slotController, VaultDialogViews dialogViews) {
		this.ctx = ctx;
		this.st = st;
		this.slotController = slotController;
		this.dialogViews = dialogViews;
	}

	void openVaultSlotContextMenu(int slot, double mx, double my, Font font) {
		VaultStorage.VaultPage page = VaultStorage.getActivePage();
		if (page == null) return;
		ItemStack existing = VaultStorage.getSlotItem(page, slot, ctx.registries());
		st.contextMenu.close();

		if (st.multiSelectedSlots.size() > 1 && st.multiSelectedSlots.contains(slot)) {
			int itemCount = st.countNonEmptyMultiSelected(page);
			st.contextMenu.add("Grab Selected (" + itemCount + " item" + (itemCount == 1 ? "" : "s") + ")", itemCount > 0, slotController::grabSelectedItems);
			st.contextMenu.add("Clear Selection", st::clearMultiSelection);
			st.contextMenu.addDanger("Clear Selected Slots (" + st.multiSelectedSlots.size() + ")", slotController::deleteSelectedGridSlot);
			st.contextMenu.addSeparator();
		}

		if (existing.isEmpty()) {
			st.contextMenu.add("Save Editor Item Here", !ctx.getWorkingStack().isEmpty(), () ->
					slotController.saveIntoSlot(page, slot, ctx.getWorkingStack()));
			Minecraft mc = Minecraft.getInstance();
			ItemStack held = mc.player != null ? mc.player.getMainHandItem() : ItemStack.EMPTY;
			st.contextMenu.add("Save Held Item Here", !held.isEmpty(), () -> slotController.saveIntoSlot(page, slot, held));
			String clip = mc.keyboardHandler.getClipboard();
			DataResult<ItemStack> parsed = clip == null || clip.isBlank()
					? DataResult.error(() -> "empty")
					: ItemSnbtHelper.decodeItemStack(clip, ctx.registries());
			st.contextMenu.add("Paste SNBT Here", parsed.result().isPresent() && !parsed.result().get().isEmpty(), () ->
					parsed.result().ifPresent(item -> slotController.saveIntoSlot(page, slot, item)));
		} else {
			VaultState.SlotRef ref = new VaultState.SlotRef(false, slot);
			st.contextMenu.add("Load in Item Editor", () -> {
				ctx.replaceStack(existing, true);
				ctx.showStatus("Loaded vault item into editor.", false);
			});
			if (existing.is(Items.PLAYER_HEAD)) {
				st.contextMenu.add("Edit Head Texture", () -> {
					ctx.replaceStack(existing, true);
					ctx.openHeadEditorFor(null, existing, null);
				});
			}
			st.contextMenu.add("Grab to Inventory", () -> slotController.grabStack(existing, true));
			st.contextMenu.addSeparator();
			if (existing.getCount() > 1) {
				st.contextMenu.add("Split Half -> Cursor", () -> {
					int take = (existing.getCount() + 1) / 2;
					int leave = existing.getCount() - take;
					ItemStack rem = leave > 0 ? existing.copyWithCount(leave) : ItemStack.EMPTY;
					if (slotController.writeSlot(ref, rem)) {
						st.cursorStack = existing.copyWithCount(take);
						st.cursorOrigin = ref;
						st.cursorFromCopy = false;
					}
				});
				st.contextMenu.add("Take 1 -> Cursor", () -> {
					ItemStack rem = existing.copyWithCount(existing.getCount() - 1);
					if (slotController.writeSlot(ref, rem)) {
						st.cursorStack = existing.copyWithCount(1);
						st.cursorOrigin = ref;
						st.cursorFromCopy = false;
					}
				});
			} else {
				st.contextMenu.add("Pick Up -> Cursor", () -> {
					if (slotController.writeSlot(ref, ItemStack.EMPTY)) {
						st.cursorStack = existing.copy();
						st.cursorOrigin = ref;
						st.cursorFromCopy = false;
					}
				});
			}
			st.contextMenu.add("Copy Full Stack -> Cursor", () -> {
				st.cursorStack = existing.copyWithCount(Math.max(1, existing.getMaxStackSize()));
				st.cursorOrigin = null;
				st.cursorFromCopy = true;
			});
			st.contextMenu.add("Duplicate to Free Slot", () -> {
				int free = VaultStorage.findFirstEmptySlot(page);
				if (free < 0) {
					ctx.showStatus("Active vault page is full.", true);
				} else {
					slotController.saveIntoSlot(page, free, existing.copy());
				}
			});
			st.contextMenu.addSeparator();
			st.contextMenu.add("Copy /give Command", () -> {
				String cmd = ItemSnbtHelper.buildGiveCommand(existing, ctx.registries());
				Minecraft.getInstance().keyboardHandler.setClipboard(cmd);
				ctx.showStatus("Copied /give command!", false);
			});
			st.contextMenu.add("Copy Raw SNBT", () ->
					ItemSnbtHelper.encodeItemStack(existing, ctx.registries()).ifPresent(snbt -> {
						Minecraft.getInstance().keyboardHandler.setClipboard(snbt);
						ctx.showStatus("Copied item SNBT!", false);
					}));
			st.contextMenu.addDanger("Clear Slot", () -> {
				VaultStorage.clearSlotItem(page, slot);
				if (st.treeWidget != null) st.treeWidget.rebuildTree();
				ctx.showStatus("Cleared slot #" + (slot + 1), false);
			});
		}

		st.contextMenu.openAt(mx, my, st.x, st.y, st.x + st.width, st.y + st.height, font);
	}

	void openInventorySlotContextMenu(int invSlot, double mx, double my, Font font) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		ItemStack existing = mc.player.getInventory().getItem(invSlot).copy();
		st.contextMenu.close();
		boolean canEditInv = ItemSyncService.canGrabFromVault(mc);

		if (existing.isEmpty()) {
			st.contextMenu.add("Put Editor Item Here", canEditInv && !ctx.getWorkingStack().isEmpty(), () -> {
				var res = ItemSyncService.applyItem(mc, invSlot, ctx.getWorkingStack());
				ctx.showStatus(res.message(), !res.success());
			});
		} else {
			VaultState.SlotRef ref = new VaultState.SlotRef(true, invSlot);
			st.contextMenu.add("Load in Item Editor", () -> {
				ctx.replaceStack(existing, true);
				ctx.showStatus("Loaded inventory item into editor.", false);
			});
			if (existing.is(Items.PLAYER_HEAD)) {
				st.contextMenu.add("Edit Head Texture", () -> {
					ctx.replaceStack(existing, true);
					ctx.openHeadEditorFor(null, existing, null);
				});
			}
			st.contextMenu.add("Save to Active Vault Page", VaultStorage.getActivePage() != null, () -> {
				VaultStorage.VaultPage page = VaultStorage.getActivePage();
				if (page == null) return;
				int free = VaultStorage.findFirstEmptySlot(page);
				if (free < 0) ctx.showStatus("Active vault page is full.", true);
				else slotController.saveIntoSlot(page, free, existing);
			});
			st.contextMenu.addSeparator();
			if (canEditInv) {
				if (existing.getCount() > 1) {
					st.contextMenu.add("Split Half -> Cursor", () -> {
						int take = (existing.getCount() + 1) / 2;
						int leave = existing.getCount() - take;
						ItemStack rem = leave > 0 ? existing.copyWithCount(leave) : ItemStack.EMPTY;
						if (slotController.writeSlot(ref, rem)) {
							st.cursorStack = existing.copyWithCount(take);
							st.cursorOrigin = ref;
							st.cursorFromCopy = false;
						}
					});
				} else {
					st.contextMenu.add("Pick Up -> Cursor", () -> {
						if (slotController.writeSlot(ref, ItemStack.EMPTY)) {
							st.cursorStack = existing.copy();
							st.cursorOrigin = ref;
							st.cursorFromCopy = false;
						}
					});
				}
			}
			st.contextMenu.add("Copy Full Stack -> Cursor", () -> {
				st.cursorStack = existing.copyWithCount(Math.max(1, existing.getMaxStackSize()));
				st.cursorOrigin = null;
				st.cursorFromCopy = true;
			});
			st.contextMenu.addSeparator();
			st.contextMenu.add("Copy /give Command", () -> {
				String cmd = ItemSnbtHelper.buildGiveCommand(existing, ctx.registries());
				Minecraft.getInstance().keyboardHandler.setClipboard(cmd);
				ctx.showStatus("Copied /give command!", false);
			});
			st.contextMenu.addDanger("Clear Inventory Slot", canEditInv, () -> {
				ItemSyncService.applyItem(mc, invSlot, ItemStack.EMPTY);
				ctx.showStatus("Cleared inventory slot.", false);
			});
		}

		st.contextMenu.openAt(mx, my, st.x, st.y, st.x + st.width, st.y + st.height, font);
	}

	void openTreeContextMenu(VaultTreeWidget.TreeNode node, double mx, double my, Font font) {
		st.contextMenu.close();

		if (node == null) {
			VaultStorage.VaultFolder activeFolder = VaultStorage.getActiveFolder();
			st.contextMenu.add("New Folder", () -> {
				var created = VaultStorage.createFolder("");
				st.treeWidget.ensureFolderExpanded(created.id);
				dialogViews.startRename(VaultState.RenameTarget.FOLDER, created.id, null, null, created.name);
			});
			if (activeFolder != null) {
				st.contextMenu.add("New Subfolder", () -> {
					var sub = VaultStorage.createSubfolder(activeFolder.id, "Subfolder");
					st.treeWidget.ensureFolderExpanded(activeFolder.id);
					st.treeWidget.ensureFolderExpanded(sub.id);
					dialogViews.startRename(VaultState.RenameTarget.FOLDER, sub.id, null, null, sub.name);
				});
			}
			st.contextMenu.add("New Vault Page", () -> {
				VaultStorage.VaultFolder target = activeFolder != null ? activeFolder : VaultStorage.createFolder("");
				VaultStorage.setActiveFolder(target.id);
				st.formMode = VaultState.PageFormMode.CREATE;
				st.draftPageName = "Page " + (target.pages.size() + 1);
				st.draftCategory = st.treeWidget != null ? st.treeWidget.getSelectedCategoryForFolder(target.id) : "General";
				st.draftSlots = "27";
				st.draftCols = "9";
				st.draftRows = "3";
				ctx.rebuildActiveTab();
			});
			st.contextMenu.addSeparator();
			st.contextMenu.add("Expand All", () -> {
				if (st.treeWidget != null) st.treeWidget.expandAll();
			});
			st.contextMenu.add("Collapse All", () -> {
				if (st.treeWidget != null) st.treeWidget.collapseAll();
			});
			st.contextMenu.openAt(mx, my, st.x, st.y, st.x + st.width, st.y + st.height, font);
			return;
		}

		switch (node.type()) {
			case FOLDER -> {
				VaultStorage.VaultFolder f = VaultStorage.findFolderById(node.folderId());
				String fName = f != null ? f.name : node.label();
				st.contextMenu.add("Rename Folder", () -> dialogViews.startRename(VaultState.RenameTarget.FOLDER, node.folderId(), null, null, fName));
				st.contextMenu.add("New Subfolder", () -> {
					var sub = VaultStorage.createSubfolder(node.folderId(), "Subfolder");
					st.treeWidget.ensureFolderExpanded(node.folderId());
					st.treeWidget.ensureFolderExpanded(sub.id);
					dialogViews.startRename(VaultState.RenameTarget.FOLDER, sub.id, null, null, sub.name);
				});
				st.contextMenu.add("New Page Here", () -> {
					VaultStorage.setActiveFolder(node.folderId());
					st.formMode = VaultState.PageFormMode.CREATE;
					st.draftPageName = "New Page";
					st.draftCategory = "General";
					st.draftSlots = "27";
					st.draftCols = "9";
					st.draftRows = "3";
					ctx.rebuildActiveTab();
				});
				if (f != null && f.parentId != null) {
					st.contextMenu.add("Move to Root", () -> {
						if (VaultStorage.moveFolder(f.id, null)) {
							ctx.showStatus("Moved \"" + f.name + "\" to Root.", false);
							ctx.rebuildActiveTab();
						}
					});
				}
				if (VaultStorage.get().folders.size() > 1) {
					st.contextMenu.add("Ungroup Folder", () -> dialogViews.ungroupFolderAction(node.folderId(), fName));
					st.contextMenu.addSeparator();
					st.contextMenu.addDanger("Delete Folder (Ungroup)", () -> dialogViews.ungroupFolderAction(node.folderId(), fName));
				}
			}
			case CATEGORY -> {
				st.contextMenu.add("Rename Category", () ->
						dialogViews.startRename(VaultState.RenameTarget.CATEGORY, node.folderId(), node.category(), null, node.category()));
				st.contextMenu.add("New Page Here", () -> {
					VaultStorage.setActiveFolder(node.folderId());
					st.formMode = VaultState.PageFormMode.CREATE;
					st.draftPageName = "New Page";
					st.draftCategory = node.category();
					st.draftSlots = "27";
					st.draftCols = "9";
					st.draftRows = "3";
					ctx.rebuildActiveTab();
				});
				if (!"General".equalsIgnoreCase(node.category())) {
					st.contextMenu.add("Ungroup Category", () -> dialogViews.ungroupCategoryAction(node.folderId(), node.category()));
				}
				st.contextMenu.addSeparator();
				st.contextMenu.addDanger("Delete Category", () -> dialogViews.requestDeleteCategory(node.folderId(), node.category()));
			}
			case PAGE -> {
				st.contextMenu.add("Rename Page", () ->
						dialogViews.startRename(VaultState.RenameTarget.PAGE, node.folderId(), node.category(), node.page(), node.page().name));
				st.contextMenu.add("Edit Grid & Slots", () -> {
					st.formMode = VaultState.PageFormMode.EDIT;
					st.draftPageName = node.page().name;
					st.draftCategory = node.page().category;
					st.draftSlots = Integer.toString(node.page().totalSlots);
					st.draftCols = Integer.toString(node.page().gridCols);
					st.draftRows = Integer.toString(node.page().gridRows);
					ctx.rebuildActiveTab();
				});
				st.contextMenu.addSeparator();
				st.contextMenu.addDanger("Delete Page", () -> dialogViews.requestDeletePage(node.folderId(), node.page()));
			}
		}

		st.contextMenu.openAt(mx, my, st.x, st.y, st.x + st.width, st.y + st.height, font);
	}
}
