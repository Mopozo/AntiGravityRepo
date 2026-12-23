package com.mopo.fabriclib.client.head;

import com.mojang.blaze3d.platform.NativeImage;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class HeadSkinModel {
	public enum RecolorScope {
		ALL("All 6+Hat"),
		LAYER_ALL("Layer+All 6"),
		FACE("This Face");

		public final String label;

		RecolorScope(String label) {
			this.label = label;
		}

		public RecolorScope next() {
			RecolorScope[] vals = values();
			return vals[(ordinal() + 1) % vals.length];
		}
	}

	public record ColorGroup(int anchorRgb, int pixelCount) {
	}
	public enum Face {
		FRONT("Front", 8, 8, 40, 8),
		BACK("Back", 24, 8, 56, 8),
		LEFT("Left", 16, 8, 48, 8),
		RIGHT("Right", 0, 8, 32, 8),
		TOP("Top", 8, 0, 40, 0),
		BOTTOM("Bot", 16, 0, 48, 0);

		public final String label;
		public final int baseU;
		public final int baseV;
		public final int hatU;
		public final int hatV;

		Face(String label, int baseU, int baseV, int hatU, int hatV) {
			this.label = label;
			this.baseU = baseU;
			this.baseV = baseV;
			this.hatU = hatU;
			this.hatV = hatV;
		}

		public int u(Layer layer) {
			return layer == Layer.HAT ? hatU : baseU;
		}

		public int v(Layer layer) {
			return layer == Layer.HAT ? hatV : baseV;
		}
	}

	public enum Layer {
		BASE("Base"),
		HAT("Hat"),
		BOTH("Both");

		public final String label;

		Layer(String label) {
			this.label = label;
		}

		public Layer toggle() {
			return switch (this) {
				case BASE -> HAT;
				case HAT -> BOTH;
				case BOTH -> BASE;
			};
		}
	}

	private static final Layer[] REAL_LAYERS = {Layer.BASE, Layer.HAT};

	private static final int SIZE = 64;
	private static final int MAX_HISTORY = 60;

	private int[] pixels = new int[SIZE * SIZE];
	private final Deque<int[]> undoStack = new ArrayDeque<>();
	private final Deque<int[]> redoStack = new ArrayDeque<>();
	private long revision = 1L;

	public HeadSkinModel() {
		loadClassicTemplate();
	}

	public long getRevision() {
		return revision;
	}

	public boolean canUndo() {
		return !undoStack.isEmpty();
	}

	public boolean canRedo() {
		return !redoStack.isEmpty();
	}

	public int[] copyBuffer() {
		return Arrays.copyOf(pixels, pixels.length);
	}

	public void restoreBuffer(int[] snapshot) {
		if (snapshot != null && snapshot.length == SIZE * SIZE) {
			this.pixels = Arrays.copyOf(snapshot, snapshot.length);
			revision++;
		}
	}

	public void pushUndoSnapshot() {
		undoStack.push(Arrays.copyOf(pixels, pixels.length));
		while (undoStack.size() > MAX_HISTORY) {
			undoStack.removeLast();
		}
		redoStack.clear();
	}

	public void commitSnapshotToUndo(int[] beforeSnapshot) {
		if (beforeSnapshot == null || beforeSnapshot.length != SIZE * SIZE) return;
		undoStack.push(Arrays.copyOf(beforeSnapshot, beforeSnapshot.length));
		while (undoStack.size() > MAX_HISTORY) {
			undoStack.removeLast();
		}
		redoStack.clear();
	}

	public boolean undo() {
		if (undoStack.isEmpty()) return false;
		redoStack.push(Arrays.copyOf(pixels, pixels.length));
		pixels = undoStack.pop();
		revision++;
		return true;
	}

	public boolean redo() {
		if (redoStack.isEmpty()) return false;
		undoStack.push(Arrays.copyOf(pixels, pixels.length));
		pixels = redoStack.pop();
		revision++;
		return true;
	}

	public int getRawPixel(int x, int y) {
		if (x < 0 || x >= SIZE || y < 0 || y >= SIZE) return 0;
		return pixels[y * SIZE + x];
	}

	public void setRawPixel(int x, int y, int argb) {
		if (x < 0 || x >= SIZE || y < 0 || y >= SIZE) return;
		pixels[y * SIZE + x] = argb;
	}

	public int getFacePixel(Layer layer, Face face, int px, int py) {
		if (px < 0 || px >= 8 || py < 0 || py >= 8) return 0;
		if (layer == Layer.BOTH) {
			int hat = getRawPixel(face.u(Layer.HAT) + px, face.v(Layer.HAT) + py);
			if ((hat & 0xFF000000) != 0) return hat;
			return getRawPixel(face.u(Layer.BASE) + px, face.v(Layer.BASE) + py);
		}
		return getRawPixel(face.u(layer) + px, face.v(layer) + py);
	}

	public void setFacePixel(Layer layer, Face face, int px, int py, int argb) {
		if (px < 0 || px >= 8 || py < 0 || py >= 8) return;
		if (layer == Layer.BOTH) {
			setFacePixel(Layer.BASE, face, px, py, argb);
			setFacePixel(Layer.HAT, face, px, py, argb);
			return;
		}
		int val = layer == Layer.BASE ? ((argb & 0xFF000000) == 0 ? 0xFF1A1D26 : (argb | 0xFF000000)) : argb;
		setRawPixel(face.u(layer) + px, face.v(layer) + py, val);
		revision++;
	}

	public boolean paintPixel(Layer layer, Face face, int px, int py, int brushRgb, boolean eraser, boolean mirrorX) {
		if (layer == Layer.BOTH) {
			boolean b = paintPixel(Layer.BASE, face, px, py, brushRgb, eraser, mirrorX);
			boolean h = paintPixel(Layer.HAT, face, px, py, brushRgb, eraser, mirrorX);
			return b || h;
		}
		int argb;
		if (eraser) {
			argb = layer == Layer.HAT ? 0x00000000 : 0xFF1A1D26;
		} else {
			argb = 0xFF000000 | (brushRgb & 0xFFFFFF);
		}
		boolean changed = false;
		if (getFacePixel(layer, face, px, py) != argb) {
			setFacePixel(layer, face, px, py, argb);
			changed = true;
		}
		if (mirrorX) {
			int mx = 7 - px;
			if (getFacePixel(layer, face, mx, py) != argb) {
				setFacePixel(layer, face, mx, py, argb);
				changed = true;
			}
		}
		return changed;
	}

	public boolean floodFill(Layer layer, Face face, int startX, int startY, int brushRgb, boolean eraser) {
		if (startX < 0 || startX >= 8 || startY < 0 || startY >= 8) return false;
		int target = getFacePixel(layer, face, startX, startY);
		int replacement = eraser ? (layer == Layer.BASE ? 0xFF1A1D26 : 0x00000000) : (0xFF000000 | (brushRgb & 0xFFFFFF));
		if (layer != Layer.BOTH && target == replacement) return false;

		pushUndoSnapshot();
		Deque<int[]> q = new ArrayDeque<>();
		boolean[][] visited = new boolean[8][8];
		q.add(new int[]{startX, startY});
		visited[startX][startY] = true;
		boolean changed = false;

		while (!q.isEmpty()) {
			int[] p = q.poll();
			int cx = p[0];
			int cy = p[1];
			if (layer == Layer.BOTH) {
				if (paintPixel(Layer.BOTH, face, cx, cy, brushRgb, eraser, false)) {
					changed = true;
				}
			} else {
				setFacePixel(layer, face, cx, cy, replacement);
				changed = true;
			}

			int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
			for (int[] d : dirs) {
				int nx = cx + d[0];
				int ny = cy + d[1];
				if (nx >= 0 && nx < 8 && ny >= 0 && ny < 8 && !visited[nx][ny]
						&& getFacePixel(layer, face, nx, ny) == target) {
					visited[nx][ny] = true;
					q.add(new int[]{nx, ny});
				}
			}
		}
		if (!changed && !undoStack.isEmpty()) {
			undoStack.pop();
		} else {
			revision++;
		}
		return changed;
	}

	public void clearFace(Layer layer, Face face) {
		pushUndoSnapshot();
		Layer[] targets = layer == Layer.BOTH ? REAL_LAYERS : new Layer[]{layer};
		for (Layer l : targets) {
			int clearVal = l == Layer.HAT ? 0x00000000 : 0xFF1A1D26;
			for (int py = 0; py < 8; py++) {
				for (int px = 0; px < 8; px++) {
					setRawPixel(face.u(l) + px, face.v(l) + py, clearVal);
				}
			}
		}
		revision++;
	}

	public int replaceColor(Layer layer, Face activeFace, boolean allFaces, int targetRgb, int newRgb, int manhattanTolerance) {
		pushUndoSnapshot();
		int tr = (targetRgb >> 16) & 0xFF;
		int tg = (targetRgb >> 8) & 0xFF;
		int tb = targetRgb & 0xFF;
		int nr = newRgb & 0xFFFFFF;
		int count = 0;
		Layer[] layers = layer == Layer.BOTH ? REAL_LAYERS : new Layer[]{layer};
		Face[] faces = allFaces ? Face.values() : new Face[]{activeFace};
		for (Layer l : layers) {
			for (Face f : faces) {
				for (int py = 0; py < 8; py++) {
					for (int px = 0; px < 8; px++) {
						int cur = getFacePixel(l, f, px, py);
						int alpha = (cur >>> 24) & 0xFF;
						if (alpha == 0) continue;
						int cr = (cur >> 16) & 0xFF;
						int cg = (cur >> 8) & 0xFF;
						int cb = cur & 0xFF;
						int dist = Math.abs(cr - tr) + Math.abs(cg - tg) + Math.abs(cb - tb);
						if (dist <= manhattanTolerance) {
							setFacePixel(l, f, px, py, (alpha << 24) | nr);
							count++;
						}
					}
				}
			}
		}
		if (count == 0 && !undoStack.isEmpty()) {
			undoStack.pop();
		} else {
			revision++;
		}
		return count;
	}

	/**
	 * Flood-fills contiguous pixels on the active face that match the clicked seed color within
	 * {@code tolerance}, applying shade-preserving recoloring relative to the seed pixel.
	 */
	public boolean looseFloodFill(Layer layer, Face face, int startX, int startY, int targetRgb, int tolerance) {
		if (startX < 0 || startX >= 8 || startY < 0 || startY >= 8) return false;
		int seedArgb = getFacePixel(layer, face, startX, startY);
		int seedAlpha = (seedArgb >>> 24) & 0xFF;
		if (seedAlpha == 0) {
			return floodFill(layer, face, startX, startY, targetRgb, false);
		}
		int seedRgb = seedArgb & 0xFFFFFF;
		int cleanTarget = targetRgb & 0xFFFFFF;
		if (tolerance <= 0 && seedRgb == cleanTarget) return false;

		pushUndoSnapshot();
		Deque<int[]> q = new ArrayDeque<>();
		boolean[][] visited = new boolean[8][8];
		q.add(new int[]{startX, startY});
		visited[startX][startY] = true;
		boolean changed = false;

		int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
		Layer[] writeLayers = layer == Layer.BOTH ? REAL_LAYERS : new Layer[]{layer};
		while (!q.isEmpty()) {
			int[] p = q.poll();
			int cx = p[0];
			int cy = p[1];
			for (Layer wl : writeLayers) {
				int curArgb = getFacePixel(wl, face, cx, cy);
				int curAlpha = (curArgb >>> 24) & 0xFF;
				if (curAlpha != 0) {
					int newRgb = shiftShadeToTarget(curArgb & 0xFFFFFF, seedRgb, cleanTarget);
					int newArgb = (curAlpha << 24) | newRgb;
					if (newArgb != curArgb) {
						setFacePixel(wl, face, cx, cy, newArgb);
						changed = true;
					}
				}
			}

			for (int[] d : dirs) {
				int nx = cx + d[0];
				int ny = cy + d[1];
				if (nx >= 0 && nx < 8 && ny >= 0 && ny < 8 && !visited[nx][ny]) {
					int nArgb = getFacePixel(layer, face, nx, ny);
					if ((nArgb & 0xFF000000) != 0 && isColorMatch(nArgb & 0xFFFFFF, seedRgb, tolerance)) {
						visited[nx][ny] = true;
						q.add(new int[]{nx, ny});
					}
				}
			}
		}

		if (!changed && !undoStack.isEmpty()) {
			undoStack.pop();
		} else {
			revision++;
		}
		return changed;
	}

	/**
	 * Groups similar opaque pixels within {@code scope} by weighted perceptual color distance
	 * and returns clusters sorted from largest pixel count to smallest.
	 */
	public List<ColorGroup> detectColorGroups(int[] sourceBuffer, Layer activeLayer, Face activeFace,
	                                            RecolorScope scope, int tolerance, int maxGroups) {
		int[] buf = (sourceBuffer != null && sourceBuffer.length == pixels.length) ? sourceBuffer : pixels;
		Map<Integer, Integer> counts = new HashMap<>();
		forEachScopeCoord(activeLayer, activeFace, scope, (idx) -> {
			int argb = buf[idx];
			if (((argb >>> 24) & 0xFF) == 0) return;
			int rgb = argb & 0xFFFFFF;
			counts.merge(rgb, 1, Integer::sum);
		});

		List<Map.Entry<Integer, Integer>> sorted = new ArrayList<>(counts.entrySet());
		sorted.sort((a, b) -> {
			int cmp = Integer.compare(b.getValue(), a.getValue());
			return cmp != 0 ? cmp : Integer.compare(a.getKey(), b.getKey());
		});

		boolean[] consumed = new boolean[sorted.size()];
		List<ColorGroup> groups = new ArrayList<>();
		for (int i = 0; i < sorted.size(); i++) {
			if (consumed[i]) continue;
			consumed[i] = true;
			int anchorRgb = sorted.get(i).getKey();
			int totalCount = sorted.get(i).getValue();

			for (int j = i + 1; j < sorted.size(); j++) {
				if (consumed[j]) continue;
				if (isColorMatch(sorted.get(j).getKey(), anchorRgb, tolerance)) {
					consumed[j] = true;
					totalCount += sorted.get(j).getValue();
				}
			}
			groups.add(new ColorGroup(anchorRgb, totalCount));
		}

		groups.sort((a, b) -> Integer.compare(b.pixelCount(), a.pixelCount()));
		if (maxGroups > 0 && groups.size() > maxGroups) {
			return new ArrayList<>(groups.subList(0, maxGroups));
		}
		return groups;
	}

	public int countMatchingPixels(int[] sourceBuffer, Layer activeLayer, Face activeFace,
	                               RecolorScope scope, int anchorRgb, int tolerance) {
		int[] buf = (sourceBuffer != null && sourceBuffer.length == pixels.length) ? sourceBuffer : pixels;
		int cleanAnchor = anchorRgb & 0xFFFFFF;
		int[] count = {0};
		forEachScopeCoord(activeLayer, activeFace, scope, idx -> {
			int argb = buf[idx];
			if (((argb >>> 24) & 0xFF) == 0) return;
			if (isColorMatch(argb & 0xFFFFFF, cleanAnchor, tolerance)) {
				count[0]++;
			}
		});
		return count[0];
	}

	public int previewLooseRecolorFromSnapshot(int[] snapshot, Layer activeLayer, Face activeFace,
	                                           RecolorScope scope, int anchorRgb, int targetRgb, int tolerance) {
		if (snapshot == null || snapshot.length != pixels.length) return 0;
		this.pixels = Arrays.copyOf(snapshot, snapshot.length);
		int[] count = {0};
		applyLooseRecolorInPlace(activeLayer, activeFace, scope, anchorRgb, targetRgb, tolerance, count);
		revision++;
		return count[0];
	}

	public int looseRecolor(Layer activeLayer, Face activeFace, RecolorScope scope,
	                        int anchorRgb, int targetRgb, int tolerance) {
		pushUndoSnapshot();
		int[] count = {0};
		applyLooseRecolorInPlace(activeLayer, activeFace, scope, anchorRgb, targetRgb, tolerance, count);
		if (count[0] == 0 && !undoStack.isEmpty()) {
			undoStack.pop();
		} else {
			revision++;
		}
		return count[0];
	}

	private void applyLooseRecolorInPlace(Layer activeLayer, Face activeFace, RecolorScope scope,
	                                      int anchorRgb, int targetRgb, int tolerance, int[] countOut) {
		int cleanAnchor = anchorRgb & 0xFFFFFF;
		int cleanTarget = targetRgb & 0xFFFFFF;
		forEachScopeCoord(activeLayer, activeFace, scope, idx -> {
			int cur = pixels[idx];
			int alpha = (cur >>> 24) & 0xFF;
			if (alpha == 0) return;
			int curRgb = cur & 0xFFFFFF;
			if (isColorMatch(curRgb, cleanAnchor, tolerance)) {
				int recolored = shiftShadeToTarget(curRgb, cleanAnchor, cleanTarget);
				pixels[idx] = (alpha << 24) | recolored;
				countOut[0]++;
			}
		});
	}

	private static void forEachScopeCoord(Layer activeLayer, Face activeFace, RecolorScope scope,
	                                      java.util.function.IntConsumer pixelIndexConsumer) {
		Layer[] layers = (scope == RecolorScope.ALL || activeLayer == Layer.BOTH) ? REAL_LAYERS : new Layer[]{activeLayer};
		Face[] faces = scope == RecolorScope.FACE ? new Face[]{activeFace} : Face.values();
		for (Layer l : layers) {
			for (Face f : faces) {
				int u = f.u(l);
				int v = f.v(l);
				for (int py = 0; py < 8; py++) {
					int row = (v + py) * SIZE;
					for (int px = 0; px < 8; px++) {
						pixelIndexConsumer.accept(row + u + px);
					}
				}
			}
		}
	}

	public static boolean isColorMatch(int rgb1, int rgb2, int tolerance) {
		if (tolerance <= 0) {
			return (rgb1 & 0xFFFFFF) == (rgb2 & 0xFFFFFF);
		}
		return colorDistance(rgb1, rgb2) <= tolerance;
	}

	/**
	 * Perceptual color distance in [0, ~160] weighting hue differences on saturated colors,
	 * chroma contrast, and lightness delta so highlights/midtones/shadows cluster cleanly.
	 */
	public static float colorDistance(int rgb1, int rgb2) {
		int c1Rgb = rgb1 & 0xFFFFFF;
		int c2Rgb = rgb2 & 0xFFFFFF;
		if (c1Rgb == c2Rgb) return 0.0f;

		float[] hsv1 = rgbToHsv(c1Rgb);
		float[] hsv2 = rgbToHsv(c2Rgb);
		float chroma1 = hsv1[1] * hsv1[2];
		float chroma2 = hsv2[1] * hsv2[2];

		float dh = Math.abs(hsv1[0] - hsv2[0]);
		if (dh > 180.0f) dh = 360.0f - dh;
		dh /= 180.0f;

		float hueDiff = dh * (float) Math.sqrt(chroma1 * chroma2) * 145.0f;
		float chromaDiff = Math.abs(chroma1 - chroma2) * 52.0f;
		float valDiff = Math.abs(hsv1[2] - hsv2[2]) * 34.0f;
		return (float) Math.sqrt(hueDiff * hueDiff + chromaDiff * chromaDiff + valDiff * valDiff);
	}

	/**
	 * Computes a pixel's respective recolor relative to {@code anchorRgb} -> {@code targetRgb}
	 * while preserving relative highlight/shadow contrast and hue variance.
	 */
	public static int shiftShadeToTarget(int pixelRgb, int anchorRgb, int targetRgb) {
		int pClean = pixelRgb & 0xFFFFFF;
		int aClean = anchorRgb & 0xFFFFFF;
		int tClean = targetRgb & 0xFFFFFF;
		if (pClean == aClean) return tClean;
		if (tClean == aClean) return pClean;

		float[] p = rgbToHsv(pClean);
		float[] a = rgbToHsv(aClean);
		float[] t = rgbToHsv(tClean);

		float nh;
		if (t[1] <= 0.02f || a[1] <= 0.03f || p[1] <= 0.03f) {
			nh = t[0];
		} else {
			float hueDelta = p[0] - a[0];
			if (hueDelta > 180.0f) hueDelta -= 360.0f;
			if (hueDelta < -180.0f) hueDelta += 360.0f;
			float hueWeight = Math.clamp(Math.min(p[1], a[1]) / 0.15f, 0.0f, 1.0f);
			nh = ((t[0] + hueDelta * hueWeight) % 360.0f + 360.0f) % 360.0f;
		}

		float ns = (t[1] <= 0.01f) ? 0.0f : remapChannel(p[1], a[1], t[1]);
		float nv = remapChannel(p[2], a[2], t[2]);

		return hsvToRgb(nh, ns, nv);
	}

	private static float remapChannel(float p, float a, float t) {
		if (t <= a) {
			if (a <= 0.001f) return Math.clamp(t, 0.0f, 1.0f);
			return Math.clamp(p * (t / a), 0.0f, 1.0f);
		}
		if (a >= 0.999f) return Math.clamp(t, 0.0f, 1.0f);
		float delta = (t - a) / (1.0f - a);
		return Math.clamp(p + (1.0f - p) * delta, 0.0f, 1.0f);
	}

	public void previewHsbFromSnapshot(int[] snapshot, Layer layer, Face activeFace, boolean allFaces,
	                                    float hueDeltaDeg, float satDelta, float brightDelta) {
		if (snapshot == null || snapshot.length != pixels.length) return;
		this.pixels = Arrays.copyOf(snapshot, snapshot.length);
		Face[] faces = allFaces ? Face.values() : new Face[]{activeFace};
		for (Face f : faces) {
			for (int py = 0; py < 8; py++) {
				for (int px = 0; px < 8; px++) {
					int x = f.u(layer) + px;
					int y = f.v(layer) + py;
					int argb = pixels[y * SIZE + x];
					int alpha = (argb >>> 24) & 0xFF;
					if (alpha == 0) continue;
					int adjustedRgb = adjustPixelHsb(argb & 0xFFFFFF, hueDeltaDeg, satDelta, brightDelta);
					pixels[y * SIZE + x] = (alpha << 24) | adjustedRgb;
				}
			}
		}
		revision++;
	}

	public void loadBlankTemplate() {
		pushUndoSnapshot();
		Arrays.fill(pixels, 0x00000000);
		for (Face f : Face.values()) {
			for (int py = 0; py < 8; py++) {
				for (int px = 0; px < 8; px++) {
					boolean checker = ((px + py) & 1) == 0;
					setRawPixel(f.baseU + px, f.baseV + py, checker ? 0xFFDCDDE6 : 0xFFC8CAD6);
				}
			}
		}
		revision++;
	}

	public void loadClassicTemplate() {
		pushUndoSnapshot();
		Arrays.fill(pixels, 0x00000000);
		int skinLight = 0xFFC89B7B;
		int skinMid = 0xFFB88765;
		int skinDark = 0xFFA27252;
		int hairDark = 0xFF3E2918;
		int hairMid = 0xFF4D3421;
		int eyeWhite = 0xFFFFFFFF;
		int eyeIris = 0xFF494696;
		int nose = 0xFF9C6949;
		int mouth = 0xFF6B3E2E;

		for (Face f : Face.values()) {
			for (int py = 0; py < 8; py++) {
				for (int px = 0; px < 8; px++) {
					setRawPixel(f.baseU + px, f.baseV + py, ((px + py) & 1) == 0 ? hairDark : hairMid);
				}
			}
		}
		// Base skin on FRONT
		for (int py = 2; py < 8; py++) {
			for (int px = 0; px < 8; px++) {
				setRawPixel(Face.FRONT.baseU + px, Face.FRONT.baseV + py, ((px + py) & 1) == 0 ? skinLight : skinMid);
			}
		}
		setRawPixel(Face.FRONT.baseU + 0, Face.FRONT.baseV + 2, hairDark);
		setRawPixel(Face.FRONT.baseU + 7, Face.FRONT.baseV + 2, hairDark);
		// Eyes
		setRawPixel(Face.FRONT.baseU + 1, Face.FRONT.baseV + 4, eyeWhite);
		setRawPixel(Face.FRONT.baseU + 2, Face.FRONT.baseV + 4, eyeIris);
		setRawPixel(Face.FRONT.baseU + 5, Face.FRONT.baseV + 4, eyeIris);
		setRawPixel(Face.FRONT.baseU + 6, Face.FRONT.baseV + 4, eyeWhite);
		// Nose & beard/mouth
		setRawPixel(Face.FRONT.baseU + 3, Face.FRONT.baseV + 5, nose);
		setRawPixel(Face.FRONT.baseU + 4, Face.FRONT.baseV + 5, nose);
		for (int px = 2; px <= 5; px++) {
			setRawPixel(Face.FRONT.baseU + px, Face.FRONT.baseV + 6, mouth);
		}
		setRawPixel(Face.FRONT.baseU + 2, Face.FRONT.baseV + 7, hairDark);
		setRawPixel(Face.FRONT.baseU + 3, Face.FRONT.baseV + 7, skinDark);
		setRawPixel(Face.FRONT.baseU + 4, Face.FRONT.baseV + 7, skinDark);
		setRawPixel(Face.FRONT.baseU + 5, Face.FRONT.baseV + 7, hairDark);

		// Side face cheeks
		for (int py = 3; py < 8; py++) {
			for (int px = 5; px < 8; px++) {
				setRawPixel(Face.RIGHT.baseU + px, Face.RIGHT.baseV + py, skinMid);
			}
			for (int px = 0; px < 3; px++) {
				setRawPixel(Face.LEFT.baseU + px, Face.LEFT.baseV + py, skinMid);
			}
		}
		// Subtle bottom chin
		for (int py = 0; py < 8; py++) {
			for (int px = 0; px < 8; px++) {
				setRawPixel(Face.BOTTOM.baseU + px, Face.BOTTOM.baseV + py, skinDark);
			}
		}
		revision++;
	}

	public boolean loadFromPngBytes(byte[] pngBytes) {
		if (pngBytes == null || pngBytes.length == 0) return false;
		try (NativeImage img = NativeImage.read(pngBytes)) {
			int w = img.getWidth();
			int h = img.getHeight();
			if (w < 64 || h < 32) return false;
			pushUndoSnapshot();
			Arrays.fill(pixels, 0x00000000);
			int step = (w >= 128 && h >= 128) ? 2 : 1;
			int copyH = Math.min(SIZE, h / step);
			for (int y = 0; y < copyH; y++) {
				for (int x = 0; x < SIZE; x++) {
					int argb = img.getPixel(x * step, y * step);
					pixels[y * SIZE + x] = argb;
				}
			}
			// Ensure Base head faces are opaque like Minecraft's skull renderer
			for (Face f : Face.values()) {
				for (int py = 0; py < 8; py++) {
					for (int px = 0; px < 8; px++) {
						int x = f.baseU + px;
						int y = f.baseV + py;
						int p = pixels[y * SIZE + x];
						if ((p & 0xFF000000) == 0) {
							pixels[y * SIZE + x] = 0xFF000000;
						} else {
							pixels[y * SIZE + x] = p | 0xFF000000;
						}
					}
				}
			}
			revision++;
			return true;
		} catch (Exception e) {
			return false;
		}
	}

	public NativeImage toNativeImage(boolean hideHat) {
		NativeImage img = new NativeImage(SIZE, SIZE, false);
		for (int y = 0; y < SIZE; y++) {
			for (int x = 0; x < SIZE; x++) {
				boolean inHat = y < 16 && x >= 32;
				int p = (hideHat && inHat) ? 0x00000000 : pixels[y * SIZE + x];
				img.setPixel(x, y, p);
			}
		}
		for (Face f : Face.values()) {
			for (int py = 0; py < 8; py++) {
				for (int px = 0; px < 8; px++) {
					int x = f.baseU + px;
					int y = f.baseV + py;
					int p = pixels[y * SIZE + x];
					img.setPixel(x, y, (p & 0xFF000000) == 0 ? 0xFF000000 : (p | 0xFF000000));
				}
			}
		}
		return img;
	}

	public byte[] exportToPngBytes() throws IOException {
		Path temp = Files.createTempFile("mopo-head-", ".png");
		try (NativeImage img = toNativeImage(false)) {
			img.writeToFile(temp);
			return Files.readAllBytes(temp);
		} finally {
			Files.deleteIfExists(temp);
		}
	}

	public void exportToFile(Path output) throws IOException {
		if (output.getParent() != null) {
			Files.createDirectories(output.getParent());
		}
		try (NativeImage img = toNativeImage(false)) {
			img.writeToFile(output);
		}
	}

	private static int adjustPixelHsb(int rgb, float hueDeltaDeg, float satDelta, float brightDelta) {
		float[] hsv = rgbToHsv(rgb);
		float h = ((hsv[0] + hueDeltaDeg) % 360.0f + 360.0f) % 360.0f;
		float s = Math.clamp(hsv[1] + satDelta, 0.0f, 1.0f);
		float v = Math.clamp(hsv[2] + brightDelta, 0.0f, 1.0f);
		return hsvToRgb(h, s, v);
	}

	private static float[] rgbToHsv(int rgb) {
		int r = (rgb >> 16) & 0xFF;
		int g = (rgb >> 8) & 0xFF;
		int b = rgb & 0xFF;

		int cmax = Math.max(r, Math.max(g, b));
		int cmin = Math.min(r, Math.min(g, b));
		int delta = cmax - cmin;

		float h;
		if (delta == 0) {
			h = 0.0f;
		} else if (cmax == r) {
			h = 60.0f * (((g - b) / (float) delta) % 6.0f);
		} else if (cmax == g) {
			h = 60.0f * (((b - r) / (float) delta) + 2.0f);
		} else {
			h = 60.0f * (((r - g) / (float) delta) + 4.0f);
		}
		if (h < 0.0f) h += 360.0f;

		float s = cmax == 0 ? 0.0f : (delta / (float) cmax);
		float v = cmax / 255.0f;
		return new float[]{h, s, v};
	}

	private static int hsvToRgb(float h, float s, float v) {
		float c = v * s;
		float x = c * (1.0f - Math.abs((h / 60.0f) % 2.0f - 1.0f));
		float m = v - c;

		float rf, gf, bf;
		if (h < 60.0f) {
			rf = c; gf = x; bf = 0;
		} else if (h < 120.0f) {
			rf = x; gf = c; bf = 0;
		} else if (h < 180.0f) {
			rf = 0; gf = c; bf = x;
		} else if (h < 240.0f) {
			rf = 0; gf = x; bf = c;
		} else if (h < 300.0f) {
			rf = x; gf = 0; bf = c;
		} else {
			rf = c; gf = 0; bf = x;
		}

		int nr = Math.clamp(Math.round((rf + m) * 255.0f), 0, 255);
		int ng = Math.clamp(Math.round((gf + m) * 255.0f), 0, 255);
		int nb = Math.clamp(Math.round((bf + m) * 255.0f), 0, 255);
		return (nr << 16) | (ng << 8) | nb;
	}
}
