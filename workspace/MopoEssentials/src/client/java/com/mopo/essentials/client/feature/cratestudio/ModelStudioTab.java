package com.mopo.essentials.client.feature.cratestudio;

import com.mopo.essentials.client.feature.cratestudio.CrateStudioModels.ModelData;
import com.mopo.essentials.client.feature.cratestudio.CrateStudioModels.ModelPartData;
import com.mopo.fabriclib.client.config.StudioThemeConfig;
import com.mopo.fabriclib.client.gui.StudioTab;
import com.mopo.fabriclib.client.gui.StudioThemeRenderer;
import com.mopo.fabriclib.client.gui.widget.ItemCatalogGridWidget;
import com.mopo.fabriclib.client.gui.widget.StudioButton;
import com.mopo.fabriclib.client.gui.widget.StudioColorPicker;
import com.mopo.fabriclib.client.gui.widget.StudioListWidget;
import com.mopo.fabriclib.client.gui.widget.StudioSlider;
import com.mopo.fabriclib.client.gui.widget.StudioTextBox;
import com.mopo.fabriclib.client.gui.widget.StudioToggle;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;

/**
 * Full Blockbench-style Display Entity Model Studio featuring:
 * textured/shaded 3D viewport, click-to-select, draggable Move/Scale/Rotate gizmos,
 * grid snap, Undo/Redo, Outliner (Hide/Lock/Reorder/Dup/MirX), visual Block/Item picker,
 * Style & Glow color picker, and in-viewport animation preview.
 */
public class ModelStudioTab extends StudioTab {
	private static final List<String> PART_TYPES = List.of("BLOCK_DISPLAY", "ITEM_DISPLAY", "TEXT_DISPLAY");
	private static final List<String> BILLBOARDS = List.of("FIXED", "VERTICAL", "HORIZONTAL", "CENTER");
	private static final List<String> ITEM_TRANSFORMS = List.of("FIXED", "GROUND", "HEAD", "GUI", "NONE");
	private static final double[] SNAP_OPTIONS = {0.0625, 0.125, 0.25, 0.5, 0.0};
	private static final int MAX_UNDO = 40;

	private final CrateStudioState state;
	private final Runnable rebuild;
	private final Runnable onSaveToServer;
	private final BiConsumer<String, Boolean> status;
	private final Model3DPreviewCanvas viewport3D = new Model3DPreviewCanvas();

	private final Deque<List<ModelPartData>> undoStack = new ArrayDeque<>();
	private final Deque<List<ModelPartData>> redoStack = new ArrayDeque<>();
	private final List<StudioTextBox> textBoxes = new ArrayList<>();

	private int canvasX, canvasY, canvasW, canvasH;
	private boolean draggingOrbit = false;
	private boolean draggingPan = false;
	private String draggingGizmoAxis = null;
	private boolean pushedUndoForGizmo = false;

	// Visual Block/Item picker modal state
	private enum PickerTarget { PART, BASE_BLOCK }
	private boolean materialPickerOpen = false;
	private PickerTarget pickerTarget = PickerTarget.PART;
	private String materialSearch = "";
	private ItemCatalogGridWidget.Category pickerCategory = ItemCatalogGridWidget.Category.BLOCKS;
	private int modalX, modalY, modalW, modalH;
	private final CrateAssetPickerModal assetPicker = new CrateAssetPickerModal();

	public ModelStudioTab(CrateStudioState state, Runnable rebuild, Runnable onSaveToServer, BiConsumer<String, Boolean> status) {
		this.state = state;
		this.rebuild = rebuild;
		this.onSaveToServer = onSaveToServer;
		this.status = status;
	}

	public boolean isMaterialPickerOpen() {
		return materialPickerOpen;
	}

	public boolean isModalOpen() {
		return materialPickerOpen || assetPicker.isOpen();
	}

