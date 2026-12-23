package com.mopo.essentials.client.feature.soundstudio;

import com.mopo.essentials.client.feature.soundstudio.SoundDurationCache.DecodedPcm;
import com.mopo.essentials.client.feature.soundstudio.SoundStudioModels.SoundClip;
import com.mopo.essentials.client.feature.soundstudio.SoundStudioModels.SoundTrackLane;
import com.mopo.essentials.client.feature.soundstudio.SoundStudioState.DragMode;
import com.mopo.essentials.client.feature.soundstudio.SoundStudioState.EditEdgeMode;
import com.mopo.fabriclib.client.config.StudioThemeConfig;
import com.mopo.fabriclib.client.gui.StudioThemeRenderer;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

import java.util.Locale;

/**
 * FL Studio–style multi-track timeline renderer and mouse controller.
 * Supports moving clips, scrubbing the playhead, dragging right edge to time-stretch speed
 * (or trim end), dragging left edge to trim start, mute/solo, obvious selected-track
 * highlighting, drag-and-drop drop preview, right-click context menus, and waveform previews.
 */
public final class SoundTimelineWidget {
	private static final int RULER_H = 18;
	private static final int HEADER_W = 84;
	private static final int ROW_H = 28;
	private static final int EDGE_GRAB_PX = 6;

	public interface ContextMenuListener {
		void onClipRightClick(SoundClip clip, double mx, double my);

		void onTrackHeaderRightClick(int trackIndex, double mx, double my);

		void onEmptyLaneRightClick(int trackIndex, double timeSec, double mx, double my);
	}

	private final SoundStudioState state;
	private final Runnable onSelectionChanged;
	private final Runnable onProjectChanged;
	private final ContextMenuListener contextMenuListener;
	private Runnable onZoomChanged;

	private int x, y, w, h;

	public SoundTimelineWidget(
			SoundStudioState state,
			Runnable onSelectionChanged,
			Runnable onProjectChanged,
			ContextMenuListener contextMenuListener
	) {
		this.state = state;
		this.onSelectionChanged = onSelectionChanged;
		this.onProjectChanged = onProjectChanged;
		this.contextMenuListener = contextMenuListener;
	}

	public void setOnZoomChanged(Runnable onZoomChanged) {
		this.onZoomChanged = onZoomChanged;
	}

	public void setBounds(int x, int y, int w, int h) {
		this.x = x;
		this.y = y;
		this.w = w;
		this.h = h;
	}

	public int laneAreaX() {
		return x + HEADER_W;
	}

	public int laneAreaW() {
		return Math.max(20, w - HEADER_W);
	}

	public int laneAreaY() {
		return y + RULER_H;
	}

	public boolean isOverLaneArea(double mx, double my) {
		return mx >= laneAreaX() && mx <= x + w && my >= laneAreaY() && my <= y + h;
	}

	public int trackIndexAt(double my) {
		if (state.project.tracks.isEmpty()) return 0;
		int idx = state.trackScroll + (int) ((my - laneAreaY()) / ROW_H);
		return Math.clamp(idx, 0, state.project.tracks.size() - 1);
	}

	private int secToScreenX(double sec) {
		return laneAreaX() + (int) Math.round((sec - state.scrollSec) * state.pixelsPerSec);
	}

	public double screenXToSec(double mx) {
		return Math.max(0.0, state.scrollSec + (mx - laneAreaX()) / state.pixelsPerSec);
	}

	/** Zooms the timeline horizontally around {@code anchorScreenX} without modifying project BPM. */
	public void zoomAroundScreenX(double anchorScreenX, double factor) {
		if (!Double.isFinite(factor) || factor <= 0.0) return;
		double anchorSec = screenXToSec(anchorScreenX);
		state.pixelsPerSec = Math.clamp(
				state.pixelsPerSec * factor,
				SoundStudioState.MIN_PIXELS_PER_SEC,
				SoundStudioState.MAX_PIXELS_PER_SEC
		);
		state.scrollSec = Math.max(0.0, anchorSec - (anchorScreenX - laneAreaX()) / state.pixelsPerSec);
		if (onZoomChanged != null) {
			onZoomChanged.run();
		}
	}

