package com.mopo.essentials.client.feature.rgb;

import com.mopo.essentials.client.feature.editor.AbstractEditorTab;
import com.mopo.essentials.client.feature.editor.EditorContext;
import com.mopo.fabriclib.client.gui.StudioThemeRenderer;
import com.mopo.fabriclib.client.gui.widget.StudioButton;
import com.mopo.fabriclib.client.gui.widget.StudioTextBox;
import com.mopo.fabriclib.client.text.GradientEngine;
import com.mopo.fabriclib.client.text.GradientPresetManager;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Manages built-in and custom gradient presets, filtering, pagination, save/delete, and empty-state hint rendering.
 */
final class RgbPresetBrowser {
	private enum PresetFilter {
		ALL("All"),
		CUSTOM("Custom"),
		BUILTIN("Built-in");

		final String label;

		PresetFilter(String label) {
			this.label = label;
		}
	}

	private record PresetItem(String id, String name, List<Integer> colors, boolean custom,
	                          GradientPresetManager.CustomGradientPreset customData) {
	}

	private final EditorContext ctx;
	private PresetFilter presetFilter = PresetFilter.ALL;
	private int presetPage = 0;
	private String selectedCustomPresetId = null;
	private String draftPresetName = "";
	private boolean showEmptyCustomHint = false;
	private int emptyHintX, emptyHintY, emptyHintW;
	private StudioTextBox presetNameBox;

	RgbPresetBrowser(EditorContext ctx) {
		this.ctx = ctx;
	}

	void clearSelection() {
		this.selectedCustomPresetId = null;
	}

