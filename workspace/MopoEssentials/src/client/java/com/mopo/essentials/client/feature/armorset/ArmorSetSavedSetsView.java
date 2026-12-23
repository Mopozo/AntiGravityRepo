package com.mopo.essentials.client.feature.armorset;

import com.mopo.essentials.client.feature.editor.EditorContext;
import com.mopo.essentials.client.net.ItemSyncService;
import com.mopo.fabriclib.client.gui.widget.ArmorPreviewWidget;
import com.mopo.fabriclib.client.preset.ArmorSetStorage;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

import com.mopo.essentials.client.feature.editor.AbstractEditorTab;
import com.mopo.fabriclib.client.gui.widget.StudioButton;
import com.mopo.fabriclib.client.gui.widget.StudioListWidget;
import com.mopo.fabriclib.client.gui.widget.StudioTextBox;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;

/**
 * Manages the Saved Sets sub-view, loading/saving full gear sets, vault export, and equipping sets onto the player.
 */
final class ArmorSetSavedSetsView {
	private final EditorContext ctx;
	private final ArmorSetState st;

	ArmorSetSavedSetsView(EditorContext ctx, ArmorSetState st) {
		this.ctx = ctx;
		this.st = st;
	}

	void buildSavedSetsSubView(Font font, AbstractEditorTab.WidgetAdder adder, int rx, int ry, int rw, int y, int height) {
		int saveW = 92;
		st.setNameBox = adder.add(new StudioTextBox(font, rx, ry, rw - saveW - 4, 20, "Armor set name..."));
		st.setNameBox.setValue(st.draftSetName);
		st.setNameBox.setResponder(s -> st.draftSetName = s);
		adder.add(new StudioButton(rx + rw - saveW, ry, saveW, 20, "Save Full Gear", StudioButton.Variant.PRIMARY, b -> {
			var saved = ArmorSetStorage.saveSet(
					st.setNameBox.getValue(),
					ctx.getArmorPiece(EquipmentSlot.HEAD),
					ctx.getArmorPiece(EquipmentSlot.CHEST),
					ctx.getArmorPiece(EquipmentSlot.LEGS),
					ctx.getArmorPiece(EquipmentSlot.FEET),
					ctx.getArmorPiece(EquipmentSlot.MAINHAND),
					ctx.getArmorPiece(EquipmentSlot.OFFHAND),
					ctx.registries()
			);
			st.selectedSet = saved;
			ctx.showStatus("Saved gear set \"" + saved.name + "\"!", false);
			refreshSetList();
		}));
		ry += 24;

		int listH = Math.max(60, (y + height - 24) - ry);
		st.setList = adder.add(new StudioListWidget<>(rx, ry, rw, listH, 22, entry -> st.selectedSet = entry.data()));
		refreshSetList();

		int botY = y + height - 20;
		int b4 = (rw - 12) / 4;
		adder.add(new StudioButton(rx, botY, b4, 19, "Load Set", StudioButton.Variant.PRIMARY, b -> {
			if (st.selectedSet == null) {
				ctx.showStatus("Select a saved set first.", true);
				return;
			}
			loadSavedSet(st.selectedSet);
			ctx.showStatus("Loaded \"" + st.selectedSet.name + "\" into preview.", false);
			ctx.rebuildActiveTab();
		}));
		adder.add(new StudioButton(rx + b4 + 4, botY, b4, 19, b4 >= 80 ? "Load & Equip" : "Equip", StudioButton.Variant.DEFAULT, b -> {
			if (st.selectedSet == null) {
				ctx.showStatus("Select a saved set first.", true);
				return;
			}
			loadSavedSet(st.selectedSet);
			applyFullSetToPlayer();
			ctx.rebuildActiveTab();
		}).setTooltipText("Load Saved Set & Equip on Player"));
		adder.add(new StudioButton(rx + (b4 + 4) * 2, botY, b4, 19, "To Vault", StudioButton.Variant.DEFAULT, b -> saveSetToVault()));
		adder.add(new StudioButton(rx + (b4 + 4) * 3, botY, b4, 19, "Delete", StudioButton.Variant.DANGER, b -> {
			if (st.selectedSet != null && ArmorSetStorage.deleteSet(st.selectedSet.id)) {
				ctx.showStatus("Deleted set \"" + st.selectedSet.name + "\"", false);
				st.selectedSet = null;
				refreshSetList();
			}
		}));
	}

