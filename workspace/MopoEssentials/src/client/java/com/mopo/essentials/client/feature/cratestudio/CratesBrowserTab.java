package com.mopo.essentials.client.feature.cratestudio;

import com.mopo.essentials.client.feature.cratestudio.CrateStudioModels.CrateData;
import com.mopo.essentials.client.feature.cratestudio.CrateStudioModels.CrateSummary;
import com.mopo.fabriclib.client.config.StudioThemeConfig;
import com.mopo.fabriclib.client.gui.StudioTab;
import com.mopo.fabriclib.client.gui.StudioThemeRenderer;
import com.mopo.fabriclib.client.gui.widget.StudioButton;
import com.mopo.fabriclib.client.gui.widget.StudioListWidget;
import com.mopo.fabriclib.client.gui.widget.StudioTextBox;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Main Crates browser tab: select a crate to unlock all crate-editing tabs,
 * create new crates, clone, delete, or sync with MopoCrates server.
 */
public class CratesBrowserTab extends StudioTab {
	private final CrateStudioState state;
	private final Consumer<String> switchTab;
	private final Runnable rebuild;
	private final Runnable onReload;
	private final BiConsumer<String, Boolean> status;

	private StudioListWidget<CrateSummary> listWidget;

	public CratesBrowserTab(CrateStudioState state, Consumer<String> switchTab, Runnable rebuild, Runnable onReload, BiConsumer<String, Boolean> status) {
		this.state = state;
		this.switchTab = switchTab;
		this.rebuild = rebuild;
		this.onReload = onReload;
		this.status = status;
	}

	@Override
	protected void build(Font font, WidgetAdder adder) {
		int pad = 6;
		int topY = y + pad;
		int searchW = Math.max(110, width - 270);

		StudioTextBox search = new StudioTextBox(font, x + pad, topY, searchW, 18, "Search crates...");
		search.setValue(state.searchQuery);
		search.setResponder(v -> {
			state.searchQuery = v == null ? "" : v;
			populateList();
		});
		adder.add(search);

		int bx = x + pad + searchW + 6;
		adder.add(new StudioButton(bx, topY, 64, 18, "+ New", StudioButton.Variant.PRIMARY, b -> createNewCrate()));
		bx += 68;
		adder.add(new StudioButton(bx, topY, 56, 18, "Clone", StudioButton.Variant.DEFAULT, b -> cloneSelected()));
		bx += 60;
		adder.add(new StudioButton(bx, topY, 60, 18, "Delete", StudioButton.Variant.DANGER, b -> deleteSelected()));
		bx += 64;
		adder.add(new StudioButton(bx, topY, 58, 18, "Reload", StudioButton.Variant.CHIP, b -> onReload.run()));

		int listY = topY + 26;
		int listH = height - 34;
		listWidget = new StudioListWidget<>(x + pad, listY, width - pad * 2, listH, 26, entry -> {
			CrateSummary s = entry.data();
			if (s == null) return;
			selectCrate(s);
		});
		adder.add(listWidget);
		populateList();
	}

	private void populateList() {
		if (listWidget == null) return;
		List<StudioListWidget.Entry<CrateSummary>> entries = new ArrayList<>();
		String q = state.searchQuery.trim().toLowerCase(Locale.ROOT);
		int accent = StudioThemeConfig.get().getAccentRgb(0.5f);
		for (CrateSummary s : state.crateSummaries) {
			if (!q.isEmpty() && !s.id().toLowerCase(Locale.ROOT).contains(q)
					&& !s.displayName().toLowerCase(Locale.ROOT).contains(q)) {
				continue;
			}
			boolean active = state.selectedCrate != null && state.selectedCrate.id.equalsIgnoreCase(s.id());
			boolean dirty = state.dirtyCrates.contains(CrateStudioState.key(s.id()));
			String sec = s.keyMode() + "  •  " + s.rewardsCount() + " rewards  •  Model: " + s.modelId()
					+ (dirty ? "  •  [Unsaved]" : "");
			entries.add(new StudioListWidget.Entry<>(s, Component.literal(s.id()), sec, accent, active));
		}
		listWidget.setEntries(entries);
	}

