package com.mopo.essentials.client.feature.cratestudio;

import com.mojang.blaze3d.platform.InputConstants;
import com.mopo.essentials.client.feature.cratestudio.CrateStudioModels.AnimationData;
import com.mopo.essentials.client.feature.cratestudio.CrateStudioModels.EffectData;
import com.mopo.essentials.client.feature.cratestudio.CrateStudioModels.EffectLayerData;
import com.mopo.essentials.client.feature.cratestudio.CrateStudioModels.EffectSoundData;
import com.mopo.essentials.client.feature.cratestudio.CrateStudioModels.KeyframeData;
import com.mopo.essentials.client.feature.cratestudio.Model3DPreviewCanvas.RenderOptions;
import com.mopo.fabriclib.client.config.StudioThemeConfig;
import com.mopo.fabriclib.client.gui.StudioTab;
import com.mopo.fabriclib.client.gui.widget.StudioButton;
import com.mopo.fabriclib.client.gui.widget.StudioListWidget;
import com.mopo.fabriclib.client.gui.widget.StudioSlider;
import com.mopo.fabriclib.client.gui.widget.StudioTextBox;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.BiConsumer;

/**
 * Effect Studio with integrated live 3D particle previewer, crate hologram readability check,
 * solo layer inspection, and real-time particles/sec performance meter.
 */
public class EffectStudioTab extends StudioTab {
	private static final List<String> SHAPES = List.of(
			"RING", "HELIX", "DOUBLE_HELIX", "BURST", "FOUNTAIN", "SPIRAL", "SPHERE", "BEAM", "VORTEX", "HALO",
			"STAR", "SHOCKWAVE", "TORNADO", "PILLARS", "ORBIT_RINGS", "RUNE_CIRCLE", "GALAXY", "RAIN", "HEART_WAVE", "CROWN"
	);
	private static final List<String> PARTICLES = List.of(
			"DUST", "DUST_COLOR_TRANSITION", "END_ROD", "ENCHANT", "FIREWORK",
			"FLAME", "SOUL_FIRE_FLAME", "COPPER_FIRE_FLAME", "SMALL_FLAME", "PORTAL", "REVERSE_PORTAL",
			"SNOWFLAKE", "HAPPY_VILLAGER", "TOTEM_OF_UNDYING", "WITCH", "DRAGON_BREATH",
			"ELECTRIC_SPARK", "SOUL", "SCULK_SOUL", "CHERRY_LEAVES", "GLOW", "WAX_ON",
			"LAVA", "CRIT", "ENCHANTED_HIT", "CLOUD", "NAUTILUS", "BUBBLE_POP", "GUST",
			"TRIAL_SPAWNER_DETECTION", "TRIAL_SPAWNER_DETECTION_OMINOUS", "FIREFLY", "HEART", "NOTE"
	);
	private static final List<String> SLOTS = List.of("IDLE", "OPEN", "WIN");

	private final CrateStudioState state;
	private final Runnable rebuild;
	private final Runnable onSaveToServer;
	private final BiConsumer<String, Boolean> status;

	private final Model3DPreviewCanvas viewport3D = new Model3DPreviewCanvas();
	private final ParticlePreviewSimulator simulator = new ParticlePreviewSimulator();
	private final List<StudioTextBox> textBoxes = new ArrayList<>();
	private final CrateAssetPickerModal assetPicker = new CrateAssetPickerModal();

	private int canvasX, canvasY, canvasW, canvasH;
	private int effectTick = 0;
	private float previewAnimTick = 0f;
	private final Set<Integer> firedAnimKeyframes = new HashSet<>();
	private boolean revealBurstFired = false;
	private int burstDecayTicks = 0;
	private boolean draggingOrbit = false;
	private boolean draggingPan = false;

	public EffectStudioTab(CrateStudioState state, Runnable rebuild, Runnable onSaveToServer, BiConsumer<String, Boolean> status) {
		this.state = state;
		this.rebuild = rebuild;
		this.onSaveToServer = onSaveToServer;
		this.status = status;
	}

	public boolean isModalOpen() {
		return assetPicker.isOpen();
	}

