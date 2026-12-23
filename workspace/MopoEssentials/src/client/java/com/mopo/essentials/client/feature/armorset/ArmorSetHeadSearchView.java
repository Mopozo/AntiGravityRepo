package com.mopo.essentials.client.feature.armorset;

import com.mopo.essentials.client.feature.editor.AbstractEditorTab;
import com.mopo.essentials.client.feature.editor.EditorContext;
import com.mopo.fabriclib.client.gui.widget.HeadGridWidget;
import com.mopo.fabriclib.client.gui.widget.StudioButton;
import com.mopo.fabriclib.client.gui.widget.StudioTextBox;
import com.mopo.fabriclib.client.head.HeadDatabaseService;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;

/**
 * Manages the HeadDB / Mojang head search sub-view inside the Armor Set tab.
 */
final class ArmorSetHeadSearchView {
	private final EditorContext ctx;
	private final ArmorSetState st;

	ArmorSetHeadSearchView(EditorContext ctx, ArmorSetState st) {
		this.ctx = ctx;
		this.st = st;
	}

	void buildHeadSearchSubView(Font font, AbstractEditorTab.WidgetAdder adder, int rx, int ry, int rw, int y, int height) {
		if (!st.headCatalogRequested && !HeadDatabaseService.isCatalogLoaded()) {
			st.headCatalogRequested = true;
			ensureHeadDbLoaded(false);
		}

		boolean isMojangMode = st.headSourceIndex >= HeadDatabaseService.HEADDB_CATEGORIES.size();

		int searchBtnW = 58;
		int syncBtnW = 42;
		st.headSearchBox = adder.add(new StudioTextBox(font, rx, ry, rw - searchBtnW - syncBtnW - 8, 19,
				isMojangMode ? "Mojang username (press Search)..." : "Search heads (/headdb style, e.g. knight, crown)..."));
		st.headSearchBox.setValue(st.headQuery);
		st.headSearchBox.setResponder(s -> {
			st.headQuery = s;
			if (!isMojangMode) {
				refreshHeadCatalogResults();
				refreshHeadGridWidget();
			}
		});
		StudioButton searchBtn = new StudioButton(rx + rw - searchBtnW - syncBtnW - 4, ry, searchBtnW, 19,
				st.headSearching ? "..." : (isMojangMode ? "Lookup" : "Search"), StudioButton.Variant.PRIMARY, b -> runHeadSearch());
		searchBtn.active = !st.headSearching;
		adder.add(searchBtn);

		StudioButton syncBtn = new StudioButton(rx + rw - syncBtnW, ry, syncBtnW, 19, "Sync", StudioButton.Variant.DEFAULT, b ->
				ensureHeadDbLoaded(true))
				.setTooltipText("Download / Refresh Full HeadDB Catalog");
		syncBtn.active = !st.headSearching;
		adder.add(syncBtn);
		ry += 22;

		String sourceLabel = getHeadSourceLabel();
		int saveW = 68;
		int delW = 34;
		int srcW = Math.max(70, rw - saveW - delW - 6);
		adder.add(new StudioButton(rx, ry, srcW, 18, "Cat: " + sourceLabel, StudioButton.Variant.CHIP, b -> {
			int totalSources = HeadDatabaseService.HEADDB_CATEGORIES.size() + 1;
			st.headSourceIndex = (st.headSourceIndex + 1) % totalSources;
			if (st.headSourceIndex < HeadDatabaseService.HEADDB_CATEGORIES.size()) {
				refreshHeadCatalogResults();
			}
			ctx.rebuildActiveTab();
		}).setTooltipText("Cycle HeadDB Category or Mojang Player Lookup"));
		adder.add(new StudioButton(rx + srcW + 3, ry, saveW, 18, "Save Head", StudioButton.Variant.DEFAULT, b -> {
			if (st.selectedHead == null) {
				ctx.showStatus("Select or import a head first.", true);
				return;
			}
			var saved = HeadDatabaseService.saveHead(st.selectedHead);
			st.selectedHead = saved;
			refreshHeadCatalogResults();
			refreshHeadGridWidget();
			ctx.showStatus("Saved head \"" + saved.name + "\" locally!", false);
		}));
		StudioButton delHeadBtn = new StudioButton(rx + srcW + saveW + 6, ry, delW, 18, "Del", StudioButton.Variant.DANGER, b -> {
			if (st.selectedHead != null && st.selectedHead.saved && HeadDatabaseService.deleteSavedHead(st.selectedHead.id)) {
				st.selectedHead = null;
				st.selectedHeadPreview = ItemStack.EMPTY;
				refreshHeadCatalogResults();
				refreshHeadGridWidget();
				ctx.showStatus("Deleted saved head.", false);
			}
		});
		delHeadBtn.setTooltipText("Delete Saved Head");
		delHeadBtn.active = st.selectedHead != null && st.selectedHead.saved;
		adder.add(delHeadBtn);
		ry += 21;

		int applyTexW = 66;
		st.manualTexBox = adder.add(new StudioTextBox(font, rx, ry, rw - applyTexW - 4, 18, "Paste Base64, Skin URL, or Player Name..."));
		st.manualTexBox.setValue(st.manualHeadInput);
		st.manualTexBox.setResponder(s -> st.manualHeadInput = s);
		adder.add(new StudioButton(rx + rw - applyTexW, ry, applyTexW, 18, "Use Tex", StudioButton.Variant.DEFAULT, b -> {
			String label = st.headQuery.isBlank() ? null : st.headQuery.trim();
			var entry = HeadDatabaseService.fromManualInput(label, st.manualTexBox.getValue());
			if (entry == null) {
				ctx.showStatus("Paste a Base64 value, Skin URL, or username.", true);
				return;
			}
			applyHeadEntry(entry);
			st.selectedHead = entry;
			st.selectedHeadPreview = HeadDatabaseService.createHeadStack(entry);
			ctx.showStatus("Applied custom texture to Helmet slot!", false);
		}));
		ry += 22;

		int gridH = Math.max(60, (y + height - 24) - ry);
		st.headGrid = adder.add(new HeadGridWidget(rx, ry, rw, gridH, entry -> {
			st.selectedHead = entry;
			st.selectedHeadPreview = HeadDatabaseService.createHeadStack(st.selectedHead);
			applyHeadEntry(st.selectedHead);
			ctx.showStatus("Equipped \"" + st.selectedHead.name + "\" to Head slot.", false);
			ctx.rebuildActiveTab();
		}));
		st.headGrid.setOnRightClickEdit(this::editHeadEntryInEditor);
		refreshHeadGridWidget();

		int botY = y + height - 20;
		int editItemW = 74;
		int skinEdW = 84;
		adder.add(new StudioButton(rx + rw - editItemW - skinEdW - 4, botY, skinEdW, 19, "Edit Skin", StudioButton.Variant.PRIMARY, b -> {
			ItemStack headStack = !st.selectedHeadPreview.isEmpty() ? st.selectedHeadPreview : ctx.getArmorPiece(EquipmentSlot.HEAD);
			ctx.openHeadEditorFor(EquipmentSlot.HEAD, headStack, st.selectedHead);
		}).setTooltipText("Open Pixel Skin Editor for Selected / Equipped Player Head"));
		adder.add(new StudioButton(rx + rw - editItemW, botY, editItemW, 19, "Edit Item", StudioButton.Variant.DEFAULT, b ->
				ctx.openArmorPieceInEditor(EquipmentSlot.HEAD)));
	}