	private void selectCrate(CrateSummary s) {
		String key = CrateStudioState.key(s.id());
		CrateData cached = state.cratesById.get(key);
		if (cached != null) {
			state.selectedCrate = cached;
			if (s.modelId() != null && !s.modelId().isBlank()) {
				var cachedModel = state.modelsById.get(CrateStudioState.key(s.modelId()));
				if (cachedModel != null) state.activeModel = cachedModel;
				else if (CrateStudioBridgeClient.isConnected()) CrateStudioBridgeClient.requestModel(s.modelId());
			}
			if (s.animationId() != null && !s.animationId().isBlank()) {
				var cachedAnim = state.animationsById.get(CrateStudioState.key(s.animationId()));
				if (cachedAnim != null) state.activeAnimation = cachedAnim;
				else if (CrateStudioBridgeClient.isConnected()) CrateStudioBridgeClient.requestAnimation(s.animationId());
			}
			status.accept("Opened crate \"" + s.id() + "\" from local cache.", false);
			switchTab.accept("overview");
			return;
		}

		CrateData placeholder = new CrateData();
		placeholder.id = s.id();
		placeholder.displayName = s.displayName();
		placeholder.keyMode = s.keyMode();
		placeholder.modelId = s.modelId();
		placeholder.animationId = s.animationId();
		state.selectedCrate = placeholder;

		if (CrateStudioBridgeClient.isConnected()) {
			CrateStudioBridgeClient.requestCrate(s.id());
			if (s.modelId() != null && !s.modelId().isBlank() && !state.modelsById.containsKey(CrateStudioState.key(s.modelId()))) {
				CrateStudioBridgeClient.requestModel(s.modelId());
			}
			if (s.animationId() != null && !s.animationId().isBlank() && !state.animationsById.containsKey(CrateStudioState.key(s.animationId()))) {
				CrateStudioBridgeClient.requestAnimation(s.animationId());
			}
			status.accept("Loading crate \"" + s.id() + "\"...", false);
		} else {
			status.accept("Opened local crate \"" + s.id() + "\".", false);
		}
		switchTab.accept("overview");
	}

	private void createNewCrate() {
		CrateData c = new CrateData();
		int idx = state.crateSummaries.size() + 1;
		while (true) {
			String candidate = "crate_" + idx;
			boolean exists = state.cratesById.containsKey(CrateStudioState.key(candidate))
					|| state.crateSummaries.stream().anyMatch(s -> s.id().equalsIgnoreCase(candidate));
			if (!exists) break;
			idx++;
		}
		c.id = "crate_" + idx;
		c.displayName = "<gold><bold>" + c.id;
		state.selectedCrate = c;
		state.markCrateDirty(c);
		status.accept("Created crate \"" + c.id + "\" locally (save to push to server).", false);
		switchTab.accept("overview");
	}

	private void cloneSelected() {
		if (state.selectedCrate == null) {
			status.accept("Select a crate first.", true);
			return;
		}
		CrateData src = state.selectedCrate;
		CrateData copy = CrateStudioStorage.GSON.fromJson(CrateStudioStorage.GSON.toJson(src), CrateData.class);
		copy.id = src.id + "_copy";
		state.selectedCrate = copy;
		state.markCrateDirty(copy);
		status.accept("Cloned crate to \"" + copy.id + "\" locally (save to push to server).", false);
		rebuild.run();
	}

	private void deleteSelected() {
		StudioListWidget.Entry<CrateSummary> sel = listWidget == null ? null : listWidget.getSelected();
		String id = sel != null && sel.data() != null ? sel.data().id()
				: (state.selectedCrate != null ? state.selectedCrate.id : null);
		if (id == null) {
			status.accept("Select a crate to delete.", true);
			return;
		}
		state.markCrateDeleted(id);
		status.accept("Marked crate \"" + id + "\" for deletion (save to apply on server).", false);
		rebuild.run();
	}

	@Override
	public void renderOverlay(GuiGraphicsExtractor g, Font font, int mouseX, int mouseY) {
		if (state.crateSummaries.isEmpty()) {
			g.text(font, "No server crates loaded yet. Click Reload or + New to create one.",
					x + 12, y + 60, StudioThemeRenderer.textMuted(), false);
		}
	}
}
