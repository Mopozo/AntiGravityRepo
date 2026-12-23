package com.mopo.essentials.client.feature.headeditor;

import com.mopo.essentials.client.config.EditorConfig;
import com.mopo.essentials.client.feature.editor.AbstractEditorTab;
import com.mopo.essentials.client.feature.editor.EditorContext;
import com.mopo.fabriclib.client.gui.StudioThemeRenderer;
import com.mopo.fabriclib.client.gui.widget.Head3DPreviewWidget;
import com.mopo.fabriclib.client.gui.widget.HeadPixelCanvasWidget;
import com.mopo.fabriclib.client.gui.widget.StudioButton;
import com.mopo.fabriclib.client.gui.widget.StudioColorPicker;
import com.mopo.fabriclib.client.gui.widget.StudioSlider;
import com.mopo.fabriclib.client.gui.widget.StudioTextBox;
import com.mopo.fabriclib.client.head.HeadDatabaseService;
import com.mopo.fabriclib.client.head.HeadSkinModel;
import com.mopo.fabriclib.client.text.GradientEngine;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;

import java.util.Objects;

/**
 * Pixel-by-pixel Player Head skin editor tab with 3D preview, loose color grouping, HeadDB picker, PNG export, and MineSkin minting.
 */
public class HeadEditorTab extends AbstractEditorTab {
	private final HeadEditorState st = new HeadEditorState();
	private final HeadColorGroupController colorController;
	private final HeadSkinIoService ioService;
	private final HeadPickerView pickerView;

	public HeadEditorTab(EditorContext ctx) {
		super(ctx);
		this.colorController = new HeadColorGroupController(ctx, st);
		this.ioService = new HeadSkinIoService(ctx, st, colorController);
		this.pickerView = new HeadPickerView(ctx, st, ioService, this::loadHeadForEditing);
		pickerView.refreshHeadCatalogResults();
	}

	public void loadHeadForEditing(ItemStack headStack, HeadDatabaseService.HeadEntry entry) {
		st.pickerOpen = false;
		st.selectedEntry = entry;
		st.hasLoadedOnce = true;
		st.canvasDirty = false;
		ItemStack target = (headStack != null && !headStack.isEmpty()) ? headStack : ctx.getWorkingStack();
		st.lastSeenProfile = target.get(DataComponents.PROFILE);

		if (entry != null && entry.name != null && !entry.name.isBlank()) {
			st.customNameDraft = entry.name + " Edit";
		} else if (!target.isEmpty() && target.has(DataComponents.CUSTOM_NAME)) {
			st.customNameDraft = target.getHoverName().getString();
		}

		if (entry != null || (target.is(Items.PLAYER_HEAD) && target.has(DataComponents.PROFILE))) {
			ioService.loadEntryIntoEditor(entry, target);
		} else {
			ioService.loadLocalPlayerSkinIntoEditor();
		}
	}

	public void resetForNewItem() {
		st.hasLoadedOnce = false;
		st.canvasDirty = false;
		st.selectedEntry = null;
		st.lastSeenProfile = null;
		st.activeGroupRgb = null;
		st.groupSnapshot = null;
		st.groupPreviewActive = false;
		st.showLooseHighlight = true;
		st.matchedGroupPixelCount = 0;
		st.cachedLooseInfoText = "";
	}

