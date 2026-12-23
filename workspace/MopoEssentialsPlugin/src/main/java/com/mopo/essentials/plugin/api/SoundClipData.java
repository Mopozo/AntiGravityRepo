package com.mopo.essentials.plugin.api;

/**
 * A single sound clip placed on a Sound Studio timeline track.
 * Schema matches the Fabric mod's {@code SoundStudioModels.SoundClip} 1:1.
 */
public final class SoundClipData {
	public String id = "";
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
	public int colorRgb = 0x5BC8FF;

	public float effectiveTrimEnd() {
		float src = Math.max(0.05f, sourceDurationSec);
		if (trimEndSec <= 0.0f || trimEndSec > src) {
			return src;
		}
		return Math.max(trimStartSec + 0.04f, trimEndSec);
	}

	public float trimmedSourceDuration() {
		return Math.max(0.04f, effectiveTrimEnd() - Math.max(0.0f, trimStartSec));
	}

	public double effectiveDurationSec() {
		return trimmedSourceDuration() / Math.max(0.25f, Math.min(4.0f, speed));
	}

	public double endSec() {
		return startSec + effectiveDurationSec();
	}
}
