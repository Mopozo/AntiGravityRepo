package com.mopo.essentials.client.feature.soundstudio;

import com.mopo.essentials.client.feature.soundstudio.SoundDurationCache.DecodedPcm;
import com.mopo.essentials.client.feature.soundstudio.SoundStudioModels.SoundClip;
import com.mopo.essentials.client.feature.soundstudio.SoundStudioModels.SoundProject;
import com.mopo.essentials.client.feature.soundstudio.SoundStudioModels.SoundTrackLane;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Low-latency playback engine for Sound Studio previews and remote server-triggered tracks.
 * Uses decoded PCM via {@link SourceDataLine} for exact trim, speed, and pitch control,
 * falling back to Minecraft's {@link SoundManager} when PCM is not yet cached.
 */
public final class SoundStudioAudioEngine {
	private static final ExecutorService PLAY_EXEC = Executors.newCachedThreadPool(r -> {
		Thread t = new Thread(r, "MopoEssentials-SoundPlay");
		t.setDaemon(true);
		return t;
	});

	private static final List<SourceDataLine> ACTIVE_LINES = new CopyOnWriteArrayList<>();
	private static final List<ScheduledStop> SCHEDULED_STOPS = new CopyOnWriteArrayList<>();

	private record ScheduledStop(SimpleSoundInstance instance, long stopAtMs) {
	}

	private record RemotePlayback(SoundProject project, long startMs, float volScale, float pitchScale, Set<String> triggered) {
	}

	private static final List<RemotePlayback> REMOTE_PLAYBACKS = new CopyOnWriteArrayList<>();

	private static boolean playing = false;
	private static double playheadSec = 0.0;
	private static long lastTickMs = 0L;
	private static SoundProject activeProject = null;
	private static final Set<String> TRIGGERED = new HashSet<>();

	private SoundStudioAudioEngine() {
	}

	public static boolean isPlaying() {
		return playing;
	}

	public static double getPlayheadSec() {
		return playheadSec;
	}

	public static void seek(double sec) {
		playheadSec = Math.max(0.0, sec);
		TRIGGERED.clear();
		if (activeProject != null) {
			for (SoundClip clip : activeProject.clips) {
				if (clip.startSec < playheadSec - 0.02) {
					TRIGGERED.add(clip.id);
				}
			}
		}
		lastTickMs = System.currentTimeMillis();
	}

	/** Starts timeline playback from {@code fromSec}. */
	public static void play(SoundProject project, double fromSec) {
		if (project == null) return;
		stop();
		activeProject = project;
		playheadSec = Math.max(0.0, fromSec);
		TRIGGERED.clear();
		for (SoundClip clip : project.clips) {
			SoundDurationCache.requestDecode(Identifier.tryParse(clip.soundId));
			if (clip.startSec < playheadSec - 0.02) {
				TRIGGERED.add(clip.id);
			}
		}
		playing = true;
		lastTickMs = System.currentTimeMillis();
	}

	/** Pauses timeline playback at the current playhead and silences active audio lines. */
	public static void pause() {
		playing = false;
		stopActiveLines();
	}

	/** Stops timeline playback, resets active audio lines, and clears triggered clips. */
	public static void stop() {
		playing = false;
		TRIGGERED.clear();
		stopActiveLines();
	}

	/** Previews a single clip with its trim, speed, pitch, and volume settings. */
	public static void previewClip(SoundClip clip) {
		if (clip == null) return;
		stopActiveLines();
		triggerClip(clip, 1.0f, 1.0f);
	}