	/** Zooms the timeline around the playhead (keeping it visible) without modifying project BPM. */
	public void zoomAroundPlayhead(double factor) {
		if (!Double.isFinite(factor) || factor <= 0.0) return;
		double phSec = SoundStudioAudioEngine.getPlayheadSec();
		int phX = secToScreenX(phSec);
		if (phX >= laneAreaX() && phX <= x + w) {
			zoomAroundScreenX(phX, factor);
		} else {
			state.pixelsPerSec = Math.clamp(
					state.pixelsPerSec * factor,
					SoundStudioState.MIN_PIXELS_PER_SEC,
					SoundStudioState.MAX_PIXELS_PER_SEC
			);
			state.scrollSec = Math.max(0.0, phSec - (laneAreaW() * 0.35) / state.pixelsPerSec);
			if (onZoomChanged != null) {
				onZoomChanged.run();
			}
		}
	}

	/** Resets timeline zoom to 1.0x centered around the playhead. */
	public void resetZoom() {
		zoomAroundPlayhead(SoundStudioState.DEFAULT_PIXELS_PER_SEC / state.pixelsPerSec);
	}

	/** Scrolls horizontally if needed so {@code sec} stays visible inside the lane area. */
	public void ensureTimeVisible(double sec) {
		double visW = laneAreaW();
		if (sec < state.scrollSec) {
			state.scrollSec = Math.max(0.0, sec - 24.0 / state.pixelsPerSec);
		} else if (sec > state.scrollSec + visW / state.pixelsPerSec) {
			state.scrollSec = Math.max(0.0, sec - (visW - 24.0) / state.pixelsPerSec);
		}
	}