	@Override
	protected void build(Font font, WidgetAdder adder) {
		ItemStack working = ctx.getWorkingStack();
		ResolvableProfile curProfile = working.get(DataComponents.PROFILE);
		boolean profileChanged = !Objects.equals(st.lastSeenProfile, curProfile);
		if (!st.hasLoadedOnce || profileChanged) {
			st.hasLoadedOnce = true;
			st.lastSeenProfile = curProfile;
			if (profileChanged) {
				st.selectedEntry = null;
				st.canvasDirty = false;
			}
			if (working.is(Items.PLAYER_HEAD) && curProfile != null) {
				if (!working.isEmpty() && working.has(DataComponents.CUSTOM_NAME)) {
					st.customNameDraft = working.getHoverName().getString();
				}
				ioService.loadEntryIntoEditor(st.selectedEntry, working);
			} else {
				ioService.loadLocalPlayerSkinIntoEditor();
			}
		}

		if (st.pickerOpen) {
			pickerView.buildHeadPickerView(x, y, width, height, font, adder);
			return;
		}

		int rx = x;
		int ry = y;
		int rw = width;
		int availH = height;

		int topGap = 3;
		int b7W = (rw - topGap * 6) / 7;
		adder.add(new StudioButton(rx, ry, b7W, 18, "Pick Head", StudioButton.Variant.PRIMARY, b -> {
			st.pickerOpen = true;
			if (!st.headCatalogRequested && !HeadDatabaseService.isCatalogLoaded()) {
				st.headCatalogRequested = true;
				pickerView.ensureHeadDbLoaded(false);
			}
			ctx.rebuildActiveTab();
		}).setTooltipText("Browse & Search Any Head from HeadDB / Saved / Mojang"));

		adder.add(new StudioButton(rx + (b7W + topGap), ry, b7W, 18, "From Item", StudioButton.Variant.DEFAULT, b ->
				loadHeadForEditing(ctx.getWorkingStack(), null))
				.setTooltipText("Reload Skin Texture from Current Player Head Item"));

		adder.add(new StudioButton(rx + (b7W + topGap) * 2, ry, b7W, 18, "My Skin", StudioButton.Variant.DEFAULT, b ->
				ioService.loadLocalPlayerSkinIntoEditor())
				.setTooltipText("Load Your Own Minecraft Skin Head"));

		adder.add(new StudioButton(rx + (b7W + topGap) * 3, ry, b7W, 18, "Steve", StudioButton.Variant.CHIP, b -> {
			colorController.resetAllPendingPreviews();
			colorController.clearLooseGroupSelection();
			st.headSkinModel.loadClassicTemplate();
			st.canvasDirty = true;
			ctx.showStatus("Loaded Classic Steve head template.", false);
			ctx.rebuildActiveTab();
		}));

		adder.add(new StudioButton(rx + (b7W + topGap) * 4, ry, b7W, 18, "Blank", StudioButton.Variant.CHIP, b -> {
			colorController.resetAllPendingPreviews();
			colorController.clearLooseGroupSelection();
			st.headSkinModel.loadBlankTemplate();
			st.canvasDirty = true;
			ctx.showStatus("Cleared head to blank canvas.", false);
			ctx.rebuildActiveTab();
		}));

		st.undoBtn = new StudioButton(rx + (b7W + topGap) * 5, ry, b7W, 18, "Undo", StudioButton.Variant.DEFAULT, b -> {
			colorController.resetAllPendingPreviews();
			colorController.clearLooseGroupSelection();
			if (st.headSkinModel.undo()) {
				st.canvasDirty = true;
				ctx.rebuildActiveTab();
			}
		});
		st.undoBtn.active = st.headSkinModel.canUndo();
		adder.add(st.undoBtn);

		st.redoBtn = new StudioButton(rx + (b7W + topGap) * 6, ry, rw - (b7W + topGap) * 6, 18, "Redo", StudioButton.Variant.DEFAULT, b -> {
			colorController.resetAllPendingPreviews();
			colorController.clearLooseGroupSelection();
			if (st.headSkinModel.redo()) {
				st.canvasDirty = true;
				ctx.rebuildActiveTab();
			}
		});
		st.redoBtn.active = st.headSkinModel.canRedo();
		adder.add(st.redoBtn);
		ry += 21;

		HeadSkinModel.Face[] faces = HeadSkinModel.Face.values();
		int fW = (rw - topGap * (faces.length - 1)) / faces.length;
		for (int i = 0; i < faces.length; i++) {
			HeadSkinModel.Face f = faces[i];
			StudioButton fb = new StudioButton(rx + i * (fW + topGap), ry, fW, 17, f.label, StudioButton.Variant.CHIP, b -> {
				if (st.recolorScope == HeadSkinModel.RecolorScope.FACE) {
					colorController.commitAllPendingPreviews();
				}
				st.editFace = f;
				if (st.looseGrouping && st.activeGroupRgb != null && st.recolorScope == HeadSkinModel.RecolorScope.FACE) {
					st.groupSnapshot = st.headSkinModel.copyBuffer();
					st.showLooseHighlight = true;
				}
				colorController.refreshLooseGroupInfo();
				ctx.rebuildActiveTab();
			});
			fb.setSelected(st.editFace == f);
			adder.add(fb);
		}
		ry += 20;

		int splitY = ry;
		int reserveBelow = st.looseGrouping ? 136 : 96;
		int maxCanvasFromH = Math.max(68, availH - 41 - reserveBelow - 40);
		int rawCanvas = Math.min((int) (rw * 0.34f), maxCanvasFromH);
		int canvasSize = Math.max(64, ((rawCanvas - 4) / 8) * 8 + 4);

		st.canvasWidget = adder.add(new HeadPixelCanvasWidget(rx, splitY, canvasSize, canvasSize, st.headSkinModel,
				pickedRgb -> {
					colorController.applyPickedOrSelectedBrushColor(pickedRgb, true, true);
					ctx.showStatus("Picked " + st.hexDraft, false);
				},
				() -> {
					st.canvasDirty = true;
					st.groupSnapshot = null;
					st.groupPreviewActive = false;
					colorController.updateUndoRedoButtons();
					colorController.updateLooseCanvasState();
				}));
		st.canvasWidget.setActiveLayer(st.editLayer);
		st.canvasWidget.setActiveFace(st.editFace);
		st.canvasWidget.setActiveTool(st.editTool);
		st.canvasWidget.setBrushRgb(st.brushRgb);
		st.canvasWidget.setMirrorX(st.mirrorX);
		st.canvasWidget.setOnLooseGroupPicked(colorController::selectLooseGroupColor);
		st.canvasWidget.setOnBeforeCommitEdit(colorController::commitAllPendingPreviews);
		colorController.updateLooseCanvasState();

		int tx = rx + canvasSize + 6;
		int tw = rw - canvasSize - 6;
		int pvSize = Math.clamp(tw / 3, 58, 92);
		int pvX = rx + rw - pvSize;

		st.preview3dWidget = adder.add(new Head3DPreviewWidget(pvX, splitY, pvSize, pvSize, st.headSkinModel));
		st.preview3dWidget.setShowHat(st.showHat3d);
		st.preview3dWidget.setAutoSpin(st.spin3d);

		int pvHalf = (pvSize - 2) / 2;
		StudioButton hat3dBtn = new StudioButton(pvX, splitY + pvSize + 3, pvHalf, 16, st.showHat3d ? "Hat: ON" : "Hat: OFF", StudioButton.Variant.CHIP, b -> {
			st.showHat3d = !st.showHat3d;
			st.preview3dWidget.setShowHat(st.showHat3d);
			ctx.rebuildActiveTab();
		});
		hat3dBtn.setSelected(st.showHat3d);
		adder.add(hat3dBtn);

		StudioButton spin3dBtn = new StudioButton(pvX + pvHalf + 2, splitY + pvSize + 3, pvHalf, 16, st.spin3d ? "Spin" : "Still", StudioButton.Variant.CHIP, b -> {
			st.spin3d = !st.spin3d;
			st.preview3dWidget.setAutoSpin(st.spin3d);
			ctx.rebuildActiveTab();
		});
		spin3dBtn.setSelected(st.spin3d);
		adder.add(spin3dBtn);

		buildMiddleControls(font, adder, tx, splitY, Math.max(80, tw - pvSize - 6));

		int outY = y + height - 40;
		int belowY = splitY + Math.max(122, Math.max(canvasSize, pvSize + 21) + 4);
		int lowerY = buildLooseGroupBar(adder, rx, belowY, rw);

		int pickerH = Math.max(46, (outY - 3) - lowerY);
		st.colorPicker = adder.add(new StudioColorPicker(rx, lowerY, rw, pickerH, st.brushRgb, rgb ->
				colorController.applyPickedOrSelectedBrushColor(rgb, true, false))
				.setItemStackSupplier(ctx::getWorkingStack));

		int nameW = (rw - 4) * 44 / 100;
		int keyW = rw - 4 - nameW;
		st.headNameBox = adder.add(new StudioTextBox(font, rx, outY, nameW, 18, "Head Name..."));
		st.headNameBox.setValue(st.customNameDraft);
		st.headNameBox.setResponder(s -> st.customNameDraft = s);

		st.mineSkinKeyBox = adder.add(new StudioTextBox(font, rx + nameW + 4, outY, keyW, 18, "MineSkin Key (account.mineskin.org/keys)"));
		st.mineSkinKeyBox.setMaxLength(160);
		st.mineSkinKeyBox.setValue(EditorConfig.get().mineSkinApiKey == null ? "" : EditorConfig.get().mineSkinApiKey);
		st.mineSkinKeyBox.setResponder(s -> {
			EditorConfig.get().mineSkinApiKey = s.trim();
			EditorConfig.save();
		});

		int outBtnY = outY + 21;
		int expW = Math.max(84, rw / 3);
		int mintW = rw - expW - 4;
		adder.add(new StudioButton(rx, outBtnY, expW, 19, "Export PNG", StudioButton.Variant.DEFAULT, b -> ioService.exportEditedHeadPng())
				.setTooltipText("Save 64x64 Skin PNG to config/MopoEssentials/exported-heads/"));

		StudioButton mintBtn = new StudioButton(rx + expW + 4, outBtnY, mintW, 19,
				st.mintBusy ? "Minting via MineSkin..." : "Mint & Apply to Head (MineSkin)",
				StudioButton.Variant.PRIMARY, b -> ioService.mintEditedHeadViaMineSkin());
		mintBtn.active = !st.mintBusy;
		adder.add(mintBtn);
	}

