package com.mopo.essentials.client.feature.cratestudio;

import com.mojang.blaze3d.platform.InputConstants;
import com.mopo.essentials.client.feature.cratestudio.CrateStudioModels.AnimationData;
import com.mopo.essentials.client.feature.cratestudio.CrateStudioModels.EffectData;
import com.mopo.essentials.client.feature.cratestudio.CrateStudioModels.KeyframeData;
import com.mopo.essentials.client.feature.cratestudio.Model3DPreviewCanvas.RenderOptions;
import com.mopo.fabriclib.client.config.StudioThemeConfig;
import com.mopo.fabriclib.client.gui.StudioTab;
import com.mopo.fabriclib.client.gui.StudioThemeRenderer;
import com.mopo.fabriclib.client.gui.widget.StudioButton;
import com.mopo.fabriclib.client.gui.widget.StudioListWidget;
import com.mopo.fabriclib.client.gui.widget.StudioSlider;
import com.mopo.fabriclib.client.gui.widget.StudioTextBox;
import com.mopo.fabriclib.client.gui.widget.StudioToggle;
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
 * Animation Studio with live 3D keyframe previewer, particle FX triggers, non-overlapping
 * reward reveal preview, interactive timeline scrubber, and performance meter.
 */
public class AnimationStudioTab extends StudioTab {
	private static final List<String> STYLES = List.of(
			"CUSTOM_TIMELINE", "ROULETTE_SPIN", "RISING_CRYSTAL", "ORBIT_REVEAL", "METEOR_DROP", "EXPLOSION_BURST"
	);
	private static final List<String> EASINGS = List.of(
			"LINEAR", "EASE_IN", "EASE_OUT", "EASE_IN_OUT", "BOUNCE",
			"ELASTIC", "BACK_OUT", "BACK_IN", "SMOOTH_STEP", "PULSE"
	);

	private final CrateStudioState state;
	private final Runnable rebuild;
	private final Runnable onSaveToServer;
	private final BiConsumer<String, Boolean> status;

	private final Model3DPreviewCanvas viewport3D = new Model3DPreviewCanvas();
	private final ParticlePreviewSimulator simulator = new ParticlePreviewSimulator();
	private final Set<Integer> firedKeyframeIndices = new HashSet<>();
	private final List<StudioTextBox> textBoxes = new ArrayList<>();
	private final CrateAssetPickerModal assetPicker = new CrateAssetPickerModal();

	private boolean revealBurstFired = false;
	private String inspectorTab = "TRANSFORM"; // TRANSFORM, EVENTS
	private int canvasX, canvasY, canvasW, canvasH;
	private int tlX, tlY, tlW, tlH;
	private boolean draggingOrbit = false;
	private boolean draggingPan = false;
	private boolean draggingScrubber = false;