	public void render(GuiGraphicsExtractor g, Font font, int mouseX, int mouseY) {
		if (w <= HEADER_W + 10 || h <= RULER_H + 10) return;
		StudioThemeConfig cfg = StudioThemeConfig.get();
		int panelBg = cfg.getPanelBgArgb();
		int accent = cfg.getAccentArgb(0.0f, 0xFF);
		int textCol = StudioThemeRenderer.textPrimary();
		int mutedText = StudioThemeRenderer.textMuted();

		StudioThemeRenderer.drawPanel(g, x, y, w, h, panelBg, 0x44FFFFFF);

		// Ruler background
		g.fill(x + 1, y + 1, x + w - 1, y + RULER_H, 0xCC11131A);
		g.fill(x + 1, y + RULER_H - 1, x + w - 1, y + RULER_H, 0x44FFFFFF);
		g.text(font, state.project.bpm + " BPM", x + 6, y + 5, mutedText, false);

		int lx = laneAreaX();
		int lw = laneAreaW();
		int ly = laneAreaY();
		int lh = h - RULER_H;

		// Zoom-adaptive beat/sub-beat grid & ruler labels (BPM unchanged)
		g.enableScissor(lx, y, x + w - 1, y + h - 1);
		double beatSec = state.beatSec();
		int subdiv = state.gridSubdivisionsPerBeat();
		double stepSec = beatSec / subdiv;
		double visStart = state.scrollSec;
		double visEnd = visStart + lw / state.pixelsPerSec;
		long firstStep = Math.max(0L, (long) Math.floor(visStart / stepSec));
		long lastStep = (long) Math.ceil(visEnd / stepSec) + 1L;
		int lastLabelX = Integer.MIN_VALUE / 2;
		for (long s = firstStep; s <= lastStep; s++) {
			double t = s * stepSec;
			int gx = secToScreenX(t);
			boolean isBeat = (s % subdiv == 0L);
			long beatIdx = s / subdiv;
			boolean isBar = isBeat && (beatIdx % 4L == 0L);
			int lineCol = isBar ? 0x38FFFFFF : (isBeat ? 0x1AFFFFFF : 0x0EFFFFFF);
			g.fill(gx, ly, gx + 1, y + h - 1, lineCol);
			if (isBar || isBeat || state.pixelsPerSec >= 180.0) {
				int tickH = isBar ? 7 : (isBeat ? 5 : 3);
				int tickCol = isBar ? 0xCCFFFFFF : (isBeat ? 0x77FFFFFF : 0x38FFFFFF);
				g.fill(gx, y + RULER_H - tickH, gx + 1, y + RULER_H, tickCol);
				if (gx - lastLabelX >= 46) {
					String lbl;
					if (isBar) {
						lbl = "Bar " + (beatIdx / 4L + 1L);
					} else if (state.pixelsPerSec >= 400.0) {
						lbl = String.format(Locale.ROOT, "%.3fs", t);
					} else if (state.pixelsPerSec >= 120.0) {
						lbl = String.format(Locale.ROOT, "%.2fs", t);
					} else {
						lbl = String.format(Locale.ROOT, "%.1fs", t);
					}
					g.text(font, lbl, gx + 3, y + 5, isBar ? textCol : mutedText, false);
					lastLabelX = gx;
				}
			}
		}

		// Loop region shading
		if (state.project.loopEnabled) {
			int loopX = secToScreenX(state.project.loopLengthSec);
			if (loopX < x + w - 1) {
				g.fill(Math.max(lx, loopX), ly, x + w - 1, y + h - 1, 0x33000000);
				g.fill(loopX, y, loopX + 2, y + h - 1, 0xAAFFE066);
			}
		}
		g.disableScissor();

		boolean dragHovering = state.browserDragActive && state.draggingBrowserSound != null && isOverLaneArea(mouseX, mouseY);
		int dropTrackIdx = dragHovering ? trackIndexAt(mouseY) : -1;

		// Track rows
		int visibleRows = Math.max(1, lh / ROW_H);
		int totalTracks = state.project.tracks.size();
		int selectedRowY = -1;
		for (int row = 0; row < visibleRows; row++) {
			int trackIdx = row + state.trackScroll;
			int ry = ly + row * ROW_H;
			if (ry + 4 >= y + h - 1) break;
			int rowBottom = Math.min(y + h - 1, ry + ROW_H);
			if (trackIdx >= totalTracks) {
				g.fill(x + 1, ry, x + w - 1, rowBottom, 0x11000000);
				continue;
			}
			SoundTrackLane lane = state.project.tracks.get(trackIdx);
			boolean selected = (trackIdx == state.selectedTrackIndex);
			boolean isDropTarget = (trackIdx == dropTrackIdx);
			int laneRgb = lane.colorRgb & 0x00FFFFFF;
			int laneOpaque = 0xFF000000 | laneRgb;

			if (selected) {
				selectedRowY = ry;
			}

			// Header box
			int hdrBg = selected ? 0xDD1A1F2B : 0xCC181B24;
			g.fill(x + 1, ry, lx, rowBottom - 1, hdrBg);
			if (selected) {
				g.fill(x + 1, ry, lx, rowBottom - 1, 0x3A000000 | laneRgb);
				g.fill(x + 1, ry, x + 6, rowBottom - 1, laneOpaque);
				// Bright border around selected header
				g.fill(x + 1, ry, lx, ry + 1, laneOpaque);
				g.fill(x + 1, rowBottom - 2, lx, rowBottom - 1, laneOpaque);
				g.fill(lx - 1, ry, lx, rowBottom - 1, laneOpaque);
			} else {
				g.fill(x + 1, ry, x + 5, rowBottom - 1, laneOpaque);
			}

			if (selected) {
				g.text(font, ">", x + 7, ry + 4, laneOpaque, false);
				String tName = lane.name.length() > 8 ? lane.name.substring(0, 8) : lane.name;
				g.text(font, tName, x + 14, ry + 4, lane.muted ? mutedText : 0xFFFFFFFF, false);
			} else {
				String tName = lane.name.length() > 9 ? lane.name.substring(0, 9) : lane.name;
				g.text(font, tName, x + 8, ry + 4, lane.muted ? mutedText : textCol, false);
			}

			// M / S mini buttons
			int mX = x + 8;
			int btnY = ry + 15;
			g.fill(mX, btnY, mX + 14, btnY + 10, lane.muted ? 0xCCFF5555 : 0x55303645);
			g.text(font, "M", mX + 4, btnY + 1, 0xFFFFFFFF, false);
			int sX = mX + 17;
			g.fill(sX, btnY, sX + 14, btnY + 10, lane.solo ? 0xCCFFD166 : 0x55303645);
			g.text(font, "S", sX + 4, btnY + 1, lane.solo ? 0xFF111111 : 0xFFFFFFFF, false);

			// Mini volume bar
			int vX = sX + 18;
			int vW = lx - vX - 4;
			int vY = btnY + 3;
			g.fill(vX, vY, vX + vW, vY + 4, 0x55000000);
			int fillW = (int) Math.round(Math.clamp(lane.volume / 2.0f, 0.0f, 1.0f) * vW);
			g.fill(vX, vY, vX + fillW, vY + 4, 0xCC000000 | laneRgb);

			// Lane background
			g.fill(lx, ry, x + w - 1, rowBottom - 1, (row % 2 == 0) ? 0x3312151C : 0x33191D26);
			if (selected) {
				g.fill(lx, ry, x + w - 1, rowBottom - 1, 0x24000000 | laneRgb);
				g.fill(lx, ry, x + w - 1, ry + 1, 0xCC000000 | laneRgb);
				g.fill(lx, rowBottom - 2, x + w - 1, rowBottom - 1, 0xCC000000 | laneRgb);
			}
			if (isDropTarget) {
				g.fill(lx, ry, x + w - 1, rowBottom - 1, 0x28000000 | laneRgb);
				g.fill(lx, ry, x + w - 1, ry + 1, 0xFFFFFFFF);
				g.fill(lx, rowBottom - 2, x + w - 1, rowBottom - 1, 0xFFFFFFFF);
			}
			g.fill(x + 1, rowBottom - 1, x + w - 1, rowBottom, 0x26FFFFFF);
		}

		// Clips
		g.enableScissor(lx, ly, x + w - 1, y + h - 1);
		for (SoundClip clip : state.project.clips) {
			int row = clip.trackIndex - state.trackScroll;
			if (row < 0) continue;
			int cy = ly + row * ROW_H + 2;
			if (cy >= y + h - 2) continue;
			int ch = Math.min(ROW_H - 5, y + h - 2 - cy);
			int cx1 = secToScreenX(clip.startSec);
			int cx2 = secToScreenX(clip.endSec());
			int trueW = Math.max(1, cx2 - cx1);
			int cw = Math.max(10, trueW);
			if (cx1 + cw < lx || cx1 > x + w) continue;
			int drawX1 = Math.max(lx, cx1);
			int drawX2 = Math.min(x + w - 1, cx1 + cw);
			if (drawX2 <= drawX1) continue;
			boolean isSel = clip.id.equals(state.selectedClipId);
			boolean audible = state.project.isTrackAudible(clip.trackIndex);

			int bodyAlpha = audible ? 0xB8000000 : 0x44000000;
			g.fill(drawX1, cy, drawX2, cy + ch, bodyAlpha | clip.colorRgb);
			g.fill(drawX1, cy, drawX2, cy + 2, 0xEEFFFFFF & ((clip.colorRgb | 0x404040) | 0xFF000000));

			// Trim-aware, zoom-responsive waveform (sample-accurate from PCM when cached)
			Identifier sid = Identifier.tryParse(clip.soundId);
			DecodedPcm pcm = SoundDurationCache.getDecodedPcm(sid);
			float[] peaks = pcm == null ? SoundDurationCache.getWaveformPeaks(sid) : null;
			if ((pcm != null || peaks != null) && cw > 12) {
				int midY = cy + ch / 2 + 2;
				int maxAmp = Math.max(2, (ch - 10) / 2);
				int waveCol = audible ? 0x99FFFFFF : 0x44FFFFFF;
				double srcDur = Math.max(0.05, clip.sourceDurationSec);
				double trimStart = Math.max(0.0, clip.trimStartSec);
				double trimmedSrc = Math.max(0.01, clip.trimmedSourceDuration());
				int wfStart = Math.max(drawX1 + 1, cx1 + 2);
				int wfEnd = Math.min(drawX2 - 1, cx1 + cw - 2);
				for (int bx = wfStart; bx < wfEnd; bx += 2) {
					double norm0 = Math.clamp((bx - cx1) / (double) trueW, 0.0, 1.0);
					double norm1 = Math.clamp((bx + 2 - cx1) / (double) trueW, norm0 + 1e-6, 1.0);
					double srcT0 = trimStart + norm0 * trimmedSrc;
					double srcT1 = trimStart + norm1 * trimmedSrc;
					float amp;
					if (pcm != null && pcm.samples().length > 0) {
						float[] samples = pcm.samples();
						float sr = pcm.sampleRate();
						int s0 = Math.clamp((int) (srcT0 * sr), 0, samples.length - 1);
						int s1 = Math.clamp((int) (srcT1 * sr), s0 + 1, samples.length);
						int span = s1 - s0;
						int stride = Math.max(1, span / 64);
						float peak = 0.0f;
						for (int si = s0; si < s1; si += stride) {
							float a = Math.abs(samples[si]);
							if (a > peak) peak = a;
						}
						amp = Math.clamp(peak, 0.0f, 1.0f);
					} else {
						int b0 = Math.clamp((int) ((srcT0 / srcDur) * peaks.length), 0, peaks.length - 1);
						int b1 = Math.clamp((int) ((srcT1 / srcDur) * peaks.length), b0, peaks.length - 1);
						float peak = 0.0f;
						for (int bi = b0; bi <= b1; bi++) {
							if (peaks[bi] > peak) peak = peaks[bi];
						}
						amp = peak;
					}
					int bh = Math.max(1, Math.round(amp * maxAmp));
					g.fill(bx, midY - bh, bx + 1, midY + bh, waveCol);
				}
			}

			// Selection outline & drag edge highlights
			if (isSel) {
				g.fill(drawX1, cy, drawX2, cy + 1, 0xFFFFFFFF);
				g.fill(drawX1, cy + ch - 1, drawX2, cy + ch, 0xFFFFFFFF);
				if (cx1 >= lx && cx1 <= x + w - 1) {
					g.fill(cx1, cy, cx1 + 2, cy + ch, 0xFFFFFFFF);
				}
				int endEdge = cx1 + cw;
				if (endEdge >= lx && endEdge <= x + w) {
					g.fill(endEdge - 2, cy, endEdge, cy + ch, 0xFFFFFFFF);
				}
			}

			// Label + duration (remains visible when scrolled inside a zoomed-in clip)
			int labelX = Math.max(cx1 + 4, lx + 4);
			int availLabelW = drawX2 - labelX;
			if (availLabelW >= 22) {
				String durText = String.format(Locale.ROOT, "%.3fs", clip.effectiveDurationSec());
				String label = availLabelW >= 92 ? (clip.shortName() + " " + durText) : clip.shortName();
				g.text(font, font.plainSubstrByWidth(label, availLabelW - 2), labelX, cy + 3, 0xFF101218, false);
			}
		}

		// Ghost clip preview when dragging a sound from the browser
		if (dragHovering && dropTrackIdx >= 0 && dropTrackIdx < state.project.tracks.size()) {
			int row = dropTrackIdx - state.trackScroll;
			int cy = ly + row * ROW_H + 2;
			int ch = Math.min(ROW_H - 5, y + h - 2 - cy);
			if (ch > 6) {
				double dropSec = state.snap(screenXToSec(mouseX));
				float dur = SoundDurationCache.getDurationSec(state.draggingBrowserSound);
				int gx1 = secToScreenX(dropSec);
				int gx2 = secToScreenX(dropSec + dur);
				int gw = Math.max(18, gx2 - gx1);
				int colorRgb = state.project.tracks.get(dropTrackIdx).colorRgb & 0x00FFFFFF;
				g.fill(gx1, cy, gx1 + gw, cy + ch, 0x66000000 | colorRgb);
				g.fill(gx1, cy, gx1 + gw, cy + 1, 0xEEFFFFFF);
				g.fill(gx1, cy + ch - 1, gx1 + gw, cy + ch, 0xEEFFFFFF);
				g.fill(gx1, cy, gx1 + 1, cy + ch, 0xEEFFFFFF);
				g.fill(gx1 + gw - 1, cy, gx1 + gw, cy + ch, 0xEEFFFFFF);

				SoundClip tmp = new SoundClip(state.draggingBrowserSound.toString(), dropTrackIdx, dropSec, dur, colorRgb);
				String lbl = String.format(Locale.ROOT, "%s @ %.2fs", tmp.shortName(), dropSec);
				g.text(font, font.plainSubstrByWidth(lbl, Math.max(24, gw + 40)), gx1 + 4, cy + 3, 0xFFFFFFFF, false);
			}
		}

		// Playhead line + millisecond readout pill
		double phSec = SoundStudioAudioEngine.getPlayheadSec();
		int phX = secToScreenX(phSec);
		if (phX >= lx && phX <= x + w - 1) {
			g.fill(phX, ly, phX + 1, y + h - 1, accent);
			// Emphasize exact cut point on the selected track
			if (selectedRowY >= ly && selectedRowY < y + h - 1) {
				int syEnd = Math.min(y + h - 1, selectedRowY + ROW_H);
				g.fill(phX - 1, selectedRowY, phX + 2, syEnd, accent);
				g.fill(phX - 2, selectedRowY + 1, phX + 3, selectedRowY + 3, 0xFFFFFFFF);
				g.fill(phX - 2, syEnd - 4, phX + 3, syEnd - 2, 0xFFFFFFFF);
			}
		}
		g.disableScissor();

		if (phX >= lx && phX <= x + w - 1) {
			g.fill(phX - 3, y + RULER_H - 6, phX + 4, y + RULER_H, accent);
			boolean hoveringRulerOrPh = (mouseY >= y && mouseY < ly && mouseX >= lx && mouseX <= x + w)
					|| (mouseY >= ly && mouseY <= y + h && Math.abs(mouseX - phX) <= 6);
			if (state.dragMode == DragMode.SCRUB_PLAYHEAD || hoveringRulerOrPh) {
				String phLabel = String.format(Locale.ROOT, "%.3fs", phSec);
				int pillW = font.width(phLabel) + 8;
				int pillX = Math.clamp(phX + 5, lx + 2, Math.max(lx + 2, x + w - pillW - 2));
				int pillY = y + 2;
				g.fill(pillX, pillY, pillX + pillW, pillY + 12, 0xEE0F131B);
				g.fill(pillX, pillY, pillX + pillW, pillY + 1, accent);
				g.fill(pillX, pillY + 11, pillX + pillW, pillY + 12, accent);
				g.fill(pillX, pillY, pillX + 1, pillY + 12, accent);
				g.fill(pillX + pillW - 1, pillY, pillX + pillW, pillY + 12, accent);
				g.text(font, phLabel, pillX + 4, pillY + 2, 0xFFFFFFFF, false);
			}
		}
	}

