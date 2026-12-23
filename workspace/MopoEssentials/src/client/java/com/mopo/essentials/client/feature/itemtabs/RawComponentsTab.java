package com.mopo.essentials.client.feature.itemtabs;

import com.mopo.essentials.client.feature.editor.AbstractEditorTab;
import com.mopo.essentials.client.feature.editor.EditorContext;
import com.mopo.fabriclib.client.gui.StudioThemeRenderer;
import com.mopo.fabriclib.client.gui.widget.StudioButton;
import com.mopo.fabriclib.client.gui.widget.StudioListWidget;
import com.mopo.fabriclib.client.gui.widget.StudioTextBox;
import com.mopo.fabriclib.client.gui.widget.StudioToggle;
import com.mopo.fabriclib.util.ItemSnbtHelper;
import com.mojang.serialization.DataResult;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public class RawComponentsTab extends AbstractEditorTab {
	private String filter = "";
	private boolean activeOnly = false;
	private DataComponentType<?> selectedType;

	private StudioListWidget<DataComponentType<?>> componentList;
	private StudioTextBox snbtBox;
	private StudioTextBox fullSnbtBox;
	private boolean loadingSnbtUi = false;
	private String snbtStatus = "";
	private boolean snbtStatusError = false;
	private int selectedHeaderY = 0;

	public RawComponentsTab(EditorContext ctx) {
		super(ctx);
	}

	@Override
	protected void build(Font font, WidgetAdder adder) {
		int curY = y;

		int activeW = Math.min(96, Math.max(66, width / 3));
		int searchW = Math.max(60, width - activeW - 4);
		StudioTextBox searchBox = adder.add(new StudioTextBox(font, x, curY, searchW, 19, "Search all DataComponents..."));
		searchBox.setValue(filter);
		searchBox.setResponder(s -> {
			filter = s;
			refreshList();
		});

		adder.add(new StudioToggle(x + searchW + 4, curY, width - searchW - 4, 19, "Active Only", activeOnly, v -> {
			activeOnly = v;
			refreshList();
		}));
		curY += 23;

		int guidedH = selectedType != null ? ComponentValueHelper.guidedHeight(selectedType) : 0;
		int bottomFixed = 14 + guidedH + 22 + 21 + 21;
		int listH = Math.max(58, height - 23 - bottomFixed);

		if (componentList == null) {
			componentList = new StudioListWidget<>(x, curY, width, listH, 20, entry -> {
				selectedType = entry.data();
				snbtStatus = "";
				snbtStatusError = false;
				ctx.rebuildActiveTab();
			});
			componentList.setOnContextMenu((entry, idx, mx, my) -> {
				DataComponentType<?> type = entry.data();
				if (type != null && ctx.getWorkingStack().has(type)) {
					ctx.mutateStack(s -> s.remove(type), true);
					snbtStatus = "Removed";
					snbtStatusError = false;
					ctx.rebuildActiveTab();
				}
			});
		} else {
			componentList.setX(x);
			componentList.setY(curY);
			componentList.setSize(width, listH);
		}
		adder.add(componentList);
		refreshList();
		curY += listH + 2;

		selectedHeaderY = curY;
		curY += 12;

		// Guided value editor for the selected component
		if (selectedType != null && guidedH > 0) {
			Runnable onChangedNoRebuild = () -> {
				refreshList();
				loadSelectedSnbt();
				refreshFullSnbt();
			};
			Runnable onChangedRebuild = () -> {
				refreshList();
				loadSelectedSnbt();
				refreshFullSnbt();
				ctx.rebuildActiveTab();
			};
			ComponentValueHelper.buildGuidedControls(
					selectedType, x, curY, width, font, adder, ctx,
					onChangedNoRebuild, onChangedRebuild
			);
			curY += guidedH;
		}

		// Raw SNBT value row + Apply button
		int applyW = 54;
		snbtBox = adder.add(new StudioTextBox(font, x, curY, Math.max(60, width - applyW - 4), 19, "Component SNBT value..."));
		loadSelectedSnbt();
		snbtBox.setResponder(s -> {
			if (!loadingSnbtUi) {
				applySelectedSnbt(false, false);
			}
		});
		adder.add(new StudioButton(x + width - applyW, curY, applyW, 19, "Apply", StudioButton.Variant.PRIMARY, b -> {
			if (applySelectedSnbt(true, true)) {
				ctx.rebuildActiveTab();
			}
		}).setTooltipText("Parse and apply raw SNBT value"));
		curY += 22;

		// Component actions row: Template | Reset | Remove | Copy
		int b4 = (width - 9) / 4;
		adder.add(new StudioButton(x, curY, b4, 18, "Template", StudioButton.Variant.CHIP, b -> applyTemplate())
				.setTooltipText("Load & apply a valid starter value for this component"));
		adder.add(new StudioButton(x + b4 + 3, curY, b4, 18, "Reset", StudioButton.Variant.DEFAULT, b -> resetToDefault())
				.setTooltipText("Reset component to the item's vanilla default"));
		adder.add(new StudioButton(x + (b4 + 3) * 2, curY, b4, 18, "Remove", StudioButton.Variant.DANGER, b -> removeSelected())
				.setTooltipText("Remove selected component from item"));
		adder.add(new StudioButton(x + (b4 + 3) * 3, curY, x + width - (x + (b4 + 3) * 3), 18, "Copy", StudioButton.Variant.DEFAULT, b -> {
			Minecraft.getInstance().keyboardHandler.setClipboard(snbtBox.getValue());
			ctx.showStatus("Copied component SNBT.", false);
		}).setTooltipText("Copy component SNBT value"));
		curY += 21;

		// Full Item SNBT compact row
		int copyW = 46;
		int importW = 50;
		int fullBoxW = Math.max(50, width - copyW - importW - 6);
		fullSnbtBox = adder.add(new StudioTextBox(font, x, curY, fullBoxW, 19, "Full Item SNBT {id:...,components:{...}}"));
		refreshFullSnbt();

		adder.add(new StudioButton(x + fullBoxW + 3, curY, importW, 19, "Import", StudioButton.Variant.DEFAULT, b -> {
			DataResult<ItemStack> res = ItemSnbtHelper.decodeItemStack(fullSnbtBox.getValue(), ctx.registries());
			if (res.result().isPresent()) {
				ctx.replaceStack(res.result().get(), true);
				ctx.showStatus("Imported full ItemStack SNBT!", false);
				ctx.rebuildActiveTab();
			} else {
				ctx.showStatus(res.error().map(DataResult.Error::message).orElse("Invalid ItemStack SNBT"), true);
			}
		}).setTooltipText("Import full ItemStack SNBT"));
		adder.add(new StudioButton(x + fullBoxW + importW + 6, curY, x + width - (x + fullBoxW + importW + 6), 19, "Copy", StudioButton.Variant.DEFAULT, b -> {
			Minecraft.getInstance().keyboardHandler.setClipboard(fullSnbtBox.getValue());
			ctx.showStatus("Copied full ItemStack SNBT!", false);
		}).setTooltipText("Copy full ItemStack SNBT"));
	}

	private void applyTemplate() {
		if (selectedType == null) {
			ctx.showStatus("Select a DataComponent first.", true);
			return;
		}
		String tmpl = ComponentValueHelper.starterSnbt(selectedType);
		loadingSnbtUi = true;
		try {
			snbtBox.setValue(tmpl);
		} finally {
			loadingSnbtUi = false;
		}
		if (selectedType.codec() != null && applySelectedSnbt(false, true)) {
			ctx.rebuildActiveTab();
		} else {
			snbtStatus = "Template loaded";
			snbtStatusError = false;
		}
	}

	@SuppressWarnings("unchecked")
	private <T> void resetToDefault() {
		if (selectedType == null) return;
		DataComponentType<T> typed = (DataComponentType<T>) selectedType;
		T def = ctx.getWorkingStack().getItem().components().get(typed);
		ctx.mutateStack(s -> {
			if (def != null) s.set(typed, def);
			else s.remove(typed);
		}, true);
		snbtStatus = def != null ? "Reset to default" : "Removed";
		snbtStatusError = false;
		ctx.rebuildActiveTab();
	}

	private void removeSelected() {
		if (selectedType == null) return;
		ctx.mutateStack(s -> s.remove(selectedType), true);
		snbtStatus = "Removed";
		snbtStatusError = false;
		ctx.showStatus("Removed component " + ComponentValueHelper.shortComponentId(selectedType), false);
		ctx.rebuildActiveTab();
	}

	private void loadSelectedSnbt() {
		if (snbtBox == null || snbtBox.isFocused()) return;
		loadingSnbtUi = true;
		try {
			if (selectedType == null) {
				snbtBox.setValue("");
				return;
			}
			ItemStack stack = ctx.getWorkingStack();
			Object val = stack.get(selectedType);
			if (val == null) {
				snbtBox.setValue("");
				return;
			}
			ItemSnbtHelper.encodeComponentValue(selectedType, val, ctx.registries())
					.ifPresentOrElse(snbtBox::setValue, () -> snbtBox.setValue(String.valueOf(val)));
		} finally {
			loadingSnbtUi = false;
		}
	}

	private void refreshFullSnbt() {
		if (fullSnbtBox == null || fullSnbtBox.isFocused()) return;
		ItemSnbtHelper.encodeItemStack(ctx.getWorkingStack(), ctx.registries()).ifPresent(fullSnbtBox::setValue);
	}

	@SuppressWarnings("unchecked")
	private <T> boolean applySelectedSnbt(boolean showErrors, boolean recordUndo) {
		if (selectedType == null) {
			if (showErrors) ctx.showStatus("Select a DataComponent first.", true);
			return false;
		}
		String raw = snbtBox.getValue();
		if (raw.isBlank()) {
			snbtStatus = "";
			snbtStatusError = false;
			return false;
		}
		DataComponentType<T> typed = (DataComponentType<T>) selectedType;
		DataResult<T> parsed = ItemSnbtHelper.decodeComponentValue(typed, raw, ctx.registries());
		if (parsed.result().isPresent()) {
			T value = parsed.result().get();
			ctx.mutateStack(s -> s.set(typed, value), recordUndo);
			snbtStatus = "Valid";
			snbtStatusError = false;
			refreshList();
			refreshFullSnbt();
			return true;
		} else {
			String err = parsed.error().map(DataResult.Error::message).orElse("Invalid SNBT");
			snbtStatus = err.length() > 34 ? err.substring(0, 31) + "..." : err;
			snbtStatusError = true;
			if (showErrors) {
				ctx.showStatus(err, true);
			}
			return false;
		}
	}

	private void refreshList() {
		if (componentList == null) return;
		ItemStack stack = ctx.getWorkingStack();
		String q = filter.trim().toLowerCase(Locale.ROOT);

		List<DataComponentType<?>> allTypes = BuiltInRegistries.DATA_COMPONENT_TYPE.listElements()
				.<DataComponentType<?>>map(Holder.Reference::value)
				.sorted(Comparator.comparingInt((DataComponentType<?> t) -> {
							if (stack.hasNonDefault(t)) return 0;
							if (stack.has(t)) return 1;
							if (t.codec() != null) return 2;
							return 3;
						})
						.thenComparing(ComponentValueHelper::shortComponentId))
				.toList();

		List<StudioListWidget.Entry<DataComponentType<?>>> rows = new ArrayList<>();
		int selIdx = -1;
		for (DataComponentType<?> type : allTypes) {
			boolean present = stack.has(type);
			if (activeOnly && !present) continue;
			Identifier id = BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(type);
			String fullId = id == null ? "unknown" : id.toString();
			String shortId = ComponentValueHelper.shortComponentId(type);
			String tag = ComponentValueHelper.typeTag(type);
			if (!q.isEmpty() && !fullId.toLowerCase(Locale.ROOT).contains(q) && !tag.toLowerCase(Locale.ROOT).contains(q)) {
				continue;
			}

			String preview;
			if (present) {
				Object val = stack.get(type);
				preview = ItemSnbtHelper.encodeComponentValue(type, val, ctx.registries())
						.orElse(String.valueOf(val));
			} else {
				preview = ComponentValueHelper.placeholderHint(type);
			}

			boolean patched = stack.hasNonDefault(type);
			int color = patched ? 0x7EF5A5 : (present ? 0xE2E8F0 : 0x9BA3B8);
			Component label = Component.literal(shortId + " " + tag).withStyle(s -> s.withColor(color));
			rows.add(new StudioListWidget.Entry<>(type, label, preview, patched ? 0x5EE88A : (present ? 0x5B8CFF : -1), patched));
			if (type.equals(selectedType)) {
				selIdx = rows.size() - 1;
			}
		}
		componentList.setEntries(rows);
		if (selIdx >= 0) {
			componentList.setSelectedIndex(selIdx);
		} else if (!rows.isEmpty() && selectedType == null) {
			componentList.setSelectedIndex(0);
			selectedType = rows.get(0).data();
		}
	}

	@Override
	public void renderOverlay(GuiGraphicsExtractor g, Font font, int mouseX, int mouseY) {
		ItemStack stack = ctx.getWorkingStack();
		String selLabel;
		if (selectedType == null) {
			selLabel = "Selected: None";
		} else {
			String state = stack.hasNonDefault(selectedType) ? " [Active]" : (stack.has(selectedType) ? " [Default]" : " [Absent]");
			selLabel = "Selected: " + ComponentValueHelper.shortComponentId(selectedType) + state;
		}
		g.text(font, selLabel, x, selectedHeaderY + 1, StudioThemeRenderer.textSecondary(), false);

		if (!snbtStatus.isEmpty()) {
			int sw = font.width(snbtStatus);
			int color = snbtStatusError ? 0xFFFF6B6B : 0xFF5EE88A;
			g.text(font, snbtStatus, x + width - sw, selectedHeaderY + 1, color, false);
		}
	}
}
