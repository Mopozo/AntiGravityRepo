package com.mopo.essentials.client.feature.itemtabs;

import com.mopo.essentials.client.feature.editor.AbstractEditorTab;

import com.mopo.essentials.client.config.EditorConfig;
import com.mopo.essentials.client.feature.editor.EditorContext;
import com.mopo.fabriclib.client.gui.StudioThemeRenderer;
import com.mopo.fabriclib.client.gui.widget.StudioButton;
import com.mopo.fabriclib.client.gui.widget.StudioColorPicker;
import com.mopo.fabriclib.client.gui.widget.StudioListWidget;
import com.mopo.fabriclib.client.gui.widget.StudioTextBox;
import com.mopo.fabriclib.client.text.GradientEngine;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.List;

public class NameLoreTab extends AbstractEditorTab {
	private boolean useItemNameComponent = false;
	private boolean colorPickerOpen = false;
	private int pickedRgb = 0x5B8CFF;
	private String pickedHexDraft = "#5B8CFF";
	private int loreHeaderY = 71;

	private StudioTextBox nameBox;
	private StudioTextBox loreLineBox;
	private StudioTextBox colorHexBox;
	private StudioButton colorToggleBtn;
	private StudioColorPicker colorPicker;
	private StudioListWidget<Integer> loreList;
	private int selectedLoreIndex = -1;
	private boolean pickerUndoRecorded = false;
	private boolean nameUndoRecorded = false;
	private boolean loreUndoRecorded = false;
	private boolean updatingColorText = false;
	private boolean updatingNameUi = false;
	private boolean updatingLoreUi = false;

	public NameLoreTab(EditorContext ctx) {
		super(ctx);
	}