	private void ensureHeadDbLoaded(boolean forceRefresh) {
		st.headSearching = true;
		ctx.showStatus(forceRefresh ? "Refreshing HeadDB catalog..." : "Loading HeadDB catalog...", false);
		HeadDatabaseService.ensureCatalogLoaded(forceRefresh).thenAccept(ok -> Minecraft.getInstance().schedule(() -> {
			st.headSearching = false;
			refreshHeadCatalogResults();
			refreshHeadGridWidget();
			if (ok) {
				ctx.showStatus("HeadDB ready (" + HeadDatabaseService.getCatalogSize() + " heads indexed).", false);
			} else {
				ctx.showStatus("Using offline Saved & Starter heads (HeadDB download unavailable).", true);
			}
			ctx.rebuildActiveTab();
		}));
	}

	private void runHeadSearch() {
		if (st.headSourceIndex >= HeadDatabaseService.HEADDB_CATEGORIES.size()) {
			String username = st.headQuery.trim();
			if (username.isEmpty()) {
				ctx.showStatus("Enter a Minecraft username to look up on Mojang.", true);
				return;
			}
			st.headSearching = true;
			ctx.showStatus("Looking up Mojang player \"" + username + "\"...", false);
			ctx.rebuildActiveTab();
			HeadDatabaseService.lookupMojangPlayer(username).thenAccept(res -> Minecraft.getInstance().schedule(() -> {
				st.headSearching = false;
				if (res.success() && !res.entries().isEmpty()) {
					st.headResults = new ArrayList<>(res.entries());
					st.selectedHead = st.headResults.get(0);
					st.selectedHeadPreview = HeadDatabaseService.createHeadStack(st.selectedHead);
					applyHeadEntry(st.selectedHead);
				}
				ctx.showStatus(res.message(), !res.success());
				ctx.rebuildActiveTab();
			}));
			return;
		}

		if (!HeadDatabaseService.isCatalogLoaded()) {
			ensureHeadDbLoaded(false);
			return;
		}
		var res = refreshHeadCatalogResults();
		refreshHeadGridWidget();
		ctx.showStatus(res.message(), false);
	}