	@Override
	protected void build(Font font, WidgetAdder adder) {
		textBoxes.clear();
		ModelData m = state.activeModel;
		if (m.parts == null) m.parts = new ArrayList<>();
		if (state.selectedPartIndex >= m.parts.size()) {
			state.selectedPartIndex = Math.max(0, m.parts.size() - 1);
		}

		// Top Blockbench toolbar
		int tx = x + 4;
		int ty = y + 3;
		adder.add(new StudioButton(tx, ty, 38, 17, "Move", toolVariant("MOVE"), b -> setTool("MOVE")));
		tx += 40;
		adder.add(new StudioButton(tx, ty, 38, 17, "Scale", toolVariant("SCALE"), b -> setTool("SCALE")));
		tx += 40;
		adder.add(new StudioButton(tx, ty, 40, 17, "Rot", toolVariant("ROTATE"), b -> setTool("ROTATE")));
		tx += 44;

		String snapLabel = "Snap:" + formatSnap(state.gridSnap);
		adder.add(new StudioButton(tx, ty, 58, 17, snapLabel, StudioButton.Variant.CHIP, b -> cycleSnap()));
		tx += 61;

		adder.add(new StudioButton(tx, ty, 34, 17, "Undo", StudioButton.Variant.DEFAULT, b -> undo()));
		tx += 36;
		adder.add(new StudioButton(tx, ty, 34, 17, "Redo", StudioButton.Variant.DEFAULT, b -> redo()));
		tx += 38;

		adder.add(new StudioButton(tx, ty, 48, 17, state.animPreviewPlaying ? "■ Stop" : "▶ Anim",
				state.animPreviewPlaying ? StudioButton.Variant.DANGER : StudioButton.Variant.CHIP, b -> {
			state.animPreviewPlaying = !state.animPreviewPlaying;
			state.animPreviewTick = 0.0f;
			rebuild.run();
		}));

		// Right-aligned model controls on top toolbar
		int rxTop = x + width - 4;
		rxTop -= 42;
		adder.add(new StudioButton(rxTop, ty, 42, 17, "Save", StudioButton.Variant.PRIMARY, b -> {
			if (state.selectedCrate != null && !m.id.equals(state.selectedCrate.modelId)) {
				state.selectedCrate.modelId = m.id;
				state.markCrateDirty(state.selectedCrate);
			}
			onSaveToServer.run();
		}));
		rxTop -= 42;
		adder.add(new StudioButton(rxTop, ty, 40, 17, "World", StudioButton.Variant.DEFAULT, b -> {
			if (state.dirtyModels.contains(CrateStudioState.key(m.id))) {
				status.accept("Save to server first to preview changes in world.", true);
				return;
			}
			if (!CrateStudioBridgeClient.previewModel(m.id)) {
				status.accept("Connect bridge for world preview.", true);
			}
		}));
		if (state.selectedCrate != null) {
			boolean applied = CrateStudioState.key(state.selectedCrate.modelId).equals(CrateStudioState.key(m.id));
			rxTop -= 48;
			adder.add(new StudioButton(rxTop, ty, 46, 17, applied ? "✓Used" : "Apply",
					applied ? StudioButton.Variant.CHIP : StudioButton.Variant.DEFAULT, b -> {
				state.selectedCrate.modelId = m.id;
				state.markCrateDirty(state.selectedCrate);
				status.accept("Applied model \"" + m.id + "\" to crate \"" + state.selectedCrate.id + "\".", false);
				rebuild.run();
			}).setTooltipText("Assign this model to the selected crate"));
		}
		rxTop -= 36;
		adder.add(new StudioButton(rxTop, ty, 34, 17, "+New", StudioButton.Variant.DEFAULT, b -> createNewModel()));
		rxTop -= 36;
		adder.add(new StudioButton(rxTop, ty, 34, 17, "Dup", StudioButton.Variant.DEFAULT, b -> cloneActiveModel())
				.setTooltipText("Clone current model as a new custom model"));
		rxTop -= 104;
		adder.add(new StudioButton(rxTop, ty, 102, 17, "Model: " + truncate(m.id, 10) + " ▾", StudioButton.Variant.CHIP, b -> openModelPicker()));

		// Panel dimensions
		int bodyY = y + 24;
		int bodyH = Math.max(120, height - 28);
		int leftW = Math.clamp(width / 4, 128, 162);
		int rightW = Math.clamp(width / 3, 168, 214);
		int lx = x + 4;
		int rx = x + width - rightW - 4;

		canvasX = lx + leftW + 6;
		canvasW = Math.max(100, rx - canvasX - 6);
		// Leave a clean 19px strip above the 3D canvas for camera preset buttons
		int camY = bodyY;
		int cxBtn = canvasX;
		adder.add(new StudioButton(cxBtn, camY, 30, 16, "Iso", StudioButton.Variant.CHIP, b -> setCamera(38f, 22f, 56f)));
		cxBtn += 32;
		adder.add(new StudioButton(cxBtn, camY, 38, 16, "Front", StudioButton.Variant.CHIP, b -> setCamera(0f, 4f, 56f)));
		cxBtn += 40;
		adder.add(new StudioButton(cxBtn, camY, 34, 16, "Side", StudioButton.Variant.CHIP, b -> setCamera(90f, 4f, 56f)));
		cxBtn += 36;
		adder.add(new StudioButton(cxBtn, camY, 30, 16, "Top", StudioButton.Variant.CHIP, b -> setCamera(0f, 82f, 56f)));
		cxBtn += 32;
		adder.add(new StudioButton(cxBtn, camY, 40, 16, "Reset", StudioButton.Variant.DEFAULT, b -> setCamera(38f, 22f, 56f)));

		canvasY = bodyY + 19;
		canvasH = Math.max(80, bodyH - 19);

		// Left panel: Model ID + Singular Base Block + Outliner
		int modelRowY = bodyY;
		StudioTextBox modelIdBox = new StudioTextBox(font, lx, modelRowY, leftW, 16, "Model ID");
		modelIdBox.setValue(m.id == null ? "" : m.id);
		modelIdBox.setResponder(v -> {
			String next = v.trim();
			if (!next.isEmpty() && !next.equals(m.id)) {
				String oldId = m.id;
				m.id = next;
				state.renameModel(oldId, m);
			}
		});
		textBoxes.add(modelIdBox);
		adder.add(modelIdBox);

		int baseRowY = modelRowY + 18;
		int halfL = (leftW - 2) / 2;
		adder.add(new StudioToggle(lx, baseRowY, m.baseBlockEnabled ? halfL : leftW, 16, "Base Blk", m.baseBlockEnabled, v -> {
			if (m.baseBlockEnabled != v) {
				m.baseBlockEnabled = v;
				if (m.baseBlockMaterial == null || m.baseBlockMaterial.isBlank()) {
					m.baseBlockMaterial = "CHEST";
				}
				state.markModelDirty(m);
				rebuild.run();
			}
		}));
		if (m.baseBlockEnabled) {
			adder.add(new StudioToggle(lx + halfL + 2, baseRowY, leftW - halfL - 2, 16, "Anim Blk", m.animateBaseBlock, v -> {
				if (m.animateBaseBlock != v) {
					m.animateBaseBlock = v;
					state.markModelDirty(m);
				}
			}));
			int blkBtnY = baseRowY + 18;
			String blkMat = (m.baseBlockMaterial == null || m.baseBlockMaterial.isBlank()) ? "CHEST" : m.baseBlockMaterial;
			adder.add(new StudioButton(lx, blkBtnY, leftW, 16, "Blk: " + truncate(blkMat, 16) + " ▾", StudioButton.Variant.CHIP, b -> {
				pickerTarget = PickerTarget.BASE_BLOCK;
				pickerCategory = ItemCatalogGridWidget.Category.BLOCKS;
				materialSearch = "";
				materialPickerOpen = true;
				rebuild.run();
			}));
			baseRowY = blkBtnY + 18;
		} else {
			baseRowY += 18;
		}

		int row1Y = baseRowY + 2;
		int b3 = (leftW - 4) / 3;
		adder.add(new StudioButton(lx, row1Y, b3, 16, "+Blk", StudioButton.Variant.PRIMARY, b -> addPart("BLOCK_DISPLAY")));
		adder.add(new StudioButton(lx + b3 + 2, row1Y, b3, 16, "+Itm", StudioButton.Variant.DEFAULT, b -> addPart("ITEM_DISPLAY")));
		adder.add(new StudioButton(lx + (b3 + 2) * 2, row1Y, leftW - (b3 + 2) * 2, 16, "+Txt", StudioButton.Variant.DEFAULT, b -> addPart("TEXT_DISPLAY")));

		int row2Y = row1Y + 18;
		adder.add(new StudioButton(lx, row2Y, b3, 16, "Dup", StudioButton.Variant.DEFAULT, b -> duplicateSelected()));
		adder.add(new StudioButton(lx + b3 + 2, row2Y, b3, 16, "MirX", StudioButton.Variant.DEFAULT, b -> mirrorSelectedX()));
		adder.add(new StudioButton(lx + (b3 + 2) * 2, row2Y, leftW - (b3 + 2) * 2, 16, "Del", StudioButton.Variant.DANGER, b -> deleteSelected()));

		int listY = row2Y + 20;
		int listH = Math.max(40, (bodyY + bodyH) - listY - 20);
		StudioListWidget<Integer> partList = new StudioListWidget<>(lx, listY, leftW, listH, 22, e -> {
			if (e.data() != null) {
				state.selectedPartIndex = e.data();
				rebuild.run();
			}
		});
		List<StudioListWidget.Entry<Integer>> entries = new ArrayList<>();
		int accent = StudioThemeConfig.get().getAccentRgb(0.5f);
		for (int i = 0; i < m.parts.size(); i++) {
			ModelPartData p = m.parts.get(i);
			String tag = "ITEM_DISPLAY".equalsIgnoreCase(p.type) ? "[I] "
					: ("TEXT_DISPLAY".equalsIgnoreCase(p.type) ? "[T] " : "[B] ");
			String flags = "";
			if (state.hiddenPartIds.contains(CrateStudioState.key(p.id))) flags += " [H]";
			if (state.lockedPartIds.contains(CrateStudioState.key(p.id))) flags += " [L]";
			entries.add(new StudioListWidget.Entry<>(i, Component.literal(tag + p.id + flags), p.material, accent, i == state.selectedPartIndex));
		}
		partList.setEntries(entries);
		adder.add(partList);

		// Outliner bottom actions: Hide, Lock, Up, Down
		int outBotY = listY + listH + 3;
		int w4 = (leftW - 6) / 4;
		adder.add(new StudioButton(lx, outBotY, w4 + 6, 16, "Hide", StudioButton.Variant.CHIP, b -> toggleHideSelected()));
		adder.add(new StudioButton(lx + w4 + 8, outBotY, w4 + 6, 16, "Lock", StudioButton.Variant.CHIP, b -> toggleLockSelected()));
		adder.add(new StudioButton(lx + (w4 + 8) * 2, outBotY, 22, 16, "▲", StudioButton.Variant.DEFAULT, b -> moveSelected(-1)));
		adder.add(new StudioButton(lx + (w4 + 8) * 2 + 24, outBotY, 22, 16, "▼", StudioButton.Variant.DEFAULT, b -> moveSelected(1)));

		// Right panel: Inspector (Transform | Style & Glow)
		int subW = (rightW - 4) / 2;
		adder.add(new StudioButton(rx, bodyY, subW, 17, "Transform",
				"TRANSFORM".equals(state.inspectorSubTab) ? StudioButton.Variant.PRIMARY : StudioButton.Variant.CHIP, b -> {
			state.inspectorSubTab = "TRANSFORM";
			rebuild.run();
		}));
		adder.add(new StudioButton(rx + subW + 4, bodyY, rightW - subW - 4, 17, "Style & Glow",
				"STYLE".equals(state.inspectorSubTab) ? StudioButton.Variant.PRIMARY : StudioButton.Variant.CHIP, b -> {
			state.inspectorSubTab = "STYLE";
			rebuild.run();
		}));

		if (state.selectedPartIndex >= 0 && state.selectedPartIndex < m.parts.size()) {
			ModelPartData p = m.parts.get(state.selectedPartIndex);
			int ry = bodyY + 21;
			if ("STYLE".equals(state.inspectorSubTab)) {
				buildStyleInspector(font, adder, m, p, rx, ry, rightW);
			} else {
				buildTransformInspector(font, adder, m, p, rx, ry, rightW);
			}
		}

		// Visual Block/Item Picker Modal overlay
		if (materialPickerOpen && (pickerTarget == PickerTarget.BASE_BLOCK
				|| (state.selectedPartIndex >= 0 && state.selectedPartIndex < m.parts.size()))) {
			ModelPartData p = pickerTarget == PickerTarget.PART ? m.parts.get(state.selectedPartIndex) : null;
			modalW = Math.min(340, width - 40);
			modalH = Math.min(270, height - 30);
			modalX = x + (width - modalW) / 2;
			modalY = y + (height - modalH) / 2;

			String title = pickerTarget == PickerTarget.BASE_BLOCK ? "Select Base Block" : "Select Block / Item Material";
			adder.add(new CrateAssetPickerModal.BackdropWidget(x, y, width, height, modalX, modalY, modalW, modalH, title, ""));

			ItemCatalogGridWidget grid = new ItemCatalogGridWidget(modalX + 8, modalY + 46, modalW - 16, modalH - 54, item -> {
				applyPickedItem(m, p, item);
			});
			grid.setFilter(pickerCategory, materialSearch);

			StudioTextBox searchBox = new StudioTextBox(font, modalX + 8, modalY + 24, modalW - 144, 16, "Search blocks/items...");
			searchBox.setValue(materialSearch);
			searchBox.setResponder(v -> {
				materialSearch = v == null ? "" : v;
				grid.setFilter(pickerCategory, materialSearch);
			});
			textBoxes.add(searchBox);
			adder.add(searchBox);

			if (pickerTarget == PickerTarget.PART) {
				adder.add(new StudioButton(modalX + modalW - 132, modalY + 24, 62, 16,
						pickerCategory == ItemCatalogGridWidget.Category.BLOCKS ? "Blocks" : "All Items",
						StudioButton.Variant.CHIP, b -> {
					pickerCategory = (pickerCategory == ItemCatalogGridWidget.Category.BLOCKS)
							? ItemCatalogGridWidget.Category.ALL
							: ItemCatalogGridWidget.Category.BLOCKS;
					rebuild.run();
				}));
			}

			adder.add(new StudioButton(modalX + modalW - 64, modalY + 24, 56, 16, "Close", StudioButton.Variant.DANGER, b -> {
				materialPickerOpen = false;
				pickerTarget = PickerTarget.PART;
				rebuild.run();
			}));

			adder.add(grid);
		}

		if (assetPicker.isOpen()) {
			assetPicker.build(font, adder, x, y, width, height, state, textBoxes);
		}
	}