	private void buildMiddleControls(Font font, WidgetAdder adder, int tx, int splitY, int mw) {
		int halfM = (mw - 3) / 2;
		StudioButton layerBtn = new StudioButton(tx, splitY, halfM, 16, "Layer: " + st.editLayer.label, StudioButton.Variant.DEFAULT, b -> {
			if (st.recolorScope != HeadSkinModel.RecolorScope.ALL) colorController.commitAllPendingPreviews();
			st.editLayer = st.editLayer.toggle();
			if (st.looseGrouping && st.activeGroupRgb != null && st.recolorScope != HeadSkinModel.RecolorScope.ALL) {
				st.groupSnapshot = st.headSkinModel.copyBuffer();
				st.showLooseHighlight = true;
			}
			colorController.refreshLooseGroupInfo();
			ctx.rebuildActiveTab();
		});
		layerBtn.setTooltipText("Switch layer mode: Base, Hat (overlay), or Both (edit Base & Hat together)");
		adder.add(layerBtn);

		StudioButton mirrorBtn = new StudioButton(tx + halfM + 3, splitY, halfM, 16, st.mirrorX ? "Mirror: ON" : "Mirror: OFF", StudioButton.Variant.CHIP, b -> {
			st.mirrorX = !st.mirrorX;
			if (st.canvasWidget != null) st.canvasWidget.setMirrorX(st.mirrorX);
			ctx.rebuildActiveTab();
		});
		mirrorBtn.setSelected(st.mirrorX);
		adder.add(mirrorBtn);

		HeadPixelCanvasWidget.Tool[] tools = HeadPixelCanvasWidget.Tool.values();
		int toolW = (mw - 3 * (tools.length - 1)) / tools.length;
		for (int i = 0; i < tools.length; i++) {
			HeadPixelCanvasWidget.Tool tool = tools[i];
			StudioButton tb = new StudioButton(tx + i * (toolW + 3), splitY + 18, toolW, 16, tool.label, StudioButton.Variant.CHIP, b -> {
				st.editTool = tool;
				if (st.canvasWidget != null) st.canvasWidget.setActiveTool(tool);
				ctx.rebuildActiveTab();
			});
			tb.setSelected(st.editTool == tool);
			adder.add(tb);
		}

		st.brushSwatchBtn = new StudioButton(tx, splitY + 36, 18, 16, "", StudioButton.Variant.CHIP, b -> {
			if (st.hexBox != null) {
				st.hexBox.setFocused(true);
				ctx.focusWidget(st.hexBox);
			}
		});
		st.brushSwatchBtn.setBadgeColor(st.brushRgb);
		st.brushSwatchBtn.setTooltipText("Current Brush Color (adjust via Color Tool below)");
		adder.add(st.brushSwatchBtn);

		st.hexBox = adder.add(new StudioTextBox(font, tx + 21, splitY + 36, Math.max(40, mw - 21), 16, "#RRGGBB"));
		st.hexBox.setValue(st.hexDraft);
		st.hexBox.setResponder(s -> {
			st.hexDraft = s;
			Integer parsed = GradientEngine.tryParseHex(s);
			if (parsed != null) colorController.applyPickedOrSelectedBrushColor(parsed, false, true);
		});

		int[] palette = {
				0xFFE0BD, 0xD29B73, 0x8D5524, 0x3E2918, 0x1A1D26, 0xFFFFFF,
				0xFF3B30, 0xFF9500, 0xFFD166, 0x34C759, 0x5B8CFF, 0xAF52DE
		};
		int swW = (mw - 2 * 5) / 6;
		for (int i = 0; i < palette.length; i++) {
			int col = palette[i];
			StudioButton sb = new StudioButton(tx + (i % 6) * (swW + 2), splitY + 54 + (i / 6) * 15, swW, 13, "", StudioButton.Variant.CHIP, b ->
					colorController.applyPickedOrSelectedBrushColor(col, true, true));
			sb.setBadgeColor(col);
			adder.add(sb);
		}

		st.fromSwatchBtn = new StudioButton(tx, splitY + 86, 18, 16, "", StudioButton.Variant.CHIP, b -> {
			if (st.looseGrouping) {
				if (st.activeGroupRgb != null) {
					st.showLooseHighlight = !st.showLooseHighlight;
					colorController.updateLooseControlsInPlace();
					colorController.updateLooseCanvasState();
				} else {
					ctx.showStatus("Click any pixel on the 2D head canvas to pick a color group.", false);
				}
			} else {
				st.replaceFromRgb = st.brushRgb;
				st.fromSwatchBtn.setBadgeColor(st.replaceFromRgb);
				ctx.showStatus("Source color to replace set to " + GradientEngine.formatHex(st.replaceFromRgb), false);
			}
		});
		st.fromSwatchBtn.setBadgeColor(st.looseGrouping && st.activeGroupRgb != null ? st.activeGroupRgb : st.replaceFromRgb);
		st.fromSwatchBtn.setTooltipText(st.looseGrouping
				? "Active Loose Group color (click canvas pixel to pick; click here to toggle highlight)"
				: "Source Color to replace (click to set from current Brush)");
		adder.add(st.fromSwatchBtn);

		int clrW = Math.max(36, mw / 4);
		int repW = Math.max(44, mw - 21 - clrW - 3);
		st.maskToggleBtn = null;
		if (st.looseGrouping) {
			st.maskToggleBtn = new StudioButton(tx + 21, splitY + 86, repW, 16,
					st.showLooseHighlight ? "Mask: ON" : "Mask: OFF", StudioButton.Variant.CHIP, b -> {
				if (st.activeGroupRgb == null) return;
				st.showLooseHighlight = !st.showLooseHighlight;
				colorController.updateLooseControlsInPlace();
				colorController.updateLooseCanvasState();
			});
			st.maskToggleBtn.setSelected(st.activeGroupRgb != null && st.showLooseHighlight);
			st.maskToggleBtn.active = st.activeGroupRgb != null;
			st.maskToggleBtn.setTooltipText("Show or hide the solid selection highlight on matching pixels (color customizable in Themes)");
			adder.add(st.maskToggleBtn);
		} else {
			adder.add(new StudioButton(tx + 21, splitY + 86, repW, 16, "Replace Color", StudioButton.Variant.DEFAULT, b -> {
				boolean allFaces = st.recolorScope != HeadSkinModel.RecolorScope.FACE;
				int count = st.headSkinModel.replaceColor(st.editLayer, st.editFace, allFaces, st.replaceFromRgb, st.brushRgb, 12);
				if (count > 0) st.canvasDirty = true;
				ctx.showStatus(count > 0 ? "Replaced " + count + " pixels!" : "No matching source color pixels found.", count == 0);
				ctx.rebuildActiveTab();
			}).setTooltipText("Replace [From] swatch color with current Brush color"));
		}
		adder.add(new StudioButton(tx + 21 + repW + 3, splitY + 86, clrW, 16, "Clear", StudioButton.Variant.DANGER, b -> {
			colorController.resetAllPendingPreviews();
			colorController.clearLooseGroupSelection();
			st.headSkinModel.clearFace(st.editLayer, st.editFace);
			st.canvasDirty = true;
			ctx.rebuildActiveTab();
		}).setTooltipText("Clear Active Face on Current Layer"));

		int lgBtnW = (mw - 3) * 54 / 100;
		int scopeBtnW = mw - 3 - lgBtnW;
		StudioButton looseToggleBtn = new StudioButton(tx, splitY + 104, lgBtnW, 16,
				st.looseGrouping ? "Loose Group: ON" : "Loose Group: OFF", StudioButton.Variant.CHIP, b -> {
			if (st.looseGrouping) {
				colorController.commitPendingGroupRecolor();
				st.looseGrouping = false;
				colorController.clearLooseGroupSelection();
			} else {
				st.looseGrouping = true;
				colorController.clearLooseGroupSelection();
				ctx.showStatus("Loose Group ON — Click any pixel on the canvas to select a color group", false);
			}
			ctx.rebuildActiveTab();
		});
		looseToggleBtn.setSelected(st.looseGrouping);
		looseToggleBtn.setTooltipText("Click a pixel to group similar shades, adjust Tolerance, then recolor or edit HSB");
		adder.add(looseToggleBtn);

		StudioButton scopeBtn = new StudioButton(tx + lgBtnW + 3, splitY + 104, scopeBtnW, 16,
				st.recolorScope.label, StudioButton.Variant.CHIP, b -> {
			colorController.commitPendingGroupRecolor();
			st.recolorScope = st.recolorScope.next();
			if (st.looseGrouping && st.activeGroupRgb != null) {
				st.groupSnapshot = st.headSkinModel.copyBuffer();
				st.showLooseHighlight = true;
			}
			colorController.refreshLooseGroupInfo();
			ctx.rebuildActiveTab();
		});
		scopeBtn.setTooltipText("Scope for Loose Grouping & Replace: All 6+Hat / Layer+All 6 / This Face");
		adder.add(scopeBtn);
	}

