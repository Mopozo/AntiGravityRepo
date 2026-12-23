package com.mopo.essentials.client.feature.soundstudio;

import com.mopo.essentials.client.feature.soundstudio.SoundClipOperations.CutResult;
import com.mopo.essentials.client.feature.soundstudio.SoundStudioModels.SoundClip;
import com.mopo.essentials.client.feature.soundstudio.SoundStudioModels.SoundTrackLane;
import com.mopo.essentials.client.feature.soundstudio.SoundStudioState.SubView;
import com.mopo.fabriclib.client.gui.StudioTab;
import com.mopo.fabriclib.client.gui.StudioThemeRenderer;
import com.mopo.fabriclib.client.gui.widget.StudioButton;
import com.mopo.fabriclib.client.gui.widget.StudioSlider;
import com.mopo.fabriclib.client.gui.widget.StudioTextBox;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.Locale;
import java.util.function.BiConsumer;

/**
 * FL Studio–style multi-track Sound Studio tab hosted inside {@link SoundStudioScreen}.
 * Provides transport controls, BPM/grid snap, Split/Cut at playhead (selected track only),
 * searchable drag-and-drop sound browser, timeline editor with Vault-style right-click
 * context menus, full Clip Properties editor, Track Rename dialog, and Saved Tracks sub-tab.
 */
public final class SoundStudioTab extends StudioTab {
	private final Runnable rebuildCallback;
	private final BiConsumer<String, Boolean> statusCallback;

	private final SoundStudioState state = new SoundStudioState();
	private final SoundTimelineWidget timeline;
	private final SoundBrowserPanel browser;
	private final SoundSavedTracksView savedView;

	private StudioTextBox renameBox;
	private StudioButton zoomResetBtn;

	public SoundStudioTab(Runnable rebuildCallback, BiConsumer<String, Boolean> statusCallback) {
		this.rebuildCallback = rebuildCallback;
		this.statusCallback = statusCallback;
		this.timeline = new SoundTimelineWidget(
				state,
				this::rebuildInspectorSoon,
				() -> showStatus("Updated track \"" + state.project.name + "\".", false),
				new SoundTimelineWidget.ContextMenuListener() {
					@Override
					public void onClipRightClick(SoundClip clip, double mx, double my) {
						openClipContextMenu(clip, mx, my);
					}

					@Override
					public void onTrackHeaderRightClick(int trackIndex, double mx, double my) {
						openTrackHeaderContextMenu(trackIndex, mx, my);
					}

					@Override
					public void onEmptyLaneRightClick(int trackIndex, double timeSec, double mx, double my) {
						openEmptyLaneContextMenu(trackIndex, timeSec, mx, my);
					}
				}
		);
		this.timeline.setOnZoomChanged(this::refreshZoomButtonLabel);
		this.browser = new SoundBrowserPanel(
				state,
				() -> {
					SoundTrackLane lane = state.selectedTrack();
					String tName = lane != null ? lane.name : ("Track " + (state.selectedTrackIndex + 1));
					showStatus("Added sound clip to " + tName + ".", false);
					rebuildCallback.run();
				},
				this::openBrowserSoundContextMenu
		);
		this.savedView = new SoundSavedTracksView(
				statusCallback,
				state,
				rebuildCallback,
				() -> {
					state.subView = SubView.STUDIO;
					rebuildCallback.run();
				}
		);
	}

	private void showStatus(String msg, boolean error) {
		statusCallback.accept(msg, error);
	}

	private void rebuildInspectorSoon() {
		if (state.dragMode == SoundStudioState.DragMode.NONE) {
			rebuildCallback.run();
		}
	}

	private void refreshZoomButtonLabel() {
		if (zoomResetBtn != null) {
			zoomResetBtn.setMessage(Component.literal(state.zoomLabel()));
		}
	}