	private void buildTransformInspector(Font font, WidgetAdder adder, ModelData m, ModelPartData p, int rx, int ry, int rw) {
		StudioTextBox idBox = new StudioTextBox(font, rx, ry, rw, 16, "Part ID");
		idBox.setValue(p.id);
		idBox.setResponder(v -> {
			String next = v.trim();
			if (!next.isEmpty() && !next.equals(p.id)) {
				String oldKey = CrateStudioState.key(p.id);
				String newKey = CrateStudioState.key(next);
				if (state.hiddenPartIds.remove(oldKey)) state.hiddenPartIds.add(newKey);
				if (state.lockedPartIds.remove(oldKey)) state.lockedPartIds.add(newKey);
				p.id = next;
				state.markModelDirty(m);
			}
		});
		textBoxes.add(idBox);
		adder.add(idBox);
		ry += 19;

		adder.add(new StudioButton(rx, ry, rw, 16, "Type: " + p.type, StudioButton.Variant.CHIP, b -> {
			pushUndo();
			int idx = PART_TYPES.indexOf(p.type);
			p.type = PART_TYPES.get((idx + 1) % PART_TYPES.size());
			state.markModelDirty(m);
			rebuild.run();
		}));
		ry += 19;

		if ("TEXT_DISPLAY".equalsIgnoreCase(p.type)) {
			StudioTextBox txtBox = new StudioTextBox(font, rx, ry, rw, 16, "Display Text");
			txtBox.setValue(p.text == null ? "" : p.text);
			txtBox.setResponder(v -> {
				String prev = p.text == null ? "" : p.text;
				if (!v.equals(prev)) {
					p.text = v;
					state.markModelDirty(m);
				}
			});
			textBoxes.add(txtBox);
			adder.add(txtBox);
		} else {
			String label = ("ITEM_DISPLAY".equalsIgnoreCase(p.type) ? "Item: " : "Block: ") + truncate(p.material, 15) + " [Pick]";
			adder.add(new StudioButton(rx, ry, rw, 17, label, StudioButton.Variant.PRIMARY, b -> {
				pickerCategory = "ITEM_DISPLAY".equalsIgnoreCase(p.type)
						? ItemCatalogGridWidget.Category.ALL
						: ItemCatalogGridWidget.Category.BLOCKS;
				materialPickerOpen = true;
				rebuild.run();
			}));
		}
		ry += 22;

		double step = state.gridSnap > 0.0 ? state.gridSnap : 0.02;
		// Position sliders
		adder.add(new StudioSlider(rx, ry, rw, 15, "X: ", -3.0, 3.0, p.x, step, false, v -> {
			if (Double.compare(p.x, v) != 0) { p.x = v; state.markModelDirty(m); }
		}));
		ry += 17;
		adder.add(new StudioSlider(rx, ry, rw, 15, "Y: ", -1.0, 4.0, p.y, step, false, v -> {
			if (Double.compare(p.y, v) != 0) { p.y = v; state.markModelDirty(m); }
		}));
		ry += 17;
		adder.add(new StudioSlider(rx, ry, rw, 15, "Z: ", -3.0, 3.0, p.z, step, false, v -> {
			if (Double.compare(p.z, v) != 0) { p.z = v; state.markModelDirty(m); }
		}));
		ry += 20;

		// Scale sliders
		adder.add(new StudioSlider(rx, ry, rw, 15, "SX: ", 0.05, 3.5, p.scaleX, step, false, v -> {
			if (Double.compare(p.scaleX, v) != 0) { p.scaleX = v; state.markModelDirty(m); }
		}));
		ry += 17;
		adder.add(new StudioSlider(rx, ry, rw, 15, "SY: ", 0.05, 3.5, p.scaleY, step, false, v -> {
			if (Double.compare(p.scaleY, v) != 0) { p.scaleY = v; state.markModelDirty(m); }
		}));
		ry += 17;
		adder.add(new StudioSlider(rx, ry, rw, 15, "SZ: ", 0.05, 3.5, p.scaleZ, step, false, v -> {
			if (Double.compare(p.scaleZ, v) != 0) { p.scaleZ = v; state.markModelDirty(m); }
		}));
		ry += 20;

		// Full XYZ Rotation sliders
		adder.add(new StudioSlider(rx, ry, rw, 15, "RX: ", -180, 180, p.rotX, 1, false, v -> {
			if (Double.compare(p.rotX, v) != 0) { p.rotX = v; state.markModelDirty(m); }
		}));
		ry += 17;
		adder.add(new StudioSlider(rx, ry, rw, 15, "RY: ", -180, 180, p.rotY, 1, false, v -> {
			if (Double.compare(p.rotY, v) != 0) { p.rotY = v; state.markModelDirty(m); }
		}));
		ry += 17;
		adder.add(new StudioSlider(rx, ry, rw, 15, "RZ: ", -180, 180, p.rotZ, 1, false, v -> {
			if (Double.compare(p.rotZ, v) != 0) { p.rotZ = v; state.markModelDirty(m); }
		}));
	}

