package com.mopo.essentials.client.feature.cratestudio;

import com.mopo.essentials.client.feature.cratestudio.CrateAssetPickerModal.Callbacks;
import com.mopo.essentials.client.feature.cratestudio.CrateAssetPickerModal.Kind;
import com.mopo.essentials.client.feature.cratestudio.CrateStudioModels.AnimationData;
import com.mopo.essentials.client.feature.cratestudio.CrateStudioModels.CrateData;
import com.mopo.essentials.client.feature.cratestudio.CrateStudioModels.EffectData;
import com.mopo.essentials.client.feature.cratestudio.CrateStudioModels.EffectLayerData;
import com.mopo.essentials.client.feature.cratestudio.CrateStudioModels.KeyframeData;
import com.mopo.essentials.client.feature.cratestudio.CrateStudioModels.ModelData;
import com.mopo.essentials.client.feature.cratestudio.CrateStudioModels.ModelPartData;
import com.mopo.fabriclib.client.gui.StudioTab;
import com.mopo.fabriclib.client.gui.StudioThemeRenderer;
import com.mopo.fabriclib.client.gui.widget.StudioButton;
import com.mopo.fabriclib.client.gui.widget.StudioSlider;
import com.mopo.fabriclib.client.gui.widget.StudioTextBox;
import com.mopo.fabriclib.client.gui.widget.StudioToggle;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Crate setup tab: identity, key mode/appearance, cooldown, hologram, and linked model/effects/animation
 * with searchable pickers and one-click + New custom asset creation.
 */
public class CrateOverviewTab extends StudioTab {
	private static final List<String> KEY_MODES = List.of("PHYSICAL", "VIRTUAL", "BOTH", "FREE");

	private final CrateStudioState state;
	private final Consumer<String> switchTab;
	private final Runnable rebuild;
	private final Runnable onSaveToServer;
	private final BiConsumer<String, Boolean> status;
	private final CrateAssetPickerModal assetPicker = new CrateAssetPickerModal();

	public CrateOverviewTab(CrateStudioState state, Consumer<String> switchTab, Runnable rebuild, Runnable onSaveToServer, BiConsumer<String, Boolean> status) {
		this.state = state;
		this.switchTab = switchTab;
		this.rebuild = rebuild;
		this.onSaveToServer = onSaveToServer;
		this.status = status;
	}

	public boolean isModalOpen() {
		return assetPicker.isOpen();
	}

