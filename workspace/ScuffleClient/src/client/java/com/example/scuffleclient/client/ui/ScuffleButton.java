package com.example.scuffleclient.client.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;

public class ScuffleButton extends AbstractWidget {
	public enum Variant {
		DEFAULT,
		PRIMARY,
		CHIP
	}

	private final Variant variant;
	private final Consumer<ScuffleButton> onPress;
	private boolean selected = false;
	private float hoverAnim = 0.0f;
	private long lastFrameMs = 0L;
	private long pressedUntilMs = 0L;

	public ScuffleButton(int x, int y, int width, int height, String label, Variant variant, Consumer<ScuffleButton> onPress) {
		super(x, y, width, height, Component.literal(label));
		this.variant = variant;
		this.onPress = onPress;
	}

	public ScuffleButton setSelected(boolean selected) {
		this.selected = selected;
		return this;
	}

	public void setLabel(String label) {
		setMessage(Component.literal(label));
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		int x = getX();
		int y = getY();
		int w = getWidth();
		int h = getHeight();
		boolean hovered = isHovered() && active;

		long now = System.currentTimeMillis();
		float dt = lastFrameMs == 0L ? 0.016f : Math.clamp((now - lastFrameMs) / 1000.0f, 0.001f, 0.08f);
		lastFrameMs = now;

		if (ScuffleThemeRenderer.animEnabled()) {
			float targetHover = hovered ? 1.0f : 0.0f;
			hoverAnim += (targetHover - hoverAnim) * Math.min(1.0f, dt * 14.0f);
		} else {
			hoverAnim = hovered ? 1.0f : 0.0f;
		}
		float pressAnim = (ScuffleThemeRenderer.animEnabled() && now < pressedUntilMs) ? 1.0f : 0.0f;

		ScuffleThemeRenderer.drawButtonFrame(
			g, x, y, w, h,
			variant == Variant.PRIMARY,
			selected,
			active,
			hoverAnim,
			pressAnim
		);

		if (active && (variant == Variant.PRIMARY || hoverAnim > 0.1f)) {
			ScuffleThemeRenderer.drawHoverSweep(
				g, x, y, w, h,
				hovered ? Math.max(0.5f, hoverAnim) : hoverAnim * 0.6f
			);
		}

		if (selected && variant == Variant.CHIP) {
			ScuffleThemeRenderer.drawGradientBar(
				g, x + 2, y + h - 2, w - 4, 2,
				ScuffleThemeRenderer.purpleAccent(),
				ScuffleThemeRenderer.greenAccent()
			);
		}

		Font font = Minecraft.getInstance().font;
		int textCol = !active
			? ScuffleThemeRenderer.textMuted()
			: (variant == Variant.PRIMARY && ScuffleThemeRenderer.theme() != ScuffleThemeRenderer.UiTheme.ROYAL_NAVY
				? 0xFF041409
				: ScuffleThemeRenderer.textPrimary());
		int ty = y + (h - font.lineHeight) / 2 + 1;

		if (pressAnim > 0.1f) {
			g.pose().pushMatrix();
			g.pose().translate(0.0f, 1.0f);
			g.centeredText(font, getMessage(), x + w / 2, ty, textCol);
			g.pose().popMatrix();
		} else {
			g.centeredText(font, getMessage(), x + w / 2, ty, textCol);
		}
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean doubleClick) {
		if (active && visible && onPress != null) {
			pressedUntilMs = System.currentTimeMillis() + 115L;
			onPress.accept(this);
		}
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput narration) {
		defaultButtonNarrationText(narration);
	}
}