	private void buildStyleInspector(Font font, WidgetAdder adder, ModelData m, ModelPartData p, int rx, int ry, int rw) {
		StudioTextBox nameBox = new StudioTextBox(font, rx, ry, rw, 16, "Part Name");
		nameBox.setValue(p.name == null ? p.id : p.name);
		nameBox.setResponder(v -> {
			String prev = p.name == null ? "" : p.name;
			if (!v.equals(prev)) {
				p.name = v;
				state.markModelDirty(m);
			}
		});
		textBoxes.add(nameBox);
		adder.add(nameBox);
		ry += 19;

		adder.add(new StudioButton(rx, ry, rw, 16, "Billboard: " + p.billboard, StudioButton.Variant.CHIP, b -> {
			int idx = BILLBOARDS.indexOf(p.billboard);
			p.billboard = BILLBOARDS.get((idx + 1) % BILLBOARDS.size());
			state.markModelDirty(m);
			rebuild.run();
		}));
		ry += 19;

		if ("ITEM_DISPLAY".equalsIgnoreCase(p.type)) {
			adder.add(new StudioButton(rx, ry, rw, 16, "ItemMode: " + p.itemDisplayTransform, StudioButton.Variant.CHIP, b -> {
				int idx = ITEM_TRANSFORMS.indexOf(p.itemDisplayTransform);
				p.itemDisplayTransform = ITEM_TRANSFORMS.get((idx + 1) % ITEM_TRANSFORMS.size());
				state.markModelDirty(m);
				rebuild.run();
			}));
			ry += 19;
		}

		adder.add(new StudioToggle(rx, ry, rw, 16, "Glowing Outline", p.glowing, v -> {
			if (p.glowing != v) {
				p.glowing = v;
				state.markModelDirty(m);
			}
		}));
		ry += 19;

		int initRgb = parseHexRgb(p.glowColorHex, 0xFFD166);
		StudioColorPicker picker = new StudioColorPicker(rx, ry, rw, 108, initRgb, rgb -> {
			String hex = String.format(Locale.US, "#%06X", rgb & 0xFFFFFF);
			if (!hex.equalsIgnoreCase(p.glowColorHex)) {
				p.glowColorHex = hex;
				state.markModelDirty(m);
			}
		});
		adder.add(picker);
		ry += 112;

		StudioTextBox hexBox = new StudioTextBox(font, rx, ry, rw, 16, "#FFD166");
		hexBox.setValue(p.glowColorHex == null ? "#FFD166" : p.glowColorHex);
		hexBox.setResponder(v -> {
			String next = v.trim();
			if (!next.equals(p.glowColorHex)) {
				p.glowColorHex = next;
				state.markModelDirty(m);
			}
		});
		textBoxes.add(hexBox);
		adder.add(hexBox);
		ry += 19;

		adder.add(new StudioSlider(rx, ry, rw, 15, "Light: ", 0, 15, p.brightnessBlock, 1, true, v -> {
			int lv = (int) Math.round(v);
			if (p.brightnessBlock != lv || p.brightnessSky != lv) {
				p.brightnessBlock = lv;
				p.brightnessSky = lv;
				state.markModelDirty(m);
			}
		}));
		ry += 17;
		adder.add(new StudioSlider(rx, ry, rw, 15, "Interp (t): ", 0, 20, p.interpolationDuration, 1, true, v -> {
			int iv = (int) Math.round(v);
			if (p.interpolationDuration != iv) {
				p.interpolationDuration = iv;
				state.markModelDirty(m);
			}
		}));
	}