	@Override
	protected void build(Font font, WidgetAdder adder) {
		renameBox = null;
		zoomResetBtn = null;
		for (SoundClip clip : state.project.clips) {
			Identifier id = Identifier.tryParse(clip.soundId);
			if (id != null) {
				clip.sourceDurationSec = SoundDurationCache.getDurationSec(id);
			}
		}

		// Modal: Clip Properties Editor
		if (state.editingClipId != null) {
			SoundClip clip = state.project.findClip(state.editingClipId);
			if (clip != null) {
				buildClipPropertiesView(clip, font, adder);
				return;
			}
			state.editingClipId = null;
		}

		// Modal: Rename Track
		if (state.renamingTrackIndex >= 0 && state.renamingTrackIndex < state.project.tracks.size()) {
			buildTrackRenameView(state.project.tracks.get(state.renamingTrackIndex), font, adder);
			return;
		}
		state.renamingTrackIndex = -1;

		int tx = x;
		int ty = y;
		adder.add(selectedChip(tx, ty, 48, 18, "Studio", state.subView == SubView.STUDIO, () -> {
			state.subView = SubView.STUDIO;
			rebuildCallback.run();
		}));
		tx += 50;
		adder.add(selectedChip(tx, ty, 68, 18, "Saved Tracks", state.subView == SubView.SAVED_TRACKS, () -> {
			state.subView = SubView.SAVED_TRACKS;
			rebuildCallback.run();
		}));
		tx += 71;

		if (state.subView == SubView.SAVED_TRACKS) {
			savedView.build(x, y + 24, width, height - 24, font, adder::add);
			return;
		}

		boolean playing = SoundStudioAudioEngine.isPlaying();
		adder.add(new StudioButton(tx, ty, 38, 18, playing ? "Pause" : "Play", StudioButton.Variant.PRIMARY, b -> {
			if (SoundStudioAudioEngine.isPlaying()) {
				SoundStudioAudioEngine.pause();
			} else {
				SoundStudioAudioEngine.play(state.project, SoundStudioAudioEngine.getPlayheadSec());
			}
			rebuildCallback.run();
		}));
		tx += 40;
		adder.add(new StudioButton(tx, ty, 30, 18, "Stop", StudioButton.Variant.DEFAULT, b -> {
			SoundStudioAudioEngine.stop();
			SoundStudioAudioEngine.seek(0.0);
			rebuildCallback.run();
		}));
		tx += 32;
		adder.add(selectedChip(tx, ty, 32, 18, "Loop", state.project.loopEnabled, () -> {
			state.project.loopEnabled = !state.project.loopEnabled;
			rebuildCallback.run();
		}));
		tx += 34;
		adder.add(selectedChip(tx, ty, 32, 18, "Snap", state.snapToGrid, () -> {
			state.snapToGrid = !state.snapToGrid;
			rebuildCallback.run();
		}));
		tx += 34;

		// Split / Cut menu anchored below this button
		StudioButton splitBtn = new StudioButton(tx, ty, 34, 18, "Split", StudioButton.Variant.DEFAULT, b ->
				openSplitToolbarMenu(b.getX(), b.getY() + b.getHeight() + 2));
		splitBtn.setTooltipText("Cut or split the selected track at the playhead");
		adder.add(splitBtn);
		tx += 36;

		if (tx + 64 <= x + width - 40) {
			adder.add(new StudioButton(tx, ty, 64, 18, state.edgeMode.label, StudioButton.Variant.CHIP, b -> {
				state.edgeMode = state.edgeMode.toggle();
				rebuildCallback.run();
			}));
			tx += 67;
		}
		if (tx + 36 <= x + width - 40) {
			StudioButton bpmMinus = new StudioButton(tx, ty, 16, 18, "-", StudioButton.Variant.DEFAULT, b -> {
				int step = Minecraft.getInstance().hasShiftDown() ? 1 : 5;
				state.project.bpm = Math.max(40, state.project.bpm - step);
				rebuildCallback.run();
			});
			bpmMinus.setTooltipText("BPM -5 (Shift: -1)");
			adder.add(bpmMinus);
			tx += 17;
			StudioButton bpmPlus = new StudioButton(tx, ty, 16, 18, "+", StudioButton.Variant.DEFAULT, b -> {
				int step = Minecraft.getInstance().hasShiftDown() ? 1 : 5;
				state.project.bpm = Math.min(240, state.project.bpm + step);
				rebuildCallback.run();
			});
			bpmPlus.setTooltipText("BPM +5 (Shift: +1)");
			adder.add(bpmPlus);
			tx += 20;
		}
		if (tx + 74 <= x + width - 40) {
			StudioButton zoomOutBtn = new StudioButton(tx, ty, 18, 18, "Z-", StudioButton.Variant.DEFAULT, b ->
					timeline.zoomAroundPlayhead(1.0 / 1.25));
			zoomOutBtn.setTooltipText("Zoom Out (Ctrl+Scroll / -)");
			adder.add(zoomOutBtn);
			tx += 19;
			zoomResetBtn = new StudioButton(tx, ty, 34, 18, state.zoomLabel(), StudioButton.Variant.CHIP, b ->
					timeline.resetZoom());
			zoomResetBtn.setTooltipText("Reset Zoom to 1.0x (0)");
			adder.add(zoomResetBtn);
			tx += 35;
			StudioButton zoomInBtn = new StudioButton(tx, ty, 18, 18, "Z+", StudioButton.Variant.DEFAULT, b ->
					timeline.zoomAroundPlayhead(1.25));
			zoomInBtn.setTooltipText("Zoom In (Ctrl+Scroll / +)");
			adder.add(zoomInBtn);
			tx += 21;
		}
		if (tx + 44 <= x + width - 40) {
			adder.add(new StudioButton(tx, ty, 44, 18, "+ Track", StudioButton.Variant.DEFAULT, b -> {
				addNewTrack();
				rebuildCallback.run();
			}));
			tx += 47;
		}
		if (tx + 38 <= x + width) {
			adder.add(new StudioButton(x + width - 38, ty, 38, 18, "Save", StudioButton.Variant.PRIMARY, b -> {
				SoundProjectStorage.save(state.project);
				showStatus("Saved \"" + state.project.name + "\" to Saved Tracks.", false);
			}));
		}

		int bodyY = y + 24;
		int inspectorH = 68;
		int bodyH = Math.max(96, height - 24 - inspectorH - 4);
		int browserW = Math.clamp(width / 4 + 12, 128, 190);

		StudioTextBox search = new StudioTextBox(font, x, bodyY, browserW, 16, "Search sounds...");
		search.setValue(state.browserSearch);
		search.setResponder(v -> state.browserSearch = v);
		adder.add(search);

		int chipX = x;
		int chipY = bodyY + 19;
		for (int i = 0; i < 4; i++) {
			String cat = SoundBrowserPanel.CATEGORIES[i];
			int cw = (browserW - 6) / 4;
			adder.add(selectedChip(chipX, chipY, cw, 14, cap(cat), cat.equals(state.browserCategory), () -> {
				state.browserCategory = cat;
				state.browserScroll = 0;
				rebuildCallback.run();
			}));
			chipX += cw + 2;
		}
		chipX = x;
		chipY += 16;
		for (int i = 4; i < SoundBrowserPanel.CATEGORIES.length; i++) {
			String cat = SoundBrowserPanel.CATEGORIES[i];
			int cw = (browserW - 6) / 4;
			adder.add(selectedChip(chipX, chipY, cw, 14, cap(cat), cat.equals(state.browserCategory), () -> {
				state.browserCategory = cat;
				state.browserScroll = 0;
				rebuildCallback.run();
			}));
			chipX += cw + 2;
		}

		int browserListY = chipY + 17;
		browser.setBounds(x, browserListY, browserW, Math.max(40, bodyY + bodyH - browserListY));
		timeline.setBounds(x + browserW + 6, bodyY, Math.max(120, width - browserW - 6), bodyH);

		buildClipInspector(x, bodyY + bodyH + 4, width, adder);
	}