	HeadDatabaseService.SearchResult refreshHeadCatalogResults() {
		String cat = st.headSourceIndex < HeadDatabaseService.HEADDB_CATEGORIES.size()
				? HeadDatabaseService.HEADDB_CATEGORIES.get(st.headSourceIndex)
				: "All";
		var res = HeadDatabaseService.searchCatalogSync(cat, st.headQuery);
		st.headResults = new ArrayList<>(res.entries());
		return res;
	}

	private void refreshHeadGridWidget() {
		if (st.headGrid == null) return;
		if (st.headSearching && !HeadDatabaseService.isCatalogLoaded() && st.headResults.isEmpty()) {
			st.headGrid.setEmptyMessage("Downloading HeadDB catalog...");
		} else if (st.headResults.isEmpty()) {
			st.headGrid.setEmptyMessage("No matching heads for \"" + st.headQuery + "\"");
		}
		st.headGrid.setEntries(st.headResults);
		st.headGrid.setSelected(st.selectedHead);
	}

	private void applyHeadEntry(HeadDatabaseService.HeadEntry entry) {
		ItemStack newHead = HeadDatabaseService.createHeadStack(entry);
		ItemStack oldHead = ctx.getArmorPiece(EquipmentSlot.HEAD);
		if (!oldHead.isEmpty()) {
			if (oldHead.has(DataComponents.ENCHANTMENTS)) {
				newHead.set(DataComponents.ENCHANTMENTS, oldHead.get(DataComponents.ENCHANTMENTS));
			}
			if (oldHead.has(DataComponents.ATTRIBUTE_MODIFIERS)) {
				newHead.set(DataComponents.ATTRIBUTE_MODIFIERS, oldHead.get(DataComponents.ATTRIBUTE_MODIFIERS));
			}
			if (oldHead.has(DataComponents.UNBREAKABLE)) {
				newHead.set(DataComponents.UNBREAKABLE, Unit.INSTANCE);
			}
		}
		ctx.setArmorPiece(EquipmentSlot.HEAD, newHead);
		st.selectedSlot = EquipmentSlot.HEAD;
		if (st.previewWidget != null) st.previewWidget.setSelectedSlot(EquipmentSlot.HEAD);
	}

	private void editHeadEntryInEditor(HeadDatabaseService.HeadEntry entry) {
		if (entry == null) return;
		st.selectedHead = entry;
		st.selectedHeadPreview = HeadDatabaseService.createHeadStack(entry);
		applyHeadEntry(entry);
		ctx.openHeadEditorFor(EquipmentSlot.HEAD, st.selectedHeadPreview, entry);
	}

	private String getHeadSourceLabel() {
		if (st.headSourceIndex >= 0 && st.headSourceIndex < HeadDatabaseService.HEADDB_CATEGORIES.size()) {
			return HeadDatabaseService.HEADDB_CATEGORIES.get(st.headSourceIndex);
		}
		return "Mojang Player";
	}
}
