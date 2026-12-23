package com.mopo.replace.gui;

import com.mojang.blaze3d.platform.InputConstants;
import com.mopo.fabriclib.client.gui.StudioThemeRenderer;
import com.mopo.replace.ReplaceController;
import com.mopo.replace.config.ReplaceConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.Component;

public class ReplaceToggleWidget extends AbstractWidget {
	private float hoverAnim = 0.0f;
	private float knobAnim = 0.0f;

	public ReplaceToggleWidget(int x, int y, int width, int height) {
		super(x, y, width, height, Component.literal("Replace"));
		this.knobAnim = ReplaceConfig.get().enabled ? 1.0f : 0.0f;
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		boolean enabled = ReplaceConfig.get().enabled;
		boolean hovered = isHoveredOrFocused();
		float targetHover = hovered ? 1.0f : 0.0f;
		float targetKnob = enabled ? 1.0f : 0.0f;
		hoverAnim += (targetHover - hoverAnim) * 0.25f;
		knobAnim += (targetKnob - knobAnim) * 0.28f;

		StudioThemeRenderer.drawButtonFrame(g, getX(), getY(), width, height, enabled, false, enabled, active, hoverAnim, 0.0f);

		Font font = Minecraft.getInstance().font;
		String label = enabled ? "Replace" : "Replace";
		int textColor = enabled ? StudioThemeRenderer.textPrimary() : StudioThemeRenderer.textSecondary();
		int textY = getY() + (height - font.lineHeight) / 2 + 1;
		g.text(font, label, getX() + 6, textY, textColor, false);

		int pillW = 20;
		int pillH = 10;
		int pillX = getX() + width - pillW - 5;
		int pillY = getY() + (height - pillH) / 2;
		StudioThemeRenderer.drawTogglePill(g, pillX, pillY, pillW, pillH, knobAnim);

		if (hovered) {
			String stateText = enabled ? "ON" : "OFF";
			g.setTooltipForNextFrame(
					font,
					Component.literal("Block Replace Mode: " + stateText + " (Click to toggle)"),
					mouseX,
					mouseY
			);
		}
	}

	@Override
	protected boolean isValidClickButton(MouseButtonInfo info) {
		return info.button() == InputConstants.MOUSE_BUTTON_LEFT;
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean doubleClick) {
		ReplaceController.get().toggleEnabled(Minecraft.getInstance());
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput narration) {
		defaultButtonNarrationText(narration);
	}
}