	private void buildClipInspector(int ix, int iy, int iw, WidgetAdder adder) {
		SoundClip clip = state.project.findClip(state.selectedClipId);
		if (clip == null) {
			return;
		}
		int colW = Math.max(70, (iw - 20) / 5);
		int sy = iy + 18;
		int sy2 = iy + 40;

		adder.add(new StudioSlider(ix, sy, colW, 18, "Vol", 0.0, 2.0, clip.volume, 0.01, false,
				v -> clip.volume = v.floatValue()));

		StudioSlider pitchSlider = new StudioSlider(ix + (colW + 4), sy, colW, 18, "Pitch", 0.5, 2.0, clip.pitch, 0.01, false,
				v -> clip.pitch = v.floatValue());
		adder.add(pitchSlider);

		adder.add(new StudioSlider(ix + (colW + 4) * 2, sy, colW, 18, "Speed", 0.25, 4.0, clip.speed, 0.01, false,
				v -> {
					clip.speed = v.floatValue();
					if (clip.linkPitchSpeed) {
						clip.pitch = Math.clamp(clip.speed, 0.5f, 2.0f);
						pitchSlider.setValue(clip.pitch);
					}
				}));

		adder.add(new StudioSlider(ix + (colW + 4) * 3, sy, colW, 18, "In(s)", 0.0,
				Math.max(0.05, clip.sourceDurationSec - 0.01), clip.trimStartSec, 0.01, false,
				v -> clip.trimStartSec = Math.min(v.floatValue(), clip.effectiveTrimEnd() - 0.01f)));

		adder.add(new StudioSlider(ix + (colW + 4) * 4, sy, colW, 18, "Out(s)", 0.01,
				Math.max(0.05, clip.sourceDurationSec), clip.effectiveTrimEnd(), 0.01, false,
				v -> clip.trimEndSec = Math.max(v.floatValue(), clip.trimStartSec + 0.01f)));

		adder.add(selectedChip(ix, sy2, 86, 18, "Link Pitch/Spd", clip.linkPitchSpeed, () -> {
			clip.linkPitchSpeed = !clip.linkPitchSpeed;
			rebuildCallback.run();
		}));
		adder.add(new StudioButton(ix + 90, sy2, 56, 18, "Audition", StudioButton.Variant.PRIMARY, b ->
				SoundStudioAudioEngine.previewClip(clip)));
		adder.add(new StudioButton(ix + 150, sy2, 52, 18, "Edit...", StudioButton.Variant.DEFAULT, b -> {
			state.editingClipId = clip.id;
			rebuildCallback.run();
		}));
		adder.add(new StudioButton(ix + 206, sy2, 62, 18, "Reset Trim", StudioButton.Variant.DEFAULT, b -> {
			clip.trimStartSec = 0.0f;
			clip.trimEndSec = 0.0f;
			clip.speed = 1.0f;
			clip.pitch = 1.0f;
			rebuildCallback.run();
		}));
		adder.add(new StudioButton(ix + iw - 54, sy2, 54, 18, "Delete", StudioButton.Variant.DANGER, b -> {
			state.project.clips.remove(clip);
			state.selectedClipId = null;
			rebuildCallback.run();
		}));
	}

