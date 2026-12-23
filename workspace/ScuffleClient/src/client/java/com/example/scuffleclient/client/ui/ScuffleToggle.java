package com.example.scuffleclient.client.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;

public class ScuffleToggle extends AbstractWidget {
	private boolean value;
	private final Consumer<Boolean> onChanged;
	private float knobAnim;
	private float hoverAnim = 0.0f;
	private long lastFrameMs = 0L;

	public ScuffleToggle(int x, int y, int width, int height, String label, boolean initialValue, Consumer<Boolean> onChanged) {
		super(x, y, width, height, Component.literal(label));
		this.value = initialValue;
		this.knobAnim = initialValue ? 1.0f : 0.0f;
		this.onChanged = onChanged;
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

		if (ScuffleThemeRenderer.animEnabled()) {
			knobAnim += ((value ? 1.0f : 0.0f) - knobAnim) * Math.min(1.0f, dt * 16.0f);
			hoverAnim += ((hovered ? 1.0f : 0.0f) - hoverAnim) * Math.min(1.0f, dt * 14.0f);
		} else {
			knobAnim = value ? 1.0f : 0.0f;
			hoverAnim = hovered ? 1.0f : 0.0f;
		}

		ScuffleThemeRenderer.drawButtonFrame(g, x, y, w, h, false, value, active, hoverAnim, 0.0f);
		if (hovered) {
			ScuffleThemeRenderer.drawHoverSweep(g, x, y, w, h, Math.max(0.45f, hoverAnim));
		}

		int pillW = 26;
		int pillH = 12;
		int px = x + w - pillW - 5;
		int py = y + (h - pillH) / 2;

		int textCol = active ? ScuffleThemeRenderer.textPrimary() : ScuffleThemeRenderer.textMuted();
		int ty = y + (h - font.lineHeight) / 2 + 1;
		g.text(font, getMessage(), x + 6, ty, textCol, false);

		ScuffleThemeRenderer.drawTogglePill(g, px, py, pillW, pillH, knobAnim);
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean doubleClick) {
		if (!active || !visible) return;
		this.value = !this.value;
		if (onChanged != null) {
			onChanged.accept(this.value);
		}
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput narration) {
		defaultButtonNarrationText(narration);
	}
}