	public AnimationStudioTab(CrateStudioState state, Runnable rebuild, Runnable onSaveToServer, BiConsumer<String, Boolean> status) {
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
		AnimationData a = state.activeAnimation;
		if (a.keyframes == null) a.keyframes = new ArrayList<>();
		a.sortKeyframes();
		if (state.selectedKeyframeIndex >= a.keyframes.size()) {
			state.selectedKeyframeIndex = Math.max(0, a.keyframes.size() - 1);
		}

		// Top toolbar
		int tx = x + 4;
		int ty = y + 3;
		adder.add(new StudioButton(tx, ty, 94, 17, "Anim: " + truncate(a.id, 9) + " ▾", StudioButton.Variant.CHIP, b -> openAnimPicker()));
		tx += 97;
		adder.add(new StudioButton(tx, ty, 46, 17, state.animPreviewPlaying ? "■ Pause" : "▶ Play",
				state.animPreviewPlaying ? StudioButton.Variant.DANGER : StudioButton.Variant.PRIMARY, b -> togglePlayback()));
		tx += 49;
		adder.add(new StudioButton(tx, ty, 34, 17, "Loop",
				state.animPreviewLoop ? StudioButton.Variant.PRIMARY : StudioButton.Variant.DEFAULT, b -> {
			state.animPreviewLoop = !state.animPreviewLoop;
			rebuild.run();
		}));
		tx += 37;
		adder.add(new StudioButton(tx, ty, 26, 17, "FX",
				state.animPreviewShowFx ? StudioButton.Variant.PRIMARY : StudioButton.Variant.DEFAULT, b -> {
			state.animPreviewShowFx = !state.animPreviewShowFx;
			if (!state.animPreviewShowFx) simulator.clear();
			rebuild.run();
		}));
		tx += 29;
		adder.add(new StudioButton(tx, ty, 42, 17, "Reward",
				state.animPreviewShowReward ? StudioButton.Variant.PRIMARY : StudioButton.Variant.DEFAULT, b -> {
			state.animPreviewShowReward = !state.animPreviewShowReward;
			rebuild.run();
		}));

		// Right-aligned toolbar actions
		int rxTop = x + width - 4;
		rxTop -= 40;
		adder.add(new StudioButton(rxTop, ty, 40, 17, "Save", StudioButton.Variant.PRIMARY, b -> {
			if (state.selectedCrate != null && !a.id.equals(state.selectedCrate.animationId)) {
				state.selectedCrate.animationId = a.id;
				state.markCrateDirty(state.selectedCrate);
			}
			onSaveToServer.run();
		}));
		rxTop -= 40;
		adder.add(new StudioButton(rxTop, ty, 38, 17, "World", StudioButton.Variant.DEFAULT, b -> {
			if (state.dirtyAnimations.contains(CrateStudioState.key(a.id))) {
				status.accept("Save to server first to preview changes in world.", true);
				return;
			}
			String modelId = state.selectedCrate != null ? state.selectedCrate.modelId : state.activeModel.id;
			if (!CrateStudioBridgeClient.previewAnimation(modelId, a.id)) {
				status.accept("Connect bridge for world playback.", true);
			}
		}));
		if (state.selectedCrate != null) {
			boolean applied = CrateStudioState.key(state.selectedCrate.animationId).equals(CrateStudioState.key(a.id));
			rxTop -= 46;
			adder.add(new StudioButton(rxTop, ty, 44, 17, applied ? "✓Used" : "Apply",
					applied ? StudioButton.Variant.CHIP : StudioButton.Variant.DEFAULT, b -> {
				state.selectedCrate.animationId = a.id;
				state.markCrateDirty(state.selectedCrate);
				status.accept("Applied animation \"" + a.id + "\" to crate \"" + state.selectedCrate.id + "\".", false);
				rebuild.run();
			}).setTooltipText("Assign this animation to the selected crate"));
		}
		rxTop -= 34;
		adder.add(new StudioButton(rxTop, ty, 32, 17, "+New", StudioButton.Variant.DEFAULT, b -> createNewAnim()));
		rxTop -= 32;
		adder.add(new StudioButton(rxTop, ty, 30, 17, "Dup", StudioButton.Variant.DEFAULT, b -> cloneActiveAnim())
				.setTooltipText("Clone current animation as a new custom animation"));

		// Bottom timeline bar geometry
		tlX = x + 4;
		tlW = width - 8;
		tlH = 38;
		tlY = y + height - tlH - 4;

		// Middle 3-column body geometry
		int bodyY = y + 24;
		int bodyH = Math.max(100, tlY - bodyY - 5);
		int leftW = Math.clamp(width / 4, 128, 158);
		int rightW = Math.clamp(width / 3, 166, 206);
		int lx = x + 4;
		int rx = x + width - rightW - 4;

		// Center live 3D canvas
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
		canvasH = Math.max(70, bodyH - 19);

		// Left column: anim ID + compact anim settings + keyframe list
		int ly = bodyY;
		StudioTextBox animIdBox = new StudioTextBox(font, lx, ly, leftW, 16, "Anim ID");
		animIdBox.setValue(a.id == null ? "" : a.id);
		animIdBox.setResponder(v -> {
			String next = v.trim();
			if (!next.isEmpty() && !next.equals(a.id)) {
				String oldId = a.id;
				a.id = next;
				state.renameAnimation(oldId, a);
			}
		});
		textBoxes.add(adder.add(animIdBox));
		ly += 18;
		adder.add(new StudioButton(lx, ly, leftW, 16, "Style: " + truncate(a.style, 13), StudioButton.Variant.CHIP, b -> {
			int idx = STYLES.indexOf(a.style);
			a.style = STYLES.get((idx + 1) % STYLES.size());
			state.markAnimationDirty(a);
			rebuild.run();
		}));
		ly += 18;
		adder.add(new StudioSlider(lx, ly, leftW, 15, "Dur: ", 10, 300, a.durationTicks, 2, true, v -> {
			int next = (int) Math.round(v);
			if (a.durationTicks != next) { a.durationTicks = next; state.markAnimationDirty(a); }
		}));
		ly += 17;
		adder.add(new StudioSlider(lx, ly, leftW, 15, "Rev: ", 0, Math.max(10, a.durationTicks), a.revealTick, 1, true, v -> {
			int next = (int) Math.round(v);
			if (a.revealTick != next) { a.revealTick = next; state.markAnimationDirty(a); }
		}));
		ly += 17;
		int halfL = (leftW - 4) / 2;
		adder.add(new StudioToggle(lx, ly, halfL, 15, "Lock", a.lockCrateWhileOpening, v -> {
			if (a.lockCrateWhileOpening != v) { a.lockCrateWhileOpening = v; state.markAnimationDirty(a); }
		}));
		adder.add(new StudioToggle(lx + halfL + 4, ly, leftW - halfL - 4, 15, "Holo", a.showRewardHologram, v -> {
			if (a.showRewardHologram != v) { a.showRewardHologram = v; state.markAnimationDirty(a); }
		}));
		ly += 18;

		int b3 = (leftW - 4) / 3;
		adder.add(new StudioButton(lx, ly, b3, 16, "+KF", StudioButton.Variant.PRIMARY, b -> {
			KeyframeData kf = new KeyframeData();
			kf.tick = Math.clamp(state.scrubberTick, 0, Math.max(10, a.durationTicks));
			a.keyframes.add(kf);
			a.sortKeyframes();
			state.selectedKeyframeIndex = a.keyframes.indexOf(kf);
			state.markAnimationDirty(a);
			rebuild.run();
		}));
		adder.add(new StudioButton(lx + b3 + 2, ly, b3, 16, "Dup", StudioButton.Variant.DEFAULT, b -> {
			if (state.selectedKeyframeIndex >= 0 && state.selectedKeyframeIndex < a.keyframes.size()) {
				KeyframeData copy = a.keyframes.get(state.selectedKeyframeIndex).copy();
				copy.tick = Math.min(Math.max(10, a.durationTicks), copy.tick);
				a.keyframes.add(copy);
				a.sortKeyframes();
				state.selectedKeyframeIndex = a.keyframes.indexOf(copy);
				state.scrubberTick = copy.tick;
				state.animPreviewTick = copy.tick;
				state.markAnimationDirty(a);
				rebuild.run();
			}
		}));
		adder.add(new StudioButton(lx + (b3 + 2) * 2, ly, leftW - (b3 + 2) * 2, 16, "Del", StudioButton.Variant.DANGER, b -> {
			if (state.selectedKeyframeIndex >= 0 && state.selectedKeyframeIndex < a.keyframes.size()) {
				a.keyframes.remove(state.selectedKeyframeIndex);
				state.selectedKeyframeIndex = Math.max(0, state.selectedKeyframeIndex - 1);
				state.markAnimationDirty(a);
				rebuild.run();
			}
		}));
		ly += 18;

		int kfListH = Math.max(36, bodyY + bodyH - ly);
		StudioListWidget<Integer> kfList = new StudioListWidget<>(lx, ly, leftW, kfListH, 19, en -> {
			if (en.data() != null) {
				state.selectedKeyframeIndex = en.data();
				KeyframeData kf = a.keyframes.get(en.data());
				state.scrubberTick = kf.tick;
				state.animPreviewTick = kf.tick;
				state.animPreviewPlaying = false;
				rebuild.run();
			}
		});
		int accent = StudioThemeConfig.get().getAccentRgb(0.5f);
		List<StudioListWidget.Entry<Integer>> kfEntries = new ArrayList<>();
		for (int i = 0; i < a.keyframes.size(); i++) {
			KeyframeData kf = a.keyframes.get(i);
			String sub = (kf.triggerEffectId != null && !kf.triggerEffectId.isBlank()) ? "FX:" + truncate(kf.triggerEffectId, 11)
					: truncate(kf.easing, 12);
			kfEntries.add(new StudioListWidget.Entry<>(i, Component.literal(kf.tick + "t " + truncate(kf.partTarget, 10)),
					sub, accent, i == state.selectedKeyframeIndex));
		}
		kfList.setEntries(kfEntries);
		adder.add(kfList);

		// Right column: Transform | Events inspector sub-tabs (prevents vertical crowding above timeline)
		int subW = (rightW - 4) / 2;
		adder.add(new StudioButton(rx, bodyY, subW, 17, "Transform",
				"TRANSFORM".equals(inspectorTab) ? StudioButton.Variant.PRIMARY : StudioButton.Variant.CHIP, b -> {
			inspectorTab = "TRANSFORM";
			rebuild.run();
		}));
		adder.add(new StudioButton(rx + subW + 4, bodyY, rightW - subW - 4, 17, "Events",
				"EVENTS".equals(inspectorTab) ? StudioButton.Variant.PRIMARY : StudioButton.Variant.CHIP, b -> {
			inspectorTab = "EVENTS";
			rebuild.run();
		}));

		if (state.selectedKeyframeIndex >= 0 && state.selectedKeyframeIndex < a.keyframes.size()) {
			KeyframeData kf = a.keyframes.get(state.selectedKeyframeIndex);
			int ry = bodyY + 21;
			if ("EVENTS".equals(inspectorTab)) {
				adder.add(new StudioButton(rx, ry, rightW, 16, "Easing: " + kf.easing, StudioButton.Variant.CHIP, b -> {
					int idx = EASINGS.indexOf(kf.easing);
					kf.easing = EASINGS.get((idx + 1) % EASINGS.size());
					state.markAnimationDirty(a);
					rebuild.run();
				}));
				ry += 20;
				StudioTextBox effBox = new StudioTextBox(font, rx, ry, rightW, 17, "Trigger Effect ID");
				effBox.setValue(kf.triggerEffectId == null ? "" : kf.triggerEffectId);
				effBox.setResponder(v -> {
					String next = v.trim();
					String prev = kf.triggerEffectId == null ? "" : kf.triggerEffectId;
					if (!next.equals(prev)) { kf.triggerEffectId = next; state.markAnimationDirty(a); }
				});
				textBoxes.add(adder.add(effBox));
				ry += 19;
				int clrW = 36;
				adder.add(new StudioButton(rx, ry, rightW - clrW - 3, 15, "Pick FX ▾", StudioButton.Variant.CHIP, b -> openKeyframeEffectPicker(a, kf)));
				adder.add(new StudioButton(rx + rightW - clrW, ry, clrW, 15, "Clear", StudioButton.Variant.DANGER, b -> {
					kf.triggerEffectId = "";
					state.markAnimationDirty(a);
					rebuild.run();
				}));
				ry += 19;
				StudioTextBox sndBox = new StudioTextBox(font, rx, ry, rightW, 17, "Sound / mopo:<track>");
				sndBox.setValue(kf.soundId == null ? "" : kf.soundId);
				sndBox.setResponder(v -> {
					String next = v.trim();
					String prev = kf.soundId == null ? "" : kf.soundId;
					if (!next.equals(prev)) { kf.soundId = next; state.markAnimationDirty(a); }
				});
				textBoxes.add(adder.add(sndBox));
				ry += 21;
				int halfR = (rightW - 4) / 2;
				adder.add(new StudioSlider(rx, ry, halfR, 15, "Vol: ", 0.0, 2.0, kf.volume, 0.05, false, v -> {
					float next = v.floatValue();
					if (Float.compare(kf.volume, next) != 0) { kf.volume = next; state.markAnimationDirty(a); }
				}));
				adder.add(new StudioSlider(rx + halfR + 4, ry, rightW - halfR - 4, 15, "Pit: ", 0.5, 2.0, kf.pitch, 0.05, false, v -> {
					float next = v.floatValue();
					if (Float.compare(kf.pitch, next) != 0) { kf.pitch = next; state.markAnimationDirty(a); }
				}));
			} else {
				StudioTextBox targetBox = new StudioTextBox(font, rx, ry, rightW, 16, "Part target (* or id)");
				targetBox.setValue(kf.partTarget);
				targetBox.setResponder(v -> {
					String next = v.trim();
					if (!next.equals(kf.partTarget)) { kf.partTarget = next; state.markAnimationDirty(a); }
				});
				textBoxes.add(adder.add(targetBox));
				ry += 19;
				adder.add(new StudioSlider(rx, ry, rightW, 15, "Tick: ", 0, Math.max(10, a.durationTicks), kf.tick, 1, true, v -> {
					int next = (int) Math.round(v);
					if (kf.tick != next) {
						kf.tick = next;
						state.scrubberTick = next;
						state.animPreviewTick = next;
						state.markAnimationDirty(a);
					}
				}));
				ry += 17;
				int halfR = (rightW - 4) / 2;
				adder.add(new StudioSlider(rx, ry, halfR, 15, "OX: ", -2.0, 2.0, kf.offsetX, 0.05, false, v -> {
					if (Double.compare(kf.offsetX, v) != 0) { kf.offsetX = v; state.markAnimationDirty(a); }
				}));
				adder.add(new StudioSlider(rx + halfR + 4, ry, rightW - halfR - 4, 15, "OZ: ", -2.0, 2.0, kf.offsetZ, 0.05, false, v -> {
					if (Double.compare(kf.offsetZ, v) != 0) { kf.offsetZ = v; state.markAnimationDirty(a); }
				}));
				ry += 17;
				adder.add(new StudioSlider(rx, ry, rightW, 15, "OY: ", -2.0, 4.0, kf.offsetY, 0.05, false, v -> {
					if (Double.compare(kf.offsetY, v) != 0) { kf.offsetY = v; state.markAnimationDirty(a); }
				}));
				ry += 17;
				adder.add(new StudioSlider(rx, ry, halfR, 15, "RX: ", -360, 360, kf.rotX, 5, false, v -> {
					if (Double.compare(kf.rotX, v) != 0) { kf.rotX = v; state.markAnimationDirty(a); }
				}));
				adder.add(new StudioSlider(rx + halfR + 4, ry, rightW - halfR - 4, 15, "RZ: ", -360, 360, kf.rotZ, 5, false, v -> {
					if (Double.compare(kf.rotZ, v) != 0) { kf.rotZ = v; state.markAnimationDirty(a); }
				}));
				ry += 17;
				adder.add(new StudioSlider(rx, ry, rightW, 15, "RY: ", -720, 720, kf.rotY, 15, false, v -> {
					if (Double.compare(kf.rotY, v) != 0) { kf.rotY = v; state.markAnimationDirty(a); }
				}));
				ry += 17;
				adder.add(new StudioSlider(rx, ry, rightW, 15, "Scale: ", 0.1, 3.0, kf.scale, 0.05, false, v -> {
					if (Double.compare(kf.scale, v) != 0) { kf.scale = v; state.markAnimationDirty(a); }
				}));
				ry += 18;
				adder.add(new StudioButton(rx, ry, rightW, 16, "Easing: " + kf.easing, StudioButton.Variant.CHIP, b -> {
					int idx = EASINGS.indexOf(kf.easing);
					kf.easing = EASINGS.get((idx + 1) % EASINGS.size());
					state.markAnimationDirty(a);
					rebuild.run();
				}));
			}
		}

		if (assetPicker.isOpen()) {
			assetPicker.build(font, adder, x, y, width, height, state, textBoxes);
		}
	}