	@Override
	protected void build(Font font, WidgetAdder adder) {
		textBoxes.clear();
		EffectData e = state.activeEffect;
		if (e.layers == null) e.layers = new ArrayList<>();
		if (e.sounds == null) e.sounds = new ArrayList<>();
		if (state.selectedLayerIndex >= e.layers.size()) {
			state.selectedLayerIndex = Math.max(0, e.layers.size() - 1);
		}
		if (state.selectedSoundIndex >= e.sounds.size()) {
			state.selectedSoundIndex = Math.max(0, e.sounds.size() - 1);
		}

		// Top toolbar
		int tx = x + 4;
		int ty = y + 3;
		adder.add(new StudioButton(tx, ty, 88, 17, "Eff: " + truncate(e.id, 9) + " ▾", StudioButton.Variant.CHIP, b -> openEffectPicker()));
		tx += 91;
		adder.add(new StudioButton(tx, ty, 52, 17, "Slot:" + state.effectSlot, StudioButton.Variant.DEFAULT, b -> {
			int idx = SLOTS.indexOf(state.effectSlot);
			state.effectSlot = SLOTS.get((idx + 1) % SLOTS.size());
			resetAnimPlayback();
			rebuild.run();
		}));
		tx += 55;
		adder.add(new StudioButton(tx, ty, 42, 17, state.effectPreviewPlaying ? "■ Stop" : "▶ Play",
				state.effectPreviewPlaying ? StudioButton.Variant.DANGER : StudioButton.Variant.PRIMARY, b -> {
			state.effectPreviewPlaying = !state.effectPreviewPlaying;
			rebuild.run();
		}));
		tx += 45;
		adder.add(new StudioButton(tx, ty, 36, 17, "Burst", StudioButton.Variant.CHIP, b -> {
			simulator.emitEffectBurst(state.activeEffect);
			burstDecayTicks = 28;
		}));
		tx += 39;
		adder.add(new StudioButton(tx, ty, 34, 17, "Anim",
				state.effectPreviewWithAnim ? StudioButton.Variant.PRIMARY : StudioButton.Variant.DEFAULT, b -> {
			state.effectPreviewWithAnim = !state.effectPreviewWithAnim;
			resetAnimPlayback();
			rebuild.run();
		}).setTooltipText("Play linked crate animation in preview when effect is part of it"));
		tx += 37;
		adder.add(new StudioButton(tx, ty, 34, 17, "Model",
				state.effectPreviewShowModel ? StudioButton.Variant.PRIMARY : StudioButton.Variant.DEFAULT, b -> {
			state.effectPreviewShowModel = !state.effectPreviewShowModel;
			rebuild.run();
		}));
		tx += 37;
		adder.add(new StudioButton(tx, ty, 30, 17, "Holo",
				state.effectPreviewShowHolo ? StudioButton.Variant.PRIMARY : StudioButton.Variant.DEFAULT, b -> {
			state.effectPreviewShowHolo = !state.effectPreviewShowHolo;
			rebuild.run();
		}));
		tx += 33;
		adder.add(new StudioButton(tx, ty, 30, 17, "Solo",
				state.effectPreviewSoloLayer ? StudioButton.Variant.PRIMARY : StudioButton.Variant.DEFAULT, b -> {
			state.effectPreviewSoloLayer = !state.effectPreviewSoloLayer;
			simulator.clear();
			rebuild.run();
		}));

		// Right-aligned toolbar actions
		int rxTop = x + width - 4;
		rxTop -= 40;
		adder.add(new StudioButton(rxTop, ty, 40, 17, "Save", StudioButton.Variant.PRIMARY, b -> saveCurrentEffect(e)));
		rxTop -= 40;
		adder.add(new StudioButton(rxTop, ty, 38, 17, "World", StudioButton.Variant.DEFAULT, b -> {
			if (state.dirtyEffects.contains(CrateStudioState.key(e.id))) {
				status.accept("Save to server first to preview changes in world.", true);
				return;
			}
			if (!CrateStudioBridgeClient.previewEffect(e.id)) {
				status.accept("Connect bridge for world preview.", true);
			}
		}));
		if (state.selectedCrate != null) {
			String curSlotId = switch (state.effectSlot) {
				case "OPEN" -> state.selectedCrate.openEffectId;
				case "WIN" -> state.selectedCrate.winEffectId;
				default -> state.selectedCrate.idleEffectId;
			};
			boolean applied = CrateStudioState.key(curSlotId).equals(CrateStudioState.key(e.id));
			rxTop -= 46;
			adder.add(new StudioButton(rxTop, ty, 44, 17, applied ? "✓Used" : "Apply",
					applied ? StudioButton.Variant.CHIP : StudioButton.Variant.DEFAULT, b -> {
				applyEffectToSelectedCrate(e);
				rebuild.run();
			}).setTooltipText("Apply this effect to selected crate's " + state.effectSlot + " slot"));
		}
		rxTop -= 34;
		adder.add(new StudioButton(rxTop, ty, 32, 17, "+New", StudioButton.Variant.DEFAULT, b -> createNewEffect()));
		rxTop -= 32;
		adder.add(new StudioButton(rxTop, ty, 30, 17, "Dup", StudioButton.Variant.DEFAULT, b -> cloneActiveEffect())
				.setTooltipText("Clone current effect as a new custom effect"));

		// 3-column layout
		int bodyY = y + 24;
		int bodyH = Math.max(120, height - 28);
		int leftW = Math.clamp(width / 4, 124, 154);
		int rightW = Math.clamp(width / 3, 166, 206);
		int lx = x + 4;
		int rx = x + width - rightW - 4;

		canvasX = lx + leftW + 6;
		canvasW = Math.max(100, rx - canvasX - 6);
		int camY = bodyY;
		int cxBtn = canvasX;
		adder.add(new StudioButton(cxBtn, camY, 28, 16, "Iso", StudioButton.Variant.CHIP, b -> setCamera(38f, 22f, 52f)));
		cxBtn += 30;
		adder.add(new StudioButton(cxBtn, camY, 36, 16, "Front", StudioButton.Variant.CHIP, b -> setCamera(0f, 4f, 52f)));
		cxBtn += 38;
		adder.add(new StudioButton(cxBtn, camY, 32, 16, "Side", StudioButton.Variant.CHIP, b -> setCamera(90f, 4f, 52f)));
		cxBtn += 34;
		adder.add(new StudioButton(cxBtn, camY, 28, 16, "Top", StudioButton.Variant.CHIP, b -> setCamera(0f, 82f, 52f)));
		cxBtn += 30;
		adder.add(new StudioButton(cxBtn, camY, 38, 16, "Reset", StudioButton.Variant.DEFAULT, b -> setCamera(38f, 22f, 52f)));

		canvasY = bodyY + 19;
		canvasH = Math.max(80, bodyH - 19);

		// Left column: Effect ID + Layers (top) + Sounds (bottom)
		int accent = StudioThemeConfig.get().getAccentRgb(0.5f);
		StudioTextBox effIdBox = new StudioTextBox(font, lx, bodyY, leftW, 16, "Effect ID");
		effIdBox.setValue(e.id == null ? "" : e.id);
		effIdBox.setResponder(v -> {
			String next = v.trim();
			if (!next.isEmpty() && !next.equals(e.id)) {
				String oldId = e.id;
				e.id = next;
				state.renameEffect(oldId, e);
			}
		});
		textBoxes.add(adder.add(effIdBox));

		int listTopY = bodyY + 19;
		int lHalf = Math.max(40, (bodyH - 64) / 2);
		int lbW = (leftW - 4) / 2;
		adder.add(new StudioButton(lx, listTopY, lbW, 16, "+ Lyr", StudioButton.Variant.PRIMARY, b -> {
			e.layers.add(new EffectLayerData());
			state.selectedLayerIndex = e.layers.size() - 1;
			state.effectInspectorSubTab = "LAYER";
			state.markEffectDirty(e);
			rebuild.run();
		}));
		adder.add(new StudioButton(lx + lbW + 4, listTopY, leftW - lbW - 4, 16, "Del Lyr", StudioButton.Variant.DANGER, b -> {
			if (state.selectedLayerIndex >= 0 && state.selectedLayerIndex < e.layers.size()) {
				e.layers.remove(state.selectedLayerIndex);
				state.selectedLayerIndex = Math.max(0, state.selectedLayerIndex - 1);
				state.markEffectDirty(e);
				simulator.clear();
				rebuild.run();
			}
		}));

		StudioListWidget<Integer> layerList = new StudioListWidget<>(lx, listTopY + 18, leftW, lHalf, 20, en -> {
			if (en.data() != null) {
				state.selectedLayerIndex = en.data();
				state.effectInspectorSubTab = "LAYER";
				rebuild.run();
			}
		});
		List<StudioListWidget.Entry<Integer>> lEntries = new ArrayList<>();
		for (int i = 0; i < e.layers.size(); i++) {
			EffectLayerData l = e.layers.get(i);
			lEntries.add(new StudioListWidget.Entry<>(i, Component.literal(truncate(l.shape, 14)),
					truncate(l.particle, 14) + " x" + l.count, accent,
					i == state.selectedLayerIndex && "LAYER".equals(state.effectInspectorSubTab)));
		}
		layerList.setEntries(lEntries);
		adder.add(layerList);

		int sndTop = listTopY + 22 + lHalf;
		adder.add(new StudioButton(lx, sndTop, lbW, 16, "+ Snd", StudioButton.Variant.DEFAULT, b -> {
			e.sounds.add(new EffectSoundData());
			state.selectedSoundIndex = e.sounds.size() - 1;
			state.effectInspectorSubTab = "SOUND";
			state.markEffectDirty(e);
			rebuild.run();
		}));
		adder.add(new StudioButton(lx + lbW + 4, sndTop, leftW - lbW - 4, 16, "Del Snd", StudioButton.Variant.DANGER, b -> {
			if (state.selectedSoundIndex >= 0 && state.selectedSoundIndex < e.sounds.size()) {
				e.sounds.remove(state.selectedSoundIndex);
				state.selectedSoundIndex = Math.max(0, state.selectedSoundIndex - 1);
				state.markEffectDirty(e);
				rebuild.run();
			}
		}));

		int sndH = Math.max(36, bodyY + bodyH - (sndTop + 18));
		StudioListWidget<Integer> sndList = new StudioListWidget<>(lx, sndTop + 18, leftW, sndH, 20, en -> {
			if (en.data() != null) {
				state.selectedSoundIndex = en.data();
				state.effectInspectorSubTab = "SOUND";
				rebuild.run();
			}
		});
		List<StudioListWidget.Entry<Integer>> sEntries = new ArrayList<>();
		for (int i = 0; i < e.sounds.size(); i++) {
			EffectSoundData s = e.sounds.get(i);
			sEntries.add(new StudioListWidget.Entry<>(i, Component.literal(truncate(s.soundId, 16)),
					"v=" + s.volume + " p=" + s.pitch, accent,
					i == state.selectedSoundIndex && "SOUND".equals(state.effectInspectorSubTab)));
		}
		sndList.setEntries(sEntries);
		adder.add(sndList);

		// Right column: Layer | Sound Inspector
		int subW = (rightW - 4) / 2;
		adder.add(new StudioButton(rx, bodyY, subW, 17, "Layer",
				"LAYER".equals(state.effectInspectorSubTab) ? StudioButton.Variant.PRIMARY : StudioButton.Variant.CHIP, b -> {
			state.effectInspectorSubTab = "LAYER";
			rebuild.run();
		}));
		adder.add(new StudioButton(rx + subW + 4, bodyY, rightW - subW - 4, 17, "Sound",
				"SOUND".equals(state.effectInspectorSubTab) ? StudioButton.Variant.PRIMARY : StudioButton.Variant.CHIP, b -> {
			state.effectInspectorSubTab = "SOUND";
			rebuild.run();
		}));

		int ry = bodyY + 21;
		if ("SOUND".equals(state.effectInspectorSubTab)) {
			if (state.selectedSoundIndex >= 0 && state.selectedSoundIndex < e.sounds.size()) {
				EffectSoundData s = e.sounds.get(state.selectedSoundIndex);
				StudioTextBox sBox = new StudioTextBox(font, rx, ry, rightW, 17, "Sound ID or mopo:<track>");
				sBox.setValue(s.soundId);
				sBox.setResponder(v -> {
					String next = v.trim();
					if (!next.equals(s.soundId)) { s.soundId = next; state.markEffectDirty(e); }
				});
				textBoxes.add(adder.add(sBox));
				ry += 21;
				adder.add(new StudioSlider(rx, ry, rightW, 16, "Vol: ", 0.0, 2.0, s.volume, 0.05, false, v -> {
					float next = v.floatValue();
					if (Float.compare(s.volume, next) != 0) { s.volume = next; state.markEffectDirty(e); }
				}));
				ry += 19;
				adder.add(new StudioSlider(rx, ry, rightW, 16, "Pitch: ", 0.5, 2.0, s.pitch, 0.05, false, v -> {
					float next = v.floatValue();
					if (Float.compare(s.pitch, next) != 0) { s.pitch = next; state.markEffectDirty(e); }
				}));
				ry += 19;
				adder.add(new StudioSlider(rx, ry, rightW, 16, "Delay (t): ", 0, 100, s.delayTicks, 1, true, v -> {
					int next = (int) Math.round(v);
					if (s.delayTicks != next) { s.delayTicks = next; state.markEffectDirty(e); }
				}));
			}
		} else if (state.selectedLayerIndex >= 0 && state.selectedLayerIndex < e.layers.size()) {
			EffectLayerData l = e.layers.get(state.selectedLayerIndex);
			adder.add(new StudioButton(rx, ry, rightW, 16, "Shape: " + l.shape, StudioButton.Variant.CHIP, b -> {
				int idx = SHAPES.indexOf(l.shape);
				l.shape = SHAPES.get((idx + 1) % SHAPES.size());
				state.markEffectDirty(e);
				rebuild.run();
			}));
			ry += 19;
			adder.add(new StudioButton(rx, ry, rightW, 16, "Particle: " + truncate(l.particle, 16), StudioButton.Variant.CHIP, b -> {
				int idx = PARTICLES.indexOf(l.particle);
				l.particle = PARTICLES.get((idx + 1) % PARTICLES.size());
				state.markEffectDirty(e);
				rebuild.run();
			}));
			ry += 19;

			int half = (rightW - 4) / 2;
			StudioTextBox c1 = new StudioTextBox(font, rx, ry, half, 16, "Start #Hex");
			c1.setValue(l.colorHex);
			c1.setResponder(v -> {
				String next = v.trim();
				if (!next.equals(l.colorHex)) { l.colorHex = next; state.markEffectDirty(e); }
			});
			textBoxes.add(adder.add(c1));

			StudioTextBox c2 = new StudioTextBox(font, rx + half + 4, ry, rightW - half - 4, 16, "End #Hex");
			c2.setValue(l.colorEndHex);
			c2.setResponder(v -> {
				String next = v.trim();
				if (!next.equals(l.colorEndHex)) { l.colorEndHex = next; state.markEffectDirty(e); }
			});
			textBoxes.add(adder.add(c2));
			ry += 19;

			adder.add(new StudioSlider(rx, ry, rightW, 15, "Radius: ", 0.1, 3.5, l.radius, 0.05, false, v -> {
				if (Double.compare(l.radius, v) != 0) { l.radius = v; state.markEffectDirty(e); }
			}));
			ry += 17;
			adder.add(new StudioSlider(rx, ry, rightW, 15, "Height: ", 0.1, 4.0, l.height, 0.1, false, v -> {
				if (Double.compare(l.height, v) != 0) { l.height = v; state.markEffectDirty(e); }
			}));
			ry += 17;
			adder.add(new StudioSlider(rx, ry, rightW, 15, "Count: ", 1, 48, l.count, 1, true, v -> {
				int next = (int) Math.round(v);
				if (l.count != next) { l.count = next; state.markEffectDirty(e); }
			}));
			ry += 17;
			adder.add(new StudioSlider(rx, ry, rightW, 15, "Size: ", 0.25, 2.0, l.dustSize, 0.05, false, v -> {
				float next = v.floatValue();
				if (Float.compare(l.dustSize, next) != 0) { l.dustSize = next; state.markEffectDirty(e); }
			}));
			ry += 17;
			adder.add(new StudioSlider(rx, ry, rightW, 15, "Y Off: ", -0.5, 3.0, l.yOffset, 0.05, false, v -> {
				if (Double.compare(l.yOffset, v) != 0) { l.yOffset = v; state.markEffectDirty(e); }
			}));
			ry += 17;
			adder.add(new StudioSlider(rx, ry, rightW, 15, "Int (t): ", 2, 40, l.intervalTicks, 1, true, v -> {
				int next = (int) Math.round(v);
				if (l.intervalTicks != next) { l.intervalTicks = next; state.markEffectDirty(e); }
			}));
			ry += 17;
			adder.add(new StudioSlider(rx, ry, rightW, 15, "Speed: ", 0.0, 0.35, l.speed, 0.01, false, v -> {
				if (Double.compare(l.speed, v) != 0) { l.speed = v; state.markEffectDirty(e); }
			}));
		}

		if (assetPicker.isOpen()) {
			assetPicker.build(font, adder, x, y, width, height, state, textBoxes);
		}
	}

