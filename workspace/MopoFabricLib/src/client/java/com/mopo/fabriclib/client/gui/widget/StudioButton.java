package com.mopo.fabriclib.client.gui.widget;

import com.mopo.fabriclib.client.config.StudioThemeConfig;
import com.mopo.fabriclib.client.gui.ScreenColorSampler;
import com.mopo.fabriclib.client.gui.StudioThemeRenderer;
import com.mopo.fabriclib.client.gui.StudioViewport;
import com.mopo.fabriclib.client.text.GradientEngine;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.function.Consumer;

public class StudioButton extends AbstractWidget {
	public enum Variant {
		DEFAULT,
		PRIMARY,
		GHOST,
		DANGER,
		CHIP
	}

	private final Variant variant;
	private final Consumer<StudioButton> onPress;
	private boolean selected = false;
	private StudioThemeConfig.ButtonStyle styleOverride = null;
	private int badgeColor = -1;
	private List<Integer> gradientBadgeColors = null;
	private int[] cachedGradientBadgeArgb = null;
	private boolean hasCustomTooltip = false;
	private Component customTooltip = null;
	private float hoverAnim = 0.0f;
	private long lastFrameMs = 0L;
	private long pressStartMs = 0L;
	private long rippleStartMs = 0L;
	private float rippleRelX = 0.5f;
	private float rippleRelY = 0.5f;

	public StudioButton(int x, int y, int width, int height, Component label, Variant variant, Consumer<StudioButton> onPress) {
		super(x, y, width, height, label);
		this.variant = variant;
		this.onPress = onPress;
	}

	public StudioButton(int x, int y, int width, int height, String label, Variant variant, Consumer<StudioButton> onPress) {
		this(x, y, width, height, Component.literal(label), variant, onPress);
	}

	public StudioButton setTooltipText(String text) {
		if (text != null && !text.isBlank()) {
			this.hasCustomTooltip = true;
			this.customTooltip = Component.literal(text);
		}
		return this;
	}

	public StudioButton setSelected(boolean selected) {
		this.selected = selected;
		return this;
	}

	public boolean isSelected() {
		return selected;
	}

	public StudioButton setStyleOverride(StudioThemeConfig.ButtonStyle style) {
		this.styleOverride = style;
		return this;
	}

	public StudioButton setBadgeColor(int rgb) {
		this.badgeColor = rgb;
		return this;
	}