	void refreshSetList() {
		if (st.setList == null) return;
		List<ArmorSetStorage.SavedArmorSet> all = ArmorSetStorage.listSets();
		List<StudioListWidget.Entry<ArmorSetStorage.SavedArmorSet>> rows = new ArrayList<>();
		for (var s : all) {
			int armorCount = (!s.headSnbt.isBlank() ? 1 : 0) + (!s.chestSnbt.isBlank() ? 1 : 0)
					+ (!s.legsSnbt.isBlank() ? 1 : 0) + (!s.feetSnbt.isBlank() ? 1 : 0);
			int handCount = (!s.mainhandSnbt.isBlank() ? 1 : 0) + (!s.offhandSnbt.isBlank() ? 1 : 0);
			String summary = handCount > 0
					? armorCount + "/4 armor + " + handCount + "/2 hands"
					: armorCount + "/4 armor pieces saved";
			rows.add(new StudioListWidget.Entry<>(s, Component.literal(s.name), summary, 0x5B8CFF, false));
		}
		st.setList.setEntries(rows);
		if (!rows.isEmpty() && st.selectedSet == null) {
			st.setList.setSelectedIndex(0);
			st.selectedSet = rows.get(0).data();
		}
	}

	private void loadSavedSet(ArmorSetStorage.SavedArmorSet set) {
		ctx.setArmorPiece(EquipmentSlot.HEAD, ArmorSetStorage.decodePiece(set.headSnbt, ctx.registries()));
		ctx.setArmorPiece(EquipmentSlot.CHEST, ArmorSetStorage.decodePiece(set.chestSnbt, ctx.registries()));
		ctx.setArmorPiece(EquipmentSlot.LEGS, ArmorSetStorage.decodePiece(set.legsSnbt, ctx.registries()));
		ctx.setArmorPiece(EquipmentSlot.FEET, ArmorSetStorage.decodePiece(set.feetSnbt, ctx.registries()));
		ctx.setArmorPiece(EquipmentSlot.MAINHAND, ArmorSetStorage.decodePiece(set.mainhandSnbt, ctx.registries()));
		ctx.setArmorPiece(EquipmentSlot.OFFHAND, ArmorSetStorage.decodePiece(set.offhandSnbt, ctx.registries()));
	}

	void saveSetToVault() {
		List<ItemStack> pieces = new ArrayList<>();
		for (EquipmentSlot slot : ArmorPreviewWidget.GEAR_SLOTS) {
			ItemStack piece = ctx.getArmorPiece(slot);
			if (!piece.isEmpty()) {
				pieces.add(piece.copy());
			}
		}
		if (pieces.isEmpty()) {
			ctx.showStatus("No gear pieces in Armor Set to save.", true);
			return;
		}
		ctx.openVaultInsert(pieces, "Armor Set (" + pieces.size() + " pieces)");
	}

	void applyFullSetToPlayer() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) {
			ctx.showStatus("Not in world.", true);
			return;
		}
		int mainhandSlot = mc.player.getInventory().getSelectedSlot();
		EquipmentSlot[] slots = ArmorPreviewWidget.GEAR_SLOTS;
		int[] invSlots = {39, 38, 37, 36, mainhandSlot, Inventory.SLOT_OFFHAND};
		int applied = 0;
		String lastMsg = "Applied full gear set!";
		boolean isBridge = ItemSyncService.getSyncMode(mc) == ItemSyncService.SyncMode.PLUGIN_BRIDGE;
		for (int i = 0; i < slots.length; i++) {
			EquipmentSlot eq = slots[i];
			ItemStack piece = ctx.getArmorPiece(eq);
			if (piece.isEmpty() && (ArmorSetState.isHandSlot(eq) || isBridge)) {
				continue;
			}
			var res = ItemSyncService.applyItem(mc, invSlots[i], piece);
			if (res.success()) {
				applied++;
			} else {
				lastMsg = res.message();
			}
		}
		ctx.showStatus(applied > 0 ? "Applied " + applied + " gear piece(s) to player!" : lastMsg, applied == 0);
	}
}
