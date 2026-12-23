package com.mopo.displaystudio.gui;

import com.mojang.blaze3d.platform.InputConstants;
import com.mopo.displaystudio.gizmo.GizmoController;
import com.mopo.displaystudio.gizmo.GizmoMode;
import com.mopo.displaystudio.gui.studio.DisplayStudioScreen;
import com.mopo.displaystudio.model.DisplayKind;
import com.mopo.displaystudio.model.DisplayModel;
import com.mopo.displaystudio.model.DisplayPart;
import com.mopo.displaystudio.model.DisplayProjectStorage;
import com.mopo.displaystudio.model.DisplaySnbtExporter;
import com.mopo.displaystudio.world.ClientDisplayWorldManager;
import com.mopo.displaystudio.world.SelectionScope;
import com.mopo.fabriclib.client.gui.StudioThemeRenderer;
import com.mopo.fabriclib.client.gui.widget.ItemCatalogGridWidget;
import com.mopo.fabriclib.client.gui.widget.StudioButton;
import com.mopo.fabriclib.client.gui.widget.StudioColorPicker;
import com.mopo.fabriclib.client.gui.widget.StudioListWidget;
import com.mopo.fabriclib.client.gui.widget.StudioSlider;
import com.mopo.fabriclib.client.gui.widget.StudioTextBox;
import com.mopo.fabriclib.client.gui.widget.StudioToggle;
import com.mopo.fabriclib.util.ItemSnbtHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;

public class DisplayEditorOverlayScreen extends Screen {
	private enum InspectorTab {
		TRANSFORM("Transform"),
		CONTENT("Content"),
		DISPLAY("Display"),
		MODEL("Model");

		final String label;

		InspectorTab(String label) {
			this.label = label;
		}
	}

	private enum ModalType {
		NONE,
		COLOR_PICKER,
		CATALOG_PICKER
	}

	private static final class BackdropWidget extends AbstractWidget {
		private final int bgArgb;
		private final int borderArgb;

		BackdropWidget(int x, int y, int width, int height, int bgArgb, int borderArgb) {
			super(x, y, width, height, Component.empty());
			this.bgArgb = bgArgb;
			this.borderArgb = borderArgb;
			this.active = false;
		}