	private void applyEffectToSelectedCrate(EffectData e) {
		if (state.selectedCrate == null) return;
		switch (state.effectSlot) {
			case "OPEN" -> state.selectedCrate.openEffectId = e.id;
			case "WIN" -> state.selectedCrate.winEffectId = e.id;
			default -> state.selectedCrate.idleEffectId = e.id;
		}
		state.markCrateDirty(state.selectedCrate);
		status.accept("Applied \"" + e.id + "\" to " + state.selectedCrate.id + " (" + state.effectSlot + ").", false);
	}

	private void saveCurrentEffect(EffectData e) {
		if (state.selectedCrate != null) {
			applyEffectToSelectedCrate(e);
		}
		onSaveToServer.run();
	}

	private void createNewEffect() {
		EffectData ne = new EffectData();
		ne.id = state.uniqueAssetId("custom_effect", state.allEffectKeys());
		ne.name = ne.id;
		ne.layers.add(new EffectLayerData());
		state.activeEffect = ne;
		state.selectedLayerIndex = 0;
		state.selectedSoundIndex = 0;
		state.effectInspectorSubTab = "LAYER";
		state.markEffectDirty(ne);
		resetAnimPlayback();
		rebuild.run();
		status.accept("Created new effect: " + ne.id, false);
	}

