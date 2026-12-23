package com.mopo.fabriclib.client.gui;

import com.mopo.fabriclib.client.text.GradientEngine;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;

/**
 * Interactive full-screen eyedropper sampler with a zoomed pixel loupe.
 * Uses Minecraft's {@link Screenshot#takeScreenshot} API on the main render target
 * so it stays 100% compatible with MC 26.3 Blaze3D rendering without raw GL stalls.
 */
public final class ScreenColorSampler {
	private static boolean active = false;
	private static boolean capturing = false;
	private static NativeImage snapshot = null;
	private static Consumer<Integer> onPicked = null;
	private static Runnable onCancel = null;

	private ScreenColorSampler() {
	}

	public static boolean isActive() {
		return active;
	}

	public static void beginSampling(Consumer<Integer> onColorPicked, Runnable onCancelled) {
		cancel();
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.gameRenderer == null || mc.gameRenderer.mainRenderTarget() == null) {
			if (onCancelled != null) onCancelled.run();
			return;
		}
		active = true;
		capturing = true;
		onPicked = onColorPicked;
		onCancel = onCancelled;
		try {
			Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), img -> {
				if (!active) {
					if (img != null) img.close();
					return;
				}
				closeSnapshot();
				snapshot = img;
				capturing = false;
			});
		} catch (Exception e) {
			cancel();
		}
	}

	public static void cancel() {
		Runnable cancelCb = active ? onCancel : null;
		active = false;
		capturing = false;
		onPicked = null;
		onCancel = null;
		closeSnapshot();
		if (cancelCb != null) {
			cancelCb.run();
		}
	}

	private static void finishWithColor(int rgb) {
		Consumer<Integer> cb = onPicked;
		active = false;
		capturing = false;
		onPicked = null;
		onCancel = null;
		closeSnapshot();
		if (cb != null) {
			cb.accept(rgb & 0xFFFFFF);
		}
	}

	private static void closeSnapshot() {
		if (snapshot != null) {
			try {
				if (!snapshot.isClosed()) {
					snapshot.close();
				}
			} catch (Exception ignored) {
			}
			snapshot = null;
		}
	}

	private static int sampleAt(double mouseX, double mouseY, int screenW, int screenH) {
		if (snapshot == null || snapshot.isClosed() || screenW <= 0 || screenH <= 0) {
			return -1;
		}
		int px = Math.clamp((int) Math.floor((mouseX / screenW) * snapshot.getWidth()), 0, snapshot.getWidth() - 1);
		int py = Math.clamp((int) Math.floor((mouseY / screenH) * snapshot.getHeight()), 0, snapshot.getHeight() - 1);
		return snapshot.getPixel(px, py) & 0xFFFFFF;
	}

	public static boolean handleMouseClick(MouseButtonEvent event, int screenW, int screenH) {
		if (!active) return false;
		if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
			cancel();
			return true;
		}
		if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			if (capturing || snapshot == null || snapshot.isClosed()) {
				return true;
			}
			int rgb = sampleAt(event.x(), event.y(), screenW, screenH);
			if (rgb >= 0) {
				finishWithColor(rgb);
			} else {
				cancel();
			}
			return true;
		}
		return true;
	}

	public static boolean handleKeyPressed(KeyEvent event) {
		if (!active) return false;
		if (event.key() == InputConstants.KEY_ESCAPE) {
			cancel();
			return true;
		}
		return true;
	}

	public static void renderOverlay(GuiGraphicsExtractor g, Font font, int screenW, int screenH, int mouseX, int mouseY) {
		if (!active) return;

		// Subtle top instruction banner
		String banner = capturing
				? "Eyedropper: Capturing screen..."
				: "Eyedropper Active — Click any item, preview, or pixel to pick  •  Right-Click / ESC to cancel";
		int bw = Math.min(screenW - 16, font.width(banner) + 18);
		int bx = (screenW - bw) / 2;
		int by = 6;
		g.fill(bx, by, bx + bw, by + 16, 0xE810141E);
		StudioThemeRenderer.drawAccentOutline(g, bx, by, bw, 16, 240);
		g.centeredText(font, Component.literal(font.plainSubstrByWidth(banner, bw - 8)), bx + bw / 2, by + 4, 0xFFF4F6FB);

		// Crosshair at cursor
		g.horizontalLine(mouseX - 6, mouseX - 2, mouseY, 0xFFFFFFFF);
		g.horizontalLine(mouseX + 2, mouseX + 6, mouseY, 0xFFFFFFFF);
		g.verticalLine(mouseX, mouseY - 6, mouseY - 2, 0xFFFFFFFF);
		g.verticalLine(mouseX, mouseY + 2, mouseY + 6, 0xFFFFFFFF);

		if (capturing || snapshot == null || snapshot.isClosed() || screenW <= 0 || screenH <= 0) {
			return;
		}

		// Zoomed 7x7 pixel loupe beside cursor
		int centerPx = Math.clamp((int) Math.floor((mouseX / (double) screenW) * snapshot.getWidth()), 0, snapshot.getWidth() - 1);
		int centerPy = Math.clamp((int) Math.floor((mouseY / (double) screenH) * snapshot.getHeight()), 0, snapshot.getHeight() - 1);
		int centerRgb = snapshot.getPixel(centerPx, centerPy) & 0xFFFFFF;

		int gridCells = 7;
		int half = gridCells / 2;
		int cellPx = 8;
		int gridW = gridCells * cellPx; // 56
		int boxW = gridW + 8;           // 64
		int boxH = gridW + 24;          // 80

		int lx = mouseX + 14;
		int ly = mouseY + 14;
		if (lx + boxW > screenW - 4) lx = mouseX - boxW - 14;
		if (ly + boxH > screenH - 4) ly = mouseY - boxH - 14;
		lx = Math.max(4, lx);
		ly = Math.max(26, ly);

		g.fill(lx, ly, lx + boxW, ly + boxH, 0xF0111520);
		g.outline(lx, ly, boxW, boxH, StudioThemeRenderer.borderBright());

		int gx = lx + 4;
		int gy = ly + 4;
		int imgW = snapshot.getWidth();
		int imgH = snapshot.getHeight();
		for (int dy = -half; dy <= half; dy++) {
			int sy = Math.clamp(centerPy + dy, 0, imgH - 1);
			for (int dx = -half; dx <= half; dx++) {
				int sx = Math.clamp(centerPx + dx, 0, imgW - 1);
				int col = snapshot.getPixel(sx, sy) & 0xFFFFFF;
				int cx0 = gx + (dx + half) * cellPx;
				int cy0 = gy + (dy + half) * cellPx;
				g.fill(cx0, cy0, cx0 + cellPx, cy0 + cellPx, 0xFF000000 | col);
			}
		}
		g.outline(gx, gy, gridW, gridW, 0x99000000);
		// Center cell highlight reticle
		int midX = gx + half * cellPx;
		int midY = gy + half * cellPx;
		g.outline(midX - 1, midY - 1, cellPx + 2, cellPx + 2, 0xFFFFFFFF);
		g.outline(midX, midY, cellPx, cellPx, 0xFF000000);

		// Bottom swatch + hex label
		int infoY = gy + gridW + 4;
		g.fill(gx, infoY, gx + 12, infoY + 12, 0xFF000000 | centerRgb);
		g.outline(gx, infoY, 12, 12, 0xFFFFFFFF);
		g.text(font, GradientEngine.formatHex(centerRgb), gx + 15, infoY + 2, 0xFFFFFFFF, false);
	}
}
