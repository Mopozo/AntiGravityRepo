package com.mopo.essentials.plugin.api;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Complete multi-track Sound Studio project stored on the server.
 */
public final class SoundTrackData {
	public String id = UUID.randomUUID().toString();
	public String name = "Untitled Track";
	public String author = "";
	public int bpm = 120;
	public boolean loopEnabled = false;
	public double loopLengthSec = 8.0;
	public List<SoundTrackLaneData> tracks = new ArrayList<>();
	public List<SoundClipData> clips = new ArrayList<>();
	public long updatedAtMs = System.currentTimeMillis();

	public boolean hasSoloTrack() {
		for (SoundTrackLaneData lane : tracks) {
			if (lane.solo) return true;
		}
		return false;
	}

	public boolean isTrackAudible(int trackIndex) {
		if (trackIndex < 0 || trackIndex >= tracks.size()) return false;
		SoundTrackLaneData lane = tracks.get(trackIndex);
		if (lane.muted) return false;
		return !hasSoloTrack() || lane.solo;
	}

	public double totalDurationSec() {
		double maxEnd = 0.0;
		for (SoundClipData c : clips) {
			if (c.endSec() > maxEnd) maxEnd = c.endSec();
		}
		return maxEnd;
	}
}
