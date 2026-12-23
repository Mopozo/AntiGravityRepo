package com.mopo.essentials.client.feature.headeditor;

import com.mopo.essentials.client.feature.editor.AbstractEditorTab;
import com.mopo.essentials.client.feature.editor.EditorContext;
import com.mopo.fabriclib.client.gui.widget.HeadGridWidget;
import com.mopo.fabriclib.client.gui.widget.StudioButton;
import com.mopo.fabriclib.client.gui.widget.StudioTextBox;
import com.mopo.fabriclib.client.head.HeadDatabaseService;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.function.BiConsumer;

/**
 * Renders the HeadDB / Mojang player picker sub-view for {@link HeadEditorTab}.
 */
final class HeadPickerView {
	private final EditorContext ctx;
	private final HeadEditorState st;
	private final HeadSkinIoService ioService;
	private final BiConsumer<ItemStack, HeadDatabaseService.HeadEntry> loadHeadCallback;

	HeadPickerView(EditorContext ctx, HeadEditorState st, HeadSkinIoService ioService,
	               BiConsumer<ItemStack, HeadDatabaseService.HeadEntry> loadHeadCallback) {
		this.ctx = ctx;
		this.st = st;
		this.ioService = ioService;
		this.loadHeadCallback = loadHeadCallback;
	}

	void buildHeadPickerView(int x, int y, int width, int height, Font font, AbstractEditorTab.WidgetAdder adder) {
		int rx = x;
		int ry = y;
		int rw = width;
		boolean isMojangMode = st.headSourceIndex >= HeadDatabaseService.HEADDB_CATEGORIES.size();

		int searchW = 58;
		int cancelW = 52;
		st.headSearchBox = adder.add(new StudioTextBox(font, rx, ry, rw - searchW - cancelW - 6, 19,
				isMojangMode ? "Mojang username..." : "Search any head to edit..."));
		st.headSearchBox.setValue(st.headQuery);
		st.headSearchBox.setResponder(s -> {
			st.headQuery = s;
			if (!isMojangMode) {
				refreshHeadCatalogResults();
				refreshHeadGridWidget();
			}
		});
		StudioButton searchBtn = new StudioButton(rx + rw - searchW - cancelW - 3, ry, searchW, 19,
				st.headSearching ? "..." : (isMojangMode ? "Lookup" : "Search"), StudioButton.Variant.PRIMARY, b -> runHeadSearch());
		searchBtn.active = !st.headSearching;
		adder.add(searchBtn);
		adder.add(new StudioButton(rx + rw - cancelW, ry, cancelW, 19, "Back", StudioButton.Variant.DEFAULT, b -> {
			st.pickerOpen = false;
			ctx.rebuildActiveTab();
		}));
		ry += 22;

		int wornW = 96;
		int catW = Math.max(70, rw - wornW - 4);
		adder.add(new StudioButton(rx, ry, catW, 18, "Cat: " + getHeadSourceLabel(), StudioButton.Variant.CHIP, b -> {
			int totalSources = HeadDatabaseService.HEADDB_CATEGORIES.size() + 1;
			st.headSourceIndex = (st.headSourceIndex + 1) % totalSources;
			if (st.headSourceIndex < HeadDatabaseService.HEADDB_CATEGORIES.size()) {
				refreshHeadCatalogResults();
			}
			ctx.rebuildActiveTab();
		}).setTooltipText("Cycle HeadDB Category or Mojang Player Lookup"));
		adder.add(new StudioButton(rx + catW + 4, ry, wornW, 18, "Use Current", StudioButton.Variant.DEFAULT, b -> {
			st.pickerOpen = false;
			loadHeadCallback.accept(ctx.getWorkingStack(), null);
			ctx.rebuildActiveTab();
		}).setTooltipText("Load Currently Edited Player Head"));
		ry += 21;

		int gridH = Math.max(60, (y + height - 4) - ry);
		st.headGrid = adder.add(new HeadGridWidget(rx, ry, rw, gridH, entry -> {
			if (entry == null) return;
			st.selectedEntry = entry;
			st.pickerOpen = false;
			ioService.loadEntryIntoEditor(entry, HeadDatabaseService.createHeadStack(entry));
			ctx.rebuildActiveTab();
		}));
		refreshHeadGridWidget();
	}

	void ensureHeadDbLoaded(boolean forceRefresh) {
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
					st.selectedEntry = st.headResults.get(0);
					st.pickerOpen = false;
					ioService.loadEntryIntoEditor(st.selectedEntry, HeadDatabaseService.createHeadStack(st.selectedEntry));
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
		st.headGrid.setSelected(st.selectedEntry);
	}

	private String getHeadSourceLabel() {
		if (st.headSourceIndex >= 0 && st.headSourceIndex < HeadDatabaseService.HEADDB_CATEGORIES.size()) {
			return HeadDatabaseService.HEADDB_CATEGORIES.get(st.headSourceIndex);
		}
		return "Mojang Player";
	}
}
