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

import java.util.function.Consumer;

public class StudioToggle extends AbstractWidget {
	private boolean value;
	private final Consumer<Boolean> onChanged;
	private float knobAnim;
	private float hoverAnim = 0.0f;
	private long lastFrameMs = 0L;
	private long rippleStartMs = 0L;
	private float rippleRelX = 0.5f;
	private float rippleRelY = 0.5f;

	public StudioToggle(int x, int y, int width, int height, String label, boolean initialValue, Consumer<Boolean> onChanged) {
		super(x, y, width, height, Component.literal(label));
		this.value = initialValue;
		this.knobAnim = initialValue ? 1.0f : 0.0f;
		this.onChanged = onChanged;
	}

	public boolean getValue() {
		return value;
	}

	public void setValue(boolean value) {
		this.value = value;
		if (!StudioThemeRenderer.animEnabled()) {
			this.knobAnim = value ? 1.0f : 0.0f;
		}
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		Font font = Minecraft.getInstance().font;
		int x = getX();
		int y = getY();
		int w = getWidth();
		int h = getHeight();
		boolean hovered = isHovered() && active;

		long now = System.currentTimeMillis();
		float dt = lastFrameMs == 0L ? 0.016f : Math.clamp((now - lastFrameMs) / 1000.0f, 0.001f, 0.08f);
		lastFrameMs = now;
		if (StudioThemeRenderer.animEnabled()) {
			knobAnim += ((value ? 1.0f : 0.0f) - knobAnim) * Math.min(1.0f, dt * 16.0f);
			hoverAnim += ((hovered ? 1.0f : 0.0f) - hoverAnim) * Math.min(1.0f, dt * 14.0f);
		} else {
			knobAnim = value ? 1.0f : 0.0f;
			hoverAnim = hovered ? 1.0f : 0.0f;
		}

		float rippleT = 0.0f;
		if (StudioThemeRenderer.animEnabled() && rippleStartMs > 0L) {
			long rAge = now - rippleStartMs;
			if (rAge >= 0L && rAge < 320L) {
				rippleT = rAge / 320.0f;
			}
		}

		StudioThemeRenderer.drawButtonFrame(g, x, y, w, h, false, false, value, active, hoverAnim, 0.0f,
				null, rippleT, rippleRelX, rippleRelY);
		if (active && hoverAnim > 0.1f) {
			StudioThemeRenderer.drawHoverSweep(g, x, y, w, h, hoverAnim * 0.65f);
		}

		int pillW = 26;
		int pillH = 12;
		int px = x + w - pillW - 5;
		int py = y + (h - pillH) / 2;

		int labelX = x + 6;
		int avail = Math.max(12, px - 4 - labelX);
		int textColor = active ? StudioThemeRenderer.textPrimary() : StudioThemeRenderer.textMuted();
		Component msg = getMessage();
		int tw = font.width(msg);
		int ty = y + (h - font.lineHeight) / 2 + 1;
		if (tw <= avail) {
			g.text(font, msg, labelX, ty, textColor, false);
		} else {
			float fitScale = Math.max(0.72f, avail / (float) tw);
			g.pose().pushMatrix();
			g.pose().translate(labelX, y + h / 2.0f + 0.5f);
			g.pose().scale(fitScale, fitScale);
			int scaledAvail = Math.max(10, (int) (avail / fitScale));
			if (tw <= scaledAvail + 1) {
				g.text(font, msg, 0, -font.lineHeight / 2, textColor, false);
			} else {
				String trimmed = font.plainSubstrByWidth(msg.getString(), Math.max(4, scaledAvail - 6)) + "..";
				g.text(font, trimmed, 0, -font.lineHeight / 2, textColor, false);
			}
			g.pose().popMatrix();
		}

		StudioThemeRenderer.drawTogglePill(g, px, py, pillW, pillH, knobAnim);
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean doubleClick) {
		if (!active || !visible) return;
		this.value = !this.value;
		this.rippleStartMs = System.currentTimeMillis();
		this.rippleRelX = Math.clamp((float) ((event.x() - getX()) / Math.max(1.0, getWidth())), 0.0f, 1.0f);
		this.rippleRelY = Math.clamp((float) ((event.y() - getY()) / Math.max(1.0, getHeight())), 0.0f, 1.0f);
		if (onChanged != null) {
			onChanged.accept(this.value);
		}
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput narration) {
		defaultButtonNarrationText(narration);
	}
}
