package com.mopo.essentials.client.feature.soundstudio;

import com.mopo.essentials.client.feature.soundstudio.SoundStudioModels.SoundClip;
import com.mopo.essentials.client.feature.soundstudio.SoundStudioModels.SoundProject;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/**
 * Pure clip-editing operations for Sound Studio (cut before/after playhead, split, duplicate).
 * Track-level operations strictly affect only the specified {@code trackIndex}.
 */
public final class SoundClipOperations {
	public record CutResult(int trimmedCount, int removedCount, int splitCount) {
		public boolean anyChanged() {
			return trimmedCount > 0 || removedCount > 0 || splitCount > 0;
		}
	}

	private static final double EDGE_EPS = 0.005;
	private static final double SPLIT_EPS = 0.01;
	private static final float MIN_TRIM_SRC = 0.01f;

	private SoundClipOperations() {
	}

	/** Removes or trims clips on {@code trackIndex} that fall before {@code playheadSec}. */
	public static CutResult cutTrackBefore(SoundProject project, int trackIndex, double playheadSec) {
		int trimmed = 0;
		int removed = 0;
		Iterator<SoundClip> it = project.clips.iterator();
		while (it.hasNext()) {
			SoundClip c = it.next();
			if (c.trackIndex != trackIndex) continue;
			if (c.endSec() <= playheadSec + EDGE_EPS) {
				it.remove();
				removed++;
			} else if (c.startSec < playheadSec - EDGE_EPS && c.endSec() > playheadSec + EDGE_EPS) {
				if (applyTrimBefore(c, playheadSec)) {
					trimmed++;
				}
			}
		}
		return new CutResult(trimmed, removed, 0);
	}

	/** Removes or trims clips on {@code trackIndex} that fall after {@code playheadSec}. */
	public static CutResult cutTrackAfter(SoundProject project, int trackIndex, double playheadSec) {
		int trimmed = 0;
		int removed = 0;
		Iterator<SoundClip> it = project.clips.iterator();
		while (it.hasNext()) {
			SoundClip c = it.next();
			if (c.trackIndex != trackIndex) continue;
			if (c.startSec >= playheadSec - EDGE_EPS) {
				it.remove();
				removed++;
			} else if (c.startSec < playheadSec - EDGE_EPS && c.endSec() > playheadSec + EDGE_EPS) {
				if (applyTrimAfter(c, playheadSec)) {
					trimmed++;
				}
			}
		}
		return new CutResult(trimmed, removed, 0);
	}

	/** Splits any clip on {@code trackIndex} that crosses {@code playheadSec} into two clips. */
	public static CutResult splitTrackAt(SoundProject project, int trackIndex, double playheadSec) {
		int split = 0;
		List<SoundClip> added = new ArrayList<>();
		for (SoundClip c : project.clips) {
			if (c.trackIndex != trackIndex) continue;
			SoundClip right = applySplit(c, playheadSec);
			if (right != null) {
				added.add(right);
				split++;
			}
		}
		project.clips.addAll(added);
		return new CutResult(0, 0, split);
	}

	/** Cuts off the portion of a single clip before {@code playheadSec}. */
	public static boolean cutClipBefore(SoundClip clip, double playheadSec) {
		if (clip == null || clip.startSec >= playheadSec - SPLIT_EPS || clip.endSec() <= playheadSec + SPLIT_EPS) {
			return false;
		}
		return applyTrimBefore(clip, playheadSec);
	}

	/** Cuts off the portion of a single clip after {@code playheadSec}. */
	public static boolean cutClipAfter(SoundClip clip, double playheadSec) {
		if (clip == null || clip.startSec >= playheadSec - SPLIT_EPS || clip.endSec() <= playheadSec + SPLIT_EPS) {
			return false;
		}
		return applyTrimAfter(clip, playheadSec);
	}

	/** Splits a single clip into two clips at {@code playheadSec} and adds the right half to {@code project}. */
	public static SoundClip splitClipAt(SoundProject project, SoundClip clip, double playheadSec) {
		if (project == null || clip == null) return null;
		SoundClip right = applySplit(clip, playheadSec);
		if (right != null) {
			project.clips.add(right);
		}
		return right;
	}

	/** Duplicates {@code clip} immediately after its end time on the same track. */
	public static SoundClip duplicateClip(SoundProject project, SoundClip clip) {
		SoundClip copy = clip.copy();
		copy.id = UUID.randomUUID().toString();
		copy.startSec = clip.endSec();
		project.clips.add(copy);
		return copy;
	}

	public static boolean canSplitClipAt(SoundClip clip, double playheadSec) {
		return clip != null && playheadSec > clip.startSec + SPLIT_EPS && playheadSec < clip.endSec() - SPLIT_EPS;
	}

	private static boolean applyTrimBefore(SoundClip c, double playheadSec) {
		float speed = Math.clamp(c.speed, 0.25f, 4.0f);
		float cutSrc = c.trimStartSec + (float) ((playheadSec - c.startSec) * speed);
		c.trimStartSec = Math.clamp(cutSrc, 0.0f, Math.max(0.0f, c.effectiveTrimEnd() - MIN_TRIM_SRC));
		c.startSec = playheadSec;
		return true;
	}

	private static boolean applyTrimAfter(SoundClip c, double playheadSec) {
		float speed = Math.clamp(c.speed, 0.25f, 4.0f);
		float cutSrc = c.trimStartSec + (float) ((playheadSec - c.startSec) * speed);
		c.trimEndSec = Math.clamp(cutSrc, c.trimStartSec + MIN_TRIM_SRC, c.sourceDurationSec);
		return true;
	}

	private static SoundClip applySplit(SoundClip c, double playheadSec) {
		if (!canSplitClipAt(c, playheadSec)) return null;
		float speed = Math.clamp(c.speed, 0.25f, 4.0f);
		float origEnd = c.effectiveTrimEnd();
		float cutSrc = c.trimStartSec + (float) ((playheadSec - c.startSec) * speed);
		SoundClip right = c.copy();
		right.id = UUID.randomUUID().toString();
		c.trimEndSec = Math.clamp(cutSrc, c.trimStartSec + MIN_TRIM_SRC, c.sourceDurationSec);
		right.trimStartSec = Math.clamp(cutSrc, 0.0f, Math.max(0.0f, origEnd - MIN_TRIM_SRC));
		right.trimEndSec = origEnd;
		right.startSec = playheadSec;
		return right;
	}
}