	@Override
	protected void build(Font font, WidgetAdder adder) {
		CrateData c = state.selectedCrate;
		if (c == null) return;

		int colW = (width - 20) / 2;
		int lx = x + 6;
		int rx = lx + colW + 8;
		int ly = y + 18;

		// Left column: identity & key
		StudioTextBox idBox = new StudioTextBox(font, lx, ly, colW, 18, "Crate ID");
		idBox.setValue(c.id);
		idBox.setResponder(v -> {
			String next = v.trim();
			if (!next.equals(c.id)) {
				String oldId = c.id;
				c.id = next;
				state.renameCrate(oldId, c);
			}
		});
		adder.add(idBox);
		ly += 24;

		StudioTextBox nameBox = new StudioTextBox(font, lx, ly, colW, 18, "Display Name (MiniMessage)");
		nameBox.setValue(c.displayName);
		nameBox.setResponder(v -> {
			if (!v.equals(c.displayName)) {
				c.displayName = v;
				state.markCrateDirty(c);
			}
		});
		adder.add(nameBox);
		ly += 24;

		adder.add(new StudioButton(lx, ly, colW, 18, "Key Mode: " + c.keyMode, StudioButton.Variant.CHIP, b -> {
			int idx = KEY_MODES.indexOf(c.keyMode);
			c.keyMode = KEY_MODES.get((idx + 1) % KEY_MODES.size());
			state.markCrateDirty(c);
			rebuild.run();
		}));
		ly += 24;

		StudioTextBox keyMat = new StudioTextBox(font, lx, ly, colW, 18, "Key Material (e.g. TRIPWIRE_HOOK)");
		keyMat.setValue(c.keyMaterial);
		keyMat.setResponder(v -> {
			String next = v.trim().toUpperCase();
			if (!next.equals(c.keyMaterial)) {
				c.keyMaterial = next;
				state.markCrateDirty(c);
			}
		});
		adder.add(keyMat);
		ly += 24;

		StudioTextBox keyName = new StudioTextBox(font, lx, ly, colW, 18, "Key Display Name");
		keyName.setValue(c.keyDisplayName);
		keyName.setResponder(v -> {
			if (!v.equals(c.keyDisplayName)) {
				c.keyDisplayName = v;
				state.markCrateDirty(c);
			}
		});
		adder.add(keyName);
		ly += 24;

		adder.add(new StudioToggle(lx, ly, colW, 18, "Key Glow", c.keyGlow, v -> {
			if (c.keyGlow != v) {
				c.keyGlow = v;
				state.markCrateDirty(c);
			}
		}));
		ly += 24;

		adder.add(new StudioSlider(lx, ly, colW, 18, "Cooldown (s): ", 0, 3600, c.cooldownSeconds, 1, true, v -> {
			int next = (int) Math.round(v);
			if (c.cooldownSeconds != next) {
				c.cooldownSeconds = next;
				state.markCrateDirty(c);
			}
		}));
		ly += 24;

		StudioTextBox permBox = new StudioTextBox(font, lx, ly, colW, 18, "Permission (optional)");
		permBox.setValue(c.permission == null ? "" : c.permission);
		permBox.setResponder(v -> {
			String next = v.trim();
			String prev = c.permission == null ? "" : c.permission;
			if (!next.equals(prev)) {
				c.permission = next;
				state.markCrateDirty(c);
			}
		});
		adder.add(permBox);

		// Right column: hologram, assets (pick / +new / edit), actions
		int ry = y + 18;
		adder.add(new StudioToggle(rx, ry, colW, 18, "Floating Hologram", c.hologramEnabled, v -> {
			if (c.hologramEnabled != v) {
				c.hologramEnabled = v;
				state.markCrateDirty(c);
			}
		}));
		ry += 24;
		adder.add(new StudioSlider(rx, ry, colW, 18, "Holo Offset Y: ", 0.5, 5.0, c.hologramOffsetY, 0.05, false, v -> {
			if (Double.compare(c.hologramOffsetY, v) != 0) {
				c.hologramOffsetY = v;
				state.markCrateDirty(c);
			}
		}));
		ry += 26;

		// Linked assets rows: [Label: id ▾] [+] [Edit →]
		addAssetRow(adder, rx, ry, colW, "Model", c.modelId,
				() -> openModelPicker(c),
				() -> createAndOpenModel(c),
				() -> openModelEditor(c.modelId));
		ry += 22;
		addAssetRow(adder, rx, ry, colW, "Idle FX", c.idleEffectId,
				() -> openEffectPicker(c, "IDLE"),
				() -> createAndOpenEffect(c, "IDLE"),
				() -> openEffectEditor(c.idleEffectId, "IDLE"));
		ry += 22;
		addAssetRow(adder, rx, ry, colW, "Open FX", c.openEffectId,
				() -> openEffectPicker(c, "OPEN"),
				() -> createAndOpenEffect(c, "OPEN"),
				() -> openEffectEditor(c.openEffectId, "OPEN"));
		ry += 22;
		addAssetRow(adder, rx, ry, colW, "Win FX", c.winEffectId,
				() -> openEffectPicker(c, "WIN"),
				() -> createAndOpenEffect(c, "WIN"),
				() -> openEffectEditor(c.winEffectId, "WIN"));
		ry += 22;
		addAssetRow(adder, rx, ry, colW, "Anim", c.animationId,
				() -> openAnimPicker(c),
				() -> createAndOpenAnim(c),
				() -> openAnimEditor(c.animationId));
		ry += 28;

		if ("BOTH".equalsIgnoreCase(c.keyMode)) {
			int third = (colW - 8) / 3;
			adder.add(new StudioButton(rx, ry, third, 20, "Phys Key", StudioButton.Variant.DEFAULT, b -> giveKey(c.id, false)));
			adder.add(new StudioButton(rx + third + 4, ry, third, 20, "Virt Key", StudioButton.Variant.DEFAULT, b -> giveKey(c.id, true)));
			adder.add(new StudioButton(rx + (third + 4) * 2, ry, colW - (third + 4) * 2, 20, "Save", StudioButton.Variant.PRIMARY, b -> onSaveToServer.run()));
		} else {
			int half = (colW - 6) / 2;
			boolean isVirt = "VIRTUAL".equalsIgnoreCase(c.keyMode);
			adder.add(new StudioButton(rx, ry, half, 20, isVirt ? "Give Virtual Key" : "Give Key", StudioButton.Variant.DEFAULT, b -> giveKey(c.id, isVirt)));
			adder.add(new StudioButton(rx + half + 6, ry, half, 20, "Save to Server", StudioButton.Variant.PRIMARY, b -> onSaveToServer.run()));
		}

		if (assetPicker.isOpen()) {
			assetPicker.build(font, adder, x, y, width, height, state, null);
		}
	}