	private void cloneActiveEffect() {
		String newId = state.uniqueAssetId(state.activeEffect.id + "_copy", state.allEffectKeys());
		EffectData copy = CrateStudioState.cloneEffect(state.activeEffect, newId);
		state.activeEffect = copy;
		state.selectedLayerIndex = 0;
		state.selectedSoundIndex = 0;
		state.markEffectDirty(copy);
		resetAnimPlayback();
		rebuild.run();
		status.accept("Cloned effect to: " + copy.id, false);
	}

	private void openEffectPicker() {
		assetPicker.open(CrateAssetPickerModal.Kind.EFFECT, "Select or Manage Effects", state.activeEffect.id,
				new CrateAssetPickerModal.Callbacks(
						id -> {
							EffectData cached = state.effectsById.get(CrateStudioState.key(id));
							if (cached != null) {
								state.activeEffect = cached;
								state.selectedLayerIndex = 0;
								state.selectedSoundIndex = 0;
								resetAnimPlayback();
								rebuild.run();
								status.accept("Opened effect: " + id, false);
								return;
							}
							if (CrateStudioBridgeClient.isConnected()) {
								CrateStudioBridgeClient.requestEffect(id);
								status.accept("Loading effect: " + id, false);
							}
							rebuild.run();
						},
						this::createNewEffect,
						id -> {
							EffectData src = state.effectsById.get(CrateStudioState.key(id));
							if (src == null) {
								status.accept("Open effect first to clone it.", true);
								return;
							}
							String newId = state.uniqueAssetId(id + "_copy", state.allEffectKeys());
							EffectData copy = CrateStudioState.cloneEffect(src, newId);
							state.activeEffect = copy;
							state.selectedLayerIndex = 0;
							state.selectedSoundIndex = 0;
							state.markEffectDirty(copy);
							resetAnimPlayback();
							rebuild.run();
							status.accept("Cloned effect to: " + copy.id, false);
						},
						id -> {
							state.markEffectDeleted(id);
							status.accept("Marked effect \"" + id + "\" for deletion.", false);
						},
						rebuild
				));
		rebuild.run();
	}