		@Override
		protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
			StudioThemeRenderer.drawPanel(g, getX(), getY(), getWidth(), getHeight(), bgArgb, borderArgb);
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput narration) {
		}
	}

	private static final int TOOLBAR_H = 26;
	private static final int OUTLINER_W = 188;
	private static final int INSPECTOR_W = 248;
	private static final int COLLAPSED_W = 22;

	private InspectorTab inspectorTab = InspectorTab.TRANSFORM;
	private boolean panelsVisible = true;
	private boolean leftCollapsed = false;
	private boolean rightCollapsed = false;
	private boolean uniformScale = true;

	private ModalType activeModal = ModalType.NONE;
	private String colorModalTitle = "Color";
	private int colorModalInitial = 0xFFFFFF;
	private Consumer<Integer> colorModalCallback = null;
	private boolean catalogBlocksOnly = false;
	private ItemCatalogGridWidget catalogGrid = null;
	private StudioTextBox catalogSearch = null;

	private int toolbarX, toolbarY, toolbarW;
	private int leftX, leftY, leftW, leftH;
	private int rightX, rightY, rightW, rightH;
	private int modalX, modalY, modalW, modalH;

	private String statusMessage = "";
	private boolean statusError = false;
	private long statusExpiryMs = 0L;

	private StudioListWidget<DisplayPart> partListWidget = null;
	private boolean rightMouseRotating = false;
	private Component cachedTextPreview = Component.empty();
	private String cachedTextPreviewKey = null;

	// Deferred rebuild flag so callbacks never mutate widgets mid-iteration
	private boolean pendingRebuild = false;

	public DisplayEditorOverlayScreen() {
		super(Component.literal("Display Studio 3D Editor"));
		ClientDisplayWorldManager.get().ensureLoaded();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		// Transparent: keep the live 3D world completely clear behind the panels.
	}

	public void showStatus(String msg, boolean error) {
		this.statusMessage = msg != null ? msg : "";
		this.statusError = error;
		this.statusExpiryMs = System.currentTimeMillis() + 3000L;
	}

	private void scheduleRebuild() {
		this.pendingRebuild = true;
	}

	@Override
	public void tick() {
		super.tick();
		if (pendingRebuild) {
			pendingRebuild = false;
			rebuildWidgets();
		}
	}

	@Override
	protected void init() {
		super.init();
		ClientDisplayWorldManager mgr = ClientDisplayWorldManager.get();
		GizmoController ctrl = GizmoController.get();
		DisplayModel model = mgr.getSelectedModel();
		DisplayPart part = mgr.getSelectedPart();

		int pad = 6;
		toolbarW = Math.min(this.width - 12, 690);
		toolbarX = (this.width - toolbarW) / 2;
		toolbarY = 6;

		int sideTop = toolbarY + TOOLBAR_H + 6;
		int sideH = Math.max(180, this.height - sideTop - 24);

		leftW = (!panelsVisible || leftCollapsed) ? COLLAPSED_W : Math.min(OUTLINER_W, Math.max(150, this.width / 4));
		leftX = pad;
		leftY = sideTop;
		leftH = sideH;

		rightW = (!panelsVisible || rightCollapsed) ? COLLAPSED_W : Math.min(INSPECTOR_W, Math.max(210, this.width / 3));
		rightX = this.width - pad - rightW;
		rightY = sideTop;
		rightH = sideH;

		buildTopToolbar(mgr, ctrl);
		buildLeftOutliner(mgr, model, part);
		buildRightInspector(mgr, model, part);

		if (activeModal == ModalType.COLOR_PICKER) {
			buildColorPickerModal();
		} else if (activeModal == ModalType.CATALOG_PICKER) {
			buildCatalogPickerModal(mgr, model, part);
		}
	}

	private void buildTopToolbar(ClientDisplayWorldManager mgr, GizmoController ctrl) {
		int x = toolbarX + 4;
		int y = toolbarY + 4;
		int h = 18;
		int gap = 3;

		x = addToolbarBtn(x, y, 42, h, "Move", ctrl.getMode() == GizmoMode.TRANSLATE, false, b -> {
			ctrl.setMode(GizmoMode.TRANSLATE);
			scheduleRebuild();
		}, "Translate Gizmo [G]") + gap;

		x = addToolbarBtn(x, y, 44, h, "Rotate", ctrl.getMode() == GizmoMode.ROTATE, false, b -> {
			ctrl.setMode(GizmoMode.ROTATE);
			scheduleRebuild();
		}, "Rotate Gizmo [R]") + gap;

		x = addToolbarBtn(x, y, 40, h, "Scale", ctrl.getMode() == GizmoMode.SCALE, false, b -> {
			ctrl.setMode(GizmoMode.SCALE);
			scheduleRebuild();
		}, "Scale Gizmo [S]") + gap;

		x += 3;
		x = addToolbarBtn(x, y, 44, h, ctrl.getSpace().label, false, false, b -> {
			ctrl.setSpace(ctrl.getSpace().toggle());
			scheduleRebuild();
		}, "Toggle World/Local [L]") + gap;

		x = addToolbarBtn(x, y, 44, h, mgr.getSelectionScope().label, false, false, b -> {
			mgr.setSelectionScope(mgr.getSelectionScope().next());
			scheduleRebuild();
		}, "Selection Scope [Tab]") + gap;

		x = addToolbarBtn(x, y, 40, h, "Snap", ctrl.isSnapEnabled(), false, b -> {
			ctrl.setSnapEnabled(!ctrl.isSnapEnabled());
			showStatus("Snap " + (ctrl.isSnapEnabled() ? "ON" : "OFF"), false);
			scheduleRebuild();
		}, "Toggle Snap [X]") + gap;

		x += 3;
		StudioButton undoBtn = new StudioButton(x, y, 36, h, "Undo", StudioButton.Variant.GHOST, b -> {
			if (mgr.undo()) {
				showStatus("Undid last change", false);
				scheduleRebuild();
			}
		});
		undoBtn.active = mgr.canUndo();
		undoBtn.setTooltipText("Undo [Ctrl+Z]");
		addRenderableWidget(undoBtn);
		x += 36 + gap;

		StudioButton redoBtn = new StudioButton(x, y, 36, h, "Redo", StudioButton.Variant.GHOST, b -> {
			if (mgr.redo()) {
				showStatus("Redid change", false);
				scheduleRebuild();
			}
		});
		redoBtn.active = mgr.canRedo();
		redoBtn.setTooltipText("Redo [Ctrl+Y]");
		addRenderableWidget(redoBtn);
		x += 36 + gap;

		int rightEdge = toolbarX + toolbarW - 4;
		StudioButton hideBtn = new StudioButton(rightEdge - 22, y, 22, h, panelsVisible ? "H" : "+", StudioButton.Variant.GHOST, b -> {
			panelsVisible = !panelsVisible;
			scheduleRebuild();
		});
		hideBtn.setTooltipText("Toggle Panels [H]");
		addRenderableWidget(hideBtn);
		rightEdge -= 22 + gap;

		StudioButton hubBtn = new StudioButton(rightEdge - 66, y, 66, h, "Studio Hub", StudioButton.Variant.DEFAULT, b -> {
			mgr.saveNow();
			if (minecraft != null) minecraft.gui.setScreen(new DisplayStudioScreen(this, "models"));
		});
		hubBtn.setTooltipText("Open full Models, Blueprints, Export & Theme Hub [O]");
		addRenderableWidget(hubBtn);
		rightEdge -= 66 + gap;

		StudioButton copyBtn = new StudioButton(rightEdge - 84, y, 84, h, "Copy /summon", StudioButton.Variant.PRIMARY, b -> {
			DisplayModel m = mgr.getSelectedModel();
			if (m == null) {
				showStatus("No model selected", true);
				return;
			}
			String cmd = DisplaySnbtExporter.buildModelPassengerSummon(m, true, minecraft != null && minecraft.level != null ? minecraft.level.registryAccess() : null);
			if (minecraft != null) minecraft.keyboardHandler.setClipboard(cmd);
			showStatus("Copied /summon (" + cmd.length() + " chars)", false);
		});
		copyBtn.setTooltipText("Copy passenger-stack /summon command");
		addRenderableWidget(copyBtn);
	}

	private int addToolbarBtn(int x, int y, int w, int h, String label, boolean selected, boolean primary, Consumer<StudioButton> onPress, String tip) {
		StudioButton.Variant v = primary ? StudioButton.Variant.PRIMARY : StudioButton.Variant.DEFAULT;
		StudioButton btn = new StudioButton(x, y, w, h, label, v, onPress);
		btn.setSelected(selected);
		if (tip != null) btn.setTooltipText(tip);
		addRenderableWidget(btn);
		return x + w;
	}

	private void buildLeftOutliner(ClientDisplayWorldManager mgr, DisplayModel model, DisplayPart part) {
		if (!panelsVisible || leftCollapsed) {
			StudioButton expand = new StudioButton(leftX, leftY, COLLAPSED_W, 24, ">", StudioButton.Variant.DEFAULT, b -> {
				panelsVisible = true;
				leftCollapsed = false;
				scheduleRebuild();
			});
			expand.setTooltipText("Expand Outliner");
			addRenderableWidget(expand);
			return;
		}

		int x = leftX + 6;
		int w = leftW - 12;
		int y = leftY + 4;

		StudioButton collapse = new StudioButton(leftX + leftW - 20, y, 16, 16, "<", StudioButton.Variant.GHOST, b -> {
			leftCollapsed = true;
			scheduleRebuild();
		});
		collapse.setTooltipText("Collapse Outliner");
		addRenderableWidget(collapse);
		y += 20;

		// Model switcher row
		List<DisplayModel> models = mgr.getModels();
		int idx = model != null ? models.indexOf(model) : -1;
		addRenderableWidget(new StudioButton(x, y, 18, 18, "<", StudioButton.Variant.GHOST, b -> {
			if (!models.isEmpty()) {
				int next = (idx <= 0 ? models.size() : idx) - 1;
				mgr.selectModel(models.get(next));
				scheduleRebuild();
			}
		}));
		String mName = model != null ? model.name : "(No Models)";
		StudioButton nameBtn = new StudioButton(x + 20, y, w - 40, 18, mName, StudioButton.Variant.DEFAULT, b -> {
			if (minecraft != null) minecraft.gui.setScreen(new DisplayStudioScreen(this, "models"));
		});
		nameBtn.setTooltipText("Click to manage all models");
		addRenderableWidget(nameBtn);
		addRenderableWidget(new StudioButton(x + w - 18, y, 18, 18, ">", StudioButton.Variant.GHOST, b -> {
			if (!models.isEmpty()) {
				int next = (idx + 1) % models.size();
				mgr.selectModel(models.get(next));
				scheduleRebuild();
			}
		}));
		y += 22;

		// Model actions row
		int bw3 = (w - 4) / 3;
		addRenderableWidget(new StudioButton(x, y, bw3, 18, "+ Model", StudioButton.Variant.PRIMARY, b -> {
			DisplayModel created = mgr.createModelAtLook(minecraft, null);
			showStatus("Created " + created.name, false);
			scheduleRebuild();
		}));
		addRenderableWidget(new StudioButton(x + bw3 + 2, y, bw3, 18, "Save BP", StudioButton.Variant.DEFAULT, b -> {
			if (model != null && DisplayProjectStorage.saveBlueprint(model)) {
				showStatus("Saved blueprint: " + model.name, false);
			}
		}));
		StudioButton delModelBtn = new StudioButton(x + (bw3 + 2) * 2, y, w - (bw3 + 2) * 2, 18, "Del", StudioButton.Variant.DANGER, b -> {
			if (model != null) {
				String n = model.name;
				mgr.deleteModel(model);
				showStatus("Deleted model: " + n, false);
				scheduleRebuild();
			}
		});
		delModelBtn.active = model != null;
		addRenderableWidget(delModelBtn);
		y += 22;

		// Add part row
		int bw4 = (w - 6) / 4;
		StudioButton addB = new StudioButton(x, y, bw4, 18, "+Blk", StudioButton.Variant.DEFAULT, b -> {
			if (model != null) {
				mgr.addPart(model, DisplayKind.BLOCK);
				scheduleRebuild();
			}
		});
		addB.active = model != null;
		addB.setTooltipText("Add Block Display");
		addRenderableWidget(addB);

		StudioButton addI = new StudioButton(x + bw4 + 2, y, bw4, 18, "+Itm", StudioButton.Variant.DEFAULT, b -> {
			if (model != null) {
				mgr.addPart(model, DisplayKind.ITEM);
				scheduleRebuild();
			}
		});
		addI.active = model != null;
		addI.setTooltipText("Add Item Display");
		addRenderableWidget(addI);

		StudioButton addT = new StudioButton(x + (bw4 + 2) * 2, y, bw4, 18, "+Txt", StudioButton.Variant.DEFAULT, b -> {
			if (model != null) {
				mgr.addPart(model, DisplayKind.TEXT);
				scheduleRebuild();
			}
		});
		addT.active = model != null;
		addT.setTooltipText("Add Text Display");
		addRenderableWidget(addT);

		StudioButton pickB = new StudioButton(x + (bw4 + 2) * 3, y, w - (bw4 + 2) * 3, 18, "Look", StudioButton.Variant.GHOST, b -> {
			if (model == null) return;
			DisplayPart added = mgr.addBlockPartFromCrosshair(minecraft, model);
			if (added != null) {
				showStatus("Added " + added.blockId, false);
				scheduleRebuild();
			} else {
				showStatus("Look at a block to add it", true);
			}
		});
		pickB.active = model != null;
		pickB.setTooltipText("Add looked-at block as Block Display");
		addRenderableWidget(pickB);
		y += 22;

		// Parts list
		int bottomRowH = 22;
		int listH = Math.max(60, (leftY + leftH) - y - bottomRowH - 6);
		partListWidget = new StudioListWidget<>(x, y, w, listH, 24, entry -> {
			if (model != null && entry != null && entry.data() != null) {
				mgr.select(model.id, entry.data().id);
				scheduleRebuild();
			}
		});
		List<StudioListWidget.Entry<DisplayPart>> entries = new ArrayList<>();
		int selIdx = -1;
		if (model != null) {
			for (int i = 0; i < model.parts.size(); i++) {
				DisplayPart p = model.parts.get(i);
				boolean isSel = part != null && p.id.equals(part.id);
				if (isSel) selIdx = i;
				String prefix = (p.visible ? "" : "[H] ") + "[" + p.kind.badge + "] ";
				String sec = p.group != null && !p.group.isBlank() ? p.group : p.kind.label;
				entries.add(new StudioListWidget.Entry<>(
						p,
						Component.literal(prefix + p.name),
						sec,
						p.kind.accentRgb,
						isSel
				));
			}
		}
		partListWidget.setEntries(entries);
		if (selIdx >= 0) partListWidget.setSelectedIndex(selIdx);
		addRenderableWidget(partListWidget);

		int by = leftY + leftH - 22;
		StudioButton dupBtn = new StudioButton(x, by, bw3, 18, "Dup", StudioButton.Variant.DEFAULT, b -> {
			if (mgr.duplicateSelectedPart() != null) {
				showStatus("Duplicated part", false);
				scheduleRebuild();
			}
		});
		dupBtn.active = part != null;
		addRenderableWidget(dupBtn);

		StudioButton visBtn = new StudioButton(x + bw3 + 2, by, bw3, 18, part != null && part.visible ? "Hide" : "Show", StudioButton.Variant.DEFAULT, b -> {
			if (model != null && part != null) {
				mgr.pushUndoSnapshot();
				part.visible = !part.visible;
				mgr.markDirty();
				mgr.syncPart(model, part, true);
				scheduleRebuild();
			}
		});
		visBtn.active = part != null;
		addRenderableWidget(visBtn);

		StudioButton delPartBtn = new StudioButton(x + (bw3 + 2) * 2, by, w - (bw3 + 2) * 2, 18, "Del", StudioButton.Variant.DANGER, b -> {
			if (mgr.deleteSelectedPart()) {
				showStatus("Deleted part", false);
				scheduleRebuild();
			}
		});
		delPartBtn.active = part != null;
		addRenderableWidget(delPartBtn);
	}

	private void buildRightInspector(ClientDisplayWorldManager mgr, DisplayModel model, DisplayPart part) {
		if (!panelsVisible || rightCollapsed) {
			StudioButton expand = new StudioButton(rightX, rightY, COLLAPSED_W, 24, "<", StudioButton.Variant.DEFAULT, b -> {
				panelsVisible = true;
				rightCollapsed = false;
				scheduleRebuild();
			});
			expand.setTooltipText("Expand Inspector");
			addRenderableWidget(expand);
			return;
		}

		int x = rightX + 6;
		int w = rightW - 12;
		int y = rightY + 4;

		StudioButton collapse = new StudioButton(rightX + 4, y, 16, 16, ">", StudioButton.Variant.GHOST, b -> {
			rightCollapsed = true;
			scheduleRebuild();
		});
		collapse.setTooltipText("Collapse Inspector");
		addRenderableWidget(collapse);
		y += 20;

		// Sub-tabs
		InspectorTab[] tabs = InspectorTab.values();
		int tw = (w - (tabs.length - 1) * 2) / tabs.length;
		for (int i = 0; i < tabs.length; i++) {
			InspectorTab t = tabs[i];
			int tx = x + i * (tw + 2);
			int actualW = i == tabs.length - 1 ? (x + w - tx) : tw;
			StudioButton tb = new StudioButton(tx, y, actualW, 18, t.label, StudioButton.Variant.CHIP, b -> {
				inspectorTab = t;
				scheduleRebuild();
			});
			tb.setSelected(inspectorTab == t);
			addRenderableWidget(tb);
		}
		y += 24;

		if (model == null) return;

		switch (inspectorTab) {
			case TRANSFORM -> {
				if (part != null) buildTransformTab(mgr, model, part, x, y, w);
			}
			case CONTENT -> {
				if (part != null) buildContentTab(mgr, model, part, x, y, w);
			}
			case DISPLAY -> {
				if (part != null) buildDisplayTab(mgr, model, part, x, y, w);
			}
			case MODEL -> buildModelTab(mgr, model, part, x, y, w);
		}
	}

	private void buildTransformTab(ClientDisplayWorldManager mgr, DisplayModel model, DisplayPart part, int x, int y, int w) {
		int cw3 = (w - 4) / 3;

		// Offset
		y = addSliderTriple(x, y, w, "Off", -8, 8, 0.05,
				part.offsetX, part.offsetY, part.offsetZ,
				v -> { part.offsetX = v.floatValue(); mgr.markDirty(); mgr.syncPart(model, part, true); },
				v -> { part.offsetY = v.floatValue(); mgr.markDirty(); mgr.syncPart(model, part, true); },
				v -> { part.offsetZ = v.floatValue(); mgr.markDirty(); mgr.syncPart(model, part, true); });

		// Quick move buttons
		int hw = (w - 2) / 2;
		addRenderableWidget(new StudioButton(x, y, hw, 16, "Model->Look", StudioButton.Variant.GHOST, b -> {
			mgr.pushUndoSnapshot();
			Vec3 p = ClientDisplayWorldManager.computePlacementPoint(minecraft, 3.5);
			model.x = Math.round(p.x * 4.0) / 4.0;
			model.y = Math.round(p.y * 4.0) / 4.0;
			model.z = Math.round(p.z * 4.0) / 4.0;
			mgr.markDirty();
			mgr.syncModel(model);
			showStatus("Moved model to crosshair", false);
		}));
		addRenderableWidget(new StudioButton(x + hw + 2, y, w - hw - 2, 16, "Model->Player", StudioButton.Variant.GHOST, b -> {
			if (minecraft != null && minecraft.player != null) {
				mgr.pushUndoSnapshot();
				Vec3 p = minecraft.player.position();
				model.x = Math.round(p.x * 4.0) / 4.0;
				model.y = Math.round(p.y * 4.0) / 4.0;
				model.z = Math.round(p.z * 4.0) / 4.0;
				mgr.markDirty();
				mgr.syncModel(model);
				showStatus("Moved model to player", false);
			}
		}));
		y += 20;

		// Yaw / Pitch
		addRenderableWidget(new StudioSlider(x, y, hw, 16, "Yaw ", -180, 180, part.yaw, 1, false, v -> {
			part.yaw = v.floatValue();
			mgr.markDirty();
			mgr.syncPart(model, part, true);
		}));
		addRenderableWidget(new StudioSlider(x + hw + 2, y, w - hw - 2, 16, "Pit ", -90, 90, part.pitch, 1, false, v -> {
			part.pitch = v.floatValue();
			mgr.markDirty();
			mgr.syncPart(model, part, true);
		}));
		y += 20;

		// Translation
		y = addSliderTriple(x, y, w, "T", -4, 4, 0.05,
				part.translationX, part.translationY, part.translationZ,
				v -> { part.translationX = v.floatValue(); mgr.markDirty(); mgr.syncPart(model, part, true); },
				v -> { part.translationY = v.floatValue(); mgr.markDirty(); mgr.syncPart(model, part, true); },
				v -> { part.translationZ = v.floatValue(); mgr.markDirty(); mgr.syncPart(model, part, true); });

		// Scale + uniform toggle
		addRenderableWidget(new StudioToggle(x, y, hw, 16, "Uniform", uniformScale, v -> uniformScale = v));
		addRenderableWidget(new StudioButton(x + hw + 2, y, w - hw - 2, 16, "Reset Xform", StudioButton.Variant.GHOST, b -> {
			mgr.pushUndoSnapshot();
			part.translationX = part.kind == DisplayKind.BLOCK ? -0.5f : 0f;
			part.translationY = part.kind == DisplayKind.BLOCK ? -0.5f : 0f;
			part.translationZ = part.kind == DisplayKind.BLOCK ? -0.5f : 0f;
			part.scaleX = part.scaleY = part.scaleZ = 1f;
			part.leftRotX = part.leftRotY = part.leftRotZ = 0f;
			part.rightRotX = part.rightRotY = part.rightRotZ = 0f;
			part.yaw = part.pitch = 0f;
			mgr.markDirty();
			mgr.syncPart(model, part, true);
			scheduleRebuild();
		}));
		y += 20;

		y = addSliderTriple(x, y, w, "S", 0.05, 6.0, 0.05,
				part.scaleX, part.scaleY, part.scaleZ,
				v -> {
					float f = v.floatValue();
					part.scaleX = f;
					if (uniformScale) { part.scaleY = f; part.scaleZ = f; }
					mgr.markDirty(); mgr.syncPart(model, part, true);
				},
				v -> {
					float f = v.floatValue();
					part.scaleY = f;
					if (uniformScale) { part.scaleX = f; part.scaleZ = f; }
					mgr.markDirty(); mgr.syncPart(model, part, true);
				},
				v -> {
					float f = v.floatValue();
					part.scaleZ = f;
					if (uniformScale) { part.scaleX = f; part.scaleY = f; }
					mgr.markDirty(); mgr.syncPart(model, part, true);
				});

		// Left Rotation
		y = addSliderTriple(x, y, w, "LR", -180, 180, 1,
				part.leftRotX, part.leftRotY, part.leftRotZ,
				v -> { part.leftRotX = v.floatValue(); mgr.markDirty(); mgr.syncPart(model, part, true); },
				v -> { part.leftRotY = v.floatValue(); mgr.markDirty(); mgr.syncPart(model, part, true); },
				v -> { part.leftRotZ = v.floatValue(); mgr.markDirty(); mgr.syncPart(model, part, true); });

		// Right Rotation
		y = addSliderTriple(x, y, w, "RR", -180, 180, 1,
				part.rightRotX, part.rightRotY, part.rightRotZ,
				v -> { part.rightRotX = v.floatValue(); mgr.markDirty(); mgr.syncPart(model, part, true); },
				v -> { part.rightRotY = v.floatValue(); mgr.markDirty(); mgr.syncPart(model, part, true); },
				v -> { part.rightRotZ = v.floatValue(); mgr.markDirty(); mgr.syncPart(model, part, true); });

		// Fine nudge row
		int bw3 = cw3;
		addRenderableWidget(new StudioButton(x, y, bw3, 16, "Off 0", StudioButton.Variant.GHOST, b -> {
			mgr.pushUndoSnapshot();
			part.offsetX = part.offsetY = part.offsetZ = 0f;
			mgr.markDirty();
			mgr.syncPart(model, part, true);
			scheduleRebuild();
		}));
		addRenderableWidget(new StudioButton(x + bw3 + 2, y, bw3, 16, "Rot 0", StudioButton.Variant.GHOST, b -> {
			mgr.pushUndoSnapshot();
			part.leftRotX = part.leftRotY = part.leftRotZ = 0f;
			part.rightRotX = part.rightRotY = part.rightRotZ = 0f;
			mgr.markDirty();
			mgr.syncPart(model, part, true);
			scheduleRebuild();
		}));
		addRenderableWidget(new StudioButton(x + (bw3 + 2) * 2, y, w - (bw3 + 2) * 2, 16, "Scl 1", StudioButton.Variant.GHOST, b -> {
			mgr.pushUndoSnapshot();
			part.scaleX = part.scaleY = part.scaleZ = 1f;
			mgr.markDirty();
			mgr.syncPart(model, part, true);
			scheduleRebuild();
		}));
	}

	private int addSliderTriple(int x, int y, int w, String pfx, double min, double max, double step,
								double vx, double vy, double vz,
								Consumer<Double> onX, Consumer<Double> onY, Consumer<Double> onZ) {
		int cw = (w - 4) / 3;
		addRenderableWidget(new StudioSlider(x, y, cw, 16, pfx + "X ", min, max, vx, step, false, onX));
		addRenderableWidget(new StudioSlider(x + cw + 2, y, cw, 16, pfx + "Y ", min, max, vy, step, false, onY));
		addRenderableWidget(new StudioSlider(x + (cw + 2) * 2, y, w - (cw + 2) * 2, 16, pfx + "Z ", min, max, vz, step, false, onZ));
		return y + 19;
	}

	private void buildContentTab(ClientDisplayWorldManager mgr, DisplayModel model, DisplayPart part, int x, int y, int w) {
		int hw = (w - 2) / 2;

		switch (part.kind) {
			case BLOCK -> {
				StudioTextBox idBox = new StudioTextBox(font, x, y, w, 18, "minecraft:quartz_block");
				idBox.setMaxLength(128);
				idBox.setValue(part.blockId != null ? part.blockId : "");
				idBox.setResponder(s -> {
					part.blockId = s.trim();
					mgr.markDirty();
					mgr.syncPart(model, part, true);
				});
				addRenderableWidget(idBox);
				y += 22;

				addRenderableWidget(new StudioButton(x, y, w, 18, "Browse Blocks...", StudioButton.Variant.PRIMARY, b -> {
					catalogBlocksOnly = true;
					activeModal = ModalType.CATALOG_PICKER;
					scheduleRebuild();
				}));
				y += 22;

				addRenderableWidget(new StudioButton(x, y, hw, 18, "From Look", StudioButton.Variant.DEFAULT, b -> {
					if (minecraft != null && minecraft.level != null && minecraft.hitResult instanceof BlockHitResult bhr && minecraft.hitResult.getType() == HitResult.Type.BLOCK) {
						BlockState bs = minecraft.level.getBlockState(bhr.getBlockPos());
						mgr.pushUndoSnapshot();
						part.blockId = BuiltInRegistries.BLOCK.getKey(bs.getBlock()).toString();
						part.syncBlockPropertiesFromState(bs);
						mgr.markDirty();
						mgr.syncPart(model, part, true);
						scheduleRebuild();
					} else {
						showStatus("Not looking at a block", true);
					}
				}));
				addRenderableWidget(new StudioButton(x + hw + 2, y, w - hw - 2, 18, "From Hand", StudioButton.Variant.DEFAULT, b -> {
					if (minecraft != null && minecraft.player != null) {
						ItemStack held = minecraft.player.getMainHandItem();
						if (held.getItem() instanceof BlockItem bi) {
							mgr.pushUndoSnapshot();
							part.blockId = BuiltInRegistries.BLOCK.getKey(bi.getBlock()).toString();
							part.blockProperties.clear();
							mgr.markDirty();
							mgr.syncPart(model, part, true);
							scheduleRebuild();
						} else {
							showStatus("Hold a block item in main hand", true);
						}
					}
				}));
				y += 24;

				// Dynamic BlockState properties
				BlockState state = part.resolveBlockState();
				for (Property<?> prop : state.getProperties()) {
					if (y + 18 > rightY + rightH - 8) break;
					String curVal = DisplayPart.propertyValueName(state, prop);
					addRenderableWidget(new StudioButton(x, y, w, 16, prop.getName() + ": " + curVal, StudioButton.Variant.GHOST, b -> {
						mgr.pushUndoSnapshot();
						BlockState next = DisplayPart.cycleProperty(part.resolveBlockState(), prop);
						part.syncBlockPropertiesFromState(next);
						mgr.markDirty();
						mgr.syncPart(model, part, true);
						scheduleRebuild();
					}));
					y += 18;
				}
			}
			case ITEM -> {
				StudioTextBox idBox = new StudioTextBox(font, x, y, w, 18, "minecraft:diamond_sword");
				idBox.setMaxLength(128);
				idBox.setValue(part.itemId != null ? part.itemId : "");
				idBox.setResponder(s -> {
					part.itemId = s.trim();
					mgr.markDirty();
					mgr.syncPart(model, part, true);
				});
				addRenderableWidget(idBox);
				y += 22;

				addRenderableWidget(new StudioButton(x, y, w, 18, "Browse Items...", StudioButton.Variant.PRIMARY, b -> {
					catalogBlocksOnly = false;
					activeModal = ModalType.CATALOG_PICKER;
					scheduleRebuild();
				}));
				y += 22;

				addRenderableWidget(new StudioButton(x, y, hw, 18, "Grab Held Item", StudioButton.Variant.DEFAULT, b -> {
					if (minecraft != null && minecraft.player != null && minecraft.level != null) {
						ItemStack held = minecraft.player.getMainHandItem();
						if (!held.isEmpty()) {
							mgr.pushUndoSnapshot();
							part.itemId = BuiltInRegistries.ITEM.getKey(held.getItem()).toString();
							Optional<String> snbt = ItemSnbtHelper.encodeItemStack(held, minecraft.level.registryAccess());
							part.itemSnbt = snbt.orElse("");
							mgr.markDirty();
							mgr.syncPart(model, part, true);
							showStatus("Captured held item + components", false);
							scheduleRebuild();
						} else {
							showStatus("Main hand is empty", true);
						}
					}
				}));
				StudioButton clearSnbt = new StudioButton(x + hw + 2, y, w - hw - 2, 18, "Clear SNBT", StudioButton.Variant.DANGER, b -> {
					mgr.pushUndoSnapshot();
					part.itemSnbt = "";
					mgr.markDirty();
					mgr.syncPart(model, part, true);
					scheduleRebuild();
				});
				clearSnbt.active = part.itemSnbt != null && !part.itemSnbt.isBlank();
				addRenderableWidget(clearSnbt);
				y += 24;

				// Item display context cycler
				ItemDisplayContext curCtx = part.resolveItemContext();
				addRenderableWidget(new StudioButton(x, y, w, 18, "Display: " + curCtx.name(), StudioButton.Variant.DEFAULT, b -> {
					ItemDisplayContext[] vals = ItemDisplayContext.values();
					ItemDisplayContext next = vals[(curCtx.ordinal() + 1) % vals.length];
					mgr.pushUndoSnapshot();
					part.itemDisplayContext = next.name();
					mgr.markDirty();
					mgr.syncPart(model, part, true);
					scheduleRebuild();
				}));
			}
			case TEXT -> {
				StudioTextBox textBox = new StudioTextBox(font, x, y, w, 18, "<gradient:#4FC3F7:#A78BFA>Text</gradient>");
				textBox.setMaxLength(512);
				textBox.setValue(part.text != null ? part.text : "");
				textBox.setResponder(s -> {
					part.text = s;
					part.invalidateTextCache();
					cachedTextPreviewKey = null;
					mgr.markDirty();
					mgr.syncPart(model, part, true);
				});
				addRenderableWidget(textBox);
				y += 22;

				// Live cached preview space is drawn in renderState
				y += 20;

				addRenderableWidget(new StudioButton(x, y, hw, 18, "Align: " + part.alignment, StudioButton.Variant.DEFAULT, b -> {
					String next = switch (part.alignment) {
						case "LEFT" -> "CENTER";
						case "CENTER" -> "RIGHT";
						default -> "LEFT";
					};
					mgr.pushUndoSnapshot();
					part.alignment = next;
					mgr.markDirty();
					mgr.syncPart(model, part, true);
					scheduleRebuild();
				}));
				addRenderableWidget(new StudioSlider(x + hw + 2, y, w - hw - 2, 18, "Width ", 20, 400, part.lineWidth, 5, true, v -> {
					part.lineWidth = v.intValue();
					mgr.markDirty();
					mgr.syncPart(model, part, true);
				}));
				y += 22;

				addRenderableWidget(new StudioSlider(x, y, w, 16, "Opacity ", 0, 255, part.textOpacity, 1, true, v -> {
					part.textOpacity = v.intValue();
					mgr.markDirty();
					mgr.syncPart(model, part, true);
				}));
				y += 20;

				addRenderableWidget(new StudioToggle(x, y, hw, 16, "Shadow", part.textShadow, v -> {
					part.textShadow = v;
					mgr.markDirty();
					mgr.syncPart(model, part, true);
				}));
				addRenderableWidget(new StudioToggle(x + hw + 2, y, w - hw - 2, 16, "See Through", part.seeThrough, v -> {
					part.seeThrough = v;
					mgr.markDirty();
					mgr.syncPart(model, part, true);
				}));
				y += 20;

				addRenderableWidget(new StudioToggle(x, y, w, 16, "Default Background", part.defaultBackground, v -> {
					part.defaultBackground = v;
					mgr.markDirty();
					mgr.syncPart(model, part, true);
				}));
				y += 20;

				int bgAlpha = (part.backgroundColor >>> 24) & 0xFF;
				addRenderableWidget(new StudioSlider(x, y, hw, 16, "BG A ", 0, 255, bgAlpha, 1, true, v -> {
					part.backgroundColor = ((v.intValue() & 0xFF) << 24) | (part.backgroundColor & 0x00FFFFFF);
					mgr.markDirty();
					mgr.syncPart(model, part, true);
				}));
				StudioButton bgColorBtn = new StudioButton(x + hw + 2, y, w - hw - 2, 16, "BG Color", StudioButton.Variant.DEFAULT, b -> {
					colorModalTitle = "Text Background Color";
					colorModalInitial = part.backgroundColor & 0x00FFFFFF;
					colorModalCallback = rgb -> {
						int a = (part.backgroundColor >>> 24) & 0xFF;
						part.backgroundColor = (a << 24) | (rgb & 0x00FFFFFF);
						mgr.markDirty();
						mgr.syncPart(model, part, true);
					};
					activeModal = ModalType.COLOR_PICKER;
					scheduleRebuild();
				});
				bgColorBtn.setBadgeColor(part.backgroundColor & 0x00FFFFFF);
				addRenderableWidget(bgColorBtn);
			}
		}
	}

	private void buildDisplayTab(ClientDisplayWorldManager mgr, DisplayModel model, DisplayPart part, int x, int y, int w) {
		int hw = (w - 2) / 2;

		addRenderableWidget(new StudioButton(x, y, w, 18, "Billboard: " + part.billboard, StudioButton.Variant.DEFAULT, b -> {
			String next = switch (part.billboard) {
				case "FIXED" -> "VERTICAL";
				case "VERTICAL" -> "HORIZONTAL";
				case "HORIZONTAL" -> "CENTER";
				default -> "FIXED";
			};
			mgr.pushUndoSnapshot();
			part.billboard = next;
			mgr.markDirty();
			mgr.syncPart(model, part, true);
			scheduleRebuild();
		}));
		y += 22;

		addRenderableWidget(new StudioToggle(x, y, w, 16, "Brightness Override", part.brightnessOverride, v -> {
			part.brightnessOverride = v;
			mgr.markDirty();
			mgr.syncPart(model, part, true);
		}));
		y += 19;
		addRenderableWidget(new StudioSlider(x, y, hw, 16, "Block ", 0, 15, part.blockLight, 1, true, v -> {
			part.blockLight = v.intValue();
			mgr.markDirty();
			mgr.syncPart(model, part, true);
		}));
		addRenderableWidget(new StudioSlider(x + hw + 2, y, w - hw - 2, 16, "Sky ", 0, 15, part.skyLight, 1, true, v -> {
			part.skyLight = v.intValue();
			mgr.markDirty();
			mgr.syncPart(model, part, true);
		}));
		y += 20;

		addRenderableWidget(new StudioToggle(x, y, hw, 16, "Glowing", part.glowing, v -> {
			part.glowing = v;
			mgr.markDirty();
			mgr.syncPart(model, part, true);
		}));
		addRenderableWidget(new StudioToggle(x + hw + 2, y, w - hw - 2, 16, "Glow Color", part.glowColorOverride, v -> {
			part.glowColorOverride = v;
			mgr.markDirty();
			mgr.syncPart(model, part, true);
		}));
		y += 19;

		StudioButton glowPick = new StudioButton(x, y, w, 16, "Pick Glow Color (#" + String.format(Locale.ROOT, "%06X", part.glowColor & 0xFFFFFF) + ")", StudioButton.Variant.DEFAULT, b -> {
			colorModalTitle = "Glow Outline Color";
			colorModalInitial = part.glowColor & 0xFFFFFF;
			colorModalCallback = rgb -> {
				part.glowColor = rgb & 0xFFFFFF;
				part.glowColorOverride = true;
				part.glowing = true;
				mgr.markDirty();
				mgr.syncPart(model, part, true);
			};
			activeModal = ModalType.COLOR_PICKER;
			scheduleRebuild();
		});
		glowPick.setBadgeColor(part.glowColor & 0xFFFFFF);
		addRenderableWidget(glowPick);
		y += 20;

		addRenderableWidget(new StudioSlider(x, y, hw, 16, "Shd R ", 0, 16, part.shadowRadius, 0.1, false, v -> {
			part.shadowRadius = v.floatValue();
			mgr.markDirty();
			mgr.syncPart(model, part, true);
		}));
		addRenderableWidget(new StudioSlider(x + hw + 2, y, w - hw - 2, 16, "Shd S ", 0, 1, part.shadowStrength, 0.05, false, v -> {
			part.shadowStrength = v.floatValue();
			mgr.markDirty();
			mgr.syncPart(model, part, true);
		}));
		y += 19;

		addRenderableWidget(new StudioSlider(x, y, w, 16, "View Range ", 0, 16, part.viewRange, 0.1, false, v -> {
			part.viewRange = v.floatValue();
			mgr.markDirty();
			mgr.syncPart(model, part, true);
		}));
		y += 19;

		addRenderableWidget(new StudioSlider(x, y, hw, 16, "Cull W ", 0, 16, part.cullWidth, 0.25, false, v -> {
			part.cullWidth = v.floatValue();
			mgr.markDirty();
			mgr.syncPart(model, part, true);
		}));
		addRenderableWidget(new StudioSlider(x + hw + 2, y, w - hw - 2, 16, "Cull H ", 0, 16, part.cullHeight, 0.25, false, v -> {
			part.cullHeight = v.floatValue();
			mgr.markDirty();
			mgr.syncPart(model, part, true);
		}));
		y += 21;

		// Interpolation section
		addRenderableWidget(new StudioSlider(x, y, w, 16, "Interp Dur ", 0, 100, part.interpolationDuration, 1, true, v -> {
			part.interpolationDuration = v.intValue();
			mgr.markDirty();
		}));
		y += 19;
		addRenderableWidget(new StudioSlider(x, y, hw, 16, "Start ", -20, 100, part.startInterpolation, 1, true, v -> {
			part.startInterpolation = v.intValue();
			mgr.markDirty();
		}));
		addRenderableWidget(new StudioSlider(x + hw + 2, y, w - hw - 2, 16, "TP Dur ", 0, 59, part.teleportDuration, 1, true, v -> {
			part.teleportDuration = v.intValue();
			mgr.markDirty();
		}));
		y += 20;

		addRenderableWidget(new StudioButton(x, y, w, 18, "Preview Interpolation", StudioButton.Variant.PRIMARY, b -> {
			if (part.interpolationDuration <= 0) {
				showStatus("Set Interp Dur > 0 to preview", true);
				return;
			}
			mgr.triggerInterpolationPreview(model, part);
			showStatus("Playing interpolation (" + part.interpolationDuration + "t)", false);
		}));
	}

	private void buildModelTab(ClientDisplayWorldManager mgr, DisplayModel model, DisplayPart part, int x, int y, int w) {
		int hw = (w - 2) / 2;

		StudioTextBox modelName = new StudioTextBox(font, x, y, w, 18, "Model Name");
		modelName.setMaxLength(64);
		modelName.setValue(model.name);
		modelName.setResponder(s -> {
			model.name = s;
			mgr.markDirty();
		});
		addRenderableWidget(modelName);
		y += 21;

		if (part != null) {
			StudioTextBox partName = new StudioTextBox(font, x, y, hw, 18, "Part Name");
			partName.setMaxLength(64);
			partName.setValue(part.name);
			partName.setResponder(s -> {
				part.name = s;
				mgr.markDirty();
			});
			addRenderableWidget(partName);

			StudioTextBox groupBox = new StudioTextBox(font, x + hw + 2, y, w - hw - 2, 18, "Group");
			groupBox.setMaxLength(48);
			groupBox.setValue(part.group != null ? part.group : "");
			groupBox.setResponder(s -> {
				part.group = s.trim();
				mgr.markDirty();
			});
			addRenderableWidget(groupBox);
			y += 22;
		}

		addRenderableWidget(new StudioToggle(x, y, hw, 16, "Model Vis", model.visible, v -> {
			model.visible = v;
			mgr.markDirty();
			mgr.syncModel(model);
		}));
		addRenderableWidget(new StudioToggle(x + hw + 2, y, w - hw - 2, 16, "All Worlds", model.showInAllWorlds, v -> {
			model.showInAllWorlds = v;
			mgr.markDirty();
			mgr.syncModel(model);
		}));
		y += 22;

		// Root transform
		y = addSliderTriple(x, y, w, "R", -180, 180, 1,
				model.rotX, model.rotY, model.rotZ,
				v -> { model.rotX = v.floatValue(); mgr.markDirty(); mgr.syncModel(model); },
				v -> { model.rotY = v.floatValue(); mgr.markDirty(); mgr.syncModel(model); },
				v -> { model.rotZ = v.floatValue(); mgr.markDirty(); mgr.syncModel(model); });

		addRenderableWidget(new StudioSlider(x, y, w, 16, "Model Scale ", 0.1, 6.0, model.scaleX, 0.05, false, v -> {
			float f = v.floatValue();
			model.scaleX = model.scaleY = model.scaleZ = f;
			mgr.markDirty();
			mgr.syncModel(model);
		}));
		y += 21;

		addRenderableWidget(new StudioButton(x, y, hw, 18, "Mirror X", StudioButton.Variant.DEFAULT, b -> {
			mgr.mirrorSelected(true);
			showStatus("Mirrored along X", false);
			scheduleRebuild();
		}));
		addRenderableWidget(new StudioButton(x + hw + 2, y, w - hw - 2, 18, "Mirror Z", StudioButton.Variant.DEFAULT, b -> {
			mgr.mirrorSelected(false);
			showStatus("Mirrored along Z", false);
			scheduleRebuild();
		}));
		y += 21;

		addRenderableWidget(new StudioButton(x, y, hw, 18, "Center Origin", StudioButton.Variant.DEFAULT, b -> {
			mgr.centerModelOrigin(model);
			showStatus("Centered model origin", false);
			scheduleRebuild();
		}));
		addRenderableWidget(new StudioButton(x + hw + 2, y, w - hw - 2, 18, "Reset Root", StudioButton.Variant.GHOST, b -> {
			mgr.pushUndoSnapshot();
			model.rotX = model.rotY = model.rotZ = 0f;
			model.scaleX = model.scaleY = model.scaleZ = 1f;
			mgr.markDirty();
			mgr.syncModel(model);
			scheduleRebuild();
		}));
		y += 22;

		addRenderableWidget(new StudioButton(x, y, w, 18, "Save as Blueprint", StudioButton.Variant.PRIMARY, b -> {
			if (DisplayProjectStorage.saveBlueprint(model)) {
				showStatus("Saved blueprint: " + model.name, false);
			}
		}));
	}

	private void buildColorPickerModal() {
		modalW = 240;
		modalH = 196;
		modalX = (this.width - modalW) / 2;
		modalY = (this.height - modalH) / 2;

		addRenderableWidget(new BackdropWidget(modalX, modalY, modalW, modalH,
				StudioThemeRenderer.argb(245, StudioThemeRenderer.windowBg() & 0xFFFFFF),
				StudioThemeRenderer.borderBright()));

		StudioButton close = new StudioButton(modalX + modalW - 22, modalY + 4, 18, 16, "X", StudioButton.Variant.GHOST, b -> {
			activeModal = ModalType.NONE;
			scheduleRebuild();
		});
		addRenderableWidget(close);

		StudioColorPicker picker = new StudioColorPicker(
				modalX + 8, modalY + 24, modalW - 16, modalH - 54, colorModalInitial,
				rgb -> {
					if (colorModalCallback != null) colorModalCallback.accept(rgb);
				}
		);
		addRenderableWidget(picker);

		addRenderableWidget(new StudioButton(modalX + modalW - 68, modalY + modalH - 24, 60, 18, "Done", StudioButton.Variant.PRIMARY, b -> {
			activeModal = ModalType.NONE;
			scheduleRebuild();
		}));
	}

	private void buildCatalogPickerModal(ClientDisplayWorldManager mgr, DisplayModel model, DisplayPart part) {
		modalW = Math.min(340, this.width - 40);
		modalH = Math.min(250, this.height - 40);
		modalX = (this.width - modalW) / 2;
		modalY = (this.height - modalH) / 2;

		addRenderableWidget(new BackdropWidget(modalX, modalY, modalW, modalH,
				StudioThemeRenderer.argb(245, StudioThemeRenderer.windowBg() & 0xFFFFFF),
				StudioThemeRenderer.borderBright()));

		addRenderableWidget(new StudioButton(modalX + modalW - 22, modalY + 4, 18, 16, "X", StudioButton.Variant.GHOST, b -> {
			activeModal = ModalType.NONE;
			scheduleRebuild();
		}));

		catalogGrid = new ItemCatalogGridWidget(modalX + 8, modalY + 46, modalW - 16, modalH - 54, item -> {
			if (model != null && part != null && item != null) {
				mgr.pushUndoSnapshot();
				if (catalogBlocksOnly && item instanceof BlockItem bi) {
					part.blockId = BuiltInRegistries.BLOCK.getKey(bi.getBlock()).toString();
					part.blockProperties.clear();
				} else {
					part.itemId = BuiltInRegistries.ITEM.getKey(item).toString();
					part.itemSnbt = "";
				}
				mgr.markDirty();
				mgr.syncPart(model, part, true);
				activeModal = ModalType.NONE;
				scheduleRebuild();
			}
		});
		ItemCatalogGridWidget.Category cat = catalogBlocksOnly
				? ItemCatalogGridWidget.Category.BLOCKS
				: ItemCatalogGridWidget.Category.ALL;
		catalogGrid.setFilter(cat, "");

		catalogSearch = new StudioTextBox(font, modalX + 8, modalY + 24, modalW - 16, 18, "Search...");
		catalogSearch.setResponder(q -> {
			if (catalogGrid != null) {
				catalogGrid.setFilter(cat, q);
			}
		});
		addRenderableWidget(catalogSearch);
		addRenderableWidget(catalogGrid);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		// Draw panels behind widgets
		StudioThemeRenderer.drawPanel(g, toolbarX, toolbarY, toolbarW, TOOLBAR_H,
				StudioThemeRenderer.argb(225, StudioThemeRenderer.windowBg() & 0xFFFFFF),
				StudioThemeRenderer.borderBright());

		if (panelsVisible && !leftCollapsed) {
			StudioThemeRenderer.drawPanel(g, leftX, leftY, leftW, leftH,
					StudioThemeRenderer.argb(218, StudioThemeRenderer.windowBg() & 0xFFFFFF),
					StudioThemeRenderer.borderSubtle());
			g.text(font, "Outliner", leftX + 8, leftY + 8, StudioThemeRenderer.textPrimary());
		}

		if (panelsVisible && !rightCollapsed) {
			StudioThemeRenderer.drawPanel(g, rightX, rightY, rightW, rightH,
					StudioThemeRenderer.argb(218, StudioThemeRenderer.windowBg() & 0xFFFFFF),
					StudioThemeRenderer.borderSubtle());
			g.text(font, "Inspector", rightX + 24, rightY + 8, StudioThemeRenderer.textPrimary());

			// Cached Text Display preview inside Content tab
			DisplayPart part = ClientDisplayWorldManager.get().getSelectedPart();
			if (inspectorTab == InspectorTab.CONTENT && part != null && part.kind == DisplayKind.TEXT) {
				String key = part.text != null ? part.text : "";
				if (!key.equals(cachedTextPreviewKey)) {
					cachedTextPreviewKey = key;
					cachedTextPreview = part.resolveTextComponent();
				}
				int px = rightX + 6;
				int py = rightY + 4 + 20 + 24 + 22;
				int pw = rightW - 12;
				StudioThemeRenderer.drawSlotWell(g, px, py, pw, 16, false);
				g.centeredText(font, cachedTextPreview, px + pw / 2, py + 4, 0xFFFFFFFF);
			}
		}

		super.extractRenderState(g, mouseX, mouseY, partialTick);

		// Modal title on top of backdrop
		if (activeModal == ModalType.COLOR_PICKER) {
			g.text(font, colorModalTitle, modalX + 8, modalY + 8, StudioThemeRenderer.textPrimary());
		} else if (activeModal == ModalType.CATALOG_PICKER) {
			g.text(font, catalogBlocksOnly ? "Select Block" : "Select Item", modalX + 8, modalY + 8, StudioThemeRenderer.textPrimary());
		}

		// Bottom status toast
		if (!statusMessage.isEmpty() && System.currentTimeMillis() < statusExpiryMs) {
			int tw = font.width(statusMessage) + 18;
			int tx = (this.width - tw) / 2;
			int ty = this.height - 22;
			int border = statusError ? StudioThemeRenderer.dangerColor() : StudioThemeRenderer.borderBright();
			StudioThemeRenderer.drawPanel(g, tx, ty, tw, 17,
					StudioThemeRenderer.argb(230, StudioThemeRenderer.windowBg() & 0xFFFFFF), border);
			g.centeredText(font, statusMessage, tx + tw / 2, ty + 4,
					statusError ? StudioThemeRenderer.dangerColor() : StudioThemeRenderer.textPrimary());
		}
	}

	private boolean isOverAnyPanel(double mx, double my) {
		if (activeModal != ModalType.NONE) {
			return true;
		}
		if (mx >= toolbarX && mx <= toolbarX + toolbarW && my >= toolbarY && my <= toolbarY + TOOLBAR_H) return true;
		if (panelsVisible && !leftCollapsed && mx >= leftX && mx <= leftX + leftW && my >= leftY && my <= leftY + leftH) return true;
		if (panelsVisible && !rightCollapsed && mx >= rightX && mx <= rightX + rightW && my >= rightY && my <= rightY + rightH) return true;
		return false;
	}

	@Override
	public void mouseMoved(double mouseX, double mouseY) {
		super.mouseMoved(mouseX, mouseY);
		if (!isOverAnyPanel(mouseX, mouseY)) {
			GizmoController.get().updateHover(mouseX, mouseY, this.width, this.height);
		}
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (activeModal == ModalType.NONE && !isOverAnyPanel(event.x(), event.y())) {
			if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
				rightMouseRotating = true;
				return true;
			}
			if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
				GizmoController ctrl = GizmoController.get();
				if (ctrl.beginDrag(event.x(), event.y(), this.width, this.height)) {
					return true;
				}
				if (ctrl.pickInWorld(event.x(), event.y(), this.width, this.height)) {
					scheduleRebuild();
					return true;
				}
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
		if (rightMouseRotating && minecraft != null && minecraft.player != null) {
			minecraft.player.turn(dragX * 6.0, dragY * 6.0);
			return true;
		}
		if (GizmoController.get().isDragging()) {
			return GizmoController.get().updateDrag(event.x(), event.y(), this.width, this.height);
		}
		return super.mouseDragged(event, dragX, dragY);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (rightMouseRotating && event.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
			rightMouseRotating = false;
			return true;
		}
		if (GizmoController.get().isDragging()) {
			GizmoController.get().endDrag();
			scheduleRebuild();
			return true;
		}
		return super.mouseReleased(event);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int key = event.key();
		if (key == InputConstants.KEY_ESCAPE) {
			if (activeModal != ModalType.NONE) {
				activeModal = ModalType.NONE;
				scheduleRebuild();
				return true;
			}
			onClose();
			return true;
		}

		// Guard hotkeys when typing in any EditBox/StudioTextBox
		if (getFocused() instanceof EditBox) {
			return super.keyPressed(event);
		}

		ClientDisplayWorldManager mgr = ClientDisplayWorldManager.get();
		GizmoController ctrl = GizmoController.get();
		boolean hasCtrl = minecraft != null && minecraft.hasControlDown();
		boolean hasShift = minecraft != null && minecraft.hasShiftDown();

		if (hasCtrl && key == InputConstants.KEY_Z) {
			if (mgr.undo()) {
				showStatus("Undid last change", false);
				scheduleRebuild();
			}
			return true;
		}
		if (hasCtrl && key == InputConstants.KEY_Y) {
			if (mgr.redo()) {
				showStatus("Redid change", false);
				scheduleRebuild();
			}
			return true;
		}
		if (hasCtrl && key == InputConstants.KEY_D) {
			if (mgr.duplicateSelectedPart() != null) {
				showStatus("Duplicated part", false);
				scheduleRebuild();
			}
			return true;
		}

		return switch (key) {
			case InputConstants.KEY_G -> { ctrl.setMode(GizmoMode.TRANSLATE); scheduleRebuild(); yield true; }
			case InputConstants.KEY_R -> { ctrl.setMode(GizmoMode.ROTATE); scheduleRebuild(); yield true; }
			case InputConstants.KEY_S -> { ctrl.setMode(GizmoMode.SCALE); scheduleRebuild(); yield true; }
			case InputConstants.KEY_L -> { ctrl.setSpace(ctrl.getSpace().toggle()); scheduleRebuild(); yield true; }
			case InputConstants.KEY_TAB -> { mgr.setSelectionScope(mgr.getSelectionScope().next()); scheduleRebuild(); yield true; }
			case InputConstants.KEY_X -> { ctrl.setSnapEnabled(!ctrl.isSnapEnabled()); scheduleRebuild(); yield true; }
			case InputConstants.KEY_H -> { panelsVisible = !panelsVisible; scheduleRebuild(); yield true; }
			case InputConstants.KEY_DELETE -> {
				if (mgr.deleteSelectedPart()) { showStatus("Deleted part", false); scheduleRebuild(); }
				yield true;
			}
			case InputConstants.KEY_LEFT -> { ctrl.nudgeSelection(-1, 0, 0, hasShift); yield true; }
			case InputConstants.KEY_RIGHT -> { ctrl.nudgeSelection(1, 0, 0, hasShift); yield true; }
			case InputConstants.KEY_UP -> { ctrl.nudgeSelection(0, 0, -1, hasShift); yield true; }
			case InputConstants.KEY_DOWN -> { ctrl.nudgeSelection(0, 0, 1, hasShift); yield true; }
			case InputConstants.KEY_PAGEUP -> { ctrl.nudgeSelection(0, 1, 0, hasShift); yield true; }
			case InputConstants.KEY_PAGEDOWN -> { ctrl.nudgeSelection(0, -1, 0, hasShift); yield true; }
			default -> super.keyPressed(event);
		};
	}

	@Override
	public void onClose() {
		GizmoController.get().endDrag();
		ClientDisplayWorldManager.get().saveNow();
		super.onClose();
	}
}