	private void addAssetRow(WidgetAdder adder, int rx, int ry, int colW, String label, String value,
							 Runnable onPick, Runnable onNew, Runnable onEdit) {
		int editW = 42;
		int plusW = 20;
		int pickW = Math.max(60, colW - editW - plusW - 6);
		String shown = (value == null || value.isBlank()) ? "(none)" : value;
		adder.add(new StudioButton(rx, ry, pickW, 18, label + ": " + truncate(shown, 14) + " ▾",
				StudioButton.Variant.CHIP, b -> onPick.run()));
		adder.add(new StudioButton(rx + pickW + 3, ry, plusW, 18, "+",
				StudioButton.Variant.DEFAULT, b -> onNew.run())
				.setTooltipText("Create new custom " + label + " & apply to crate"));
		adder.add(new StudioButton(rx + pickW + plusW + 6, ry, editW, 18, "Edit→",
				StudioButton.Variant.DEFAULT, b -> onEdit.run()));
	}

	private void giveKey(String crateId, boolean virtual) {
		if (!CrateStudioBridgeClient.giveKey(crateId, 1, virtual)) {
			status.accept("Bridge not connected.", true);
		}
	}

	private void openModelPicker(CrateData c) {
		assetPicker.open(Kind.MODEL, "Assign Model to " + c.id, c.modelId, new Callbacks(
				id -> {
					c.modelId = id;
					state.markCrateDirty(c);
					status.accept("Applied model \"" + id + "\" to " + c.id + ".", false);
					rebuild.run();
				},
				() -> createAndOpenModel(c),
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
					c.modelId = copy.id;
					state.markCrateDirty(c);
					status.accept("Cloned model to \"" + copy.id + "\" & applied.", false);
					switchTab.accept("model");
				},
				id -> {
					state.markModelDeleted(id);
					status.accept("Marked model \"" + id + "\" for deletion.", false);
				},
				rebuild
		));
		rebuild.run();
	}

	private void openEffectPicker(CrateData c, String slot) {
		String cur = switch (slot) {
			case "OPEN" -> c.openEffectId;
			case "WIN" -> c.winEffectId;
			default -> c.idleEffectId;
		};
		assetPicker.open(Kind.EFFECT, "Assign " + slot + " Effect to " + c.id, cur, new Callbacks(
				id -> {
					assignEffectToCrate(c, slot, id);
					status.accept("Applied " + slot + " effect \"" + id + "\" to " + c.id + ".", false);
					rebuild.run();
				},
				() -> createAndOpenEffect(c, slot),
				id -> {
					EffectData src = state.effectsById.get(CrateStudioState.key(id));
					if (src == null) {
						status.accept("Open effect first to clone it.", true);
						return;
					}
					String newId = state.uniqueAssetId(id + "_copy", state.allEffectKeys());
					EffectData copy = CrateStudioState.cloneEffect(src, newId);
					state.activeEffect = copy;
					state.effectSlot = slot;
					state.selectedLayerIndex = 0;
					state.selectedSoundIndex = 0;
					state.markEffectDirty(copy);
					assignEffectToCrate(c, slot, copy.id);
					status.accept("Cloned effect to \"" + copy.id + "\" & applied to " + slot + ".", false);
					switchTab.accept("effects");
				},
				id -> {
					state.markEffectDeleted(id);
					status.accept("Marked effect \"" + id + "\" for deletion.", false);
				},
				rebuild
		));
		rebuild.run();
	}

	private void openAnimPicker(CrateData c) {
		assetPicker.open(Kind.ANIMATION, "Assign Animation to " + c.id, c.animationId, new Callbacks(
				id -> {
					c.animationId = id;
					state.markCrateDirty(c);
					status.accept("Applied animation \"" + id + "\" to " + c.id + ".", false);
					rebuild.run();
				},
				() -> createAndOpenAnim(c),
				id -> {
					AnimationData src = state.animationsById.get(CrateStudioState.key(id));
					if (src == null) {
						status.accept("Open animation first to clone it.", true);
						return;
					}
					String newId = state.uniqueAssetId(id + "_copy", state.allAnimationKeys());
					AnimationData copy = CrateStudioState.cloneAnimation(src, newId);
					state.activeAnimation = copy;
					state.selectedKeyframeIndex = 0;
					state.markAnimationDirty(copy);
					c.animationId = copy.id;
					state.markCrateDirty(c);
					status.accept("Cloned animation to \"" + copy.id + "\" & applied.", false);
					switchTab.accept("animation");
				},
				id -> {
					state.markAnimationDeleted(id);
					status.accept("Marked animation \"" + id + "\" for deletion.", false);
				},
				rebuild
		));
		rebuild.run();
	}

	private void assignEffectToCrate(CrateData c, String slot, String effectId) {
		switch (slot) {
			case "OPEN" -> c.openEffectId = effectId;
			case "WIN" -> c.winEffectId = effectId;
			default -> c.idleEffectId = effectId;
		}
		state.markCrateDirty(c);
	}

	private void createAndOpenModel(CrateData c) {
		ModelData m = new ModelData();
		m.id = state.uniqueAssetId(c.id + "_model", state.allModelKeys());
		m.name = m.id;
		m.description = "Custom crate model";
		ModelPartData base = new ModelPartData();
		base.id = "base_plinth";
		base.name = "Base";
		base.type = "BLOCK_DISPLAY";
		base.material = "POLISHED_BLACKSTONE_BRICKS";
		base.scaleX = 1.1;
		base.scaleY = 0.2;
		base.scaleZ = 1.1;
		m.parts.add(base);
		state.activeModel = m;
		state.selectedPartIndex = 0;
		state.markModelDirty(m);
		c.modelId = m.id;
		state.markCrateDirty(c);
		status.accept("Created & applied model: " + m.id, false);
		switchTab.accept("model");
	}

	private void createAndOpenEffect(CrateData c, String slot) {
		EffectData ne = new EffectData();
		ne.id = state.uniqueAssetId(c.id + "_" + slot.toLowerCase(), state.allEffectKeys());
		ne.name = ne.id;
		ne.layers.add(new EffectLayerData());
		state.activeEffect = ne;
		state.effectSlot = slot;
		state.selectedLayerIndex = 0;
		state.selectedSoundIndex = 0;
		state.effectInspectorSubTab = "LAYER";
		state.markEffectDirty(ne);
		assignEffectToCrate(c, slot, ne.id);
		status.accept("Created & applied " + slot + " effect: " + ne.id, false);
		switchTab.accept("effects");
	}

	private void createAndOpenAnim(CrateData c) {
		AnimationData na = new AnimationData();
		na.id = state.uniqueAssetId(c.id + "_anim", state.allAnimationKeys());
		na.name = na.id;
		KeyframeData k0 = new KeyframeData();
		k0.tick = 0;
		k0.partTarget = "*";
		na.keyframes.add(k0);
		state.activeAnimation = na;
		state.selectedKeyframeIndex = 0;
		state.scrubberTick = 0;
		state.animPreviewTick = 0f;
		state.markAnimationDirty(na);
		c.animationId = na.id;
		state.markCrateDirty(c);
		status.accept("Created & applied animation: " + na.id, false);
		switchTab.accept("animation");
	}

	private void openModelEditor(String modelId) {
		if (modelId != null && !modelId.isBlank()) {
			ModelData cached = state.modelsById.get(CrateStudioState.key(modelId));
			if (cached != null) {
				state.activeModel = cached;
				state.selectedPartIndex = 0;
			} else if (CrateStudioBridgeClient.isConnected()) {
				CrateStudioBridgeClient.requestModel(modelId);
			}
		}
		switchTab.accept("model");
	}

	private void openEffectEditor(String effectId, String slot) {
		state.effectSlot = slot;
		if (effectId != null && !effectId.isBlank()) {
			EffectData cached = state.effectsById.get(CrateStudioState.key(effectId));
			if (cached != null) {
				state.activeEffect = cached;
				state.selectedLayerIndex = 0;
				state.selectedSoundIndex = 0;
			} else if (CrateStudioBridgeClient.isConnected()) {
				CrateStudioBridgeClient.requestEffect(effectId);
			}
		}
		switchTab.accept("effects");
	}

	private void openAnimEditor(String animId) {
		if (animId != null && !animId.isBlank()) {
			AnimationData cached = state.animationsById.get(CrateStudioState.key(animId));
			if (cached != null) {
				state.activeAnimation = cached;
				state.selectedKeyframeIndex = 0;
			} else if (CrateStudioBridgeClient.isConnected()) {
				CrateStudioBridgeClient.requestAnimation(animId);
			}
		}
		switchTab.accept("animation");
	}

	@Override
	public boolean onMouseClickedOverlay(MouseButtonEvent event, boolean doubleClick) {
		return false;
	}

	@Override
	public void renderOverlay(GuiGraphicsExtractor g, Font font, int mouseX, int mouseY) {
		if (assetPicker.isOpen()) return;
		g.text(font, "Identity & Key Settings", x + 6, y + 6, StudioThemeRenderer.textPrimary(), false);
		g.text(font, "Hologram & Linked Studios", x + (width - 20) / 2 + 14, y + 6, StudioThemeRenderer.textPrimary(), false);
	}

	private static String truncate(String s, int max) {
		if (s == null) return "";
		return s.length() <= max ? s : s.substring(0, max - 1) + "..";
	}
}