	private void resetAnimPlayback() {
		simulator.clear();
		effectTick = 0;
		previewAnimTick = 0f;
		firedAnimKeyframes.clear();
		revealBurstFired = false;
	}

	private AnimationData resolveLinkedAnimation() {
		EffectData e = state.activeEffect;
		if (e == null) return null;
		// First check active animation for explicit keyframe trigger match
		if (state.activeAnimation != null && hasKeyframeEffect(state.activeAnimation, e.id)) {
			return state.activeAnimation;
		}
		// Check selected crate's linked animation
		if (state.selectedCrate != null && state.selectedCrate.animationId != null && !state.selectedCrate.animationId.isBlank()) {
			AnimationData crateAnim = state.animationsById.get(CrateStudioState.key(state.selectedCrate.animationId));
			if (crateAnim != null) {
				if (hasKeyframeEffect(crateAnim, e.id)
						|| "OPEN".equalsIgnoreCase(state.effectSlot)
						|| "WIN".equalsIgnoreCase(state.effectSlot)
						|| CrateStudioState.key(state.selectedCrate.openEffectId).equals(CrateStudioState.key(e.id))
						|| CrateStudioState.key(state.selectedCrate.winEffectId).equals(CrateStudioState.key(e.id))) {
					return crateAnim;
				}
			}
		}
		// Check any cached animation that references this effect in a keyframe
		for (AnimationData a : state.animationsById.values()) {
			if (hasKeyframeEffect(a, e.id)) return a;
		}
		if ("OPEN".equalsIgnoreCase(state.effectSlot) || "WIN".equalsIgnoreCase(state.effectSlot)) {
			return state.activeAnimation;
		}
		return null;
	}