	private void togglePlayback() {
		state.animPreviewPlaying = !state.animPreviewPlaying;
		if (state.animPreviewPlaying) {
			int dur = Math.max(10, state.activeAnimation.durationTicks);
			if (state.scrubberTick >= dur) {
				state.scrubberTick = 0;
				state.animPreviewTick = 0f;
			} else {
				state.animPreviewTick = state.scrubberTick;
			}
			resetPlaybackTriggers();
		}
		rebuild.run();
	}

	private void resetPlaybackTriggers() {
		firedKeyframeIndices.clear();
		revealBurstFired = false;
		simulator.clear();
	}

	private void setCamera(float yaw, float pitch, float zoom) {
		state.previewYaw = yaw;
		state.previewPitch = pitch;
		state.previewZoom = zoom;
		state.previewPanX = 0f;
		state.previewPanY = 0f;
	}

	private void createNewAnim() {
		AnimationData na = new AnimationData();
		na.id = state.uniqueAssetId("custom_anim", state.allAnimationKeys());
		na.name = na.id;
		KeyframeData k0 = new KeyframeData();
		k0.tick = 0;
		k0.partTarget = "*";
		na.keyframes.add(k0);
		state.activeAnimation = na;
		state.selectedKeyframeIndex = 0;
		state.scrubberTick = 0;
		state.animPreviewTick = 0f;
		resetPlaybackTriggers();
		state.markAnimationDirty(na);
		rebuild.run();
		status.accept("Created new animation: " + na.id, false);
	}