	void build(Font font, AbstractEditorTab.WidgetAdder adder, int rightColX, int ry, int rightColW, int bottomY,
	           GradientEngine.GradientOptions options, Runnable onPresetApplied) {
		List<GradientPresetManager.CustomGradientPreset> customPresets = GradientPresetManager.listPresets();
		List<PresetItem> visiblePresets = new ArrayList<>();
		if (presetFilter == PresetFilter.ALL || presetFilter == PresetFilter.CUSTOM) {
			for (var cp : customPresets) {
				visiblePresets.add(new PresetItem(cp.id, cp.name, cp.colors, true, cp));
			}
		}
		if (presetFilter == PresetFilter.ALL || presetFilter == PresetFilter.BUILTIN) {
			for (var bp : GradientEngine.PRESETS) {
				visiblePresets.add(new PresetItem("builtin:" + bp.name(), bp.name(), bp.colors(), false, null));
			}
		}

		int navW = 42;
		int filterAreaW = rightColW - navW - 4;
		int fBtnW = (filterAreaW - 6) / 3;
		for (int i = 0; i < PresetFilter.values().length; i++) {
			PresetFilter pf = PresetFilter.values()[i];
			String lbl = pf == PresetFilter.CUSTOM ? "Custom (" + customPresets.size() + ")" : pf.label;
			StudioButton fBtn = new StudioButton(rightColX + i * (fBtnW + 3), ry, fBtnW, 17, lbl, StudioButton.Variant.CHIP, b -> {
				presetFilter = pf;
				presetPage = 0;
				ctx.rebuildActiveTab();
			});
			fBtn.setSelected(presetFilter == pf);
			adder.add(fBtn);
		}

		int gridStartY = ry + 40;
		int pCols = rightColW >= 340 ? 4 : 3;
		int availGridH = Math.max(19, (bottomY - 4) - gridStartY);
		int rowsPerPage = Math.max(1, availGridH / 19);
		int perPage = pCols * rowsPerPage;
		int totalPages = Math.max(1, (int) Math.ceil(visiblePresets.size() / (double) perPage));
		if (presetPage >= totalPages) presetPage = totalPages - 1;
		if (presetPage < 0) presetPage = 0;

		int navX = rightColX + filterAreaW + 4;
		StudioButton prevPage = new StudioButton(navX, ry, 19, 17, "<", StudioButton.Variant.DEFAULT, b -> {
			if (presetPage > 0) {
				presetPage--;
				ctx.rebuildActiveTab();
			}
		});
		prevPage.active = presetPage > 0;
		adder.add(prevPage);

		StudioButton nextPage = new StudioButton(navX + 22, ry, 20, 17, ">", StudioButton.Variant.DEFAULT, b -> {
			if (presetPage < totalPages - 1) {
				presetPage++;
				ctx.rebuildActiveTab();
			}
		});
		nextPage.active = presetPage < totalPages - 1;
		adder.add(nextPage);
		ry += 19;

		int saveBtnW = 54;
		int delBtnW = 36;
		int nameBoxW = Math.max(50, rightColW - saveBtnW - delBtnW - 6);
		presetNameBox = adder.add(new StudioTextBox(font, rightColX, ry, nameBoxW, 18, "Custom preset name..."));
		presetNameBox.setValue(draftPresetName);
		presetNameBox.setResponder(s -> draftPresetName = s);

		adder.add(new StudioButton(rightColX + nameBoxW + 3, ry, saveBtnW, 18, "+ Save", StudioButton.Variant.PRIMARY, b -> {
			String name = presetNameBox.getValue().trim();
			var saved = GradientPresetManager.savePreset(name, options);
			selectedCustomPresetId = saved.id;
			draftPresetName = saved.name;
			if (presetFilter == PresetFilter.BUILTIN) {
				presetFilter = PresetFilter.ALL;
			}
			presetPage = 0;
			ctx.showStatus("Saved gradient preset \"" + saved.name + "\"!", false);
			ctx.rebuildActiveTab();
		}));

		StudioButton delBtn = new StudioButton(rightColX + nameBoxW + saveBtnW + 6, ry, delBtnW, 18, "Del", StudioButton.Variant.DANGER, b -> {
			if (selectedCustomPresetId != null && GradientPresetManager.deletePreset(selectedCustomPresetId)) {
				ctx.showStatus("Deleted custom gradient preset.", false);
				selectedCustomPresetId = null;
				draftPresetName = "";
				ctx.rebuildActiveTab();
			}
		});
		delBtn.active = selectedCustomPresetId != null;
		adder.add(delBtn);
		ry += 21;

		int pGap = 3;
		int pW = (rightColW - pGap * (pCols - 1)) / pCols;
		int startIdx = presetPage * perPage;
		int endIdx = Math.min(visiblePresets.size(), startIdx + perPage);
		showEmptyCustomHint = visiblePresets.isEmpty();
		emptyHintX = rightColX;
		emptyHintY = ry + 6;
		emptyHintW = rightColW;

		for (int i = startIdx; i < endIdx; i++) {
			PresetItem preset = visiblePresets.get(i);
			int slot = i - startIdx;
			int px = rightColX + (slot % pCols) * (pW + pGap);
			int py = ry + (slot / pCols) * 19;
			StudioButton pb = new StudioButton(px, py, pW, 17, preset.name(), StudioButton.Variant.CHIP, b -> {
				if (preset.custom() && preset.customData() != null) {
					GradientPresetManager.applyToOptions(preset.customData(), options);
					selectedCustomPresetId = preset.id();
					draftPresetName = preset.name();
					ctx.showStatus("Loaded custom preset \"" + preset.name() + "\"", false);
				} else {
					options.colors = new ArrayList<>(preset.colors());
					selectedCustomPresetId = null;
				}
				onPresetApplied.run();
			});
			pb.setGradientBadgeColors(preset.colors());
			pb.setSelected(preset.custom() && preset.id().equals(selectedCustomPresetId));
			pb.setTooltipText(preset.name() + (preset.custom() ? " (Custom)" : " (Built-in)"));
			adder.add(pb);
		}
	}

	void renderEmptyHint(GuiGraphicsExtractor g, Font font) {
		if (showEmptyCustomHint) {
			g.centeredText(font, Component.literal("No custom presets yet — pick colors and click + Save!"),
					emptyHintX + emptyHintW / 2, emptyHintY, StudioThemeRenderer.textMuted());
		}
	}
}