	private static boolean hasKeyframeEffect(AnimationData a, String effectId) {
		if (a == null || a.keyframes == null || effectId == null || effectId.isBlank()) return false;
		for (KeyframeData kf : a.keyframes) {
			if (kf != null && kf.triggerEffectId != null && kf.triggerEffectId.equalsIgnoreCase(effectId)) {
				return true;
			}
		}
		return false;
	}

	private void setCamera(float yaw, float pitch, float zoom) {
		state.previewYaw = yaw;
		state.previewPitch = pitch;
		state.previewZoom = zoom;
		state.previewPanX = 0f;
		state.previewPanY = 0f;
	}

	@Override
	public void tick() {
		int solo = state.effectPreviewSoloLayer ? state.selectedLayerIndex : -1;
		AnimationData linkedAnim = state.effectPreviewWithAnim ? resolveLinkedAnimation() : null;
		if (state.effectPreviewPlaying) {
			effectTick++;
			burstDecayTicks = 0;
			if (linkedAnim != null) {
				int dur = Math.max(10, linkedAnim.durationTicks);
				int loopDur = Math.max(dur, linkedAnim.revealTick + 16);
				previewAnimTick += 1.0f;
				if (previewAnimTick >= loopDur) {
					previewAnimTick = 0f;
					firedAnimKeyframes.clear();
					revealBurstFired = false;
				}
				int tInt = Math.round(previewAnimTick);
				boolean kfTriggered = false;
				if (linkedAnim.keyframes != null) {
					for (int i = 0; i < linkedAnim.keyframes.size(); i++) {
						KeyframeData kf = linkedAnim.keyframes.get(i);
						if (kf != null && kf.triggerEffectId != null
								&& kf.triggerEffectId.equalsIgnoreCase(state.activeEffect.id)) {
							kfTriggered = true;
							if (kf.tick <= tInt && firedAnimKeyframes.add(i)) {
								simulator.emitEffectTick(state.activeEffect, 0, solo);
							}
						}
					}
				}
				if ("WIN".equalsIgnoreCase(state.effectSlot)) {
					if (!revealBurstFired && tInt >= linkedAnim.revealTick) {
						revealBurstFired = true;
						simulator.emitEffectTick(state.activeEffect, 0, solo);
					}
				} else if ("OPEN".equalsIgnoreCase(state.effectSlot) && !kfTriggered) {
					if (tInt == 0 || tInt < linkedAnim.revealTick) {
						simulator.emitEffectTick(state.activeEffect, tInt, solo);
					}
				} else if (!kfTriggered) {
					simulator.emitEffectTick(state.activeEffect, effectTick, solo);
				}
			} else {
				simulator.emitEffectTick(state.activeEffect, effectTick, solo);
			}
			simulator.stepTick();
		} else if (burstDecayTicks > 0) {
			burstDecayTicks--;
			simulator.stepTick();
		}
	}