	private void buildClipPropertiesView(SoundClip clip, Font font, WidgetAdder adder) {
		int pad = 10;
		int panelW = Math.min(width - 20, 440);
		int px = x + (width - panelW) / 2;
		int py = y + 10;

		adder.add(new StudioButton(px + panelW - 60, py, 60, 18, "Done", StudioButton.Variant.PRIMARY, b -> {
			state.editingClipId = null;
			rebuildCallback.run();
		}));

		int sy = py + 34;
		int halfW = (panelW - pad) / 2;
		int numBoxW = 48;
		int sliderW = Math.max(60, halfW - numBoxW - 4);
		boolean[] syncing = {false};

		// Volume
		StudioTextBox volBox = new StudioTextBox(font, px + sliderW + 4, sy, numBoxW, 18, "Vol");
		volBox.setValue(fmt3(clip.volume));
		StudioSlider volSlider = new StudioSlider(px, sy, sliderW, 18, "Volume", 0.0, 2.0, clip.volume, 0.01, false, v -> {
			clip.volume = v.floatValue();
			if (!syncing[0]) {
				syncing[0] = true;
				volBox.setValue(fmt3(clip.volume));
				syncing[0] = false;
			}
		});
		volBox.setResponder(v -> {
			if (syncing[0]) return;
			Double p = parseDouble(v);
			if (p != null) {
				clip.volume = (float) Math.clamp(p, 0.0, 2.0);
				syncing[0] = true;
				volSlider.setValue(clip.volume);
				syncing[0] = false;
			}
		});
		adder.add(volSlider);
		adder.add(volBox);

		// Pitch
		int rx = px + halfW + pad;
		StudioTextBox pitchBox = new StudioTextBox(font, rx + sliderW + 4, sy, numBoxW, 18, "Pitch");
		pitchBox.setValue(fmt3(clip.pitch));
		StudioSlider pitchSlider = new StudioSlider(rx, sy, sliderW, 18, "Pitch", 0.5, 2.0, clip.pitch, 0.01, false, v -> {
			clip.pitch = v.floatValue();
			if (!syncing[0]) {
				syncing[0] = true;
				pitchBox.setValue(fmt3(clip.pitch));
				syncing[0] = false;
			}
		});
		pitchBox.setResponder(v -> {
			if (syncing[0]) return;
			Double p = parseDouble(v);
			if (p != null) {
				clip.pitch = (float) Math.clamp(p, 0.5, 2.0);
				syncing[0] = true;
				pitchSlider.setValue(clip.pitch);
				syncing[0] = false;
			}
		});
		adder.add(pitchSlider);
		adder.add(pitchBox);
		sy += 24;

		// Speed
		StudioTextBox speedBox = new StudioTextBox(font, px + sliderW + 4, sy, numBoxW, 18, "Spd");
		speedBox.setValue(fmt3(clip.speed));
		StudioSlider speedSlider = new StudioSlider(px, sy, sliderW, 18, "Speed", 0.25, 4.0, clip.speed, 0.01, false, v -> {
			clip.speed = v.floatValue();
			if (clip.linkPitchSpeed) {
				clip.pitch = Math.clamp(clip.speed, 0.5f, 2.0f);
			}
			if (!syncing[0]) {
				syncing[0] = true;
				speedBox.setValue(fmt3(clip.speed));
				if (clip.linkPitchSpeed) {
					pitchSlider.setValue(clip.pitch);
					pitchBox.setValue(fmt3(clip.pitch));
				}
				syncing[0] = false;
			}
		});
		speedBox.setResponder(v -> {
			if (syncing[0]) return;
			Double p = parseDouble(v);
			if (p != null) {
				clip.speed = (float) Math.clamp(p, 0.25, 4.0);
				if (clip.linkPitchSpeed) {
					clip.pitch = Math.clamp(clip.speed, 0.5f, 2.0f);
				}
				syncing[0] = true;
				speedSlider.setValue(clip.speed);
				if (clip.linkPitchSpeed) {
					pitchSlider.setValue(clip.pitch);
					pitchBox.setValue(fmt3(clip.pitch));
				}
				syncing[0] = false;
			}
		});
		adder.add(speedSlider);
		adder.add(speedBox);
		adder.add(selectedChip(rx, sy, halfW, 18, "Link Pitch & Speed", clip.linkPitchSpeed, () -> {
			clip.linkPitchSpeed = !clip.linkPitchSpeed;
			rebuildCallback.run();
		}));
		sy += 24;

		// Trim In
		double maxTrimIn = Math.max(0.05, clip.sourceDurationSec - 0.01);
		StudioTextBox trimInBox = new StudioTextBox(font, px + sliderW + 4, sy, numBoxW, 18, "In");
		trimInBox.setValue(fmt3(clip.trimStartSec));
		StudioSlider trimInSlider = new StudioSlider(px, sy, sliderW, 18, "Trim In (s)", 0.0, maxTrimIn,
				clip.trimStartSec, 0.01, false, v -> {
			clip.trimStartSec = Math.min(v.floatValue(), clip.effectiveTrimEnd() - 0.01f);
			if (!syncing[0]) {
				syncing[0] = true;
				trimInBox.setValue(fmt3(clip.trimStartSec));
				syncing[0] = false;
			}
		});
		trimInBox.setResponder(v -> {
			if (syncing[0]) return;
			Double p = parseDouble(v);
			if (p != null) {
				clip.trimStartSec = (float) Math.clamp(p, 0.0, Math.max(0.0, clip.effectiveTrimEnd() - 0.01));
				syncing[0] = true;
				trimInSlider.setValue(clip.trimStartSec);
				syncing[0] = false;
			}
		});
		adder.add(trimInSlider);
		adder.add(trimInBox);

		// Trim Out
		double maxTrimOut = Math.max(0.05, clip.sourceDurationSec);
		StudioTextBox trimOutBox = new StudioTextBox(font, rx + sliderW + 4, sy, numBoxW, 18, "Out");
		trimOutBox.setValue(fmt3(clip.effectiveTrimEnd()));
		StudioSlider trimOutSlider = new StudioSlider(rx, sy, sliderW, 18, "Trim Out (s)", 0.01, maxTrimOut,
				clip.effectiveTrimEnd(), 0.01, false, v -> {
			clip.trimEndSec = Math.max(v.floatValue(), clip.trimStartSec + 0.01f);
			if (!syncing[0]) {
				syncing[0] = true;
				trimOutBox.setValue(fmt3(clip.effectiveTrimEnd()));
				syncing[0] = false;
			}
		});
		trimOutBox.setResponder(v -> {
			if (syncing[0]) return;
			Double p = parseDouble(v);
			if (p != null) {
				clip.trimEndSec = (float) Math.clamp(p, clip.trimStartSec + 0.01, clip.sourceDurationSec);
				syncing[0] = true;
				trimOutSlider.setValue(clip.effectiveTrimEnd());
				syncing[0] = false;
			}
		});
		adder.add(trimOutSlider);
		adder.add(trimOutBox);
		sy += 28;

		// Start time input + fine/coarse nudge buttons
		int nudgeW = 26;
		int nudgeGap = 2;
		int totalNudgeW = nudgeW * 4 + nudgeGap * 3 + 4;
		int startBoxW = Math.max(54, halfW - totalNudgeW);
		StudioTextBox startBox = new StudioTextBox(font, px, sy, startBoxW, 18, "Start (s)");
		startBox.setValue(fmt3(clip.startSec));
		startBox.setResponder(v -> {
			Double parsed = parseDouble(v);
			if (parsed != null && parsed >= 0.0) {
				clip.startSec = parsed;
			}
		});
		adder.add(startBox);
		int nx = px + startBoxW + 4;
		adder.add(new StudioButton(nx, sy, nudgeW, 18, "-.1", StudioButton.Variant.DEFAULT, b -> {
			clip.startSec = Math.max(0.0, clip.startSec - 0.1);
			rebuildCallback.run();
		}));
		nx += nudgeW + nudgeGap;
		adder.add(new StudioButton(nx, sy, nudgeW, 18, "-.01", StudioButton.Variant.DEFAULT, b -> {
			clip.startSec = Math.max(0.0, clip.startSec - 0.01);
			rebuildCallback.run();
		}));
		nx += nudgeW + nudgeGap;
		adder.add(new StudioButton(nx, sy, nudgeW, 18, "+.01", StudioButton.Variant.DEFAULT, b -> {
			clip.startSec += 0.01;
			rebuildCallback.run();
		}));
		nx += nudgeW + nudgeGap;
		adder.add(new StudioButton(nx, sy, nudgeW, 18, "+.1", StudioButton.Variant.DEFAULT, b -> {
			clip.startSec += 0.1;
			rebuildCallback.run();
		}));

		// Track lane + color cyclers
		int laneBtnW = Math.max(60, halfW - 58);
		String laneName = (clip.trackIndex >= 0 && clip.trackIndex < state.project.tracks.size())
				? state.project.tracks.get(clip.trackIndex).name : ("Track " + (clip.trackIndex + 1));
		adder.add(new StudioButton(px + halfW + pad, sy, laneBtnW, 18, "Track: " + laneName, StudioButton.Variant.DEFAULT, b -> {
			if (!state.project.tracks.isEmpty()) {
				clip.trackIndex = (clip.trackIndex + 1) % state.project.tracks.size();
				clip.colorRgb = state.project.tracks.get(clip.trackIndex).colorRgb;
				state.selectedTrackIndex = clip.trackIndex;
				rebuildCallback.run();
			}
		}));
		adder.add(new StudioButton(px + halfW + pad + laneBtnW + 4, sy, 54, 18, "Color", StudioButton.Variant.DEFAULT, b -> {
			clip.colorRgb = nextPaletteColor(clip.colorRgb);
			rebuildCallback.run();
		}));
		sy += 30;

		// Action buttons
		int bw = Math.max(54, (panelW - 12) / 4);
		adder.add(new StudioButton(px, sy, bw, 18, "Audition", StudioButton.Variant.PRIMARY, b ->
				SoundStudioAudioEngine.previewClip(clip)));
		adder.add(new StudioButton(px + bw + 4, sy, bw, 18, "Reset All", StudioButton.Variant.DEFAULT, b -> {
			clip.volume = 1.0f;
			clip.pitch = 1.0f;
			clip.speed = 1.0f;
			clip.trimStartSec = 0.0f;
			clip.trimEndSec = 0.0f;
			clip.linkPitchSpeed = true;
			rebuildCallback.run();
		}));
		adder.add(new StudioButton(px + (bw + 4) * 2, sy, bw, 18, "Duplicate", StudioButton.Variant.DEFAULT, b -> {
			SoundClip copy = SoundClipOperations.duplicateClip(state.project, clip);
			state.selectedClipId = copy.id;
			state.editingClipId = copy.id;
			showStatus("Duplicated clip \"" + copy.shortName() + "\".", false);
			rebuildCallback.run();
		}));
		adder.add(new StudioButton(px + (bw + 4) * 3, sy, bw, 18, "Delete Clip", StudioButton.Variant.DANGER, b -> {
			state.project.clips.remove(clip);
			if (clip.id.equals(state.selectedClipId)) state.selectedClipId = null;
			state.editingClipId = null;
			showStatus("Deleted clip \"" + clip.shortName() + "\".", false);
			rebuildCallback.run();
		}));
	}

