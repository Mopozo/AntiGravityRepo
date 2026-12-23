package com.mopo.essentials.client.feature.headeditor;

import com.mopo.essentials.client.feature.editor.EditorContext;
import com.mopo.fabriclib.client.text.GradientEngine;
import net.minecraft.network.chat.Component;

import java.util.Objects;

/**
 * Manages brush color sync, loose color-group selection, live recolor previews, and undo/redo button state.
 */
final class HeadColorGroupController {
	private final EditorContext ctx;
	private final HeadEditorState st;

	HeadColorGroupController(EditorContext ctx, HeadEditorState st) {
		this.ctx = ctx;
		this.st = st;
	}

	void syncColorControlsWithoutPreview(int rgb) {
		st.updatingColorUi = true;
		try {
			st.brushRgb = rgb & 0xFFFFFF;
			st.hexDraft = GradientEngine.formatHex(st.brushRgb);
			if (st.hexBox != null && !Objects.equals(st.hexBox.getValue(), st.hexDraft)) {
				st.hexBox.setValue(st.hexDraft);
			}
			if (st.brushSwatchBtn != null) st.brushSwatchBtn.setBadgeColor(st.brushRgb);
			if (st.canvasWidget != null) st.canvasWidget.setBrushRgb(st.brushRgb);
			if (st.colorPicker != null) st.colorPicker.setRgb(st.brushRgb, false);
		} finally {
			st.updatingColorUi = false;
		}
	}

	void applyPickedOrSelectedBrushColor(int rgb, boolean updateHexBox, boolean syncColorPicker) {
		if (st.updatingColorUi) return;
		st.updatingColorUi = true;
		try {
			st.brushRgb = rgb & 0xFFFFFF;
			st.hexDraft = GradientEngine.formatHex(st.brushRgb);
			if (updateHexBox && st.hexBox != null && !Objects.equals(st.hexBox.getValue(), st.hexDraft)) {
				st.hexBox.setValue(st.hexDraft);
			}
			if (st.brushSwatchBtn != null) st.brushSwatchBtn.setBadgeColor(st.brushRgb);
			if (st.canvasWidget != null) st.canvasWidget.setBrushRgb(st.brushRgb);
			if (syncColorPicker && st.colorPicker != null) st.colorPicker.setRgb(st.brushRgb, false);

			if (st.looseGrouping && st.activeGroupRgb != null) {
				st.showLooseHighlight = false;
				applyLiveGroupPreview();
				refreshLooseGroupInfo();
				updateLooseControlsInPlace();
			}
		} finally {
			st.updatingColorUi = false;
		}
	}

	void selectLooseGroupColor(int pickedRgb) {
		if (st.groupPreviewActive) {
			commitPendingGroupRecolor();
		}
		int clean = pickedRgb & 0xFFFFFF;
		st.activeGroupRgb = clean;
		st.replaceFromRgb = clean;
		st.groupSnapshot = st.headSkinModel.copyBuffer();
		st.groupPreviewActive = false;
		st.showLooseHighlight = true;
		syncColorControlsWithoutPreview(clean);
		refreshLooseGroupInfo();
		updateUndoRedoButtons();
		updateLooseControlsInPlace();
		updateLooseCanvasState();
		ctx.showStatus("Grouped " + GradientEngine.formatHex(clean) + " (" + st.matchedGroupPixelCount
				+ " px) — adjust Tolerance, then change color or HSB", false);
	}

	void clearLooseGroupSelection() {
		st.activeGroupRgb = null;
		st.groupSnapshot = null;
		st.groupPreviewActive = false;
		st.showLooseHighlight = true;
		st.matchedGroupPixelCount = 0;
		refreshLooseGroupInfo();
	}

	void resetCurrentGroupToAnchor() {
		if (st.groupSnapshot != null && st.groupPreviewActive) {
			st.headSkinModel.restoreBuffer(st.groupSnapshot);
		}
		st.groupPreviewActive = false;
		st.showLooseHighlight = true;
		if (st.activeGroupRgb != null) {
			syncColorControlsWithoutPreview(st.activeGroupRgb);
		}
		refreshLooseGroupInfo();
		updateLooseControlsInPlace();
		updateLooseCanvasState();
		ctx.showStatus("Reverted group recolor — adjust Tolerance or pick a new color / HSB.", false);
	}