	public boolean mouseClicked(double mx, double my, int button) {
		if (mx < x || mx > x + w || my < y || my > y + h) return false;
		int lx = laneAreaX();
		int ly = laneAreaY();

		boolean shift = Minecraft.getInstance().hasShiftDown();

		// Ruler scrub
		if (my >= y && my < ly && mx >= lx) {
			if (button == InputConstants.MOUSE_BUTTON_LEFT) {
				state.dragMode = DragMode.SCRUB_PLAYHEAD;
				state.lastDragMouseX = mx;
				SoundStudioAudioEngine.seek(state.snap(screenXToSec(mx), shift));
			}
			return true;
		}

		// Track header clicks (select, mute, solo, volume, right-click menu)
		if (mx >= x && mx < lx && my >= ly) {
			int trackIdx = state.trackScroll + (int) ((my - ly) / ROW_H);
			if (trackIdx >= 0 && trackIdx < state.project.tracks.size()) {
				SoundTrackLane lane = state.project.tracks.get(trackIdx);
				state.selectedTrackIndex = trackIdx;
				if (button == InputConstants.MOUSE_BUTTON_RIGHT) {
					onSelectionChanged.run();
					if (contextMenuListener != null) {
						contextMenuListener.onTrackHeaderRightClick(trackIdx, mx, my);
					}
					return true;
				}
				int ry = ly + (trackIdx - state.trackScroll) * ROW_H;
				int mX = x + 8;
				int sX = mX + 17;
				int btnY = ry + 15;
				if (my >= btnY && my <= btnY + 11) {
					if (mx >= mX && mx <= mX + 14) {
						lane.muted = !lane.muted;
						return true;
					}
					if (mx >= sX && mx <= sX + 14) {
						lane.solo = !lane.solo;
						return true;
					}
					int vX = sX + 18;
					int vW = lx - vX - 4;
					if (mx >= vX && mx <= vX + vW && vW > 4) {
						lane.volume = (float) Math.clamp((mx - vX) / vW * 2.0, 0.0, 2.0);
						state.dragMode = DragMode.DRAG_TRACK_VOLUME;
						state.draggingVolumeTrackIndex = trackIdx;
						state.lastDragMouseX = mx;
						return true;
					}
				}
				onSelectionChanged.run();
				return true;
			}
		}

		// Direct playhead grab anywhere along the play line
		if (mx >= lx && my >= ly && button == InputConstants.MOUSE_BUTTON_LEFT) {
			int phX = secToScreenX(SoundStudioAudioEngine.getPlayheadSec());
			if (Math.abs(mx - phX) <= 4) {
				state.dragMode = DragMode.SCRUB_PLAYHEAD;
				state.lastDragMouseX = mx;
				return true;
			}
		}

		// Clip hit testing (top-most last drawn)
		if (mx >= lx && my >= ly) {
			for (int i = state.project.clips.size() - 1; i >= 0; i--) {
				SoundClip clip = state.project.clips.get(i);
				int row = clip.trackIndex - state.trackScroll;
				if (row < 0) continue;
				int cy = ly + row * ROW_H + 2;
				int ch = ROW_H - 5;
				int cx1 = secToScreenX(clip.startSec);
				int cx2 = secToScreenX(clip.endSec());
				int hitX2 = Math.max(cx1 + 10, cx2);
				int grabPx = Math.min(EDGE_GRAB_PX, Math.max(2, (hitX2 - cx1) / 4));
				if (mx >= cx1 && mx <= hitX2 && my >= cy && my <= cy + ch) {
					if (button == InputConstants.MOUSE_BUTTON_RIGHT) {
						state.selectedClipId = clip.id;
						state.selectedTrackIndex = clip.trackIndex;
						onSelectionChanged.run();
						if (contextMenuListener != null) {
							contextMenuListener.onClipRightClick(clip, mx, my);
						}
						return true;
					}
					if (button == InputConstants.MOUSE_BUTTON_LEFT) {
						state.selectedClipId = clip.id;
						state.selectedTrackIndex = clip.trackIndex;
						state.dragStartMouseX = mx;
						state.lastDragMouseX = mx;
						state.dragOrigStartSec = clip.startSec;
						state.dragOrigSpeed = clip.speed;
						state.dragOrigPitch = clip.pitch;
						state.dragOrigTrimStart = clip.trimStartSec;
						state.dragOrigTrimEnd = clip.effectiveTrimEnd();
						state.dragOrigDuration = clip.effectiveDurationSec();
						if (mx >= hitX2 - grabPx) {
							state.dragMode = DragMode.DRAG_RIGHT_EDGE;
						} else if (mx <= cx1 + grabPx) {
							state.dragMode = DragMode.DRAG_LEFT_EDGE;
						} else {
							state.dragMode = DragMode.MOVE_CLIP;
						}
						onSelectionChanged.run();
						return true;
					}
				}
			}
			// Clicked empty lane area: select track & scrub playhead or open context menu
			int clickedTrack = state.trackScroll + (int) ((my - ly) / ROW_H);
			if (clickedTrack >= 0 && clickedTrack < state.project.tracks.size()) {
				state.selectedTrackIndex = clickedTrack;
			}
			double clickedSec = state.snap(screenXToSec(mx), shift);
			if (button == InputConstants.MOUSE_BUTTON_RIGHT) {
				onSelectionChanged.run();
				if (contextMenuListener != null) {
					contextMenuListener.onEmptyLaneRightClick(state.selectedTrackIndex, clickedSec, mx, my);
				}
				return true;
			}
			SoundStudioAudioEngine.seek(clickedSec);
			state.selectedClipId = null;
			state.dragMode = DragMode.SCRUB_PLAYHEAD;
			state.lastDragMouseX = mx;
			onSelectionChanged.run();
			return true;
		}
		return false;
	}

