package com.mopo.essentials.client.feature.itemtabs;

import com.mopo.essentials.client.feature.editor.AbstractEditorTab;

import com.mopo.essentials.client.feature.editor.EditorContext;
import com.mopo.fabriclib.client.gui.StudioThemeRenderer;
import com.mopo.fabriclib.client.gui.widget.StudioButton;
import com.mopo.fabriclib.client.gui.widget.StudioColorPicker;
import com.mopo.fabriclib.client.gui.widget.StudioTextBox;
import com.mopo.fabriclib.client.gui.widget.StudioToggle;
import com.mopo.fabriclib.client.text.GradientEngine;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Unit;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.equipment.trim.ArmorTrim;
import net.minecraft.world.item.equipment.trim.TrimMaterial;
import net.minecraft.world.item.equipment.trim.TrimPattern;

import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.SequencedSet;

public class VisualsTab extends AbstractEditorTab {
	private int dyeRgb = 0x5B8CFF;
	private int trimMatIdx = 0;
	private int trimPatIdx = 0;
	private boolean pickerUndoRecorded = false;
	private boolean updatingHexUi = false;

	private int cachedLeftW = 148;
	private int trimHeaderY, modelHeaderY, tooltipHeaderY, cmdHeaderY;

	private StudioColorPicker dyePicker;
	private StudioTextBox dyeHexBox;
	private StudioTextBox itemModelBox;
	private StudioTextBox tooltipStyleBox;
	private StudioTextBox cmdFloatBox;
	private StudioTextBox cmdStringBox;

	public VisualsTab(EditorContext ctx) {
		super(ctx);
	}

