package com.mopo.fabriclib.client.gui.widget;

import com.mopo.fabriclib.client.config.StudioThemeConfig;
import com.mopo.fabriclib.client.gui.StudioThemeRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.Locale;
import java.util.function.Consumer;

public class StudioSlider extends AbstractWidget {
	private final String prefix;
	private final double min;
	private final double max;
	private final double step;
	private final boolean integerMode;
	private double value;
	private double visualRatio;
	private float hoverAnim = 0.0f;
	private long lastFrameMs = 0L;
	private final Consumer<Double> onChanged;
	private boolean dragging = false;

	public StudioSlider(int x, int y, int width, int height, String prefix, double min, double max, double initial, double step, boolean integerMode, Consumer<Double> onChanged) {
		super(x, y, width, height, Component.literal(prefix));
		this.prefix = prefix;
		this.min = min;
		this.max = Math.max(min + 1e-6, max);
		this.step = step;
		this.integerMode = integerMode;
		this.value = clampAndSnap(initial);
		this.visualRatio = (this.value - this.min) / Math.max(1e-9, this.max - this.min);
		this.onChanged = onChanged;
	}

	public double getValue() {
		return value;
	}

	public int getIntValue() {
		return (int) Math.round(value);
	}

	public void setValue(double v) {
		this.value = clampAndSnap(v);
	}

	private double clampAndSnap(double v) {
		double clamped = Math.clamp(v, min, max);
		if (step > 0) {
			clamped = min + Math.round((clamped - min) / step) * step;
			clamped = Math.clamp(clamped, min, max);
		}
		if (integerMode) {
			clamped = Math.round(clamped);
		}
		return clamped;
	}

	private void updateFromMouse(double mouseX) {
		int pad = 4;
		double ratio = (mouseX - (getX() + pad)) / Math.max(1.0, getWidth() - pad * 2.0);
		ratio = Math.clamp(ratio, 0.0, 1.0);
		double next = clampAndSnap(min + ratio * (max - min));
		if (Math.abs(next - value) > 1e-7) {
			value = next;
			if (onChanged != null) {
				onChanged.accept(value);
			}
		}
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		Font font = Minecraft.getInstance().font;
		int x = getX();
		int y = getY();
		int w = getWidth();
		int h = getHeight();
		boolean hovered = isHovered() || dragging;

		double ratio = (value - min) / Math.max(1e-9, max - min);
		long now = System.currentTimeMillis();
		float dt = lastFrameMs == 0L ? 0.016f : Math.clamp((now - lastFrameMs) / 1000.0f, 0.001f, 0.08f);
		lastFrameMs = now;
		if (StudioThemeRenderer.animEnabled()) {
			hoverAnim += ((hovered ? 1.0f : 0.0f) - hoverAnim) * Math.min(1.0f, dt * 14.0f);
			visualRatio += (ratio - visualRatio) * Math.min(1.0f, dt * (dragging ? 26.0f : 16.0f));
		} else {
			hoverAnim = hovered ? 1.0f : 0.0f;
			visualRatio = ratio;
		}
		StudioThemeRenderer.drawSliderControl(g, x, y, w, h, visualRatio, hovered || hoverAnim > 0.2f);

		String formatted = integerMode
				? Integer.toString((int) Math.round(value))
				: String.format(Locale.ROOT, "%.2f", value);
		String label = prefix + ": " + formatted;
		int maxTxtW = Math.max(12, w - 8);
		int tw = font.width(label);
		if (tw > maxTxtW) {
			float sc = Math.max(0.62f, maxTxtW / (float) tw);
			g.pose().pushMatrix();
			g.pose().translate(x + w / 2.0f, y + (h - font.lineHeight * sc) / 2.0f + 0.5f);
			g.pose().scale(sc, sc);
			g.centeredText(font, Component.literal(label), 0, 0, StudioThemeRenderer.textPrimary());
			g.pose().popMatrix();
		} else {
			int ty = y + (h - font.lineHeight) / 2 + 1;
			g.centeredText(font, Component.literal(label), x + w / 2, ty - 1, StudioThemeRenderer.textPrimary());
		}
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean doubleClick) {
		if (!active || !visible) return;
		dragging = true;
		updateFromMouse(event.x());
	}

	@Override
	protected void onDrag(MouseButtonEvent event, double dragX, double dragY) {
		if (dragging && active) {
			updateFromMouse(event.x());
		}
	}

	@Override
	public void onRelease(MouseButtonEvent event) {
		dragging = false;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (!active || !visible || !isMouseOver(mouseX, mouseY)) return false;
		double delta = step > 0 ? step : (max - min) / 50.0;
		double next = clampAndSnap(value + (scrollY > 0 ? delta : -delta));
		if (Math.abs(next - value) > 1e-7) {
			value = next;
			if (onChanged != null) {
				onChanged.accept(value);
			}
		}
		return true;
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput narration) {
		defaultButtonNarrationText(narration);
	}
}