	public boolean mouseDragged(double mx, double my, int button) {
		if (state.dragMode == DragMode.NONE) return false;
		boolean shift = Minecraft.getInstance().hasShiftDown();
		if (state.dragMode == DragMode.SCRUB_PLAYHEAD) {
			if (shift) {
				double deltaSec = ((mx - state.lastDragMouseX) / state.pixelsPerSec) * 0.25;
				SoundStudioAudioEngine.seek(Math.max(0.0, SoundStudioAudioEngine.getPlayheadSec() + deltaSec));
			} else {
				SoundStudioAudioEngine.seek(state.snap(screenXToSec(mx), false));
			}
			state.lastDragMouseX = mx;
			return true;
		}
		if (state.dragMode == DragMode.DRAG_TRACK_VOLUME) {
			int idx = state.draggingVolumeTrackIndex;
			if (idx >= 0 && idx < state.project.tracks.size()) {
				SoundTrackLane lane = state.project.tracks.get(idx);
				int vX = x + 8 + 17 + 18;
				int vW = Math.max(5, laneAreaX() - vX - 4);
				if (shift) {
					double dVol = ((mx - state.lastDragMouseX) / vW) * 2.0 * 0.25;
					lane.volume = (float) Math.clamp(lane.volume + dVol, 0.0, 2.0);
				} else {
					lane.volume = (float) Math.clamp((mx - vX) / vW * 2.0, 0.0, 2.0);
				}
			}
			state.lastDragMouseX = mx;
			return true;
		}
		SoundClip clip = state.project.findClip(state.selectedClipId);
		if (clip == null) {
			state.dragMode = DragMode.NONE;
			return false;
		}
		double rawDt = (mx - state.dragStartMouseX) / state.pixelsPerSec;
		double dt = shift ? rawDt * 0.25 : rawDt;
		state.lastDragMouseX = mx;
		switch (state.dragMode) {
			case MOVE_CLIP -> {
				clip.startSec = state.snap(state.dragOrigStartSec + rawDt, shift);
				int newTrack = state.trackScroll + (int) ((my - laneAreaY()) / ROW_H);
				if (newTrack >= 0 && newTrack < state.project.tracks.size()) {
					clip.trackIndex = newTrack;
					clip.colorRgb = state.project.tracks.get(newTrack).colorRgb;
					state.selectedTrackIndex = newTrack;
				}
				return true;
			}
			case DRAG_RIGHT_EDGE -> {
				double targetDur = Math.max(0.02, state.dragOrigDuration + dt);
				if (state.edgeMode == EditEdgeMode.STRETCH_SPEED) {
					float newSpeed = (float) Math.clamp(clip.trimmedSourceDuration() / targetDur, 0.25, 4.0);
					clip.speed = newSpeed;
					if (clip.linkPitchSpeed) {
						clip.pitch = Math.clamp(newSpeed, 0.5f, 2.0f);
					}
				} else {
					float newTrimEnd = state.dragOrigTrimStart + (float) (targetDur * clip.speed);
					clip.trimEndSec = Math.clamp(newTrimEnd, clip.trimStartSec + 0.01f, clip.sourceDurationSec);
				}
				onSelectionChanged.run();
				return true;
			}
			case DRAG_LEFT_EDGE -> {
				float deltaSrc = (float) (dt * state.dragOrigSpeed);
				float maxStart = clip.effectiveTrimEnd() - 0.01f;
				float newTrimStart = Math.clamp(state.dragOrigTrimStart + deltaSrc, 0.0f, Math.max(0.0f, maxStart));
				double appliedTimelineDelta = (newTrimStart - state.dragOrigTrimStart) / state.dragOrigSpeed;
				clip.trimStartSec = newTrimStart;
				clip.startSec = Math.max(0.0, state.dragOrigStartSec + appliedTimelineDelta);
				onSelectionChanged.run();
				return true;
			}
			default -> {
				return false;
			}
		}
	}