	@Override
	protected void build(Font font, WidgetAdder adder) {
		ItemStack stack = ctx.getWorkingStack();
		int curY = y;

		// Name section + Color Wheel/Chart toggle + Mode toggle
		pickerUndoRecorded = false;
		int toggleW = Math.min(116, Math.max(70, (width * 38) / 100));
		int colorBtnW = Math.min(86, Math.max(56, (width * 28) / 100));
		colorToggleBtn = new StudioButton(x + width - toggleW - colorBtnW - 4, curY, colorBtnW, 16,
				colorPickerOpen ? "Close Color" : "Color Wheel",
				StudioButton.Variant.CHIP, b -> {
			colorPickerOpen = !colorPickerOpen;
			ctx.rebuildActiveTab();
		});
		colorToggleBtn.setBadgeColor(pickedRgb);
		colorToggleBtn.setSelected(colorPickerOpen);
		colorToggleBtn.setTooltipText("Open Color Wheel & Chart to insert &#RRGGBB into Name or Lore");
		adder.add(colorToggleBtn);

		adder.add(new StudioButton(x + width - toggleW, curY, toggleW, 16,
				useItemNameComponent ? "Mode: Item Name" : "Mode: Custom Name",
				StudioButton.Variant.CHIP, b -> {
			useItemNameComponent = !useItemNameComponent;
			ctx.rebuildActiveTab();
		}));
		curY += 18;

		nameUndoRecorded = false;
		loreUndoRecorded = false;
		Component existingName = useItemNameComponent ? stack.get(DataComponents.ITEM_NAME) : stack.get(DataComponents.CUSTOM_NAME);
		nameBox = adder.add(new StudioTextBox(font, x, curY, width, 20, "Name (supports &a, &#RRGGBB, <gradient:#ff0000:#00ff00>text</gradient>)"));
		if (existingName != null) {
			nameBox.setValue(existingName.getString());
		}
		nameBox.setResponder(raw -> {
			if (updatingNameUi) return;
			ctx.mutateStack(s -> {
				var targetType = useItemNameComponent ? DataComponents.ITEM_NAME : DataComponents.CUSTOM_NAME;
				if (raw.isEmpty()) {
					s.remove(targetType);
				} else {
					Component prev = s.get(targetType);
					s.set(targetType, GradientEngine.preserveCustomFonts(prev, GradientEngine.parseFormattedText(raw, EditorConfig.get().autoResetItalic)));
				}
			}, !nameUndoRecorded);
			nameUndoRecorded = true;
		});
		curY += 23;

		int bW = (width - 6) / 2;
		adder.add(new StudioButton(x, curY, bW, 19, "RGB Studio", StudioButton.Variant.PRIMARY, b -> {
			String text = nameBox.getValue().isBlank() ? stack.getHoverName().getString() : nameBox.getValue();
			ctx.openRgbStudioFor(text, -1);
		}));
		adder.add(new StudioButton(x + bW + 6, curY, bW, 19, "Clear Name", StudioButton.Variant.DANGER, b -> {
			ctx.mutateStack(s -> {
				s.remove(DataComponents.CUSTOM_NAME);
				s.remove(DataComponents.ITEM_NAME);
			}, true);
			updatingNameUi = true;
			try {
				nameBox.setValue("");
			} finally {
				updatingNameUi = false;
			}
			ctx.showStatus("Cleared custom/item name.", false);
		}));
		curY += 24;

		if (colorPickerOpen) {
			int pickerH = Math.min(86, Math.max(66, height / 4));
			int pickerW = Math.min(180, Math.max(132, width / 2));
			colorPicker = adder.add(new StudioColorPicker(x, curY, pickerW, pickerH, pickedRgb, rgb -> {
				pickedRgb = rgb;
				pickedHexDraft = GradientEngine.formatHex(rgb);
				if (colorToggleBtn != null) colorToggleBtn.setBadgeColor(rgb);
				if (!updatingColorText && colorHexBox != null && !colorHexBox.isFocused()) {
					updatingColorText = true;
					try {
						colorHexBox.setValue(pickedHexDraft);
					} finally {
						updatingColorText = false;
					}
				}
				applyPickedColorLive(rgb, !pickerUndoRecorded);
				pickerUndoRecorded = true;
			}).setItemStackSupplier(ctx::getWorkingStack)
					.setOnCommit(() -> {
				if (pickerUndoRecorded) {
					pickerUndoRecorded = false;
					ctx.showStatus("Updated color " + GradientEngine.formatHex(pickedRgb) + ".", false);
				}
			}));

			int cx = x + pickerW + 8;
			int cw = width - pickerW - 8;
			colorHexBox = adder.add(new StudioTextBox(font, cx, curY, cw, 18, "#RRGGBB"));
			colorHexBox.setValue(pickedHexDraft);
			colorHexBox.setResponder(s -> {
				if (updatingColorText) return;
				pickedHexDraft = s;
				Integer parsed = GradientEngine.tryParseHex(s);
				if (parsed != null) {
					pickedRgb = parsed;
					if (colorToggleBtn != null) colorToggleBtn.setBadgeColor(parsed);
					if (colorPicker != null) colorPicker.setRgb(parsed, false);
					applyPickedColorLive(parsed, true);
				}
			});

			int halfC = (cw - 4) / 2;
			adder.add(new StudioButton(cx, curY + 21, halfC, 18, "+ Name Hex", StudioButton.Variant.PRIMARY, b -> {
				String tag = "&" + GradientEngine.formatHex(pickedRgb);
				String cur = nameBox.getValue();
				nameBox.setValue(cur.isEmpty() ? tag + stack.getHoverName().getString() : tag + cur);
				ctx.showStatus("Prepended " + tag + " to Name.", false);
			}).setTooltipText("Prepend &#RRGGBB color tag to Name"));
			adder.add(new StudioButton(cx + halfC + 4, curY + 21, halfC, 18, "+ Lore Hex", StudioButton.Variant.PRIMARY, b -> {
				String tag = "&" + GradientEngine.formatHex(pickedRgb);
				String cur = loreLineBox.getValue();
				loreLineBox.setValue(cur.isEmpty() ? tag + "Lore Line" : tag + cur);
				ctx.showStatus("Prepended " + tag + " to Lore line.", false);
			}).setTooltipText("Prepend &#RRGGBB color tag to Lore line"));

			adder.add(new StudioButton(cx, curY + 42, cw, 18, "Solid Color Name", StudioButton.Variant.DEFAULT, b -> {
				String plain = stripLeadingHex(nameBox.getValue().isBlank() ? stack.getHoverName().getString() : nameBox.getValue());
				String formatted = "&" + GradientEngine.formatHex(pickedRgb) + plain;
				nameBox.setValue(formatted);
				ctx.showStatus("Set solid color " + GradientEngine.formatHex(pickedRgb) + " on Name.", false);
			}));

			curY += pickerH + 6;
		} else {
			curY += 4;
		}

		// Lore list section
		loreHeaderY = curY;
		int listH = Math.max(38, height - (curY - y) - 74);
		loreList = adder.add(new StudioListWidget<>(x, curY + 12, width, listH, 18, entry -> {
			selectedLoreIndex = entry.data();
			loreUndoRecorded = false;
			if (loreLineBox != null) {
				updatingLoreUi = true;
				try {
					loreLineBox.setValue(entry.primary().getString());
				} finally {
					updatingLoreUi = false;
				}
			}
		}));
		refreshLoreList();
		curY += 12 + listH + 5;

		loreLineBox = adder.add(new StudioTextBox(font, x, curY, width, 20, "Lore line (& or MiniMessage <gradient:...>) — auto-saves selected line"));
		if (selectedLoreIndex >= 0 && selectedLoreIndex < loreList.getEntries().size()) {
			loreLineBox.setValue(loreList.getEntries().get(selectedLoreIndex).primary().getString());
		}
		loreLineBox.setResponder(raw -> {
			if (updatingLoreUi) return;
			List<Component> lines = getMutableLore();
			if (selectedLoreIndex >= 0 && selectedLoreIndex < lines.size()) {
				Component prev = lines.get(selectedLoreIndex);
				lines.set(selectedLoreIndex, GradientEngine.preserveCustomFonts(prev, GradientEngine.parseFormattedText(raw, EditorConfig.get().autoResetItalic)));
				ctx.mutateStack(s -> s.set(DataComponents.LORE, new ItemLore(lines)), !loreUndoRecorded);
				loreUndoRecorded = true;
				refreshLoreList();
			}
		});
		curY += 23;

		int col3 = (width - 8) / 3;
		adder.add(new StudioButton(x, curY, col3, 18, "+ Add Line", StudioButton.Variant.PRIMARY, b -> {
			List<Component> lines = getMutableLore();
			lines.add(GradientEngine.parseFormattedText(loreLineBox.getValue(), EditorConfig.get().autoResetItalic));
			selectedLoreIndex = lines.size() - 1;
			setLore(lines);
			refreshLoreList();
		}));
		adder.add(new StudioButton(x + col3 + 4, curY, col3, 18, "RGB Studio", StudioButton.Variant.DEFAULT, b -> {
			String text = loreLineBox.getValue();
			if (text.isBlank() && selectedLoreIndex >= 0 && selectedLoreIndex < loreList.getEntries().size()) {
				text = loreList.getEntries().get(selectedLoreIndex).primary().getString();
			}
			ctx.openRgbStudioFor(text.isBlank() ? "Lore Line" : text, selectedLoreIndex);
		}));
		adder.add(new StudioButton(x + (col3 + 4) * 2, curY, col3, 18, "Delete Line", StudioButton.Variant.DANGER, b -> {
			List<Component> lines = getMutableLore();
			if (selectedLoreIndex >= 0 && selectedLoreIndex < lines.size()) {
				lines.remove(selectedLoreIndex);
				if (selectedLoreIndex >= lines.size()) selectedLoreIndex = lines.size() - 1;
				setLore(lines);
				refreshLoreList();
			}
		}));
		curY += 21;

		int col4 = (width - 12) / 4;

		adder.add(new StudioButton(x, curY, col4, 17, "Move Up", StudioButton.Variant.DEFAULT, b -> moveSelected(-1)));
		adder.add(new StudioButton(x + col4 + 4, curY, col4, 17, "Move Down", StudioButton.Variant.DEFAULT, b -> moveSelected(1)));
		adder.add(new StudioButton(x + (col4 + 4) * 2, curY, col4, 17, "Duplicate", StudioButton.Variant.DEFAULT, b -> {
			List<Component> lines = getMutableLore();
			if (selectedLoreIndex >= 0 && selectedLoreIndex < lines.size()) {
				lines.add(selectedLoreIndex + 1, lines.get(selectedLoreIndex).copy());
				selectedLoreIndex++;
				setLore(lines);
				refreshLoreList();
			}
		}));
		adder.add(new StudioButton(x + (col4 + 4) * 3, curY, col4, 17, "Clear Lore", StudioButton.Variant.DANGER, b -> {
			selectedLoreIndex = -1;
			ctx.mutateStack(s -> s.remove(DataComponents.LORE), true);
			refreshLoreList();
		}));
	}