	private void buildTrackRenameView(SoundTrackLane lane, Font font, WidgetAdder adder) {
		int panelW = Math.min(width - 20, 280);
		int px = x + (width - panelW) / 2;
		int py = y + Math.max(24, height / 3 - 20);

		renameBox = new StudioTextBox(font, px, py + 24, panelW, 18, "Track Name");
		renameBox.setValue(state.draftTrackName);
		renameBox.setResponder(v -> state.draftTrackName = v);
		adder.add(renameBox);
		Minecraft mc = Minecraft.getInstance();
		if (mc.gui.screen() != null) {
			mc.gui.screen().setFocused(renameBox);
			renameBox.setFocused(true);
		}

		int bw = (panelW - 6) / 2;
		adder.add(new StudioButton(px, py + 48, bw, 18, "Save", StudioButton.Variant.PRIMARY, b -> commitTrackRename()));
		adder.add(new StudioButton(px + bw + 6, py + 48, bw, 18, "Cancel", StudioButton.Variant.DEFAULT, b -> {
			state.renamingTrackIndex = -1;
			rebuildCallback.run();
		}));
	}

	private void commitTrackRename() {
		if (state.renamingTrackIndex >= 0 && state.renamingTrackIndex < state.project.tracks.size()) {
			String name = state.draftTrackName == null ? "" : state.draftTrackName.trim();
			if (!name.isEmpty()) {
				state.project.tracks.get(state.renamingTrackIndex).name = name;
				showStatus("Renamed track to \"" + name + "\".", false);
			}
		}
		state.renamingTrackIndex = -1;
		rebuildCallback.run();
	}

	private void openSplitToolbarMenu(double mx, double my) {
		SoundTrackLane lane = state.selectedTrack();
		if (lane == null) return;
		int idx = state.selectedTrackIndex;
		double ph = SoundStudioAudioEngine.getPlayheadSec();
		String label = lane.name;
		state.contextMenu.close();
		state.contextMenu.add("Cut Before Playhead (" + label + ")", () -> runCutBefore(idx, ph));
		state.contextMenu.add("Cut After Playhead (" + label + ")", () -> runCutAfter(idx, ph));
		state.contextMenu.add("Split Into 2 Clips (" + label + ")", () -> runSplitAt(idx, ph));
		state.contextMenu.openAt(mx, my, x, y, x + width, y + height, Minecraft.getInstance().font);
	}

	private void openClipContextMenu(SoundClip clip, double mx, double my) {
		double ph = SoundStudioAudioEngine.getPlayheadSec();
		boolean canCut = SoundClipOperations.canSplitClipAt(clip, ph);
		state.contextMenu.close();
		state.contextMenu.add("Edit Pitch / Volume / Trim...", () -> {
			state.editingClipId = clip.id;
			rebuildCallback.run();
		});
		state.contextMenu.add("Audition Clip", () -> SoundStudioAudioEngine.previewClip(clip));
		state.contextMenu.add("Duplicate Clip", () -> {
			SoundClip copy = SoundClipOperations.duplicateClip(state.project, clip);
			state.selectedClipId = copy.id;
			showStatus("Duplicated \"" + copy.shortName() + "\".", false);
			rebuildCallback.run();
		});
		state.contextMenu.addSeparator();
		state.contextMenu.add("Cut Before Playhead", canCut, () -> {
			if (SoundClipOperations.cutClipBefore(clip, ph)) {
				showStatus("Cut \"" + clip.shortName() + "\" before " + String.format(Locale.ROOT, "%.2fs", ph) + ".", false);
				rebuildCallback.run();
			}
		});
		state.contextMenu.add("Cut After Playhead", canCut, () -> {
			if (SoundClipOperations.cutClipAfter(clip, ph)) {
				showStatus("Cut \"" + clip.shortName() + "\" after " + String.format(Locale.ROOT, "%.2fs", ph) + ".", false);
				rebuildCallback.run();
			}
		});
		state.contextMenu.add("Split at Playhead", canCut, () -> {
			if (SoundClipOperations.splitClipAt(state.project, clip, ph) != null) {
				showStatus("Split \"" + clip.shortName() + "\" at " + String.format(Locale.ROOT, "%.2fs", ph) + ".", false);
				rebuildCallback.run();
			}
		});
		state.contextMenu.addSeparator();
		state.contextMenu.add("Reset Pitch / Speed / Trim", () -> {
			clip.volume = 1.0f;
			clip.pitch = 1.0f;
			clip.speed = 1.0f;
			clip.trimStartSec = 0.0f;
			clip.trimEndSec = 0.0f;
			showStatus("Reset clip properties for \"" + clip.shortName() + "\".", false);
			rebuildCallback.run();
		});
		state.contextMenu.addDanger("Delete Clip", () -> {
			state.project.clips.remove(clip);
			if (clip.id.equals(state.selectedClipId)) {
				state.selectedClipId = null;
			}
			showStatus("Deleted clip \"" + clip.shortName() + "\".", false);
			rebuildCallback.run();
		});
		state.contextMenu.openAt(mx, my, x, y, x + width, y + height, Minecraft.getInstance().font);
	}