	public StudioButton setGradientBadgeColors(List<Integer> colors) {
		this.gradientBadgeColors = colors;
		if (colors == null || colors.isEmpty()) {
			this.cachedGradientBadgeArgb = null;
		} else {
			int segs = 16;
			int[] cache = new int[segs];
			if (colors.size() == 1 || (colors.size() == 2 && colors.get(0).equals(colors.get(1)))) {
				int solid = 0xFF000000 | (colors.get(0) & 0xFFFFFF);
				java.util.Arrays.fill(cache, solid);
			} else {
				GradientEngine.GradientOptions previewOpts = new GradientEngine.GradientOptions();
				previewOpts.colors = colors;
				for (int i = 0; i < segs; i++) {
					double t = i / (double) (segs - 1);
					cache[i] = 0xFF000000 | GradientEngine.sampleGradient(colors, t, previewOpts);
				}
			}
			this.cachedGradientBadgeArgb = cache;
		}
		return this;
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

		if (StudioThemeRenderer.animEnabled()) {
			float targetHover = hovered ? 1.0f : 0.0f;
			hoverAnim += (targetHover - hoverAnim) * Math.min(1.0f, dt * 15.0f);
		} else {
			hoverAnim = hovered ? 1.0f : 0.0f;
		}
		float pressAnim = 0.0f;
		if (StudioThemeRenderer.animEnabled() && pressStartMs > 0L) {
			long pAge = now - pressStartMs;
			if (pAge >= 0L && pAge < 150L) {
				pressAnim = 1.0f - StudioThemeRenderer.easeOutCubic(pAge / 150.0f);
			}
		}
		float rippleT = 0.0f;
		if (StudioThemeRenderer.animEnabled() && rippleStartMs > 0L) {
			long rAge = now - rippleStartMs;
			if (rAge >= 0L && rAge < 340L) {
				rippleT = rAge / 340.0f;
			}
		}

		StudioThemeConfig.ButtonStyle resolvedStyle = (styleOverride != null && styleOverride != StudioThemeConfig.ButtonStyle.THEME_AUTO)
				? styleOverride
				: (styleOverride == StudioThemeConfig.ButtonStyle.THEME_AUTO
						? themeDefaultButtonStyle(StudioThemeConfig.get().uiTheme)
						: StudioThemeConfig.get().effectiveButtonStyle());

		float microLift = 0.0f;
		if (StudioThemeRenderer.animEnabled() && variant != Variant.GHOST) {
			boolean elevated = resolvedStyle == StudioThemeConfig.ButtonStyle.SOFT_CARD
					|| resolvedStyle == StudioThemeConfig.ButtonStyle.GLASS
					|| resolvedStyle == StudioThemeConfig.ButtonStyle.PILL;
			if (elevated) {
				microLift = -0.75f * hoverAnim * Math.min(1.0f, StudioThemeConfig.get().effectiveAnimationLevel().intensity());
			}
			microLift += 1.0f * pressAnim;
		}

		int baseTextColor = active ? StudioThemeRenderer.textPrimary() : StudioThemeRenderer.textMuted();
		int textColor = active ? StudioThemeRenderer.lerpArgb(baseTextColor, 0xFFFFFFFF, (variant == Variant.PRIMARY ? 0.55f : 0.35f * hoverAnim)) : baseTextColor;

		g.pose().pushMatrix();
		if (Math.abs(microLift) > 0.02f) {
			g.pose().translate(0.0f, microLift);
		}

		if (variant == Variant.GHOST) {
			if (hovered || selected || hoverAnim > 0.04f) {
				int selBg = (StudioThemeRenderer.buttonSelectedBg() & 0x00FFFFFF) | 0xAA000000;
				int hovBg = (StudioThemeRenderer.hoverGlow() & 0x00FFFFFF) | 0x88000000;
				int bg = selected ? selBg : StudioThemeRenderer.lerpArgb(0x00000000, hovBg, hoverAnim);
				g.fill(x, y, x + w, y + h, bg);
				if (selected) {
					g.outline(x, y, w, h, StudioThemeConfig.get().getAccentArgb(0.5f, 190));
				} else if (hoverAnim > 0.08f) {
					g.outline(x, y, w, h, StudioThemeRenderer.lerpArgb(0x00000000, StudioThemeRenderer.borderBright(), hoverAnim * 0.75f));
				}
				float lineProg = selected ? 1.0f : hoverAnim;
				int lw = Math.round((w - 4) * lineProg);
				if (lw > 0) {
					int lx = x + (w - lw) / 2;
					StudioThemeRenderer.drawAccentBarHorizontal(g, lx, y + h - 1, lw, 1, Math.round(230 * lineProg));
				}
			}
		} else {
			StudioThemeRenderer.drawButtonFrame(
					g, x, y, w, h,
					variant == Variant.PRIMARY,
					variant == Variant.DANGER,
					selected,
					active,
					hoverAnim,
					pressAnim,
					styleOverride,
					rippleT,
					rippleRelX,
					rippleRelY
			);
			if (active && (variant == Variant.PRIMARY || hoverAnim > 0.1f)) {
				StudioThemeRenderer.drawHoverSweep(g, x, y, w, h, hovered ? Math.max(0.45f, hoverAnim) : hoverAnim * 0.6f);
			}
		}

		if (cachedGradientBadgeArgb != null && cachedGradientBadgeArgb.length > 0) {
			int barW = Math.max(2, w - 2);
			int segs = cachedGradientBadgeArgb.length;
			for (int i = 0; i < segs; i++) {
				int gx0 = x + 1 + (i * barW) / segs;
				int gx1 = x + 1 + ((i + 1) * barW) / segs;
				if (gx1 > gx0) {
					g.fill(gx0, y + h - 3, gx1, y + h - 1, cachedGradientBadgeArgb[i]);
				}
			}
		} else if (selected && variant == Variant.CHIP && resolvedStyle != StudioThemeConfig.ButtonStyle.MINIMAL_LINE) {
			StudioThemeRenderer.drawAccentBarHorizontal(g, x + 2, y + h - 2, w - 4, 2, 235);
		}
		drawText(g, textColor);
		g.pose().popMatrix();

		if (isHovered() && customTooltip != null && !ScreenColorSampler.isActive()) {
			Font font = Minecraft.getInstance().font;
			g.setTooltipForNextFrame(font, customTooltip,
					StudioViewport.toScreenX(g, mouseX), StudioViewport.toScreenY(g, mouseY));
		}
	}