	@Override
	protected void build(Font font, WidgetAdder adder) {
		ItemStack stack = ctx.getWorkingStack();
		DyedItemColor existingDye = stack.get(DataComponents.DYED_COLOR);
		if (existingDye != null) {
			dyeRgb = existingDye.rgb() & 0xFFFFFF;
		}

		pickerUndoRecorded = false;
		int leftW = Math.clamp(width / 3 + 10, Math.min(118, width / 3), 168);
		cachedLeftW = leftW;
		int rightX = x + leftW + 10;
		int rightW = Math.max(80, width - leftW - 10);

		// Left Column: Dyed Color Picker (Wheel/Chart/Box/HSB/Pick — auto-saves live)
		int leftBodyY = y + 12;
		int availLeftH = Math.max(96, (y + height) - leftBodyY);
		int swRowsH = availLeftH >= 156 ? 34 : 16;
		int pickerH = Math.clamp(availLeftH - 42 - swRowsH, 68, 114);
		dyePicker = adder.add(new StudioColorPicker(x, leftBodyY, leftW, pickerH, dyeRgb, rgb -> {
			dyeRgb = rgb;
			if (!updatingHexUi && dyeHexBox != null && !dyeHexBox.isFocused()) {
				updatingHexUi = true;
				try {
					dyeHexBox.setValue(GradientEngine.formatHex(rgb));
				} finally {
					updatingHexUi = false;
				}
			}
			applyDyeLive(rgb, !pickerUndoRecorded);
			pickerUndoRecorded = true;
		}).setItemStackSupplier(ctx::getWorkingStack)
				.setOnCommit(() -> {
			if (pickerUndoRecorded) {
				pickerUndoRecorded = false;
				ctx.showStatus("Updated dyed color " + GradientEngine.formatHex(dyeRgb), false);
			}
		}));

		int hexY = leftBodyY + pickerH + 3;
		dyeHexBox = adder.add(new StudioTextBox(font, x, hexY, leftW, 17, "#RRGGBB"));
		dyeHexBox.setValue(GradientEngine.formatHex(dyeRgb));
		dyeHexBox.setResponder(s -> {
			if (updatingHexUi) return;
			Integer parsed = GradientEngine.tryParseHex(s);
			if (parsed != null) {
				dyeRgb = parsed;
				if (dyePicker != null) dyePicker.setRgb(parsed, false);
				applyDyeLive(parsed, true);
			}
		});

		int clrY = hexY + 20;
		adder.add(new StudioButton(x, clrY, leftW, 16, "Clear Dye", StudioButton.Variant.DANGER, b -> {
			ctx.mutateStack(s -> s.remove(DataComponents.DYED_COLOR), true);
			ctx.showStatus("Cleared dyed color.", false);
		}));

		// Quick Dye Swatches
		int[] swatches = {0xFF3B30, 0xFF9500, 0xFFCC00, 0x34C759, 0x00C7BE, 0x007AFF, 0xAF52DE, 0xFFFFFF};
		int swStartY = clrY + 19;
		int maxSwRows = swRowsH >= 34 ? 2 : 1;
		int swCount = maxSwRows * 4;
		int swW = (leftW - 3 * 3) / 4;
		for (int i = 0; i < Math.min(swatches.length, swCount); i++) {
			int sc = swatches[i];
			int sx = x + (i % 4) * (swW + 3);
			int sy = swStartY + (i / 4) * 17;
			StudioButton sb = new StudioButton(sx, sy, swW, 14, "", StudioButton.Variant.CHIP, b -> {
				dyeRgb = sc;
				dyePicker.setRgb(sc, false);
				updatingHexUi = true;
				try {
					dyeHexBox.setValue(GradientEngine.formatHex(sc));
				} finally {
					updatingHexUi = false;
				}
				applyDyeLive(sc, true);
			});
			sb.setBadgeColor(sc);
			adder.add(sb);
		}

		// Right Column: Armor Trim, Models, CustomModelData, TooltipDisplay (responsive spacing)
		boolean compactV = height < 220;
		int rowH = compactV ? 16 : 18;
		int lblOff = compactV ? 9 : 11;
		int secGap = compactV ? 3 : 5;
		int ry = y;
		trimHeaderY = ry + 1;
		var matLookup = ctx.registries().lookupOrThrow(Registries.TRIM_MATERIAL);
		var patLookup = ctx.registries().lookupOrThrow(Registries.TRIM_PATTERN);
		List<Holder.Reference<TrimMaterial>> materials = matLookup.listElements()
				.sorted(Comparator.comparing(h -> h.key().identifier().toString())).toList();
		List<Holder.Reference<TrimPattern>> patterns = patLookup.listElements()
				.sorted(Comparator.comparing(h -> h.key().identifier().toString())).toList();

		if (!materials.isEmpty() && trimMatIdx >= materials.size()) trimMatIdx = 0;
		if (!patterns.isEmpty() && trimPatIdx >= patterns.size()) trimPatIdx = 0;

		int halfR = (rightW - 4) / 2;
		String matName = materials.isEmpty() ? "none" : materials.get(trimMatIdx).key().identifier().getPath();
		String patName = patterns.isEmpty() ? "none" : patterns.get(trimPatIdx).key().identifier().getPath();

		adder.add(new StudioButton(rightX, ry + lblOff, halfR, rowH, "Mat: " + matName, StudioButton.Variant.DEFAULT, b -> {
			if (!materials.isEmpty()) {
				trimMatIdx = (trimMatIdx + 1) % materials.size();
				if (!patterns.isEmpty()) {
					ArmorTrim trim = new ArmorTrim(materials.get(trimMatIdx), patterns.get(trimPatIdx));
					ctx.mutateStack(s -> s.set(DataComponents.TRIM, trim), true);
				}
				ctx.rebuildActiveTab();
			}
		}));
		adder.add(new StudioButton(rightX + halfR + 4, ry + lblOff, rightW - halfR - 4, rowH, "Pat: " + patName, StudioButton.Variant.DEFAULT, b -> {
			if (!patterns.isEmpty()) {
				trimPatIdx = (trimPatIdx + 1) % patterns.size();
				if (!materials.isEmpty()) {
					ArmorTrim trim = new ArmorTrim(materials.get(trimMatIdx), patterns.get(trimPatIdx));
					ctx.mutateStack(s -> s.set(DataComponents.TRIM, trim), true);
				}
				ctx.rebuildActiveTab();
			}
		}));
		ry += lblOff + rowH + 3;

		adder.add(new StudioButton(rightX, ry, rightW, rowH - 1, "Clear Trim", StudioButton.Variant.DANGER, b -> {
			ctx.mutateStack(s -> s.remove(DataComponents.TRIM), true);
			ctx.showStatus("Cleared Armor Trim.", false);
		}));
		ry += (rowH - 1) + secGap;

		// Item Model & Tooltip Style (auto-save live when valid Identifier or blank)
		modelHeaderY = ry + 1;
		Identifier curModel = stack.get(DataComponents.ITEM_MODEL);
		itemModelBox = adder.add(new StudioTextBox(font, rightX, ry + lblOff, rightW - 37, rowH, "Item Model ID (e.g. minecraft:apple)"));
		if (curModel != null) itemModelBox.setValue(curModel.toString());
		itemModelBox.setResponder(s -> {
			String trimmed = s.trim();
			if (trimmed.isEmpty()) {
				ctx.mutateStack(st -> st.remove(DataComponents.ITEM_MODEL), false);
			} else {
				Identifier id = Identifier.tryParse(trimmed);
				if (id != null) {
					ctx.mutateStack(st -> st.set(DataComponents.ITEM_MODEL, id), false);
				}
			}
		});
		adder.add(new StudioButton(rightX + rightW - 33, ry + lblOff, 33, rowH, "Clr", StudioButton.Variant.DANGER, b -> {
			ctx.mutateStack(s -> s.remove(DataComponents.ITEM_MODEL), true);
			itemModelBox.setValue("");
		}));
		ry += lblOff + rowH + secGap;

		tooltipHeaderY = ry + 1;
		Identifier curTooltipStyle = stack.get(DataComponents.TOOLTIP_STYLE);
		tooltipStyleBox = adder.add(new StudioTextBox(font, rightX, ry + lblOff, rightW - 37, rowH, "Tooltip Style ID"));
		if (curTooltipStyle != null) tooltipStyleBox.setValue(curTooltipStyle.toString());
		tooltipStyleBox.setResponder(s -> {
			String trimmed = s.trim();
			if (trimmed.isEmpty()) {
				ctx.mutateStack(st -> st.remove(DataComponents.TOOLTIP_STYLE), false);
			} else {
				Identifier id = Identifier.tryParse(trimmed);
				if (id != null) {
					ctx.mutateStack(st -> st.set(DataComponents.TOOLTIP_STYLE, id), false);
				}
			}
		});
		adder.add(new StudioButton(rightX + rightW - 33, ry + lblOff, 33, rowH, "Clr", StudioButton.Variant.DANGER, b -> {
			ctx.mutateStack(s -> s.remove(DataComponents.TOOLTIP_STYLE), true);
			tooltipStyleBox.setValue("");
		}));
		ry += lblOff + rowH + secGap;

		// Custom Model Data (float + string — auto-save live)
		cmdHeaderY = ry + 1;
		CustomModelData curCmd = stack.get(DataComponents.CUSTOM_MODEL_DATA);
		int cmdFieldW = (rightW - 41) / 2;
		cmdFloatBox = adder.add(new StudioTextBox(font, rightX, ry + lblOff, cmdFieldW, rowH, "CMD Float"));
		cmdStringBox = adder.add(new StudioTextBox(font, rightX + cmdFieldW + 4, ry + lblOff, cmdFieldW, rowH, "CMD String"));
		if (curCmd != null) {
			if (!curCmd.floats().isEmpty()) cmdFloatBox.setValue(Float.toString(curCmd.floats().get(0)));
			if (!curCmd.strings().isEmpty()) cmdStringBox.setValue(curCmd.strings().get(0));
		}
		Runnable syncCmdLive = () -> {
			List<Float> floats = List.of();
			String fVal = cmdFloatBox.getValue().trim();
			if (!fVal.isEmpty()) {
				try {
					floats = List.of(Float.parseFloat(fVal));
				} catch (NumberFormatException e) {
					return;
				}
			}
			List<String> strs = cmdStringBox.getValue().isBlank() ? List.of() : List.of(cmdStringBox.getValue().trim());
			List<Float> finalFloats = floats;
			ctx.mutateStack(s -> {
				if (finalFloats.isEmpty() && strs.isEmpty()) s.remove(DataComponents.CUSTOM_MODEL_DATA);
				else s.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(finalFloats, List.of(), strs, List.of()));
			}, false);
		};
		cmdFloatBox.setResponder(s -> syncCmdLive.run());
		cmdStringBox.setResponder(s -> syncCmdLive.run());
		adder.add(new StudioButton(rightX + rightW - 33, ry + lblOff, 33, rowH, "Clr", StudioButton.Variant.DANGER, b -> {
			ctx.mutateStack(s -> s.remove(DataComponents.CUSTOM_MODEL_DATA), true);
			cmdFloatBox.setValue("");
			cmdStringBox.setValue("");
		}));
		ry += lblOff + rowH + secGap;