	private void openTrackHeaderContextMenu(int trackIdx, double mx, double my) {
		if (trackIdx < 0 || trackIdx >= state.project.tracks.size()) return;
		SoundTrackLane lane = state.project.tracks.get(trackIdx);
		double ph = SoundStudioAudioEngine.getPlayheadSec();
		state.contextMenu.close();
		state.contextMenu.add("Rename Track...", () -> {
			state.renamingTrackIndex = trackIdx;
			state.draftTrackName = lane.name;
			rebuildCallback.run();
		});
		state.contextMenu.add("Cycle Track Color", () -> {
			int next = nextPaletteColor(lane.colorRgb);
			lane.colorRgb = next;
			for (SoundClip c : state.project.clips) {
				if (c.trackIndex == trackIdx) c.colorRgb = next;
			}
			rebuildCallback.run();
		});
		state.contextMenu.add("Volume +10%", () -> lane.volume = Math.clamp(lane.volume + 0.1f, 0.0f, 2.0f));
		state.contextMenu.add("Volume -10%", () -> lane.volume = Math.clamp(lane.volume - 0.1f, 0.0f, 2.0f));
		state.contextMenu.add("Reset Volume (100%)", () -> lane.volume = 1.0f);
		state.contextMenu.addSeparator();
		state.contextMenu.add(lane.muted ? "Unmute Track" : "Mute Track", () -> lane.muted = !lane.muted);
		state.contextMenu.add(lane.solo ? "Unsolo Track" : "Solo Track", () -> lane.solo = !lane.solo);
		state.contextMenu.addSeparator();
		state.contextMenu.add("Cut Track Before Playhead", () -> runCutBefore(trackIdx, ph));
		state.contextMenu.add("Cut Track After Playhead", () -> runCutAfter(trackIdx, ph));
		state.contextMenu.add("Split Track at Playhead", () -> runSplitAt(trackIdx, ph));
		state.contextMenu.addSeparator();
		state.contextMenu.addDanger("Clear Clips on Track", () -> {
			state.project.clips.removeIf(c -> c.trackIndex == trackIdx);
			if (state.project.findClip(state.selectedClipId) == null) {
				state.selectedClipId = null;
			}
			showStatus("Cleared clips on " + lane.name + ".", false);
			rebuildCallback.run();
		});
		state.contextMenu.addDanger("Delete Track", state.project.tracks.size() > 1, () -> {
			state.project.clips.removeIf(c -> c.trackIndex == trackIdx);
			for (SoundClip c : state.project.clips) {
				if (c.trackIndex > trackIdx) c.trackIndex--;
			}
			state.project.tracks.remove(trackIdx);
			state.selectedTrackIndex = Math.clamp(state.selectedTrackIndex, 0, state.project.tracks.size() - 1);
			if (state.project.findClip(state.selectedClipId) == null) {
				state.selectedClipId = null;
			}
			showStatus("Deleted track \"" + lane.name + "\".", false);
			rebuildCallback.run();
		});
		state.contextMenu.openAt(mx, my, x, y, x + width, y + height, Minecraft.getInstance().font);
	}

	private void openEmptyLaneContextMenu(int trackIdx, double timeSec, double mx, double my) {
		double ph = SoundStudioAudioEngine.getPlayheadSec();
		SoundTrackLane lane = state.selectedTrack();
		String tLabel = lane != null ? lane.name : "Selected Track";
		state.contextMenu.close();
		state.contextMenu.add("Move Playhead Here (" + String.format(Locale.ROOT, "%.2fs", timeSec) + ")", () ->
				SoundStudioAudioEngine.seek(timeSec));
		state.contextMenu.addSeparator();
		state.contextMenu.add("Cut " + tLabel + " Before Playhead", () -> runCutBefore(trackIdx, ph));
		state.contextMenu.add("Cut " + tLabel + " After Playhead", () -> runCutAfter(trackIdx, ph));
		state.contextMenu.add("Split " + tLabel + " at Playhead", () -> runSplitAt(trackIdx, ph));
		state.contextMenu.addSeparator();
		state.contextMenu.add("Add New Track", () -> {
			addNewTrack();
			rebuildCallback.run();
		});
		state.contextMenu.openAt(mx, my, x, y, x + width, y + height, Minecraft.getInstance().font);
	}

	private void openBrowserSoundContextMenu(Identifier id, double mx, double my) {
		SoundTrackLane lane = state.selectedTrack();
		String tName = lane != null ? lane.name : ("Track " + (state.selectedTrackIndex + 1));
		state.contextMenu.close();
		state.contextMenu.add("Preview Sound", () -> SoundStudioAudioEngine.previewSound(id, 1.0f, 1.0f));
		state.contextMenu.add("Add at Playhead (" + tName + ")", () -> browser.addSoundClipAtPlayhead(id));
		state.contextMenu.openAt(mx, my, x, y, x + width, y + height, Minecraft.getInstance().font);
	}

	private void runCutBefore(int trackIdx, double ph) {
		CutResult res = SoundClipOperations.cutTrackBefore(state.project, trackIdx, ph);
		String tName = trackName(trackIdx);
		if (state.project.findClip(state.selectedClipId) == null) {
			state.selectedClipId = null;
		}
		if (res.anyChanged()) {
			showStatus(String.format(Locale.ROOT, "%s: cut before %.2fs (%d trimmed, %d removed).",
					tName, ph, res.trimmedCount(), res.removedCount()), false);
		} else {
			showStatus(tName + ": no clips before the playhead to cut.", true);
		}
		rebuildCallback.run();
	}

	private void runCutAfter(int trackIdx, double ph) {
		CutResult res = SoundClipOperations.cutTrackAfter(state.project, trackIdx, ph);
		String tName = trackName(trackIdx);
		if (state.project.findClip(state.selectedClipId) == null) {
			state.selectedClipId = null;
		}
		if (res.anyChanged()) {
			showStatus(String.format(Locale.ROOT, "%s: cut after %.2fs (%d trimmed, %d removed).",
					tName, ph, res.trimmedCount(), res.removedCount()), false);
		} else {
			showStatus(tName + ": no clips after the playhead to cut.", true);
		}
		rebuildCallback.run();
	}

