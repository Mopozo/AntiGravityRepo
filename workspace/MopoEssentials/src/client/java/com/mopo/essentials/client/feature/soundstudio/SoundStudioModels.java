package com.mopo.essentials.client.feature.soundstudio;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Pure JSON-serializable data models for the MopoEssentials Sound Studio.
 * Schema matches the companion Paper plugin API 1:1.
 */
public final class SoundStudioModels {
	public static final int[] TRACK_PALETTE = {
			0x5BC8FF, 0x5EE88A, 0xFFB86C, 0xFF6B9D,
			0xB388FF, 0xFFE066, 0x4ECDC4, 0xFF7B72
	};

	private SoundStudioModels() {
	}

	/**
	 * A single placed sound clip on a timeline track.
	 */
	public static final class SoundClip {
		public String id = UUID.randomUUID().toString();
		public String soundId = "minecraft:block.note_block.harp";
		public int trackIndex = 0;
		public double startSec = 0.0;
		public float sourceDurationSec = 1.0f;
		public float speed = 1.0f;
		public float pitch = 1.0f;
		public boolean linkPitchSpeed = true;
		public float volume = 1.0f;
		public float trimStartSec = 0.0f;
		public float trimEndSec = 0.0f;
		public int colorRgb = TRACK_PALETTE[0];

		public SoundClip() {
		}

		public SoundClip(String soundId, int trackIndex, double startSec, float sourceDurationSec, int colorRgb) {
			this.id = UUID.randomUUID().toString();
			this.soundId = soundId;
			this.trackIndex = trackIndex;
			this.startSec = Math.max(0.0, startSec);
			this.sourceDurationSec = Math.max(0.05f, sourceDurationSec);
			this.colorRgb = colorRgb;
		}

		public SoundClip copy() {
			SoundClip c = new SoundClip();
			c.id = this.id;
			c.soundId = this.soundId;
			c.trackIndex = this.trackIndex;
			c.startSec = this.startSec;
			c.sourceDurationSec = this.sourceDurationSec;
			c.speed = this.speed;
			c.pitch = this.pitch;
			c.linkPitchSpeed = this.linkPitchSpeed;
			c.volume = this.volume;
			c.trimStartSec = this.trimStartSec;
			c.trimEndSec = this.trimEndSec;
			c.colorRgb = this.colorRgb;
			return c;
		}

		/** Effective trim end in source seconds (falls back to full source duration when {@code <= 0}). */
		public float effectiveTrimEnd() {
			float src = Math.max(0.05f, sourceDurationSec);
			if (trimEndSec <= 0.0f || trimEndSec > src) {
				return src;
			}
			return Math.max(trimStartSec + 0.01f, trimEndSec);
		}

		/** Source duration remaining after applying start/end trims. */
		public float trimmedSourceDuration() {
			return Math.max(0.01f, effectiveTrimEnd() - Math.max(0.0f, trimStartSec));
		}

		/** Playback duration on the timeline in seconds after trimming and speed scaling. */
		public double effectiveDurationSec() {
			return trimmedSourceDuration() / Math.max(0.25f, Math.min(4.0f, speed));
		}

		/** Timeline end time in seconds. */
		public double endSec() {
			return startSec + effectiveDurationSec();
		}

		/** Short human-readable label for drawing inside timeline clip blocks. */
		public String shortName() {
			String s = soundId == null ? "" : soundId;
			int colon = s.indexOf(':');
			if (colon >= 0) s = s.substring(colon + 1);
			int dot = s.lastIndexOf('.');
			if (dot >= 0 && dot + 1 < s.length()) {
				int prevDot = s.lastIndexOf('.', dot - 1);
				if (prevDot >= 0 && prevDot + 1 < s.length()) {
					return s.substring(prevDot + 1);
				}
				return s.substring(dot + 1);
			}
			return s;
		}
	}

	/**
	 * A horizontal track lane (FL Studio channel row) with mute/solo and volume controls.
	 */
	public static final class SoundTrackLane {
		public String name = "Track 1";
		public int colorRgb = TRACK_PALETTE[0];
		public float volume = 1.0f;
		public boolean muted = false;
		public boolean solo = false;

		public SoundTrackLane() {
		}

		public SoundTrackLane(String name, int colorRgb) {
			this.name = name;
			this.colorRgb = colorRgb;
		}

		public SoundTrackLane copy() {
			SoundTrackLane t = new SoundTrackLane(name, colorRgb);
			t.volume = volume;
			t.muted = muted;
			t.solo = solo;
			return t;
		}
	}

	/**
	 * A complete multi-track Sound Studio project / saved track.
	 */
	public static final class SoundProject {
		public String id = UUID.randomUUID().toString();
		public String name = "Untitled Track";
		public String author = "";
		public int bpm = 120;
		public boolean loopEnabled = true;
		public double loopLengthSec = 8.0;
		public List<SoundTrackLane> tracks = new ArrayList<>();
		public List<SoundClip> clips = new ArrayList<>();
		public long updatedAtMs = System.currentTimeMillis();

		/** Creates a new blank 4-track project. */
		public static SoundProject createDefault() {
			SoundProject p = new SoundProject();
			for (int i = 0; i < 4; i++) {
				p.tracks.add(new SoundTrackLane("Track " + (i + 1), TRACK_PALETTE[i % TRACK_PALETTE.length]));
			}
			return p;
		}

		/** Deep copies this project preserving ID (use {@link #copyWithNewId()} for Save As). */
		public SoundProject copy() {
			SoundProject p = new SoundProject();
			p.id = this.id;
			p.name = this.name;
			p.author = this.author;
			p.bpm = this.bpm;
			p.loopEnabled = this.loopEnabled;
			p.loopLengthSec = this.loopLengthSec;
			p.updatedAtMs = this.updatedAtMs;
			if (this.tracks != null) {
				for (SoundTrackLane t : this.tracks) {
					p.tracks.add(t.copy());
				}
			}
			if (this.clips != null) {
				for (SoundClip c : this.clips) {
					p.clips.add(c.copy());
				}
			}
			if (p.tracks.isEmpty()) {
				p.tracks.add(new SoundTrackLane("Track 1", TRACK_PALETTE[0]));
			}
			return p;
		}

		/** Deep copies this project with a brand-new UUID. */
		public SoundProject copyWithNewId() {
			SoundProject p = copy();
			p.id = UUID.randomUUID().toString();
			p.updatedAtMs = System.currentTimeMillis();
			return p;
		}

		/** Returns true if any track is soloed. */
		public boolean hasSoloTrack() {
			for (SoundTrackLane lane : tracks) {
				if (lane.solo) return true;
			}
			return false;
		}

		/** Checks whether a clip's track is currently audible (respecting mute & solo). */
		public boolean isTrackAudible(int trackIndex) {
			if (trackIndex < 0 || trackIndex >= tracks.size()) return false;
			SoundTrackLane lane = tracks.get(trackIndex);
			if (lane.muted) return false;
			return !hasSoloTrack() || lane.solo;
		}

		/** Finds a clip by ID, or {@code null} if not present. */
		public SoundClip findClip(String clipId) {
			if (clipId == null) return null;
			for (SoundClip c : clips) {
				if (clipId.equals(c.id)) return c;
			}
			return null;
		}

		/** Computes the end time of the last clip (minimum {@code 4.0s}). */
		public double totalDurationSec() {
			double maxEnd = 0.0;
			for (SoundClip c : clips) {
				if (c.endSec() > maxEnd) maxEnd = c.endSec();
			}
			return Math.max(4.0, maxEnd);
		}
	}
}