	private void cloneActiveAnim() {
		String newId = state.uniqueAssetId(state.activeAnimation.id + "_copy", state.allAnimationKeys());
		AnimationData copy = CrateStudioState.cloneAnimation(state.activeAnimation, newId);
		state.activeAnimation = copy;
		state.selectedKeyframeIndex = 0;
		state.scrubberTick = 0;
		state.animPreviewTick = 0f;
		resetPlaybackTriggers();
		state.markAnimationDirty(copy);
		rebuild.run();
		status.accept("Cloned animation to: " + copy.id, false);
	}

	private void openAnimPicker() {
		assetPicker.open(CrateAssetPickerModal.Kind.ANIMATION, "Select or Manage Animations", state.activeAnimation.id,
				new CrateAssetPickerModal.Callbacks(
						id -> {
							AnimationData cached = state.animationsById.get(CrateStudioState.key(id));
							if (cached != null) {
								state.activeAnimation = cached;
								state.selectedKeyframeIndex = 0;
								state.scrubberTick = 0;
								state.animPreviewTick = 0f;
								resetPlaybackTriggers();
								rebuild.run();
								status.accept("Opened animation: " + id, false);
								return;
							}
							if (CrateStudioBridgeClient.isConnected()) {
								CrateStudioBridgeClient.requestAnimation(id);
								status.accept("Loading animation: " + id, false);
							}
							rebuild.run();
						},
						this::createNewAnim,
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
							state.scrubberTick = 0;
							state.animPreviewTick = 0f;
							resetPlaybackTriggers();
							state.markAnimationDirty(copy);
							rebuild.run();
							status.accept("Cloned animation to: " + copy.id, false);
						},
						id -> {
							state.markAnimationDeleted(id);
							status.accept("Marked animation \"" + id + "\" for deletion.", false);
						},
						rebuild
				));
		rebuild.run();
	}

	private void openKeyframeEffectPicker(AnimationData a, KeyframeData kf) {
		assetPicker.open(CrateAssetPickerModal.Kind.EFFECT, "Pick Effect for Keyframe (" + kf.tick + "t)",
				kf.triggerEffectId == null ? "" : kf.triggerEffectId,
				new CrateAssetPickerModal.Callbacks(
						id -> {
							kf.triggerEffectId = id;
							state.markAnimationDirty(a);
							if (!state.effectsById.containsKey(CrateStudioState.key(id))
									&& CrateStudioBridgeClient.isConnected()) {
								CrateStudioBridgeClient.requestEffect(id);
							}
							status.accept("Linked effect \"" + id + "\" to keyframe at " + kf.tick + "t.", false);
							rebuild.run();
						},
						() -> {
							CrateStudioModels.EffectData ne = new CrateStudioModels.EffectData();
							ne.id = state.uniqueAssetId("custom_effect", state.allEffectKeys());
							ne.name = ne.id;
							ne.layers.add(new CrateStudioModels.EffectLayerData());
							state.markEffectDirty(ne);
							kf.triggerEffectId = ne.id;
							state.markAnimationDirty(a);
							status.accept("Created & linked effect \"" + ne.id + "\" at " + kf.tick + "t.", false);
							rebuild.run();
						},
						id -> {
							CrateStudioModels.EffectData src = state.effectsById.get(CrateStudioState.key(id));
							if (src == null) {
								status.accept("Open effect first to clone it.", true);
								return;
							}
							String newId = state.uniqueAssetId(id + "_copy", state.allEffectKeys());
							CrateStudioModels.EffectData copy = CrateStudioState.cloneEffect(src, newId);
							state.markEffectDirty(copy);
							kf.triggerEffectId = copy.id;
							state.markAnimationDirty(a);
							status.accept("Cloned & linked effect \"" + copy.id + "\" at " + kf.tick + "t.", false);
							rebuild.run();
						},
						id -> {
							state.markEffectDeleted(id);
							status.accept("Marked effect \"" + id + "\" for deletion.", false);
						},
						rebuild
				));
		rebuild.run();
	}

	@Override
	public void tick() {
		AnimationData a = state.activeAnimation;
		int dur = Math.max(10, a.durationTicks);
		if (state.animPreviewPlaying) {
			float prevTick = state.animPreviewTick;
			float nextTick = prevTick + 1.0f;
			if (nextTick >= dur) {
				if (state.animPreviewLoop) {
					nextTick = 0f;
					resetPlaybackTriggers();
				} else {
					nextTick = dur;
					state.animPreviewPlaying = false;
				}
			}
			state.animPreviewTick = nextTick;
			state.scrubberTick = Math.round(nextTick);

			if (state.animPreviewShowFx) {
				int tInt = Math.round(nextTick);
				if (nextTick < a.revealTick && state.selectedCrate != null && state.selectedCrate.openEffectId != null) {
					EffectData openFx = state.effectsById.get(CrateStudioState.key(state.selectedCrate.openEffectId));
					if (openFx != null) simulator.emitEffectTick(openFx, tInt, -1);
				}
				if (a.keyframes != null) {
					for (int i = 0; i < a.keyframes.size(); i++) {
						KeyframeData kf = a.keyframes.get(i);
						if (kf != null && kf.tick <= tInt && firedKeyframeIndices.add(i)) {
							if (kf.triggerEffectId != null && !kf.triggerEffectId.isBlank()) {
								EffectData fx = state.effectsById.get(CrateStudioState.key(kf.triggerEffectId));
								if (fx != null) simulator.emitEffectBurst(fx);
							}
						}
					}
				}
				if (!revealBurstFired && tInt >= a.revealTick) {
					revealBurstFired = true;
					if (state.selectedCrate != null && state.selectedCrate.winEffectId != null) {
						EffectData winFx = state.effectsById.get(CrateStudioState.key(state.selectedCrate.winEffectId));
						if (winFx != null) simulator.emitEffectBurst(winFx);
					}
				}
				simulator.stepTick();
			}
		} else if (state.animPreviewShowFx && simulator.activeCount() > 0) {
			simulator.stepTick();
		}
	}

	@Override
	public void onDeactivated() {
		simulator.clear();
		firedKeyframeIndices.clear();
		revealBurstFired = false;
		draggingOrbit = false;
		draggingPan = false;
		draggingScrubber = false;
	}

	@Override
	public void renderOverlay(GuiGraphicsExtractor g, Font font, int mouseX, int mouseY) {
		if (isModalOpen()) return;
		AnimationData a = state.activeAnimation;
		int dur = Math.max(10, a.durationTicks);
		float activeTick = state.animPreviewPlaying ? state.animPreviewTick : state.scrubberTick;

		int partsCount = (state.activeModel != null && state.activeModel.parts != null) ? state.activeModel.parts.size() : 0;
		String perfBadge = partsCount + " Parts";
		int perfColor = partsCount <= 18 ? 0xFF4ADE80 : (partsCount <= 28 ? 0xFFFFD166 : 0xFFF87171);
		if (state.animPreviewShowFx && simulator.activeCount() > 0) {
			perfBadge += " | " + simulator.activeCount() + "pt";
		}
		String leftHud = (state.animPreviewPlaying ? "PLAY " : "SCRUB ") + Math.round(activeTick) + "/" + dur + "t";
		int leftCol = state.animPreviewPlaying ? 0xFF4ADE80 : 0xFFFFD166;

		RenderOptions opts = new RenderOptions(
				true,
				false,
				a.showRewardHologram,
				a,
				activeTick,
				state.animPreviewShowReward && a.showRewardHologram,
				state.animPreviewShowFx ? simulator.particles() : null,
				leftHud,
				leftCol,
				perfBadge,
				perfColor,
				"Drag:Orbit Sh:Pan Space:Play"
		);
		viewport3D.render(g, font, canvasX, canvasY, canvasW, canvasH, state, mouseX, mouseY, opts);

		// Bottom timeline scrubber
		StudioThemeRenderer.drawPanel(g, tlX, tlY, tlW, tlH, StudioThemeConfig.get().getCardBgArgb(), 0x44FFFFFF);
		int trackLeft = tlX + 8;
		int trackRight = tlX + tlW - 8;
		int trackW = Math.max(10, trackRight - trackLeft);
		int midY = tlY + tlH / 2;
		g.fill(trackLeft, midY - 1, trackRight, midY + 1, 0x55FFFFFF);

		// Tick markers every 10t
		for (int t = 0; t <= dur; t += 10) {
			int tx = trackLeft + (int) ((long) t * trackW / dur);
			g.fill(tx, midY - 3, tx + 1, midY + 3, 0x33FFFFFF);
		}

		// Reveal tick marker (gold)
		int revX = trackLeft + (int) ((long) Math.clamp(a.revealTick, 0, dur) * trackW / dur);
		g.fill(revX - 1, tlY + 4, revX + 1, tlY + tlH - 4, 0xFFFFD166);
		g.text(font, "R", revX - 2, tlY + 3, 0xFFFFD166, false);

		// Keyframe markers
		int accent = 0xFF000000 | StudioThemeConfig.get().getAccentRgb(0.5f);
		for (int i = 0; i < a.keyframes.size(); i++) {
			KeyframeData kf = a.keyframes.get(i);
			int kx = trackLeft + (int) ((long) Math.clamp(kf.tick, 0, dur) * trackW / dur);
			int col = (i == state.selectedKeyframeIndex) ? accent : 0xFF94A3B8;
			g.fill(kx - 3, midY - 6, kx + 3, midY + 6, col);
			if (kf.triggerEffectId != null && !kf.triggerEffectId.isBlank()) {
				g.fill(kx - 1, midY - 9, kx + 1, midY - 7, 0xFF38BDF8);
			}
		}

		// Playhead
		int phX = trackLeft + (int) ((long) Math.clamp(Math.round(activeTick), 0, dur) * trackW / dur);
		g.fill(phX, tlY + 2, phX + 1, tlY + tlH - 2, 0xFFFFFFFF);

		g.text(font, "0t", trackLeft, tlY + tlH - 10, StudioThemeRenderer.textMuted(), false);
		String curLabel = String.format(Locale.ROOT, "%dt / %dt", Math.round(activeTick), dur);
		g.centeredText(font, curLabel, tlX + tlW / 2, tlY + tlH - 10, StudioThemeRenderer.textPrimary());
		g.text(font, dur + "t", trackRight - font.width(dur + "t"), tlY + tlH - 10, StudioThemeRenderer.textMuted(), false);
	}

	private void scrubAt(double mx) {
		AnimationData a = state.activeAnimation;
		int trackLeft = tlX + 8;
		int trackW = Math.max(10, tlW - 16);
		int dur = Math.max(10, a.durationTicks);
		double frac = Math.clamp((mx - trackLeft) / trackW, 0.0, 1.0);
		int tick = (int) Math.round(frac * dur);
		state.scrubberTick = tick;
		state.animPreviewTick = tick;
		state.animPreviewPlaying = false;
	}

	@Override
	public boolean onMouseClickedOverlay(MouseButtonEvent event, boolean doubleClick) {
		if (isModalOpen()) return false;
		double mx = event.x();
		double my = event.y();
		if (mx >= tlX && mx <= tlX + tlW && my >= tlY && my <= tlY + tlH) {
			scrubAt(mx);
			draggingScrubber = true;
			// Select nearest keyframe if within 5 ticks
			AnimationData a = state.activeAnimation;
			int best = -1;
			int bestDist = 6;
			for (int i = 0; i < a.keyframes.size(); i++) {
				int d = Math.abs(a.keyframes.get(i).tick - state.scrubberTick);
				if (d < bestDist) {
					bestDist = d;
					best = i;
				}
			}
			if (best >= 0 && best != state.selectedKeyframeIndex) {
				state.selectedKeyframeIndex = best;
				rebuild.run();
			}
			return true;
		}
		if (mx >= canvasX && mx <= canvasX + canvasW && my >= canvasY && my <= canvasY + canvasH) {
			if (event.button() == 2 || event.hasShiftDown()) {
				draggingPan = true;
			} else {
				draggingOrbit = true;
			}
			return true;
		}
		return false;
	}

	@Override
	public boolean onMouseDragged(MouseButtonEvent event, double dragX, double dragY) {
		if (isModalOpen()) return false;
		if (draggingScrubber) {
			scrubAt(event.x());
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
		draggingScrubber = false;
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
		int key = event.key();
		if (key == InputConstants.KEY_SPACE) {
			togglePlayback();
			return true;
		}
		if (key == InputConstants.KEY_LEFT || key == InputConstants.KEY_RIGHT) {
			int step = event.hasShiftDown() ? 5 : 1;
			int dir = key == InputConstants.KEY_RIGHT ? 1 : -1;
			int dur = Math.max(10, state.activeAnimation.durationTicks);
			state.animPreviewPlaying = false;
			state.scrubberTick = Math.clamp(state.scrubberTick + dir * step, 0, dur);
			state.animPreviewTick = state.scrubberTick;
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