	private static StudioThemeConfig.ButtonStyle themeDefaultButtonStyle(StudioThemeConfig.UiTheme theme) {
		if (theme == null) return StudioThemeConfig.ButtonStyle.GLASS;
		return switch (theme) {
			case ROYAL_NAVY -> StudioThemeConfig.ButtonStyle.ROYAL_CREST;
			case RETRO_FORGE -> StudioThemeConfig.ButtonStyle.BEVEL_3D;
			case ARCADE_QUEST -> StudioThemeConfig.ButtonStyle.NEON_CYBER;
			default -> StudioThemeConfig.ButtonStyle.GLASS;
		};
	}

	private void drawText(GuiGraphicsExtractor g, int textColor) {
		Font font = Minecraft.getInstance().font;
		int x = getX();
		int y = getY();
		int w = getWidth();
		int h = getHeight();

		Component msg = getMessage();
		String raw = msg.getString();

		if (badgeColor >= 0 && raw.isEmpty()) {
			int bw = Math.max(6, w - 8);
			int bh = Math.max(6, h - 6);
			int bx = x + (w - bw) / 2;
			int by = y + (h - bh) / 2;
			g.fill(bx, by, bx + bw, by + bh, 0xFF000000 | (badgeColor & 0xFFFFFF));
			g.outline(bx, by, bw, bh, 0xAAFFFFFF);
			return;
		}

		int areaX = x + 3;
		if (badgeColor >= 0) {
			int bx = x + 4;
			int by = y + (h - 7) / 2;
			g.fill(bx, by, bx + 7, by + 7, 0xFF000000 | (badgeColor & 0xFFFFFF));
			g.outline(bx, by, 7, 7, 0xAAFFFFFF);
			areaX = x + 13;
		}

		int avail = Math.max(6, (x + w - 3) - areaX);
		int tw = font.width(msg);
		int ty = y + (h - font.lineHeight) / 2 + 1;

		if (tw <= avail) {
			int tx = areaX + (avail - tw) / 2;
			g.text(font, msg, tx, ty, textColor, false);
		} else {
			if (!hasCustomTooltip && !raw.isBlank()) {
				this.customTooltip = msg;
				hasCustomTooltip = true;
			}
			float fitScale = avail / (float) tw;
			if (fitScale >= 0.72f) {
				float cx = areaX + avail / 2.0f;
				float cy = y + h / 2.0f + 0.5f;
				g.pose().pushMatrix();
				g.pose().translate(cx, cy);
				g.pose().scale(fitScale, fitScale);
				g.text(font, msg, -tw / 2, -font.lineHeight / 2, textColor, false);
				g.pose().popMatrix();
			} else {
				float minScale = 0.75f;
				int scaledAvail = Math.max(6, (int) (avail / minScale));
				String trimmed = font.plainSubstrByWidth(raw, Math.max(4, scaledAvail - 6)) + "..";
				int trW = font.width(trimmed);
				float cx = areaX + avail / 2.0f;
				float cy = y + h / 2.0f + 0.5f;
				g.pose().pushMatrix();
				g.pose().translate(cx, cy);
				g.pose().scale(minScale, minScale);
				g.text(font, trimmed, -trW / 2, -font.lineHeight / 2, textColor, false);
				g.pose().popMatrix();
			}
		}
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean doubleClick) {
		if (active && visible && onPress != null) {
			long now = System.currentTimeMillis();
			pressStartMs = now;
			rippleStartMs = now;
			rippleRelX = Math.clamp((float) ((event.x() - getX()) / Math.max(1.0, getWidth())), 0.0f, 1.0f);
			rippleRelY = Math.clamp((float) ((event.y() - getY()) / Math.max(1.0, getHeight())), 0.0f, 1.0f);
			onPress.accept(this);
		}
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput narration) {
		defaultButtonNarrationText(narration);
	}
}