	private void applyPickedItem(ModelData m, ModelPartData p, Item item) {
		if (item == null) return;
		String key = BuiltInRegistries.ITEM.getKey(item).getPath().toUpperCase(Locale.ROOT);
		if (pickerTarget == PickerTarget.BASE_BLOCK) {
			m.baseBlockMaterial = key;
			materialPickerOpen = false;
			pickerTarget = PickerTarget.PART;
			state.markModelDirty(m);
			rebuild.run();
			status.accept("Set base block to " + key, false);
			return;
		}
		if (p == null) return;
		pushUndo();
		p.material = key;
		materialPickerOpen = false;
		state.markModelDirty(m);
		rebuild.run();
		status.accept("Set material to " + key, false);
	}

	private void setTool(String tool) {
		state.gizmoTool = tool;
		rebuild.run();
	}

	private StudioButton.Variant toolVariant(String tool) {
		return tool.equalsIgnoreCase(state.gizmoTool) ? StudioButton.Variant.PRIMARY : StudioButton.Variant.CHIP;
	}

	private void cycleSnap() {
		int next = 0;
		for (int i = 0; i < SNAP_OPTIONS.length; i++) {
			if (Math.abs(SNAP_OPTIONS[i] - state.gridSnap) < 0.001) {
				next = (i + 1) % SNAP_OPTIONS.length;
				break;
			}
		}
		state.gridSnap = SNAP_OPTIONS[next];
		rebuild.run();
	}