	private int buildLooseGroupBar(WidgetAdder adder, int rx, int belowY, int rw) {
		st.toleranceSlider = null;
		st.looseAnchorSwatchBtn = null;
		st.doneGroupBtn = null;
		st.resetGroupBtn = null;
		if (!st.looseGrouping) return belowY;

		colorController.refreshLooseGroupInfo();
		int swW2 = 18;
		int doneW = 42;
		int rstW = 42;
		int gap = 3;
		st.looseInfoX = rx + swW2 + gap;
		st.looseInfoY = belowY;
		st.looseInfoW = Math.max(40, rw - swW2 - doneW - rstW - gap * 3);

		st.looseAnchorSwatchBtn = new StudioButton(rx, belowY, swW2, 15, "", StudioButton.Variant.CHIP, b -> {
			if (st.activeGroupRgb != null) {
				st.showLooseHighlight = !st.showLooseHighlight;
				colorController.updateLooseControlsInPlace();
				colorController.updateLooseCanvasState();
			} else {
				ctx.showStatus("Click any pixel on the canvas to select a color group.", false);
			}
		});
		st.looseAnchorSwatchBtn.setBadgeColor(st.activeGroupRgb != null ? st.activeGroupRgb : 0x2B3040);
		st.looseAnchorSwatchBtn.setTooltipText(st.activeGroupRgb != null
				? "Selected Group " + GradientEngine.formatHex(st.activeGroupRgb) + " (click to toggle highlight)"
				: "Click any pixel on the 2D canvas to select its color group");
		adder.add(st.looseAnchorSwatchBtn);

		st.resetGroupBtn = new StudioButton(rx + rw - doneW - rstW - gap, belowY, rstW, 15, "Reset", StudioButton.Variant.DEFAULT, b ->
				colorController.resetCurrentGroupToAnchor());
		st.resetGroupBtn.active = st.groupPreviewActive;
		st.resetGroupBtn.setTooltipText("Revert color/HSB changes for this group and show selection mask again");
		adder.add(st.resetGroupBtn);

		st.doneGroupBtn = new StudioButton(rx + rw - doneW, belowY, doneW, 15, "Done", StudioButton.Variant.PRIMARY, b -> {
			boolean hadPreview = st.groupPreviewActive;
			int count = st.matchedGroupPixelCount;
			colorController.commitPendingGroupRecolor();
			colorController.clearLooseGroupSelection();
			colorController.updateUndoRedoButtons();
			colorController.updateLooseControlsInPlace();
			colorController.updateLooseCanvasState();
			ctx.showStatus(hadPreview
					? "Applied loose group recolor (" + count + " px)!"
					: "Cleared loose group selection.", false);
		});
		st.doneGroupBtn.active = st.activeGroupRgb != null;
		st.doneGroupBtn.setTooltipText("Keep changes and finish this color group");
		adder.add(st.doneGroupBtn);

		st.toleranceSlider = adder.add(new StudioSlider(rx, belowY + 17, rw, 15, "Tolerance", 0, 100, st.looseTolerance, 1, true, v -> {
			st.looseTolerance = v.intValue();
			if (st.activeGroupRgb != null) {
				if (st.groupPreviewActive) colorController.applyLiveGroupPreview();
				colorController.refreshLooseGroupInfo();
				colorController.updateLooseCanvasState();
			}
		}));
		return belowY + 35;
	}

	@Override
	public void renderOverlay(GuiGraphicsExtractor g, Font font, int mouseX, int mouseY) {
		if (st.pickerOpen || !st.looseGrouping || st.looseInfoW <= 8) return;
		g.fill(st.looseInfoX, st.looseInfoY, st.looseInfoX + st.looseInfoW, st.looseInfoY + 15, StudioThemeRenderer.slotWellBg());
		g.outline(st.looseInfoX, st.looseInfoY, st.looseInfoW, 15,
				st.activeGroupRgb != null ? StudioThemeRenderer.borderBright() : StudioThemeRenderer.borderSubtle());
		String text = font.plainSubstrByWidth(st.cachedLooseInfoText, Math.max(8, st.looseInfoW - 6));
		int col = st.activeGroupRgb != null ? StudioThemeRenderer.textPrimary() : StudioThemeRenderer.textSecondary();
		g.text(font, text, st.looseInfoX + 3, st.looseInfoY + (15 - font.lineHeight) / 2 + 1, col, false);
	}

	@Override
	public void onDeactivated() {
		colorController.commitAllPendingPreviews();
	}
}