	void refreshLooseGroupInfo() {
		if (!st.looseGrouping || st.activeGroupRgb == null) {
			st.matchedGroupPixelCount = 0;
			st.cachedLooseInfoText = "Click any pixel on canvas to select a color group";
			return;
		}
		st.matchedGroupPixelCount = st.headSkinModel.countMatchingPixels(
				st.groupSnapshot, st.editLayer, st.editFace, st.recolorScope, st.activeGroupRgb, st.looseTolerance);
		String anchorHex = GradientEngine.formatHex(st.activeGroupRgb);
		if (st.groupPreviewActive) {
			st.cachedLooseInfoText = anchorHex + " -> " + GradientEngine.formatHex(st.brushRgb)
					+ " (" + st.matchedGroupPixelCount + " px)";
		} else {
			st.cachedLooseInfoText = anchorHex + " (" + st.matchedGroupPixelCount + " px) — Set Tolerance, then edit color/HSB";
		}
	}

	void updateUndoRedoButtons() {
		if (st.undoBtn != null) st.undoBtn.active = st.headSkinModel.canUndo();
		if (st.redoBtn != null) st.redoBtn.active = st.headSkinModel.canRedo();
	}

	void updateLooseControlsInPlace() {
		if (st.fromSwatchBtn != null) {
			st.fromSwatchBtn.setBadgeColor(st.looseGrouping && st.activeGroupRgb != null ? st.activeGroupRgb : st.replaceFromRgb);
		}
		if (st.looseAnchorSwatchBtn != null) {
			st.looseAnchorSwatchBtn.setBadgeColor(st.activeGroupRgb != null ? st.activeGroupRgb : 0x2B3040);
			st.looseAnchorSwatchBtn.setTooltipText(st.activeGroupRgb != null
					? "Selected Group " + GradientEngine.formatHex(st.activeGroupRgb) + " (click to toggle highlight)"
					: "Click any pixel on the 2D canvas to select its color group");
		}
		if (st.maskToggleBtn != null) {
			st.maskToggleBtn.setMessage(Component.literal(st.showLooseHighlight ? "Mask: ON" : "Mask: OFF"));
			st.maskToggleBtn.setSelected(st.activeGroupRgb != null && st.showLooseHighlight);
			st.maskToggleBtn.active = st.activeGroupRgb != null;
		}
		if (st.doneGroupBtn != null) {
			st.doneGroupBtn.active = st.activeGroupRgb != null;
		}
		if (st.resetGroupBtn != null) {
			st.resetGroupBtn.active = st.groupPreviewActive;
		}
	}

	void updateLooseCanvasState() {
		if (st.canvasWidget != null) {
			st.canvasWidget.setLooseState(st.looseGrouping, st.looseTolerance, st.activeGroupRgb, st.groupSnapshot, st.showLooseHighlight);
		}
	}

	void applyLiveGroupPreview() {
		if (st.activeGroupRgb == null) return;
		if (st.groupSnapshot == null) {
			st.groupSnapshot = st.headSkinModel.copyBuffer();
		}
		st.headSkinModel.previewLooseRecolorFromSnapshot(
				st.groupSnapshot,
				st.editLayer,
				st.editFace,
				st.recolorScope,
				st.activeGroupRgb,
				st.brushRgb,
				st.looseTolerance
		);
		st.groupPreviewActive = true;
		if (st.resetGroupBtn != null) st.resetGroupBtn.active = true;
		if (st.doneGroupBtn != null) st.doneGroupBtn.active = true;
		updateLooseCanvasState();
	}

	void commitPendingGroupRecolor() {
		if (st.groupSnapshot != null && st.groupPreviewActive) {
			st.headSkinModel.commitSnapshotToUndo(st.groupSnapshot);
			st.canvasDirty = true;
		}
		st.groupSnapshot = null;
		st.groupPreviewActive = false;
		if (st.resetGroupBtn != null) st.resetGroupBtn.active = false;
		updateUndoRedoButtons();
		updateLooseCanvasState();
	}

	void resetPendingGroupPreview() {
		if (st.groupSnapshot != null && st.groupPreviewActive) {
			st.headSkinModel.restoreBuffer(st.groupSnapshot);
		}
		st.groupSnapshot = null;
		st.groupPreviewActive = false;
		st.showLooseHighlight = true;
		if (st.resetGroupBtn != null) st.resetGroupBtn.active = false;
		updateLooseCanvasState();
	}

	void commitAllPendingPreviews() {
		commitPendingGroupRecolor();
	}

	void resetAllPendingPreviews() {
		resetPendingGroupPreview();
	}
}
