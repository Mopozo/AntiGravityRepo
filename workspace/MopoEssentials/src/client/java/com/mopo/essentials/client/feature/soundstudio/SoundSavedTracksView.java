package com.mopo.essentials.client.feature.soundstudio;

import com.mopo.essentials.client.feature.soundstudio.SoundStudioModels.SoundProject;
import com.mopo.essentials.client.feature.soundstudio.SoundStudioState.ServerTrackSummary;
import com.mopo.fabriclib.client.gui.widget.StudioButton;
import com.mopo.fabriclib.client.gui.widget.StudioListWidget;
import com.mopo.fabriclib.client.gui.widget.StudioTextBox;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Custom track saver sub-view for saving, loading, duplicating, deleting,
 * copying JSON, and syncing Sound Studio tracks with the Paper plugin bridge.
 */
public final class SoundSavedTracksView {
	private final BiConsumer<String, Boolean> statusCallback;
	private final SoundStudioState state;
	private final Runnable onRebuild;
	private final Runnable onOpenInStudio;

	public SoundSavedTracksView(BiConsumer<String, Boolean> statusCallback, SoundStudioState state, Runnable onRebuild, Runnable onOpenInStudio) {
		this.statusCallback = statusCallback;
		this.state = state;
		this.onRebuild = onRebuild;
		this.onOpenInStudio = onOpenInStudio;
	}

	private void showStatus(String msg, boolean error) {
		statusCallback.accept(msg, error);
	}