	@Override
	public void onDeactivated() {
		resetAnimPlayback();
		burstDecayTicks = 0;
		draggingOrbit = false;
		draggingPan = false;
	}

	@Override
	public void renderOverlay(GuiGraphicsExtractor g, Font font, int mouseX, int mouseY) {
		if (isModalOpen()) return;
		double pps = ParticlePreviewSimulator.estimateParticlesPerSecond(state.activeEffect);
		String perfLabel = String.format(Locale.ROOT, "%.0f p/s [%s]", pps, ParticlePreviewSimulator.performanceLabel(pps));
		int perfColor = ParticlePreviewSimulator.performanceColor(pps);
		AnimationData linkedAnim = state.effectPreviewWithAnim ? resolveLinkedAnimation() : null;
		boolean showReward = linkedAnim != null
				&& ("WIN".equalsIgnoreCase(state.effectSlot) || hasKeyframeEffect(linkedAnim, state.activeEffect.id));

		String leftHud = (state.effectPreviewPlaying ? "LIVE FX" : "PAUSED")
				+ (linkedAnim != null ? " +ANIM " + Math.round(previewAnimTick) + "t" : "")
				+ (state.effectPreviewSoloLayer ? " (SOLO L" + (state.selectedLayerIndex + 1) + ")" : "")
				+ "  " + simulator.activeCount() + "pt";
		int leftCol = state.effectPreviewPlaying ? 0xFF4ADE80 : 0xFFFFD166;

		RenderOptions opts = new RenderOptions(
				state.effectPreviewShowModel,
				false,
				state.effectPreviewShowHolo,
				linkedAnim,
				linkedAnim != null ? previewAnimTick : 0f,
				showReward,
				simulator.particles(),
				leftHud,
				leftCol,
				perfLabel,
				perfColor,
				"Drag:Orbit Sh:Pan Space:Play"
		);
		viewport3D.render(g, font, canvasX, canvasY, canvasW, canvasH, state, mouseX, mouseY, opts);
	}

	@Override
	public boolean onMouseClickedOverlay(MouseButtonEvent event, boolean doubleClick) {
		if (isModalOpen()) return false;
		double mx = event.x();
		double my = event.y();
		if (mx < canvasX || mx > canvasX + canvasW || my < canvasY || my > canvasY + canvasH) {
			return false;
		}
		if (event.button() == 2 || event.hasShiftDown()) {
			draggingPan = true;
		} else {
			draggingOrbit = true;
		}
		return true;
	}

	@Override
	public boolean onMouseDragged(MouseButtonEvent event, double dragX, double dragY) {
		if (isModalOpen()) return false;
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
		draggingOrbit = false;
		draggingPan = false;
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
		if (isAnyTextBoxFocused()) return false;
		if (event.key() == InputConstants.KEY_SPACE) {
			state.effectPreviewPlaying = !state.effectPreviewPlaying;
			rebuild.run();
			return true;
		}
		return false;
	}

	private boolean isAnyTextBoxFocused() {
		for (StudioTextBox tb : textBoxes) {
			if (tb.isFocused()) return true;
		}
		return false;
	}

	private static String truncate(String s, int max) {
		if (s == null) return "";
		return s.length() <= max ? s : s.substring(0, max - 1) + "…";
	}
}
