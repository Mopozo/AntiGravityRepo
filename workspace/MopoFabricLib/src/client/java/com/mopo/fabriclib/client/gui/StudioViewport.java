package com.mopo.fabriclib.client.gui;

import com.mopo.fabriclib.client.config.StudioThemeConfig;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import org.joml.Matrix3x2fc;

/**
 * Normalizes Studio screens to a consistent virtual design canvas (940x520) scaled uniformly
 * to match the user's chosen screen coverage ({@link StudioThemeConfig.GuiSize}), so the GUI
 * looks identical and never clips or overlaps across Minecraft GUI Scales (1, 2, 3, 4, Auto)
 * and window resolutions.
 */
public final class StudioViewport {
	public static final int DESIGN_WIDTH = 940;
	public static final int DESIGN_HEIGHT = 520;

	private int screenW = DESIGN_WIDTH;
	private int screenH = DESIGN_HEIGHT;
	private float scale = 1.0f;
	private float virtualScreenW = DESIGN_WIDTH;
	private float virtualScreenH = DESIGN_HEIGHT;
	private int panelX = 0;
	private int panelY = 0;
	private int panelW = DESIGN_WIDTH;
	private int panelH = DESIGN_HEIGHT;

	public void update(int rawScreenW, int rawScreenH, StudioThemeConfig.GuiSize guiSize) {
		this.screenW = Math.max(1, rawScreenW);
		this.screenH = Math.max(1, rawScreenH);
		StudioThemeConfig.GuiSize size = guiSize == null ? StudioThemeConfig.GuiSize.LARGE : guiSize;
		float coverage = size.coverage();

		float targetW = Math.max(160.0f, this.screenW * coverage);
		float targetH = Math.max(110.0f, this.screenH * coverage);

		// Uniform scale that makes the 940x520 canvas occupy the exact same screen proportion at every GUI scale
		float fitScale = Math.min(targetW / (float) DESIGN_WIDTH, targetH / (float) DESIGN_HEIGHT);
		float maxFit = Math.min(this.screenW / (float) DESIGN_WIDTH, this.screenH / (float) DESIGN_HEIGHT);
		this.scale = Math.max(0.1f, Math.min(fitScale, maxFit));

		this.virtualScreenW = this.screenW / this.scale;
		this.virtualScreenH = this.screenH / this.scale;
		this.panelW = DESIGN_WIDTH;
		this.panelH = DESIGN_HEIGHT;
		this.panelX = Math.max(0, Math.round((this.virtualScreenW - this.panelW) * 0.5f));
		this.panelY = Math.max(0, Math.round((this.virtualScreenH - this.panelH) * 0.5f));
	}

	public float scale() {
		return scale;
	}

	public int screenW() {
		return screenW;
	}

	public int screenH() {
		return screenH;
	}

	public float virtualScreenW() {
		return virtualScreenW;
	}

	public float virtualScreenH() {
		return virtualScreenH;
	}

	public int panelX() {
		return panelX;
	}

	public int panelY() {
		return panelY;
	}

	public int panelW() {
		return panelW;
	}

	public int panelH() {
		return panelH;
	}

	public double toVirtualX(double rawX) {
		return rawX / scale;
	}

	public double toVirtualY(double rawY) {
		return rawY / scale;
	}

	public int toVirtualIntX(int rawX) {
		return (int) Math.floor(rawX / (double) scale);
	}

	public int toVirtualIntY(int rawY) {
		return (int) Math.floor(rawY / (double) scale);
	}

	public double toVirtualDelta(double rawDelta) {
		return rawDelta / scale;
	}

	public MouseButtonEvent toVirtualEvent(MouseButtonEvent raw) {
		if (raw == null) return null;
		return new MouseButtonEvent(toVirtualX(raw.x()), toVirtualY(raw.y()), raw.buttonInfo());
	}

	/**
	 * Projects a virtual X coordinate through the current {@link GuiGraphicsExtractor#pose()}
	 * back into raw screen GUI coordinates (required for deferred tooltips and Picture-in-Picture
	 * states like {@code g.entity} and {@code g.skin}, which bypass the pose matrix).
	 */
	public static int toScreenX(GuiGraphicsExtractor g, float virtualX) {
		Matrix3x2fc m = g.pose();
		return Math.round(virtualX * m.m00() + m.m20());
	}

	/**
	 * Projects a virtual Y coordinate through the current {@link GuiGraphicsExtractor#pose()}
	 * back into raw screen GUI coordinates.
	 */
	public static int toScreenY(GuiGraphicsExtractor g, float virtualY) {
		Matrix3x2fc m = g.pose();
		return Math.round(virtualY * m.m11() + m.m21());
	}

	/**
	 * Returns the active uniform scale factor on {@link GuiGraphicsExtractor#pose()} (1.0 when unscaled).
	 */
	public static float poseScale(GuiGraphicsExtractor g) {
		Matrix3x2fc m = g.pose();
		float sx = Math.abs(m.m00());
		float sy = Math.abs(m.m11());
		float s = Math.min(sx, sy);
		return s > 0.001f ? s : 1.0f;
	}
}