	private void setCamera(float yaw, float pitch, float zoom) {
		state.previewYaw = yaw;
		state.previewPitch = pitch;
		state.previewZoom = zoom;
		state.previewPanX = 0f;
		state.previewPanY = 0f;
	}

	private void pushUndo() {
		undoStack.push(cloneParts(state.activeModel.parts));
		while (undoStack.size() > MAX_UNDO) undoStack.removeLast();
		redoStack.clear();
	}

	private void undo() {
		if (undoStack.isEmpty()) {
			status.accept("Nothing to undo.", true);
			return;
		}
		redoStack.push(cloneParts(state.activeModel.parts));
		state.activeModel.parts = undoStack.pop();
		state.selectedPartIndex = Math.clamp(state.selectedPartIndex, 0, Math.max(0, state.activeModel.parts.size() - 1));
		state.markModelDirty(state.activeModel);
		rebuild.run();
		status.accept("Undo applied.", false);
	}

	private void redo() {
		if (redoStack.isEmpty()) {
			status.accept("Nothing to redo.", true);
			return;
		}
		undoStack.push(cloneParts(state.activeModel.parts));
		state.activeModel.parts = redoStack.pop();
		state.selectedPartIndex = Math.clamp(state.selectedPartIndex, 0, Math.max(0, state.activeModel.parts.size() - 1));
		state.markModelDirty(state.activeModel);
		rebuild.run();
		status.accept("Redo applied.", false);
	}

	private void addPart(String type) {
		pushUndo();
		ModelData m = state.activeModel;
		ModelPartData p = new ModelPartData();
		p.id = uniqueId(m, "ITEM_DISPLAY".equals(type) ? "gem_" : ("TEXT_DISPLAY".equals(type) ? "label_" : "part_"));
		p.name = p.id;
		p.type = type;
		p.material = "ITEM_DISPLAY".equals(type) ? "NETHER_STAR" : "GOLD_BLOCK";
		p.text = "TEXT_DISPLAY".equals(type) ? "Crate" : "";
		if (m.baseBlockEnabled) {
			p.y = "ITEM_DISPLAY".equals(type) ? 1.45 : ("TEXT_DISPLAY".equals(type) ? 1.5 : 1.0);
			p.scaleX = "ITEM_DISPLAY".equals(type) ? 0.45 : 0.5;
			p.scaleY = "ITEM_DISPLAY".equals(type) ? 0.45 : 0.5;
			p.scaleZ = "ITEM_DISPLAY".equals(type) ? 0.45 : 0.5;
		} else {
			p.y = "ITEM_DISPLAY".equals(type) ? 1.4 : 0.25;
			p.scaleX = "ITEM_DISPLAY".equals(type) ? 0.5 : 0.6;
			p.scaleY = "ITEM_DISPLAY".equals(type) ? 0.5 : 0.6;
			p.scaleZ = "ITEM_DISPLAY".equals(type) ? 0.5 : 0.6;
		}
		m.parts.add(p);
		state.selectedPartIndex = m.parts.size() - 1;
		state.markModelDirty(m);
		rebuild.run();
	}

	private void duplicateSelected() {
		ModelData m = state.activeModel;
		if (state.selectedPartIndex < 0 || state.selectedPartIndex >= m.parts.size()) return;
		pushUndo();
		ModelPartData copy = m.parts.get(state.selectedPartIndex).copy();
		copy.id = uniqueId(m, m.parts.get(state.selectedPartIndex).id + "_copy");
		m.parts.add(copy);
		state.selectedPartIndex = m.parts.size() - 1;
		state.markModelDirty(m);
		rebuild.run();
	}

	private void mirrorSelectedX() {
		ModelData m = state.activeModel;
		if (state.selectedPartIndex < 0 || state.selectedPartIndex >= m.parts.size()) return;
		pushUndo();
		ModelPartData src = m.parts.get(state.selectedPartIndex);
		ModelPartData copy = src.copy();
		copy.id = uniqueId(m, src.id + "_mir");
		copy.x = -src.x;
		copy.y = src.y;
		copy.z = src.z;
		copy.rotY = -src.rotY;
		copy.rotZ = -src.rotZ;
		m.parts.add(copy);
		state.selectedPartIndex = m.parts.size() - 1;
		state.markModelDirty(m);
		rebuild.run();
		status.accept("Mirrored part across X axis.", false);
	}

	private void deleteSelected() {
		ModelData m = state.activeModel;
		if (state.selectedPartIndex < 0 || state.selectedPartIndex >= m.parts.size()) return;
		pushUndo();
		ModelPartData rem = m.parts.remove(state.selectedPartIndex);
		state.hiddenPartIds.remove(CrateStudioState.key(rem.id));
		state.lockedPartIds.remove(CrateStudioState.key(rem.id));
		state.selectedPartIndex = Math.max(0, state.selectedPartIndex - 1);
		state.markModelDirty(m);
		rebuild.run();
	}