	private void applyPickedColorLive(int rgb, boolean recordUndo) {
		List<Component> lines = getMutableLore();
		String tag = "&" + GradientEngine.formatHex(rgb);
		if (selectedLoreIndex >= 0 && selectedLoreIndex < lines.size()) {
			String curText = loreLineBox != null && !loreLineBox.getValue().isBlank()
					? loreLineBox.getValue()
					: lines.get(selectedLoreIndex).getString();
			String formatted = tag + stripLeadingHex(curText);
			if (loreLineBox != null && !loreLineBox.isFocused()) {
				updatingLoreUi = true;
				try {
					loreLineBox.setValue(formatted);
				} finally {
					updatingLoreUi = false;
				}
			}
			Component prev = lines.get(selectedLoreIndex);
			lines.set(selectedLoreIndex, GradientEngine.preserveCustomFonts(prev, GradientEngine.parseFormattedText(formatted, EditorConfig.get().autoResetItalic)));
			ctx.mutateStack(s -> s.set(DataComponents.LORE, new ItemLore(lines)), recordUndo);
			refreshLoreList();
		} else {
			ItemStack stack = ctx.getWorkingStack();
			String rawName = nameBox != null && !nameBox.getValue().isBlank()
					? nameBox.getValue()
					: stack.getHoverName().getString();
			String formatted = tag + stripLeadingHex(rawName);
			if (nameBox != null && !nameBox.isFocused()) {
				updatingNameUi = true;
				try {
					nameBox.setValue(formatted);
				} finally {
					updatingNameUi = false;
				}
			}
			ctx.mutateStack(s -> {
				var targetType = useItemNameComponent ? DataComponents.ITEM_NAME : DataComponents.CUSTOM_NAME;
				Component prev = s.get(targetType);
				s.set(targetType, GradientEngine.preserveCustomFonts(prev, GradientEngine.parseFormattedText(formatted, EditorConfig.get().autoResetItalic)));
			}, recordUndo);
		}
	}