	private void runSplitAt(int trackIdx, double ph) {
		CutResult res = SoundClipOperations.splitTrackAt(state.project, trackIdx, ph);
		String tName = trackName(trackIdx);
		if (res.anyChanged()) {
			showStatus(String.format(Locale.ROOT, "%s: split %d clip%s at %.2fs.",
					tName, res.splitCount(), res.splitCount() == 1 ? "" : "s", ph), false);
		} else {
			showStatus(tName + ": playhead is not inside any clip on this track.", true);
		}
		rebuildCallback.run();
	}

	private void addNewTrack() {
		int idx = state.project.tracks.size();
		state.project.tracks.add(new SoundTrackLane("Track " + (idx + 1),
				SoundStudioModels.TRACK_PALETTE[idx % SoundStudioModels.TRACK_PALETTE.length]));
		state.selectedTrackIndex = idx;
	}

	private String trackName(int trackIdx) {
		if (trackIdx >= 0 && trackIdx < state.project.tracks.size()) {
			return state.project.tracks.get(trackIdx).name;
		}
		return "Track " + (trackIdx + 1);
	}

	private static int nextPaletteColor(int currentRgb) {
		int cur = currentRgb & 0x00FFFFFF;
		int[] pal = SoundStudioModels.TRACK_PALETTE;
		for (int i = 0; i < pal.length; i++) {
			if ((pal[i] & 0x00FFFFFF) == cur) {
				return pal[(i + 1) % pal.length];
			}
		}
		return pal[0];
	}

	@Override
	public void tick() {
		SoundStudioAudioEngine.tickStudio();
	}

	@Override
	public void onDeactivated() {
		SoundStudioAudioEngine.pause();
		state.contextMenu.close();
		state.draggingBrowserSound = null;
		state.browserDragActive = false;
	}

	@Override
	public void renderOverlay(GuiGraphicsExtractor g, Font font, int mouseX, int mouseY) {
		if (state.editingClipId != null) {
			SoundClip clip = state.project.findClip(state.editingClipId);
			if (clip != null) {
				int panelW = Math.min(width - 20, 440);
				int px = x + (width - panelW) / 2;
				int py = y + 10;
				g.text(font, "Clip Properties — " + clip.shortName(), px, py + 2, StudioThemeRenderer.textPrimary(), false);
				g.text(font, font.plainSubstrByWidth(clip.soundId, panelW - 70), px, py + 14, StudioThemeRenderer.textMuted(), false);
				// Color swatch next to Color button
				int halfW = (panelW - 10) / 2;
				int colorBtnX = px + halfW + 10 + Math.max(60, halfW - 58) + 4;
				int colorBtnY = py + 34 + 24 + 24 + 28;
				g.fill(colorBtnX - 3, colorBtnY + 4, colorBtnX - 1, colorBtnY + 14, 0xFF000000 | clip.colorRgb);
				String meta = String.format(Locale.ROOT, "Source: %.3fs  |  Clip Len: %.3fs  |  Ends: %.3fs",
						clip.sourceDurationSec, clip.effectiveDurationSec(), clip.endSec());
				g.text(font, meta, px, py + 166, StudioThemeRenderer.textMuted(), false);
			}
			return;
		}

		if (state.renamingTrackIndex >= 0 && state.renamingTrackIndex < state.project.tracks.size()) {
			int panelW = Math.min(width - 20, 280);
			int px = x + (width - panelW) / 2;
			int py = y + Math.max(24, height / 3 - 20);
			g.text(font, "Rename Track", px, py + 8, StudioThemeRenderer.textPrimary(), false);
			return;
		}

		if (state.subView != SubView.STUDIO) return;
		browser.render(g, font, mouseX, mouseY);
		timeline.render(g, font, mouseX, mouseY);

		SoundClip clip = state.project.findClip(state.selectedClipId);
		int iy = y + height - 68;
		g.fill(x, iy, x + width, iy + 64, 0xCC12151C);
		g.fill(x, iy, x + width, iy + 1, 0x33FFFFFF);
		if (clip == null) {
			SoundTrackLane sel = state.selectedTrack();
			String selName = sel != null ? sel.name : "Track 1";
			String hint = String.format(Locale.ROOT,
					"%s  |  PH: %.3fs  |  Zoom: %s  |  Ctrl+Scroll: Zoom  |  Shift+Drag: Free/Fine  |  Left/Right: Nudge PH",
					selName, SoundStudioAudioEngine.getPlayheadSec(), state.zoomLabel());
			g.text(font, font.plainSubstrByWidth(hint, width - 12), x + 6, iy + 26, 0xCCFFFFFF, false);
		} else {
			String info = String.format(Locale.ROOT, "%s  |  Start: %.3fs  |  Src: %.3fs  |  Len: %.3fs  |  PH: %.3fs  |  %s",
					clip.shortName(), clip.startSec, clip.sourceDurationSec, clip.effectiveDurationSec(),
					SoundStudioAudioEngine.getPlayheadSec(), trackName(clip.trackIndex));
			g.text(font, font.plainSubstrByWidth(info, width - 12), x + 6, iy + 5, 0xFFE6EDF3, false);
		}

		// Floating drag pill when dragging a sound from browser
		if (state.browserDragActive && state.draggingBrowserSound != null) {
			String path = state.draggingBrowserSound.getPath();
			int dot = path.lastIndexOf('.');
			String shortName = (dot >= 0 && dot + 1 < path.length()) ? path.substring(dot + 1) : path;
			int pillW = Math.min(180, font.width(shortName) + 14);
			int pillX = mouseX + 10;
			int pillY = mouseY - 8;
			StudioThemeRenderer.drawPanel(g, pillX, pillY, pillW, 16, 0xEE141822, 0xFF000000);
			StudioThemeRenderer.drawAccentOutline(g, pillX, pillY, pillW, 16, 240);
			g.text(font, font.plainSubstrByWidth(shortName, pillW - 10), pillX + 5, pillY + 4, 0xFFFFFFFF, false);
		}

		// Render context menu on top of everything
		state.contextMenu.render(g, font, mouseX, mouseY);
	}