	/** Quick-previews a raw Minecraft sound event from the Sound Browser. */
	public static void previewSound(Identifier soundId, float pitch, float volume) {
		if (soundId == null) return;
		SoundDurationCache.requestDecode(soundId);
		Minecraft mc = Minecraft.getInstance();
		float p = Math.clamp(pitch, 0.5f, 2.0f);
		float v = Math.clamp(volume, 0.0f, 2.0f);
		mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(soundId), p, v));
	}

	/** Plays a track triggered by the companion Paper plugin bridge (works outside the Studio UI). */
	public static void playRemoteTrack(SoundProject project, float volumeScale, float pitchScale) {
		if (project == null) return;
		for (SoundClip clip : project.clips) {
			SoundDurationCache.requestDecode(Identifier.tryParse(clip.soundId));
		}
		REMOTE_PLAYBACKS.add(new RemotePlayback(project, System.currentTimeMillis(), volumeScale, pitchScale, new HashSet<>()));
	}

	/** Advances timeline playback; call from {@code SoundStudioTab.tick()}. */
	public static void tickStudio() {
		long now = System.currentTimeMillis();
		if (playing && activeProject != null) {
			double dt = Math.min(0.25, Math.max(0.0, (now - lastTickMs) / 1000.0));
			playheadSec += dt;
			for (SoundClip clip : activeProject.clips) {
				if (TRIGGERED.contains(clip.id)) continue;
				if (clip.startSec <= playheadSec && activeProject.isTrackAudible(clip.trackIndex)) {
					TRIGGERED.add(clip.id);
					float trackVol = (clip.trackIndex >= 0 && clip.trackIndex < activeProject.tracks.size())
							? activeProject.tracks.get(clip.trackIndex).volume : 1.0f;
					triggerClip(clip, trackVol, 1.0f);
				}
			}
			double endBound = activeProject.loopEnabled
					? Math.max(1.0, activeProject.loopLengthSec)
					: activeProject.totalDurationSec() + 0.5;
			if (playheadSec >= endBound) {
				if (activeProject.loopEnabled) {
					playheadSec = 0.0;
					TRIGGERED.clear();
				} else {
					playing = false;
				}
			}
		}
		lastTickMs = now;
	}

	/** Processes scheduled stops and remote server-triggered track playbacks; call on {@code END_CLIENT_TICK}. */
	public static void tickGlobal() {
		long now = System.currentTimeMillis();
		if (!SCHEDULED_STOPS.isEmpty()) {
			SoundManager sm = Minecraft.getInstance().getSoundManager();
			for (ScheduledStop s : SCHEDULED_STOPS) {
				if (now >= s.stopAtMs) {
					sm.stop(s.instance);
					SCHEDULED_STOPS.remove(s);
				}
			}
		}
		if (!REMOTE_PLAYBACKS.isEmpty()) {
			Iterator<RemotePlayback> it = REMOTE_PLAYBACKS.iterator();
			while (it.hasNext()) {
				RemotePlayback rp = it.next();
				double elapsed = (now - rp.startMs) / 1000.0;
				for (SoundClip clip : rp.project.clips) {
					if (rp.triggered.contains(clip.id)) continue;
					if (clip.startSec <= elapsed && rp.project.isTrackAudible(clip.trackIndex)) {
						rp.triggered.add(clip.id);
						SoundTrackLane lane = (clip.trackIndex >= 0 && clip.trackIndex < rp.project.tracks.size())
								? rp.project.tracks.get(clip.trackIndex) : null;
						float laneVol = lane != null ? lane.volume : 1.0f;
						triggerClip(clip, laneVol * rp.volScale, rp.pitchScale);
					}
				}
				if (elapsed > rp.project.totalDurationSec() + 0.5) {
					REMOTE_PLAYBACKS.remove(rp);
				}
			}
		}
	}

	private static void triggerClip(SoundClip clip, float volumeScale, float pitchScale) {
		Identifier id = Identifier.tryParse(clip.soundId);
		if (id == null) return;
		float gain = Math.clamp(clip.volume * volumeScale, 0.0f, 2.5f);
		float speed = Math.clamp(clip.speed, 0.25f, 4.0f);
		float pitch = Math.clamp(clip.pitch * pitchScale, 0.5f, 2.0f);
		DecodedPcm pcm = SoundDurationCache.getDecodedPcm(id);
		if (pcm != null && gain > 0.001f) {
			PLAY_EXEC.submit(() -> playPcm(pcm, clip.trimStartSec, clip.effectiveTrimEnd(), speed, pitch, gain));
			return;
		}
		// Fallback to vanilla SoundManager with optional scheduled stop
		float effectivePitch = Math.clamp(clip.linkPitchSpeed ? speed : pitch, 0.5f, 2.0f);
		SimpleSoundInstance inst = SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(id), effectivePitch, Math.min(2.0f, gain));
		Minecraft.getInstance().getSoundManager().play(inst);
		if (clip.trimEndSec > 0.0f && clip.trimEndSec < clip.sourceDurationSec) {
			long stopAt = System.currentTimeMillis() + (long) (clip.effectiveDurationSec() * 1000.0);
			SCHEDULED_STOPS.add(new ScheduledStop(inst, stopAt));
		}
	}

	private static void playPcm(DecodedPcm pcm, float trimStart, float trimEnd, float speed, float pitch, float gain) {
		float sr = pcm.sampleRate();
		int startIdx = Math.clamp((int) (trimStart * sr), 0, pcm.samples().length - 1);
		int endIdx = Math.clamp((int) (trimEnd * sr), startIdx + 1, pcm.samples().length);
		int srcLen = endIdx - startIdx;
		if (srcLen <= 0) return;

		float[] sliced = new float[srcLen];
		System.arraycopy(pcm.samples(), startIdx, sliced, 0, srcLen);
		float[] processed = Math.abs(speed - pitch) < 0.005f
				? resample(sliced, speed)
				: resample(timeStretchOverlapAdd(sliced, sr, speed / pitch), pitch);

		byte[] bytes = new byte[processed.length * 2];
		for (int i = 0; i < processed.length; i++) {
			float s = Math.clamp(processed[i] * gain, -1.0f, 1.0f);
			short val = (short) (s * 32767.0f);
			bytes[i * 2] = (byte) (val & 0xFF);
			bytes[i * 2 + 1] = (byte) ((val >> 8) & 0xFF);
		}

		AudioFormat outFmt = new AudioFormat(sr, 16, 1, true, false);
		try (SourceDataLine line = AudioSystem.getSourceDataLine(outFmt)) {
			line.open(outFmt);
			line.start();
			ACTIVE_LINES.add(line);
			try {
				int offset = 0;
				int chunk = 2048;
				while (offset < bytes.length && ACTIVE_LINES.contains(line)) {
					int len = Math.min(chunk, bytes.length - offset);
					line.write(bytes, offset, len);
					offset += len;
				}
				if (ACTIVE_LINES.contains(line)) {
					line.drain();
				}
			} finally {
				ACTIVE_LINES.remove(line);
			}
		} catch (Exception ignored) {
			// Audio device unavailable; ignore cleanly
		}
	}

	private static float[] resample(float[] input, float rate) {
		float r = Math.max(0.25f, Math.min(4.0f, rate));
		int outLen = Math.max(1, (int) (input.length / r));
		float[] out = new float[outLen];
		for (int i = 0; i < outLen; i++) {
			float srcPos = i * r;
			int idx = (int) srcPos;
			float frac = srcPos - idx;
			float s0 = input[Math.min(idx, input.length - 1)];
			float s1 = input[Math.min(idx + 1, input.length - 1)];
			out[i] = s0 + (s1 - s0) * frac;
		}
		return out;
	}

	/** Lightweight Hann-windowed overlap-add time-stretch for independent speed & pitch. */
	private static float[] timeStretchOverlapAdd(float[] input, float sampleRate, float stretchFactor) {
		float f = Math.clamp(stretchFactor, 0.25f, 4.0f);
		if (Math.abs(f - 1.0f) < 0.02f || input.length < 512) return input;
		int win = Math.min(1024, Math.max(256, (int) (sampleRate * 0.025f)));
		int outHop = win / 2;
		int inHop = Math.max(1, Math.round(outHop * f));
		int outLen = Math.max(win, (int) (input.length / f) + win);
		float[] out = new float[outLen];
		float[] norm = new float[outLen];

		float[] window = new float[win];
		for (int i = 0; i < win; i++) {
			window[i] = 0.5f * (1.0f - (float) Math.cos(2.0 * Math.PI * i / (win - 1)));
		}
		int inPos = 0;
		int outPos = 0;
		while (inPos + win <= input.length && outPos + win <= outLen) {
			for (int i = 0; i < win; i++) {
				float w = window[i];
				out[outPos + i] += input[inPos + i] * w;
				norm[outPos + i] += w;
			}
			inPos += inHop;
			outPos += outHop;
		}
		for (int i = 0; i < outLen; i++) {
			if (norm[i] > 0.001f) out[i] /= norm[i];
		}
		return out;
	}

	private static void stopActiveLines() {
		for (SourceDataLine line : ACTIVE_LINES) {
			try {
				line.stop();
				line.flush();
			} catch (Exception ignored) {
			}
		}
		ACTIVE_LINES.clear();
	}
}
