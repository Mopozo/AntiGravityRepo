package com.mopo.essentials.client.feature.soundstudio;

import com.mopo.essentials.MopoEssentials;
import it.unimi.dsi.fastutil.floats.FloatList;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.sounds.JOrbisAudioStream;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.util.RandomSource;

import javax.sound.sampled.AudioFormat;
import java.io.InputStream;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Asynchronous decoder and cache for Minecraft {@code .ogg} sound durations,
 * 256-bar timeline waveforms, and mono PCM buffers for trim/speed/pitch playback.
 * Never performs I/O on the render thread.
 */
public final class SoundDurationCache {
	public static final int WAVEFORM_BINS = 256;
	private static final int MAX_PCM_CACHE = 32;
	private static final float FALLBACK_DURATION = 1.0f;

	/** Decoded mono float samples in [-1, 1] at {@code sampleRate}. */
	public record DecodedPcm(float[] samples, float sampleRate, float durationSec) {
	}

	private static final Map<Identifier, Float> DURATION_CACHE = new ConcurrentHashMap<>();
	private static final Map<Identifier, float[]> WAVEFORM_CACHE = new ConcurrentHashMap<>();
	private static final Set<Identifier> IN_FLIGHT = ConcurrentHashMap.newKeySet();
	private static final Map<Identifier, DecodedPcm> PCM_LRU = Collections.synchronizedMap(
			new LinkedHashMap<>(16, 0.75f, true) {
				@Override
				protected boolean removeEldestEntry(Map.Entry<Identifier, DecodedPcm> eldest) {
					return size() > MAX_PCM_CACHE;
				}
			}
	);

	private static final ExecutorService DECODER_EXEC = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "MopoEssentials-SoundDecoder");
		t.setDaemon(true);
		return t;
	});

	private SoundDurationCache() {
	}

	/**
	 * Returns cached duration in seconds, or {@code 1.0f} while asynchronously decoding.
	 */
	public static float getDurationSec(Identifier soundId) {
		if (soundId == null) return FALLBACK_DURATION;
		Float cached = DURATION_CACHE.get(soundId);
		if (cached != null) return cached;
		requestDecode(soundId);
		return FALLBACK_DURATION;
	}

	/**
	 * Returns cached 256-bin normalized waveform peaks, or {@code null} if not decoded yet.
	 */
	public static float[] getWaveformPeaks(Identifier soundId) {
		if (soundId == null) return null;
		float[] peaks = WAVEFORM_CACHE.get(soundId);
		if (peaks == null) requestDecode(soundId);
		return peaks;
	}

	/**
	 * Returns cached mono PCM buffer if available (triggers background decode otherwise).
	 */
	public static DecodedPcm getDecodedPcm(Identifier soundId) {
		if (soundId == null) return null;
		DecodedPcm pcm = PCM_LRU.get(soundId);
		if (pcm == null) requestDecode(soundId);
		return pcm;
	}

	/**
	 * Requests background decoding of a sound event's {@code .ogg} resource.
	 */
	public static void requestDecode(Identifier soundId) {
		if (soundId == null || PCM_LRU.containsKey(soundId) || !IN_FLIGHT.add(soundId)) {
			return;
		}
		DECODER_EXEC.submit(() -> {
			try {
				DecodedPcm decoded = decodeSoundEvent(soundId);
				if (decoded != null) {
					DURATION_CACHE.put(soundId, decoded.durationSec());
					WAVEFORM_CACHE.put(soundId, computePeaks(decoded.samples()));
					PCM_LRU.put(soundId, decoded);
				} else {
					DURATION_CACHE.putIfAbsent(soundId, FALLBACK_DURATION);
				}
			} catch (Exception e) {
				MopoEssentials.LOGGER.debug("Could not decode sound {}: {}", soundId, e.getMessage());
				DURATION_CACHE.putIfAbsent(soundId, FALLBACK_DURATION);
			} finally {
				IN_FLIGHT.remove(soundId);
			}
		});
	}

	private static DecodedPcm decodeSoundEvent(Identifier soundId) {
		Minecraft mc = Minecraft.getInstance();
		SoundManager sm = mc.getSoundManager();
		WeighedSoundEvents weighted = sm.getSoundEvent(soundId);
		if (weighted == null) return null;
		Sound sound = weighted.getSound(RandomSource.create());
		if (sound == null || sound == SoundManager.EMPTY_SOUND) return null;

		Identifier path = sound.getPath();
		Optional<Resource> resOpt = mc.getResourceManager().getResource(path);
		if (resOpt.isEmpty()) return null;

		try (InputStream in = resOpt.get().open(); JOrbisAudioStream stream = new JOrbisAudioStream(in)) {
			AudioFormat fmt = stream.getFormat();
			float sampleRate = fmt.getSampleRate();
			int channels = Math.max(1, fmt.getChannels());
			FloatList raw = new FloatArrayList(4096);
			int maxSamples = (int) (sampleRate * channels * 20.0f); // cap at 20s per clip for memory safety
			while (raw.size() < maxSamples && stream.readChunk(raw::add)) {
				// stream chunks into raw buffer
			}
			int frames = raw.size() / channels;
			if (frames <= 0) return null;
			float[] mono = new float[frames];
			if (channels == 1) {
				for (int i = 0; i < frames; i++) {
					mono[i] = raw.getFloat(i);
				}
			} else {
				for (int i = 0; i < frames; i++) {
					float sum = 0.0f;
					int base = i * channels;
					for (int c = 0; c < channels; c++) {
						sum += raw.getFloat(base + c);
					}
					mono[i] = sum / channels;
				}
			}
			float duration = Math.max(0.05f, frames / sampleRate);
			return new DecodedPcm(mono, sampleRate, duration);
		} catch (Exception e) {
			return null;
		}
	}

	private static float[] computePeaks(float[] mono) {
		float[] peaks = new float[WAVEFORM_BINS];
		if (mono.length == 0) return peaks;
		int binSize = Math.max(1, mono.length / WAVEFORM_BINS);
		float maxPeak = 0.001f;
		for (int b = 0; b < WAVEFORM_BINS; b++) {
			int start = b * binSize;
			int end = (b == WAVEFORM_BINS - 1) ? mono.length : Math.min(mono.length, start + binSize);
			float peak = 0.0f;
			for (int i = start; i < end; i++) {
				float a = Math.abs(mono[i]);
				if (a > peak) peak = a;
			}
			peaks[b] = peak;
			if (peak > maxPeak) maxPeak = peak;
		}
		for (int b = 0; b < WAVEFORM_BINS; b++) {
			peaks[b] /= maxPeak;
		}
		return peaks;
	}
}