	private void toggleHideSelected() {
		ModelData m = state.activeModel;
		if (state.selectedPartIndex < 0 || state.selectedPartIndex >= m.parts.size()) return;
		String k = CrateStudioState.key(m.parts.get(state.selectedPartIndex).id);
		if (!state.hiddenPartIds.add(k)) state.hiddenPartIds.remove(k);
		rebuild.run();
	}

	private void toggleLockSelected() {
		ModelData m = state.activeModel;
		if (state.selectedPartIndex < 0 || state.selectedPartIndex >= m.parts.size()) return;
		String k = CrateStudioState.key(m.parts.get(state.selectedPartIndex).id);
		if (!state.lockedPartIds.add(k)) state.lockedPartIds.remove(k);
		rebuild.run();
	}

	private void moveSelected(int delta) {
		ModelData m = state.activeModel;
		int idx = state.selectedPartIndex;
		int target = idx + delta;
		if (idx < 0 || target < 0 || target >= m.parts.size()) return;
		pushUndo();
		ModelPartData p = m.parts.remove(idx);
		m.parts.add(target, p);
		state.selectedPartIndex = target;
		state.markModelDirty(m);
		rebuild.run();
	}

	private void createNewModel() {
		ModelData m = new ModelData();
		m.id = state.uniqueAssetId("custom_model", state.allModelKeys());
		m.name = m.id;
		m.description = "Custom BlockDisplay crate model";
		ModelPartData base = new ModelPartData();
		base.id = "base_plinth";
		base.name = "Base";
		base.type = "BLOCK_DISPLAY";
		base.material = "POLISHED_BLACKSTONE_BRICKS";
		base.scaleX = 1.2;
		base.scaleY = 0.2;
		base.scaleZ = 1.2;
		m.parts.add(base);
		state.activeModel = m;
		state.selectedPartIndex = 0;
		state.markModelDirty(m);
		undoStack.clear();
		redoStack.clear();
		rebuild.run();
		status.accept("Created new model: " + m.id, false);
	}

	private void cloneActiveModel() {
		String newId = state.uniqueAssetId(state.activeModel.id + "_copy", state.allModelKeys());
		ModelData copy = CrateStudioState.cloneModel(state.activeModel, newId);
		state.activeModel = copy;
		state.selectedPartIndex = 0;
		state.markModelDirty(copy);
		undoStack.clear();
		redoStack.clear();
		rebuild.run();
		status.accept("Cloned model to: " + copy.id, false);
	}

	private void openModelPicker() {
		assetPicker.open(CrateAssetPickerModal.Kind.MODEL, "Select or Manage Models", state.activeModel.id,
				new CrateAssetPickerModal.Callbacks(
						id -> {
							ModelData cached = state.modelsById.get(CrateStudioState.key(id));
							if (cached != null) {
								state.activeModel = cached;
								state.selectedPartIndex = 0;
								undoStack.clear();
								redoStack.clear();
								rebuild.run();
								status.accept("Opened model: " + id, false);
								return;
							}
							if (CrateStudioBridgeClient.isConnected()) {
								CrateStudioBridgeClient.requestModel(id);
								status.accept("Loading model: " + id, false);
							}
							rebuild.run();
						},
						this::createNewModel,
						id -> {
							ModelData src = state.modelsById.get(CrateStudioState.key(id));
							if (src == null) {
								status.accept("Open model first to clone it.", true);
								return;
							}
							String newId = state.uniqueAssetId(id + "_copy", state.allModelKeys());
							ModelData copy = CrateStudioState.cloneModel(src, newId);
							state.activeModel = copy;
							state.selectedPartIndex = 0;
							state.markModelDirty(copy);
							undoStack.clear();
							redoStack.clear();
							rebuild.run();
							status.accept("Cloned model to: " + copy.id, false);
						},
						id -> {
							state.markModelDeleted(id);
							status.accept("Marked model \"" + id + "\" for deletion.", false);
						},
						rebuild
				));
		rebuild.run();
	}

	@Override
	public void tick() {
		if (state.animPreviewPlaying) {
			int dur = Math.max(10, state.activeAnimation.durationTicks);
			state.animPreviewTick = (state.animPreviewTick + 1.0f) % dur;
		}
	}

	@Override
	public void renderOverlay(GuiGraphicsExtractor g, Font font, int mouseX, int mouseY) {
		if (isModalOpen()) return;
		viewport3D.render(g, font, canvasX, canvasY, canvasW, canvasH, state, mouseX, mouseY);
	}

	@Override
	public boolean onMouseClickedOverlay(MouseButtonEvent event, boolean doubleClick) {
		// Let modal child widgets handle clicks first when picker modal is open
		if (isModalOpen()) {
			return false;
		}
		double mx = event.x();
		double my = event.y();
		if (mx < canvasX || mx > canvasX + canvasW || my < canvasY || my > canvasY + canvasH) {
			return false;
		}
		int btn = event.button();
		// Right-click always orbits; Middle-click or Shift+Drag always pans
		if (btn == 1) {
			draggingOrbit = true;
			return true;
		}
		if (btn == 2 || event.hasShiftDown()) {
			draggingPan = true;
			return true;
		}
		// Left-click: try 3D gizmo handle first, then 3D part pick, else orbit
		if (!state.animPreviewPlaying && state.selectedPartIndex >= 0 && state.selectedPartIndex < state.activeModel.parts.size()) {
			ModelPartData sel = state.activeModel.parts.get(state.selectedPartIndex);
			if (!state.lockedPartIds.contains(CrateStudioState.key(sel.id))) {
				String axis = viewport3D.hitTestGizmo(mx, my);
				if (axis != null) {
					draggingGizmoAxis = axis;
					pushedUndoForGizmo = false;
					viewport3D.setActiveGizmoAxis(axis, axis);
					return true;
				}
			}
		}
		int hitIdx = viewport3D.hitTestPart(mx, my);
		if (hitIdx >= 0 && hitIdx < state.activeModel.parts.size()) {
			state.selectedPartIndex = hitIdx;
			rebuild.run();
			return true;
		}
		draggingOrbit = true;
		return true;
	}