		// Tooltip Display Hide Toggles
		int togH = Math.clamp(((y + height) - ry - 4) / 3, 14, rowH);
		int togStep = togH + 2;
		TooltipDisplay td = stack.getOrDefault(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT);
		adder.add(new StudioToggle(rightX, ry, halfR, togH, "Hide Enchants", !td.shows(DataComponents.ENCHANTMENTS), v ->
				toggleHiddenComponent(DataComponents.ENCHANTMENTS, v)));
		adder.add(new StudioToggle(rightX + halfR + 4, ry, rightW - halfR - 4, togH, "Hide Attribs", !td.shows(DataComponents.ATTRIBUTE_MODIFIERS), v ->
				toggleHiddenComponent(DataComponents.ATTRIBUTE_MODIFIERS, v)));
		ry += togStep;
		adder.add(new StudioToggle(rightX, ry, halfR, togH, "Hide Dye", !td.shows(DataComponents.DYED_COLOR), v ->
				toggleHiddenComponent(DataComponents.DYED_COLOR, v)));
		adder.add(new StudioToggle(rightX + halfR + 4, ry, rightW - halfR - 4, togH, "Hide Trim", !td.shows(DataComponents.TRIM), v ->
				toggleHiddenComponent(DataComponents.TRIM, v)));
		ry += togStep;
		adder.add(new StudioToggle(rightX, ry, halfR, togH, "Unbreakable", stack.has(DataComponents.UNBREAKABLE), v -> {
			ctx.mutateStack(s -> {
				if (v) s.set(DataComponents.UNBREAKABLE, Unit.INSTANCE);
				else s.remove(DataComponents.UNBREAKABLE);
			}, true);
			ctx.showStatus(v ? "Item is now Unbreakable." : "Removed Unbreakable.", false);
		}));
		adder.add(new StudioToggle(rightX + halfR + 4, ry, rightW - halfR - 4, togH, "Hide Unbreak", !td.shows(DataComponents.UNBREAKABLE), v ->
				toggleHiddenComponent(DataComponents.UNBREAKABLE, v)));
	}

	private void applyDyeLive(int rgb, boolean recordUndo) {
		int clean = rgb & 0xFFFFFF;
		ctx.mutateStack(s -> s.set(DataComponents.DYED_COLOR, new DyedItemColor(clean)), recordUndo);
	}

	private void toggleHiddenComponent(DataComponentType<?> type, boolean hide) {
		ctx.mutateStack(s -> {
			TooltipDisplay cur = s.getOrDefault(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT);
			SequencedSet<DataComponentType<?>> next = new LinkedHashSet<>(cur.hiddenComponents());
			if (hide) next.add(type);
			else next.remove(type);
			if (!cur.hideTooltip() && next.isEmpty()) {
				s.remove(DataComponents.TOOLTIP_DISPLAY);
			} else {
				s.set(DataComponents.TOOLTIP_DISPLAY, new TooltipDisplay(cur.hideTooltip(), next));
			}
		}, true);
	}

	@Override
	public void renderOverlay(GuiGraphicsExtractor g, Font font, int mouseX, int mouseY) {
		g.text(font, "Dyed Item Color", x, y + 1, StudioThemeRenderer.textSecondary(), false);
		int rightX = x + cachedLeftW + 10;
		g.text(font, "Armor Trim", rightX, trimHeaderY, StudioThemeRenderer.textSecondary(), false);
		g.text(font, "Item Model Override", rightX, modelHeaderY, StudioThemeRenderer.textSecondary(), false);
		g.text(font, "Tooltip Style Override", rightX, tooltipHeaderY, StudioThemeRenderer.textSecondary(), false);
		g.text(font, "Custom Model Data", rightX, cmdHeaderY, StudioThemeRenderer.textSecondary(), false);
	}
}
