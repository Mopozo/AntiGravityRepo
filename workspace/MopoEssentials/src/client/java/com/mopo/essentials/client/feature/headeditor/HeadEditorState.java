package com.mopo.essentials.client.feature.headeditor;

import com.mopo.fabriclib.client.gui.widget.Head3DPreviewWidget;
import com.mopo.fabriclib.client.gui.widget.HeadGridWidget;
import com.mopo.fabriclib.client.gui.widget.HeadPixelCanvasWidget;
import com.mopo.fabriclib.client.gui.widget.StudioButton;
import com.mopo.fabriclib.client.gui.widget.StudioColorPicker;
import com.mopo.fabriclib.client.gui.widget.StudioSlider;
import com.mopo.fabriclib.client.gui.widget.StudioTextBox;
import com.mopo.fabriclib.client.head.HeadDatabaseService;
import com.mopo.fabriclib.client.head.HeadSkinModel;
import net.minecraft.world.item.component.ResolvableProfile;

import java.util.ArrayList;
import java.util.List;

/**
 * Shared mutable state and widget references for the Head Editor feature package.
 */
final class HeadEditorState {
	final HeadSkinModel headSkinModel = new HeadSkinModel();
	boolean pickerOpen = false;

	HeadSkinModel.Layer editLayer = HeadSkinModel.Layer.BASE;
	HeadSkinModel.Face editFace = HeadSkinModel.Face.FRONT;
	HeadPixelCanvasWidget.Tool editTool = HeadPixelCanvasWidget.Tool.PENCIL;
	boolean mirrorX = false;
	boolean showHat3d = true;
	boolean spin3d = false;
	boolean looseGrouping = false;
	int looseTolerance = 26;
	HeadSkinModel.RecolorScope recolorScope = HeadSkinModel.RecolorScope.ALL;

	int brushRgb = 0x5B8CFF;
	int replaceFromRgb = 0x494696;
	Integer activeGroupRgb = null;
	int[] groupSnapshot = null;
	boolean groupPreviewActive = false;
	boolean showLooseHighlight = true;
	int matchedGroupPixelCount = 0;
	String cachedLooseInfoText = "";
	int looseInfoX = 0;
	int looseInfoY = 0;
	int looseInfoW = 0;
	boolean updatingColorUi = false;

	String hexDraft = "#5B8CFF";
	String customNameDraft = "Custom Pixel Head";
	boolean mintBusy = false;

	// HeadDB / Mojang picker sub-view state
	int headSourceIndex = 0;
	String headQuery = "";
	boolean headSearching = false;
	boolean headCatalogRequested = false;
	List<HeadDatabaseService.HeadEntry> headResults = new ArrayList<>();
	HeadDatabaseService.HeadEntry selectedEntry = null;

	// Auto-load tracking for the active working PLAYER_HEAD
	boolean hasLoadedOnce = false;
	boolean canvasDirty = false;
	ResolvableProfile lastSeenProfile = null;

	StudioTextBox headSearchBox;
	HeadGridWidget headGrid;
	HeadPixelCanvasWidget canvasWidget;
	Head3DPreviewWidget preview3dWidget;
	StudioTextBox hexBox;
	StudioButton undoBtn;
	StudioButton redoBtn;
	StudioButton brushSwatchBtn;
	StudioButton fromSwatchBtn;
	StudioButton maskToggleBtn;
	StudioButton looseAnchorSwatchBtn;
	StudioButton doneGroupBtn;
	StudioButton resetGroupBtn;
	StudioSlider toleranceSlider;
	StudioColorPicker colorPicker;
	StudioTextBox headNameBox;
	StudioTextBox mineSkinKeyBox;
}