	public void build(int x, int y, int w, int h, Font font, Consumer<AbstractWidget> adder) {
		SoundStudioBridgeClient.setListeners(
				list -> {
					state.serverTracks.clear();
					state.serverTracks.addAll(list);
					showStatus("Loaded " + list.size() + " server sound tracks.", false);
					onRebuild.run();
				},
				proj -> {
					state.project = proj.copy();
					state.selectedClipId = null;
					SoundProjectStorage.save(state.project);
					showStatus("Downloaded \"" + proj.name + "\" from server.", false);
					onOpenInStudio.run();
				}
		);

		int halfW = (w - 8) / 2;
		int topY = y + 2;

		StudioTextBox nameBox = new StudioTextBox(font, x, topY, Math.max(80, w - 166), 18, "Track Name");
		nameBox.setValue(state.project.name == null ? "" : state.project.name);
		nameBox.setResponder(v -> state.project.name = v);
		adder.accept(nameBox);

		adder.accept(new StudioButton(x + w - 162, topY, 52, 18, "Save", StudioButton.Variant.PRIMARY, b -> {
			if (state.project.name == null || state.project.name.isBlank()) {
				state.project.name = "Untitled Track";
			}
			SoundProjectStorage.save(state.project);
			state.selectedSavedId = state.project.id;
			showStatus("Saved \"" + state.project.name + "\" locally.", false);
			onRebuild.run();
		}));
		adder.accept(new StudioButton(x + w - 106, topY, 52, 18, "Save As", StudioButton.Variant.DEFAULT, b -> {
			SoundProject copy = state.project.copyWithNewId();
			if (copy.name == null || copy.name.isBlank()) copy.name = "Untitled Track";
			SoundProjectStorage.save(copy);
			state.project = copy;
			state.selectedSavedId = copy.id;
			showStatus("Saved copy \"" + copy.name + "\".", false);
			onRebuild.run();
		}));
		adder.accept(new StudioButton(x + w - 50, topY, 50, 18, "Import", StudioButton.Variant.DEFAULT, b -> {
			String clip = Minecraft.getInstance().keyboardHandler.getClipboard();
			SoundProject imported = SoundProjectStorage.fromJson(clip);
			if (imported == null) {
				showStatus("Clipboard does not contain valid track JSON.", true);
				return;
			}
			SoundProjectStorage.save(imported);
			state.project = imported;
			showStatus("Imported \"" + imported.name + "\".", false);
			onRebuild.run();
		}));

		int listY = topY + 24;
		int listH = Math.max(60, h - 56);

		// Local saved tracks list
		StudioListWidget<SoundProject> localList = new StudioListWidget<>(x, listY, halfW, listH, 24, entry -> {
			if (entry != null) {
				state.selectedSavedId = entry.data().id;
			}
		});
		List<SoundProject> saved = SoundProjectStorage.list();
		List<StudioListWidget.Entry<SoundProject>> localEntries = new ArrayList<>();
		for (SoundProject p : saved) {
			localEntries.add(new StudioListWidget.Entry<>(
					p,
					Component.literal(p.name),
					p.clips.size() + " clips • " + String.format(Locale.ROOT, "%.1fs", p.totalDurationSec()),
					0x5BC8FF,
					p.id.equals(state.selectedSavedId)
			));
		}
		localList.setEntries(localEntries);
		adder.accept(localList);

		// Server tracks list
		int rightX = x + halfW + 8;
		StudioListWidget<ServerTrackSummary> serverList = new StudioListWidget<>(rightX, listY, halfW, listH, 24, entry -> {
			if (entry != null) {
				SoundStudioBridgeClient.requestLoadTrack(entry.data().id());
			}
		});
		List<StudioListWidget.Entry<ServerTrackSummary>> serverEntries = new ArrayList<>();
		for (ServerTrackSummary st : state.serverTracks) {
			serverEntries.add(new StudioListWidget.Entry<>(
					st,
					Component.literal("[Server] " + st.name()),
					st.clipCount() + " clips • " + String.format(Locale.ROOT, "%.1fs", st.durationSec()),
					0x5EE88A,
					false
			));
		}
		serverList.setEntries(serverEntries);
		adder.accept(serverList);

		// Action row
		int actY = listY + listH + 4;
		int bw = Math.max(40, (halfW - 12) / 4);
		adder.accept(new StudioButton(x, actY, bw, 18, "Load", StudioButton.Variant.PRIMARY, b -> {
			SoundProject sel = SoundProjectStorage.findById(state.selectedSavedId);
			if (sel == null) {
				showStatus("Select a saved track first.", true);
				return;
			}
			state.project = sel.copy();
			state.selectedClipId = null;
			showStatus("Loaded \"" + sel.name + "\".", false);
			onOpenInStudio.run();
		}));
		adder.accept(new StudioButton(x + bw + 4, actY, bw, 18, "Play", StudioButton.Variant.DEFAULT, b -> {
			SoundProject sel = SoundProjectStorage.findById(state.selectedSavedId);
			if (sel == null) sel = state.project;
			SoundStudioAudioEngine.play(sel, 0.0);
			showStatus("Playing \"" + sel.name + "\".", false);
		}));
		adder.accept(new StudioButton(x + (bw + 4) * 2, actY, bw, 18, "Copy JSON", StudioButton.Variant.DEFAULT, b -> {
			SoundProject sel = SoundProjectStorage.findById(state.selectedSavedId);
			if (sel == null) sel = state.project;
			Minecraft.getInstance().keyboardHandler.setClipboard(SoundProjectStorage.toJson(sel));
			showStatus("Copied track JSON to clipboard.", false);
		}));
		adder.accept(new StudioButton(x + (bw + 4) * 3, actY, bw, 18, "Delete", StudioButton.Variant.DANGER, b -> {
			if (SoundProjectStorage.delete(state.selectedSavedId)) {
				state.selectedSavedId = null;
				showStatus("Deleted saved track.", false);
				onRebuild.run();
			} else {
				showStatus("Select a saved track to delete.", true);
			}
		}));

		boolean connected = SoundStudioBridgeClient.isConnected();
		int sw = (halfW - 4) / 2;
		StudioButton uploadBtn = new StudioButton(rightX, actY, sw, 18, "Upload Server", StudioButton.Variant.PRIMARY, b -> {
			SoundProject sel = SoundProjectStorage.findById(state.selectedSavedId);
			if (sel == null) sel = state.project;
			if (SoundStudioBridgeClient.uploadTrack(sel)) {
				showStatus("Uploaded \"" + sel.name + "\" to server.", false);
				SoundStudioBridgeClient.requestListTracks();
			} else {
				showStatus("Requires MopoEssentials Paper plugin bridge.", true);
			}
		});
		uploadBtn.active = connected;
		adder.accept(uploadBtn);

		StudioButton refreshBtn = new StudioButton(rightX + sw + 4, actY, sw, 18, "Pull Server", StudioButton.Variant.DEFAULT, b -> {
			if (!SoundStudioBridgeClient.requestListTracks()) {
				showStatus("Not connected to MopoEssentials server plugin.", true);
			}
		});
		refreshBtn.active = connected;
		adder.accept(refreshBtn);
	}
}
