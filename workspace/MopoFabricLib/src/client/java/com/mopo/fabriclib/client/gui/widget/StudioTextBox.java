package com.mopo.fabriclib.client.gui.widget;

import com.mopo.fabriclib.client.gui.StudioAnimFx;
import com.mopo.fabriclib.client.gui.StudioThemeRenderer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

public class StudioTextBox extends EditBox {
	private float focusAnim = 0.0f;
	private long lastFrameMs = 0L;
	public StudioTextBox(Font font, int x, int y, int width, int height, String placeholder) {
		super(font, x + 4, y + Math.max(2, (height - 8) / 2), Math.max(10, width - 8), Math.max(10, height - 4), Component.literal(placeholder));
		setBordered(false);
		setMaxLength(8192);
		setTextColor(StudioThemeRenderer.textPrimary());
		setTextColorUneditable(StudioThemeRenderer.textMuted());
		if (placeholder != null && !placeholder.isEmpty()) {
			setHint(Component.literal(placeholder).withStyle(s -> s.withColor(StudioThemeRenderer.palette().textMuted)));
		}
		this.boxX = x;
		this.boxY = y;
		this.boxW = width;
		this.boxH = height;
	}

	private final int boxX;
	private final int boxY;
	private final int boxW;
	private final int boxH;

	@Override
	public boolean isMouseOver(double mouseX, double mouseY) {
		return this.visible && mouseX >= boxX && mouseY >= boxY && mouseX < boxX + boxW && mouseY < boxY + boxH;
	}

	@Override
	public void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		if (!isVisible()) return;
		long now = System.currentTimeMillis();
		float dt = lastFrameMs == 0L ? 0.016f : Math.clamp((now - lastFrameMs) / 1000.0f, 0.001f, 0.08f);
		lastFrameMs = now;
		float target = isFocused() ? 1.0f : (isHovered() ? 0.35f : 0.0f);
		if (StudioThemeRenderer.animEnabled()) {
			focusAnim += (target - focusAnim) * Math.min(1.0f, dt * 16.0f);
		} else {
			focusAnim = target;
		}
		setTextColor(StudioThemeRenderer.textPrimary());
		setTextColorUneditable(StudioThemeRenderer.textMuted());
		if (focusAnim > 0.12f) {
			StudioAnimFx.drawSoftGlow(g, boxX, boxY, boxW, boxH,
					StudioThemeRenderer.palette().accent1, Math.round(62 * focusAnim), 2);
		}
		StudioThemeRenderer.drawSlotWell(g, boxX, boxY, boxW, boxH, isFocused() || isHovered());
		if (focusAnim > 0.08f) {
			int barW = Math.round((boxW - 2) * focusAnim);
			int barX = boxX + (boxW - barW) / 2;
			StudioThemeRenderer.drawAccentBarHorizontal(g, barX, boxY + boxH - 1, barW, 1, Math.round(235 * focusAnim));
		}
		super.extractWidgetRenderState(g, mouseX, mouseY, partialTick);
	}
}
