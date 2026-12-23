package com.mopo.essentials.client.feature.soundstudio;

import com.mopo.essentials.client.feature.soundstudio.SoundStudioModels.SoundProject;
import com.mopo.essentials.client.feature.soundstudio.SoundStudioModels.SoundTrackLane;
import com.mopo.fabriclib.client.gui.widget.StudioContextMenu;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Shared UI state holder for {@link SoundStudioTab}, {@link SoundTimelineWidget},
 * {@link SoundBrowserPanel}, and {@link SoundSavedTracksView}.
 */
public final class SoundStudioState {
	public enum SubView {
		STUDIO("Studio"),
		SAVED_TRACKS("Saved Tracks");

		public final String label;

		SubView(String label) {
			this.label = label;
		}
	}

	public enum EditEdgeMode {
		STRETCH_SPEED("Edge: Stretch"),
		TRIM_BOUNDS("Edge: Trim");

		public final String label;

		EditEdgeMode(String label) {
			this.label = label;
		}

		public EditEdgeMode toggle() {
			return this == STRETCH_SPEED ? TRIM_BOUNDS : STRETCH_SPEED;
		}
	}

	public enum DragMode {
		NONE,
		MOVE_CLIP,
		DRAG_RIGHT_EDGE,
		DRAG_LEFT_EDGE,
		SCRUB_PLAYHEAD,
		DRAG_TRACK_VOLUME
	}

	public static final double MIN_PIXELS_PER_SEC = 20.0;
	public static final double DEFAULT_PIXELS_PER_SEC = 90.0;
	public static final double MAX_PIXELS_PER_SEC = 2400.0;

	public record ServerTrackSummary(String id, String name, int clipCount, double durationSec) {
	}

	public SubView subView = SubView.STUDIO;
	public EditEdgeMode edgeMode = EditEdgeMode.STRETCH_SPEED;
	public SoundProject project = SoundProject.createDefault();
	public String selectedClipId = null;
	public int selectedTrackIndex = 0;

	public double pixelsPerSec = DEFAULT_PIXELS_PER_SEC;
	public double scrollSec = 0.0;
	public int trackScroll = 0;
	public boolean snapToGrid = true;

	public DragMode dragMode = DragMode.NONE;
	public double dragStartMouseX = 0.0;
	public double lastDragMouseX = 0.0;
	public int draggingVolumeTrackIndex = -1;
	public double dragOrigStartSec = 0.0;
	public float dragOrigSpeed = 1.0f;
	public float dragOrigPitch = 1.0f;
	public float dragOrigTrimStart = 0.0f;
	public float dragOrigTrimEnd = 0.0f;
	public double dragOrigDuration = 1.0;

	public String browserSearch = "";
	public String browserCategory = "All";
	public int browserScroll = 0;

	public String selectedSavedId = null;
	public final List<ServerTrackSummary> serverTracks = new ArrayList<>();

	public final StudioContextMenu contextMenu = new StudioContextMenu();
	public String editingClipId = null;
	public int renamingTrackIndex = -1;
	public String draftTrackName = "";

	public Identifier draggingBrowserSound = null;
	public double browserDragStartX = 0.0;
	public double browserDragStartY = 0.0;
	public double browserDragCurX = 0.0;
	public double browserDragCurY = 0.0;
	public boolean browserDragActive = false;

	/** Returns the currently selected track lane, or {@code null} if the project has no tracks. */
	public SoundTrackLane selectedTrack() {
		if (project.tracks.isEmpty()) return null;
		selectedTrackIndex = Math.clamp(selectedTrackIndex, 0, project.tracks.size() - 1);
		return project.tracks.get(selectedTrackIndex);
	}

	/** Returns the current horizontal zoom multiplier relative to the default scale. */
	public double zoomFactor() {
		return pixelsPerSec / DEFAULT_PIXELS_PER_SEC;
	}

	/** Returns a compact label describing the current zoom level (e.g. {@code 1.0x}, {@code 12x}). */
	public String zoomLabel() {
		double f = zoomFactor();
		return f < 10.0
				? String.format(Locale.ROOT, "%.1fx", f)
				: String.format(Locale.ROOT, "%.0fx", f);
	}

	/** Returns the beat interval in seconds for the current project BPM. */
	public double beatSec() {
		return 60.0 / Math.max(40, Math.min(240, project.bpm));
	}

	/**
	 * Returns the adaptive grid subdivisions per beat based on current horizontal zoom
	 * without altering the project BPM.
	 */
	public int gridSubdivisionsPerBeat() {
		double beatPx = beatSec() * pixelsPerSec;
		if (beatPx >= 768.0) return 64;
		if (beatPx >= 384.0) return 32;
		if (beatPx >= 192.0) return 16;
		if (beatPx >= 96.0) return 8;
		if (beatPx >= 36.0) return 4;
		if (beatPx >= 18.0) return 2;
		return 1;
	}

	/** Snaps a time value in seconds to the zoom-adaptive grid when {@link #snapToGrid} is active. */
	public double snap(double sec) {
		return snap(sec, false);
	}

	/** Snaps a time value in seconds to the zoom-adaptive grid unless {@code bypassSnap} is true. */
	public double snap(double sec, boolean bypassSnap) {
		double clamped = Math.max(0.0, sec);
		if (bypassSnap || !snapToGrid) return clamped;
		double step = beatSec() / gridSubdivisionsPerBeat();
		return Math.round(clamped / step) * step;
	}
}