	@Override
	public boolean onMouseDragged(MouseButtonEvent event, double dragX, double dragY) {
		if (isModalOpen()) return false;
		if (draggingGizmoAxis != null && state.selectedPartIndex >= 0 && state.selectedPartIndex < state.activeModel.parts.size()) {
			ModelPartData part = state.activeModel.parts.get(state.selectedPartIndex);
			if (!pushedUndoForGizmo) {
				pushUndo();
				pushedUndoForGizmo = true;
			}
			String badge = viewport3D.applyGizmoDrag(part, state.gizmoTool, draggingGizmoAxis,
					dragX, dragY, event.hasShiftDown(), state.gridSnap);
			viewport3D.setActiveGizmoAxis(draggingGizmoAxis, badge);
			state.markModelDirty(state.activeModel);
			return true;
		}
		if (draggingPan) {
			state.previewPanX += (float) dragX;
			state.previewPanY += (float) dragY;
			return true;
		}
		if (draggingOrbit) {
			state.previewYaw = (state.previewYaw + (float) dragX * 1.1f) % 360f;
			state.previewPitch = Math.clamp(state.previewPitch + (float) dragY * 0.8f, -65f, 88f);
			return true;
		}
		return false;
	}

	@Override
	public boolean onMouseReleased(MouseButtonEvent event) {
		boolean hadGizmo = draggingGizmoAxis != null;
		draggingOrbit = false;
		draggingPan = false;
		draggingGizmoAxis = null;
		pushedUndoForGizmo = false;
		viewport3D.setActiveGizmoAxis(null, null);
		if (hadGizmo) {
			rebuild.run();
		}
		return false;
	}

	public boolean onMouseScrolled(double mx, double my, double scrollY) {
		if (isModalOpen()) return false;
		if (mx >= canvasX && mx <= canvasX + canvasW && my >= canvasY && my <= canvasY + canvasH) {
			state.previewZoom = Math.clamp(state.previewZoom + (float) scrollY * 6f, 22f, 160f);
			return true;
		}
		return false;
	}

	@Override
	public boolean onKeyPressed(KeyEvent event) {
		int key = event.key();
		if (materialPickerOpen) {
			if (key == InputConstants.KEY_ESCAPE) {
				materialPickerOpen = false;
				rebuild.run();
				return true;
			}
			return false;
		}
		for (StudioTextBox tb : textBoxes) {
			if (tb.isFocused()) return false;
		}
		if (event.hasControlDown()) {
			if (key == InputConstants.KEY_Z) {
				if (event.hasShiftDown()) redo();
				else undo();
				return true;
			}
			if (key == InputConstants.KEY_Y) {
				redo();
				return true;
			}
			if (key == InputConstants.KEY_D) {
				duplicateSelected();
				return true;
			}
		}
		if (key == InputConstants.KEY_V) { setTool("MOVE"); return true; }
		if (key == InputConstants.KEY_S) { setTool("SCALE"); return true; }
		if (key == InputConstants.KEY_R) { setTool("ROTATE"); return true; }
		if (key == InputConstants.KEY_H) { toggleHideSelected(); return true; }
		if (key == InputConstants.KEY_SPACE) {
			state.animPreviewPlaying = !state.animPreviewPlaying;
			state.animPreviewTick = 0.0f;
			rebuild.run();
			return true;
		}
		if (key == InputConstants.KEY_DELETE) {
			deleteSelected();
			return true;
		}
		return false;
	}

	private static List<ModelPartData> cloneParts(List<ModelPartData> src) {
		List<ModelPartData> copy = new ArrayList<>(src.size());
		for (ModelPartData p : src) {
			ModelPartData c = p.copy();
			c.id = p.id;
			c.name = p.name;
			c.y = p.y;
			copy.add(c);
		}
		return copy;
	}

	private static String uniqueId(ModelData m, String base) {
		String clean = base.replaceAll("_copy+$", "");
		int i = 1;
		while (true) {
			String cand = clean + i;
			boolean exists = false;
			for (ModelPartData p : m.parts) {
				if (cand.equalsIgnoreCase(p.id)) {
					exists = true;
					break;
				}
			}
			if (!exists) return cand;
			i++;
		}
	}

	private static String formatSnap(double snap) {
		if (snap <= 0.0) return "Free";
		if (Math.abs(snap - 0.0625) < 0.001) return "1/16";
		if (Math.abs(snap - 0.125) < 0.001) return "1/8";
		if (Math.abs(snap - 0.25) < 0.001) return "1/4";
		return String.valueOf(snap);
	}

	private static String truncate(String s, int max) {
		if (s == null) return "";
		return s.length() <= max ? s : s.substring(0, max - 2) + "..";
	}

	private static int parseHexRgb(String hex, int fallback) {
		if (hex == null || hex.isBlank()) return fallback;
		String clean = hex.trim().replace("#", "");
		if (clean.length() != 6) return fallback;
		try {
			return Integer.parseInt(clean, 16) & 0xFFFFFF;
		} catch (NumberFormatException e) {
			return fallback;
		}
	}
}