	public boolean mouseReleased() {
		if (state.dragMode != DragMode.NONE) {
			state.dragMode = DragMode.NONE;
			state.draggingVolumeTrackIndex = -1;
			onProjectChanged.run();
			return true;
		}
		return false;
	}

	public boolean mouseScrolled(double mx, double my, double scrollY) {
		if (mx < x || mx > x + w || my < y || my > y + h) return false;
		Minecraft mc = Minecraft.getInstance();
		boolean shift = mc.hasShiftDown();
		boolean ctrl = mc.hasControlDown();
		int lx = laneAreaX();
		int ly = laneAreaY();

		// Ruler scroll or Ctrl+Scroll zooms timeline without changing BPM
		if ((mx >= lx && my >= y && my < ly) || (ctrl && mx >= lx)) {
			zoomAroundScreenX(mx, scrollY > 0 ? 1.25 : 1.0 / 1.25);
			return true;
		}

		// Track header area: scroll over volume bar adjusts volume finely; else scroll tracks
		if (mx < lx) {
			if (my >= ly) {
				int trackIdx = state.trackScroll + (int) ((my - ly) / ROW_H);
				if (trackIdx >= 0 && trackIdx < state.project.tracks.size()) {
					int ry = ly + (trackIdx - state.trackScroll) * ROW_H;
					int btnY = ry + 15;
					int vX = x + 8 + 17 + 18;
					int vW = lx - vX - 4;
					if (my >= btnY && my <= btnY + 11 && mx >= vX && mx <= vX + vW && vW > 4) {
						SoundTrackLane lane = state.project.tracks.get(trackIdx);
						float step = shift ? 0.01f : 0.02f;
						lane.volume = Math.clamp(lane.volume + (scrollY > 0 ? step : -step), 0.0f, 2.0f);
						return true;
					}
				}
			}
			int maxScroll = Math.max(0, state.project.tracks.size() - 2);
			state.trackScroll = Math.clamp(state.trackScroll - (int) Math.signum(scrollY), 0, maxScroll);
			return true;
		}

		// Zoom-proportional horizontal scroll
		double stepSec = Math.max(0.01, 48.0 / state.pixelsPerSec);
		state.scrollSec = Math.max(0.0, state.scrollSec - scrollY * stepSec);
		return true;
	}
}