	@Override
	public boolean onMouseClickedOverlay(MouseButtonEvent event, boolean doubleClick) {
		if (state.contextMenu.isOpen()) {
			if (state.contextMenu.handleMouseClicked(event)) {
				return true;
			}
		}
		if (state.editingClipId != null || state.renamingTrackIndex >= 0) {
			return false;
		}
		if (state.subView != SubView.STUDIO) return false;
		if (browser.mouseClicked(event.x(), event.y(), event.button())) return true;
		return timeline.mouseClicked(event.x(), event.y(), event.button());
	}

	@Override
	public boolean onMouseDragged(MouseButtonEvent event, double dragX, double dragY) {
		if (state.editingClipId != null || state.renamingTrackIndex >= 0) {
			return false;
		}
		if (state.subView != SubView.STUDIO) return false;
		if (state.draggingBrowserSound != null) {
			state.browserDragCurX = event.x();
			state.browserDragCurY = event.y();
			if (!state.browserDragActive
					&& Math.hypot(event.x() - state.browserDragStartX, event.y() - state.browserDragStartY) >= 4.0) {
				state.browserDragActive = true;
				SoundDurationCache.requestDecode(state.draggingBrowserSound);
			}
			return true;
		}
		return timeline.mouseDragged(event.x(), event.y(), event.button());
	}

	@Override
	public boolean onMouseReleased(MouseButtonEvent event) {
		if (state.draggingBrowserSound != null) {
			Identifier soundId = state.draggingBrowserSound;
			boolean wasDragging = state.browserDragActive;
			state.draggingBrowserSound = null;
			state.browserDragActive = false;
			if (wasDragging && state.subView == SubView.STUDIO && timeline.isOverLaneArea(event.x(), event.y())) {
				if (state.project.tracks.isEmpty()) {
					state.project.tracks.add(new SoundTrackLane("Track 1", SoundStudioModels.TRACK_PALETTE[0]));
				}
				int targetTrack = timeline.trackIndexAt(event.y());
				SoundTrackLane lane = state.project.tracks.get(targetTrack);
				double startSec = state.snap(timeline.screenXToSec(event.x()));
				float dur = SoundDurationCache.getDurationSec(soundId);
				SoundClip clip = new SoundClip(soundId.toString(), targetTrack, startSec, dur, lane.colorRgb);
				state.project.clips.add(clip);
				state.selectedTrackIndex = targetTrack;
				state.selectedClipId = clip.id;
				showStatus(String.format(Locale.ROOT, "Dropped %s on %s at %.2fs.",
						clip.shortName(), lane.name, startSec), false);
				rebuildCallback.run();
			}
			return true;
		}
		if (state.subView != SubView.STUDIO) return false;
		return timeline.mouseReleased();
	}

	public boolean onMouseScrolled(double mouseX, double mouseY, double scrollY) {
		if (state.editingClipId != null || state.renamingTrackIndex >= 0) return false;
		if (state.subView != SubView.STUDIO) return false;
		if (browser.mouseScrolled(mouseX, mouseY, scrollY)) return true;
		return timeline.mouseScrolled(mouseX, mouseY, scrollY);
	}

	@Override
	public boolean onKeyPressed(KeyEvent event) {
		if (state.contextMenu.handleKeyPressed(event)) {
			return true;
		}
		if (state.editingClipId != null) {
			if (event.key() == InputConstants.KEY_ESCAPE) {
				state.editingClipId = null;
				rebuildCallback.run();
				return true;
			}
			return false;
		}
		if (state.renamingTrackIndex >= 0) {
			if (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER) {
				commitTrackRename();
				return true;
			}
			if (event.key() == InputConstants.KEY_ESCAPE) {
				state.renamingTrackIndex = -1;
				rebuildCallback.run();
				return true;
			}
			return false;
		}
		if (state.subView == SubView.STUDIO) {
			Minecraft mc = Minecraft.getInstance();
			boolean textFocused = mc.gui.screen() != null
					&& mc.gui.screen().getFocused() instanceof EditBox eb
					&& eb.isFocused();
			if (!textFocused) {
				boolean shift = mc.hasShiftDown();
				boolean ctrl = mc.hasControlDown();
				if (event.key() == InputConstants.KEY_SPACE) {
					if (SoundStudioAudioEngine.isPlaying()) {
						SoundStudioAudioEngine.pause();
					} else {
						SoundStudioAudioEngine.play(state.project, SoundStudioAudioEngine.getPlayheadSec());
					}
					rebuildCallback.run();
					return true;
				}
				if (event.key() == InputConstants.KEY_LEFT || event.key() == InputConstants.KEY_RIGHT) {
					double step = shift ? 0.002 : (ctrl ? 0.1 : 0.01);
					double dir = (event.key() == InputConstants.KEY_RIGHT) ? 1.0 : -1.0;
					double nextPh = Math.max(0.0, SoundStudioAudioEngine.getPlayheadSec() + dir * step);
					SoundStudioAudioEngine.seek(nextPh);
					timeline.ensureTimeVisible(nextPh);
					return true;
				}
				if (event.key() == InputConstants.KEY_EQUALS || event.key() == InputConstants.KEY_ADD) {
					timeline.zoomAroundPlayhead(1.25);
					return true;
				}
				if (event.key() == InputConstants.KEY_MINUS) {
					timeline.zoomAroundPlayhead(1.0 / 1.25);
					return true;
				}
				if (event.key() == InputConstants.KEY_0) {
					timeline.resetZoom();
					return true;
				}
			}
		}
		return false;
	}

	private static StudioButton selectedChip(int x, int y, int w, int h, String label, boolean selected, Runnable onClick) {
		StudioButton b = new StudioButton(x, y, w, h, label, StudioButton.Variant.CHIP, btn -> onClick.run());
		b.setSelected(selected);
		return b;
	}

	private static String cap(String s) {
		if (s == null || s.isEmpty()) return "";
		return Character.toUpperCase(s.charAt(0)) + s.substring(1);
	}

	private static String fmt3(double v) {
		return String.format(Locale.ROOT, "%.3f", v);
	}

	private static Double parseDouble(String raw) {
		if (raw == null) return null;
		try {
			double d = Double.parseDouble(raw.trim());
			return Double.isFinite(d) ? d : null;
		} catch (NumberFormatException ignored) {
			return null;
		}
	}
}