	private static String stripLeadingHex(String s) {
		if (s != null && s.startsWith("&#") && s.length() >= 8) {
			return s.substring(8);
		}
		return s == null ? "" : s;
	}

	private void moveSelected(int delta) {
		List<Component> lines = getMutableLore();
		int next = selectedLoreIndex + delta;
		if (selectedLoreIndex >= 0 && selectedLoreIndex < lines.size() && next >= 0 && next < lines.size()) {
			Component item = lines.remove(selectedLoreIndex);
			lines.add(next, item);
			selectedLoreIndex = next;
			setLore(lines);
			refreshLoreList();
		}
	}

	private List<Component> getMutableLore() {
		ItemLore lore = ctx.getWorkingStack().get(DataComponents.LORE);
		return lore == null ? new ArrayList<>() : new ArrayList<>(lore.lines());
	}

	private void setLore(List<Component> lines) {
		ctx.mutateStack(s -> {
			if (lines.isEmpty()) s.remove(DataComponents.LORE);
			else s.set(DataComponents.LORE, new ItemLore(lines));
		}, true);
	}

	private void refreshLoreList() {
		if (loreList == null) return;
		List<Component> lines = getMutableLore();
		List<StudioListWidget.Entry<Integer>> entries = new ArrayList<>();
		for (int i = 0; i < lines.size(); i++) {
			Component line = lines.get(i);
			entries.add(new StudioListWidget.Entry<>(i, line, "Line " + (i + 1), -1, false));
		}
		loreList.setEntries(entries);
		if (selectedLoreIndex >= 0 && selectedLoreIndex < entries.size()) {
			loreList.setSelectedIndex(selectedLoreIndex);
		}
	}

	@Override
	public void renderOverlay(GuiGraphicsExtractor g, Font font, int mouseX, int mouseY) {
		int maxTitleW = Math.max(40, width - 210);
		g.text(font, font.plainSubstrByWidth("Display Name (MiniMessage / Hex)", maxTitleW), x, y + 3, StudioThemeRenderer.textSecondary(), false);
		g.text(font, "Item Lore Lines (Click a line to edit)", x, loreHeaderY, StudioThemeRenderer.textSecondary(), false);
	}
}
