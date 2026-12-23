package com.mopo.fabriclib.client.gui;

import com.mopo.fabriclib.client.config.StudioThemeConfig;
import com.mopo.fabriclib.client.config.ThemePalette;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;

public final class StudioThemeRenderer {
	// Legacy constant fallbacks retained only for signatures; live UI reads dynamic methods below.
	public static final int TEXT_PRIMARY = 0xFFF2F4F8;
	public static final int TEXT_SECONDARY = 0xFFA4ACC0;
	public static final int TEXT_MUTED = 0xFF6B738A;
	public static final int BORDER_SUBTLE = 0xFF2B3040;
	public static final int BORDER_BRIGHT = 0xFF3E465E;

	private StudioThemeRenderer() {
	}

	public static StudioThemeConfig.UiTheme theme() {
		StudioThemeConfig.UiTheme t = StudioThemeConfig.get().uiTheme;
		return t == null ? StudioThemeConfig.UiTheme.DARK_STUDIO : t;
	}

	public static ThemePalette palette() {
		return StudioThemeConfig.get().activePalette();
	}

	public static boolean animEnabled() {
		return StudioThemeConfig.get().effectiveAnimationLevel().enabled();
	}

	public static float easeOutCubic(float t) {
		float inv = 1.0f - Math.clamp(t, 0.0f, 1.0f);
		return 1.0f - inv * inv * inv;
	}

	public static int argb(int alpha, int rgb) {
		return ((alpha & 0xFF) << 24) | (rgb & 0xFFFFFF);
	}

	public static int shadeRgb(int rgb, float factor) {
		int r = Math.clamp(Math.round(((rgb >> 16) & 0xFF) * factor), 0, 255);
		int g = Math.clamp(Math.round(((rgb >> 8) & 0xFF) * factor), 0, 255);
		int b = Math.clamp(Math.round((rgb & 0xFF) * factor), 0, 255);
		return (r << 16) | (g << 8) | b;
	}

	public static int lerpArgb(int c1, int c2, float t) {
		t = Math.clamp(t, 0.0f, 1.0f);
		int a1 = (c1 >>> 24) & 0xFF, r1 = (c1 >> 16) & 0xFF, g1 = (c1 >> 8) & 0xFF, b1 = c1 & 0xFF;
		int a2 = (c2 >>> 24) & 0xFF, r2 = (c2 >> 16) & 0xFF, g2 = (c2 >> 8) & 0xFF, b2 = c2 & 0xFF;
		int a = Math.round(a1 + (a2 - a1) * t);
		int r = Math.round(r1 + (r2 - r1) * t);
		int g = Math.round(g1 + (g2 - g1) * t);
		int b = Math.round(b1 + (b2 - b1) * t);
		return (a << 24) | (r << 16) | (g << 8) | b;
	}

	public static int windowBg() {
		return StudioThemeConfig.get().getPanelBgArgb();
	}

	public static int cardBg() {
		return StudioThemeConfig.get().getCardBgArgb();
	}

	public static int textPrimary() {
		return argb(255, palette().textPrimary);
	}

	public static int textSecondary() {
		return argb(255, palette().textSecondary);
	}

	public static int textMuted() {
		return argb(255, palette().textMuted);
	}

	public static int headerBg() {
		return argb(theme() == StudioThemeConfig.UiTheme.DARK_STUDIO ? 0xC8 : 0xEE, palette().headerBg);
	}

	public static int footerBg() {
		return argb(0xDD, palette().footerBg);
	}

	public static int slotWellBg() {
		return argb(0xEE, palette().slotWellBg);
	}

	public static int borderSubtle() {
		return argb(255, palette().borderSubtle);
	}

	public static int borderBright() {
		return argb(255, palette().borderBright);
	}

	public static int buttonBg() {
		return argb(0xE8, palette().buttonBg);
	}

	public static int buttonSelectedBg() {
		return argb(0xEE, palette().buttonSelectedBg);
	}

	public static int hoverGlow() {
		return argb(0xEE, palette().hoverGlow);
	}

	public static int dangerColor() {
		return argb(255, palette().dangerColor);
	}

	public static int successColor() {
		return argb(255, palette().successColor);
	}

	public static int pixelSelectColor() {
		return argb(255, palette().pixelSelect);
	}

	public static void drawWindowFrame(GuiGraphicsExtractor g, int x, int y, int w, int h, int bgArgb) {
		int sub = borderSubtle();
		int bri = borderBright();
		StudioAnimFx.drawDropShadow(g, x, y, w, h, 4, 96);
		switch (theme()) {
			case ROYAL_NAVY -> {
				// Double-beveled gilded royal crest window
				g.fill(x, y, x + w, y + h, bgArgb);
				g.fillGradient(x + 2, y + 2, x + w - 2, y + Math.min(h - 2, 48), 0x16FFFFFF, 0x00000000);
				int outer = argb(255, shadeRgb(palette().borderSubtle, 0.48f));
				g.outline(x, y, w, h, outer);
				g.outline(x + 1, y + 1, w - 2, h - 2, sub);
				g.outline(x + 2, y + 2, w - 4, h - 4, bri);
				g.horizontalLine(x + 3, x + w - 4, y + 3, argb(210, shadeRgb(palette().borderBright, 1.15f)));
				drawCornerFinials(g, x + 1, y + 1, w - 2, h - 2, bri, outer);
			}
			case RETRO_FORGE -> {
				// Heavy stone & riveted copper RPG frame with 3D outer chisel bevel
				g.fill(x, y, x + w, y + h, bgArgb);
				g.fillGradient(x + 3, y + 3, x + w - 3, y + Math.min(h - 3, 40), 0x12FFFFFF, 0x00000000);
				int hi = argb(255, shadeRgb(palette().windowBg, 1.65f));
				int sh = argb(255, shadeRgb(palette().windowBg, 0.35f));
				g.outline(x, y, w, h, sh);
				g.horizontalLine(x + 1, x + w - 2, y + 1, hi);
				g.horizontalLine(x + 1, x + w - 2, y + 2, argb(190, shadeRgb(palette().windowBg, 1.35f)));
				g.verticalLine(x + 1, y + 1, y + h - 2, hi);
				g.horizontalLine(x + 1, x + w - 2, y + h - 2, sh);
				g.verticalLine(x + w - 2, y + 1, y + h - 2, sh);
				g.outline(x + 3, y + 3, w - 6, h - 6, sub);
				drawRivets(g, x + 1, y + 1, w - 2, h - 2, bri, sh);
			}
			case ARCADE_QUEST -> {
				// Chamfered cyber frame with subtle animated synth grid + scanlines
				g.fill(x + 2, y, x + w - 2, y + h, bgArgb);
				g.fill(x, y + 2, x + w, y + h - 2, bgArgb);
				drawCyberBackdrop(g, x + 3, y + 3, w - 6, h - 6);
				StudioAnimFx.drawSoftGlow(g, x + 1, y + 1, w - 2, h - 2, palette().accent1, 44, 2);
				StudioAnimFx.drawFlowingGradientBorder(g, x + 1, y + 1, w - 2, h - 2, 240, 1.0f);
				drawPixelCorners(g, x, y, w, h,
						StudioThemeConfig.get().getAccentArgb(0.0f, 255),
						StudioThemeConfig.get().getAccentArgb(1.0f, 255));
			}
			default -> {
				g.fill(x, y, x + w, y + h, bgArgb);
				// Frosted glass top-to-bottom depth sheen
				g.fillGradient(x + 1, y + 1, x + w - 1, y + Math.min(h - 1, 56), 0x18FFFFFF, 0x00000000);
				StudioAnimFx.drawSoftGlow(g, x, y, w, h, palette().accent1, 28, 2);
				g.outline(x, y, w, h, bri);
				drawAccentBarHorizontal(g, x + 1, y + 1, w - 2, 2, 255);
				// Specular glint traveling along top bar
				if (animEnabled() && w > 40) {
					double prog = (System.currentTimeMillis() % 4200L) / 4200.0;
					int gx = x + 1 + (int) Math.round((w - 26) * prog);
					g.fill(gx, y + 1, gx + 24, y + 3, 0x55FFFFFF);
				}
			}
		}
	}

	private static void drawCyberBackdrop(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		if (w < 24 || h < 24) return;
		g.enableScissor(x, y, x + w, y + h);
		int gridStep = 28;
		int gridCol = argb(18, palette().borderBright);
		long scroll = animEnabled() ? (System.currentTimeMillis() / 90L) % gridStep : 0;
		for (int gx = x + (int) scroll; gx < x + w; gx += gridStep) {
			g.verticalLine(gx, y, y + h, gridCol);
		}
		for (int gy = y; gy < y + h; gy += gridStep) {
			g.horizontalLine(x, x + w, gy, gridCol);
		}
		// Subtle horizontal CRT scanlines
		int scanCol = argb(16, 0x000000);
		for (int sy = y + 1; sy < y + h; sy += 4) {
			g.horizontalLine(x, x + w, sy, scanCol);
		}
		g.disableScissor();
	}

	public static void drawPanel(GuiGraphicsExtractor g, int x, int y, int w, int h, int bgArgb, int borderArgb) {
		if (w >= 12 && h >= 12) {
			StudioAnimFx.drawDropShadow(g, x, y, w, h, 2, 42);
		}
		int topHighlightH = Math.min(h - 2, Math.max(4, Math.min(20, h / 3)));
		switch (theme()) {
			case ROYAL_NAVY -> {
				g.fill(x, y, x + w, y + h, bgArgb);
				if (topHighlightH > 2 && w >= 6) {
					g.fillGradient(x + 2, y + 2, x + w - 2, y + topHighlightH, 0x12FFFFFF, 0x00000000);
				}
				int outer = argb(255, shadeRgb(palette().borderSubtle, 0.55f));
				g.outline(x, y, w, h, outer);
				if (w >= 6 && h >= 6) {
					g.outline(x + 1, y + 1, w - 2, h - 2, borderArgb);
					g.horizontalLine(x + 2, x + w - 3, y + 1, borderBright());
				}
				if (w >= 28 && h >= 28) {
					drawCornerFinials(g, x + 1, y + 1, w - 2, h - 2, borderBright(), outer);
				}
			}
			case RETRO_FORGE -> {
				// Raised stone/amber beveled card
				g.fill(x, y, x + w, y + h, bgArgb);
				if (topHighlightH > 2 && w >= 6) {
					g.fillGradient(x + 2, y + 2, x + w - 2, y + topHighlightH, 0x10FFFFFF, 0x00000000);
				}
				int sh = argb(255, shadeRgb(palette().borderSubtle, 0.45f));
				int hi = borderBright();
				g.outline(x, y, w, h, sh);
				if (w >= 6 && h >= 6) {
					g.horizontalLine(x + 1, x + w - 2, y + 1, hi);
					g.verticalLine(x + 1, y + 1, y + h - 2, argb(220, shadeRgb(palette().borderBright, 0.85f)));
					g.horizontalLine(x + 1, x + w - 2, y + h - 2, sh);
					g.verticalLine(x + w - 2, y + 1, y + h - 2, sh);
					g.outline(x + 2, y + 2, w - 4, h - 4, borderSubtle());
				}
			}
			case ARCADE_QUEST -> {
				// Chamfered cyber card
				if (w >= 6 && h >= 6) {
					g.fill(x + 2, y, x + w - 2, y + h, bgArgb);
					g.fill(x, y + 2, x + w, y + h - 2, bgArgb);
					if (topHighlightH > 2) {
						g.fillGradient(x + 2, y + 2, x + w - 2, y + topHighlightH, 0x10FFFFFF, 0x00000000);
					}
				} else {
					g.fill(x, y, x + w, y + h, bgArgb);
				}
				boolean highlighted = borderArgb == borderBright();
				int neon = highlighted ? StudioThemeConfig.get().getAccentArgb(0.25f, 240) : borderSubtle();
				g.outline(x + 1, y + 1, Math.max(1, w - 2), Math.max(1, h - 2), neon);
				if (w >= 20 && h >= 20) {
					drawPixelCorners(g, x, y, w, h,
							StudioThemeConfig.get().getAccentArgb(0.0f, 245),
							StudioThemeConfig.get().getAccentArgb(1.0f, 245));
				}
			}
			default -> {
				g.fill(x, y, x + w, y + h, bgArgb);
				if (topHighlightH > 2 && w >= 4) {
					g.fillGradient(x + 1, y + 1, x + w - 1, y + topHighlightH, 0x13FFFFFF, 0x00000000);
					g.horizontalLine(x + 1, x + w - 2, y + 1, 0x1AFFFFFF);
				}
				g.outline(x, y, w, h, borderArgb);
			}
		}
	}

	/**
	 * Draws recessed/sunken well geometry for inputs, sliders, lists and item pedestals.
	 */
	public static void drawSlotWell(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean focusedOrHovered) {
		int well = slotWellBg();
		int border = focusedOrHovered ? borderBright() : borderSubtle();
		if (focusedOrHovered && w >= 6 && h >= 6) {
			StudioAnimFx.drawSoftGlow(g, x, y, w, h, palette().accent1, 34, 1);
		}
		switch (theme()) {
			case RETRO_FORGE -> {
				// Classic recessed Minecraft slot bevel (dark top/left, bright bottom/right)
				g.fill(x, y, x + w, y + h, well);
				if (h >= 6) {
					g.fillGradient(x + 1, y + 1, x + w - 1, y + Math.min(h - 1, 8), 0x26000000, 0x00000000);
				}
				int deep = argb(255, shadeRgb(palette().slotWellBg, 0.35f));
				int lip = focusedOrHovered ? borderBright() : argb(210, shadeRgb(palette().borderSubtle, 1.25f));
				g.horizontalLine(x, x + w - 1, y, deep);
				g.verticalLine(x, y, y + h - 1, deep);
				g.horizontalLine(x, x + w - 1, y + h - 1, lip);
				g.verticalLine(x + w - 1, y, y + h - 1, lip);
			}
			case ROYAL_NAVY -> {
				g.fill(x, y, x + w, y + h, well);
				if (h >= 6) {
					g.fillGradient(x + 1, y + 1, x + w - 1, y + Math.min(h - 1, 8), 0x24000000, 0x00000000);
				}
				g.outline(x, y, w, h, argb(220, shadeRgb(palette().borderSubtle, 0.5f)));
				if (w >= 6 && h >= 6) {
					g.outline(x + 1, y + 1, w - 2, h - 2, border);
				}
			}
			case ARCADE_QUEST -> {
				g.fill(x + 1, y, x + w - 1, y + h, well);
				g.fill(x, y + 1, x + w, y + h - 1, well);
				if (focusedOrHovered) {
					drawAccentOutline(g, x, y, w, h, 240);
				} else {
					g.outline(x, y, w, h, border);
				}
			}
			default -> {
				g.fill(x, y, x + w, y + h, well);
				if (h >= 6) {
					g.fillGradient(x + 1, y + 1, x + w - 1, y + Math.min(h - 1, 7), 0x28000000, 0x00000000);
				}
				if (focusedOrHovered) {
					drawAccentOutline(g, x, y, w, h, 235);
				} else {
					g.outline(x, y, w, h, border);
				}
			}
		}
	}

	public static void drawHeaderPlate(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h, String title,
	                                   String syncLabel, int syncRgb, int toolbarLeftX) {
		int hBg = headerBg();
		int hBgTop = argb(245, shadeRgb(palette().headerBg, 1.18f));
		switch (theme()) {
			case ROYAL_NAVY -> {
				g.fillGradient(x + 2, y + 3, x + w - 2, y + h, hBgTop, hBg);
				g.horizontalLine(x + 3, x + w - 4, y + h, borderBright());
				g.horizontalLine(x + 3, x + w - 4, y + h + 1, argb(180, shadeRgb(palette().borderSubtle, 0.5f)));
				// Ornate gilded title crest pill
				int tw = font.width(title) + 20;
				int cx = x + 10;
				g.fill(cx, y + 6, cx + tw, y + h - 4, argb(235, palette().buttonSelectedBg));
				g.outline(cx, y + 6, tw, h - 10, borderBright());
				g.text(font, "◆", cx + 4, y + (h - font.lineHeight) / 2 + 1, borderBright(), false);
				g.text(font, title, cx + 13, y + (h - font.lineHeight) / 2 + 1, textPrimary(), false);
				drawSyncBadge(g, font, cx + tw + 6, y + (h - 14) / 2, toolbarLeftX, syncLabel, syncRgb);
			}
			case RETRO_FORGE -> {
				g.fillGradient(x + 3, y + 3, x + w - 3, y + h, hBgTop, hBg);
				int hi = argb(220, shadeRgb(palette().headerBg, 1.45f));
				int sh = argb(255, shadeRgb(palette().headerBg, 0.35f));
				g.horizontalLine(x + 3, x + w - 4, y + 3, hi);
				g.horizontalLine(x + 3, x + w - 4, y + h, sh);
				// Forged nameplate
				int tw = font.width(title) + 14;
				int cx = x + 10;
				g.fill(cx, y + 6, cx + tw, y + h - 4, slotWellBg());
				g.outline(cx, y + 6, tw, h - 10, borderBright());
				g.text(font, title, cx + 7, y + (h - font.lineHeight) / 2 + 1, borderBright(), true);
				drawSyncBadge(g, font, cx + tw + 6, y + (h - 14) / 2, toolbarLeftX, syncLabel, syncRgb);
			}
			case ARCADE_QUEST -> {
				g.fillGradient(x + 2, y + 2, x + w - 2, y + h, hBgTop, hBg);
				drawAccentBarHorizontal(g, x + 2, y + h, w - 4, 2, 235);
				g.text(font, "▸ " + title, x + 10, y + (h - font.lineHeight) / 2 + 1, textPrimary(), false);
				int badgeStart = x + 10 + font.width("▸ " + title) + 8;
				drawSyncBadge(g, font, badgeStart, y + (h - 14) / 2, toolbarLeftX, syncLabel, syncRgb);
			}
			default -> {
				g.fillGradient(x + 2, y + 3, x + w - 2, y + h, hBgTop, hBg);
				drawAccentBarHorizontal(g, x + 2, y + h, w - 4, 1, 130);
				if (animEnabled() && w > 40) {
					double prog = (System.currentTimeMillis() % 4800L) / 4800.0;
					int px = x + 2 + (int) Math.round((w - 36) * prog);
					g.fill(px, y + h, px + 32, y + h + 1, 0x88FFFFFF);
				}
				g.text(font, title, x + 10, y + (h - font.lineHeight) / 2 + 1, textPrimary(), false);
				int badgeStart = x + 10 + font.width(title) + 10;
				drawSyncBadge(g, font, badgeStart, y + (h - 14) / 2, toolbarLeftX, syncLabel, syncRgb);
			}
		}
	}

	private static void drawSyncBadge(GuiGraphicsExtractor g, Font font, int badgeX, int badgeY, int toolbarLeftX, String syncLabel, int syncRgb) {
		int badgeW = font.width(syncLabel) + 18;
		if (badgeX + badgeW < toolbarLeftX - 6) {
			g.fill(badgeX + 1, badgeY, badgeX + badgeW - 1, badgeY + 14, slotWellBg());
			g.fill(badgeX, badgeY + 1, badgeX + badgeW, badgeY + 13, slotWellBg());
			g.outline(badgeX, badgeY, badgeW, 14, argb(175, syncRgb));
			float pulse = StudioAnimFx.pulse01(1400.0, 0.0);
			int dotA = Math.round(70 + 70 * pulse);
			g.fill(badgeX + 4, badgeY + 4, badgeX + 10, badgeY + 10, (dotA << 24) | (syncRgb & 0xFFFFFF));
			g.fill(badgeX + 5, badgeY + 5, badgeX + 9, badgeY + 9, argb(255, syncRgb));
			g.text(font, syncLabel, badgeX + 12, badgeY + 3, argb(255, syncRgb), false);
		}
	}

	public static void drawButtonFrame(GuiGraphicsExtractor g, int x, int y, int w, int h,
	                                   boolean primary, boolean danger, boolean selected, boolean active,
	                                   float hoverAnim, float pressAnim) {
		drawButtonFrame(g, x, y, w, h, primary, danger, selected, active, hoverAnim, pressAnim, null, 0.0f, 0.5f, 0.5f);
	}

	public static void drawButtonFrame(GuiGraphicsExtractor g, int x, int y, int w, int h,
	                                   boolean primary, boolean danger, boolean selected, boolean active,
	                                   float hoverAnim, float pressAnim,
	                                   StudioThemeConfig.ButtonStyle styleOverride,
	                                   float rippleT, float rippleRelX, float rippleRelY) {
		StudioThemeConfig cfg = StudioThemeConfig.get();
		ThemePalette p = palette();
		StudioThemeConfig.ButtonStyle style = resolveEffectiveButtonStyle(styleOverride, cfg);

		int baseFill = selected ? buttonSelectedBg() : buttonBg();
		int hoverFill = hoverGlow();
		int dangerFill = argb(0xDD, shadeRgb(p.dangerColor, 0.35f));
		int dangerHover = argb(0xEE, shadeRgb(p.dangerColor, 0.58f));
		int rippleRgb = danger ? p.dangerColor : (primary || selected ? cfg.getAccentRgb(0.5f) : p.borderBright);

		switch (style) {
			case GLASS -> {
				if (active && (primary || selected || hoverAnim > 0.25f)) {
					int gCol = danger ? p.dangerColor : cfg.getAccentRgb(0.4f);
					StudioAnimFx.drawSoftGlow(g, x, y, w, h, gCol, Math.round((primary ? 54 : 38) * Math.max(selected ? 0.8f : 0.0f, Math.max(primary ? 0.65f : 0.0f, hoverAnim))), 1);
				}
				if (primary && active) {
					drawAccentBarHorizontal(g, x, y, w, h, Math.round(212 + 36 * hoverAnim));
					int tintA = Math.round(52 * (1.0f - hoverAnim));
					if (tintA > 0) g.fill(x, y, x + w, y + h, tintA << 24);
					g.fillGradient(x + 1, y + 1, x + w - 1, y + Math.max(2, h / 2), 0x36FFFFFF, 0x00FFFFFF);
					if (pressAnim > 0.01f) g.fill(x, y, x + w, y + h, (Math.round(48 * pressAnim) << 24));
					drawAccentOutline(g, x, y, w, h, 255);
				} else {
					int bg = danger ? lerpArgb(dangerFill, dangerHover, hoverAnim)
							: (!active ? argb(0x99, shadeRgb(p.buttonBg, 0.72f))
							: lerpArgb(baseFill, hoverFill, selected ? hoverAnim * 0.45f : hoverAnim));
					g.fill(x, y, x + w, y + h, (bg & 0x00FFFFFF) | 0xD2000000);
					if (h >= 6) {
						g.fillGradient(x + 1, y + 1, x + w - 1, y + h / 2, 0x22FFFFFF, 0x00FFFFFF);
						g.horizontalLine(x + 1, x + w - 2, y + 1, 0x36FFFFFF);
					}
					if (danger) {
						g.outline(x, y, w, h, lerpArgb(argb(255, shadeRgb(p.dangerColor, 0.65f)), dangerColor(), hoverAnim));
					} else if (selected || (active && hoverAnim > 0.25f)) {
						drawAccentOutline(g, x, y, w, h, Math.round(145 + 100 * Math.max(selected ? 1.0f : 0.0f, hoverAnim)));
					} else {
						g.outline(x, y, w, h, borderSubtle());
					}
				}
			}
			case PILL -> {
				if (active && (primary || selected || hoverAnim > 0.2f)) {
					int gCol = danger ? p.dangerColor : cfg.getAccentRgb(0.5f);
					StudioAnimFx.drawSoftGlow(g, x + 1, y, Math.max(2, w - 2), h, gCol, Math.round(48 * Math.max(selected || primary ? 0.75f : 0.0f, hoverAnim)), 1);
				}
				int bg = danger ? lerpArgb(dangerFill, dangerHover, hoverAnim)
						: (!active ? argb(0xAA, shadeRgb(p.buttonBg, 0.7f))
						: lerpArgb(baseFill, hoverFill, selected ? hoverAnim * 0.45f : hoverAnim));
				int border = danger ? dangerColor()
						: (primary || selected ? cfg.getAccentArgb(0.45f, 245)
						: lerpArgb(borderSubtle(), cfg.getAccentArgb(0.45f, 225), hoverAnim));
				int r = (h >= 12 && w >= 12) ? 3 : 1;
				if (r == 3) {
					g.fill(x + 3, y, x + w - 3, y + h, bg);
					g.fill(x + 1, y + 1, x + w - 1, y + h - 1, bg);
					g.fill(x, y + 2, x + w, y + h - 2, bg);
					if (primary && active) {
						drawAccentBarHorizontal(g, x + 2, y + 1, Math.max(1, w - 4), Math.max(1, h - 2), Math.round(200 + 40 * hoverAnim));
					}
					g.fillGradient(x + 3, y + 1, x + w - 3, y + Math.max(2, h / 2), 0x26FFFFFF, 0x00FFFFFF);
					g.horizontalLine(x + 3, x + w - 4, y, border);
					g.horizontalLine(x + 3, x + w - 4, y + h - 1, border);
					g.verticalLine(x, y + 2, y + h - 3, border);
					g.verticalLine(x + w - 1, y + 2, y + h - 3, border);
					g.fill(x + 1, y + 1, x + 3, y + 2, border);
					g.fill(x + w - 3, y + 1, x + w - 1, y + 2, border);
					g.fill(x + 1, y + h - 2, x + 3, y + h - 1, border);
					g.fill(x + w - 3, y + h - 2, x + w - 1, y + h - 1, border);
				} else {
					g.fill(x + 1, y, x + w - 1, y + h, bg);
					g.fill(x, y + 1, x + w, y + h - 1, bg);
					g.outline(x, y, w, h, border);
				}
			}
			case NEON_CYBER -> {
				int neonCol = danger ? p.dangerColor : cfg.getAccentRgb(hoverAnim * 0.5f);
				float pulse = StudioAnimFx.pulse01(1400.0, 0.0);
				if (active && (primary || selected || hoverAnim > 0.12f)) {
					int glowA = Math.round((46 + 44 * pulse) * Math.max(selected || primary ? 0.85f : 0.0f, hoverAnim));
					StudioAnimFx.drawSoftGlow(g, x, y, w, h, neonCol, glowA, 2);
				}
				int neonBg = danger ? lerpArgb(dangerFill, dangerHover, hoverAnim)
						: (primary || selected ? lerpArgb(buttonSelectedBg(), hoverFill, hoverAnim * 0.65f)
						: lerpArgb(buttonBg(), hoverFill, hoverAnim));
				if (!active) neonBg = argb(0xBB, shadeRgb(p.buttonBg, 0.65f));
				if (w >= 6 && h >= 6) {
					g.fill(x + 2, y + 1, x + w - 2, y + h - 1, neonBg);
					g.fill(x + 1, y + 2, x + w - 1, y + h - 2, neonBg);
				} else {
					g.fill(x + 1, y + 1, x + w - 1, y + h - 1, neonBg);
				}
				if (danger) {
					g.outline(x + 1, y + 1, Math.max(1, w - 2), Math.max(1, h - 2), lerpArgb(argb(255, shadeRgb(p.dangerColor, 0.75f)), dangerColor(), hoverAnim));
				} else if (!active) {
					g.outline(x + 1, y + 1, Math.max(1, w - 2), Math.max(1, h - 2), borderSubtle());
				} else if (primary || selected || hoverAnim > 0.25f) {
					StudioAnimFx.drawFlowingGradientBorder(g, x + 1, y + 1, Math.max(1, w - 2), Math.max(1, h - 2), 255, 1.3f);
				} else {
					g.outline(x + 1, y + 1, Math.max(1, w - 2), Math.max(1, h - 2), lerpArgb(borderSubtle(), cfg.getAccentArgb(0.25f, 255), 0.35f));
				}
				if (active && w >= 12 && h >= 10) {
					int bracketCol = argb(Math.round(145 + 110 * Math.max(selected || primary ? 1.0f : hoverAnim, pulse * 0.4f)), neonCol);
					g.fill(x + 1, y + 1, x + 4, y + 2, bracketCol);
					g.fill(x + 1, y + 1, x + 2, y + 4, bracketCol);
					g.fill(x + w - 4, y + 1, x + w - 1, y + 2, bracketCol);
					g.fill(x + w - 2, y + 1, x + w - 1, y + 4, bracketCol);
					g.fill(x + 1, y + h - 2, x + 4, y + h - 1, bracketCol);
					g.fill(x + w - 4, y + h - 2, x + w - 1, y + h - 1, bracketCol);
				}
			}
			case CHAMFERED -> {
				int bg = danger ? lerpArgb(dangerFill, dangerHover, hoverAnim)
						: (primary ? lerpArgb(buttonSelectedBg(), cfg.getAccentArgb(0.4f, 235), 0.45f + 0.35f * hoverAnim)
						: (!active ? argb(0xAA, shadeRgb(p.buttonBg, 0.7f))
						: lerpArgb(baseFill, hoverFill, selected ? hoverAnim * 0.45f : hoverAnim)));
				int edge = danger ? dangerColor()
						: (primary || selected ? cfg.getAccentArgb(0.35f, 255)
						: lerpArgb(borderSubtle(), borderBright(), 0.35f + 0.65f * hoverAnim));
				if (w >= 8 && h >= 8) {
					// Tactical 45-degree chamfered cut-corner plate (top-left & bottom-right cuts)
					g.fill(x + 3, y, x + w, y + h - 3, bg);
					g.fill(x, y + 3, x + w - 3, y + h, bg);
					g.fill(x + 2, y + 1, x + w, y + h - 1, bg);
					g.fill(x + 1, y + 2, x + w - 1, y + h - 2, bg);
					// Outer frame lines
					g.horizontalLine(x + 3, x + w - 1, y, edge);
					g.verticalLine(x + w - 1, y, y + h - 4, edge);
					g.horizontalLine(x, x + w - 4, y + h - 1, edge);
					g.verticalLine(x, y + 3, y + h - 1, edge);
					// Diagonal notch pixels
					g.fill(x + 2, y + 1, x + 3, y + 2, edge);
					g.fill(x + 1, y + 2, x + 2, y + 3, edge);
					g.fill(x + w - 3, y + h - 2, x + w - 2, y + h - 1, edge);
					g.fill(x + w - 2, y + h - 3, x + w - 1, y + h - 2, edge);
					// LED accent tick bar
					if (active && w >= 18) {
						int ledCol = danger ? dangerColor() : (primary || selected || hoverAnim > 0.25f ? cfg.getAccentArgb(0.5f, 255) : argb(160, p.textMuted));
						g.fill(x + 3, y + 2, x + 5, y + h - 2, ledCol);
					}
				} else {
					g.fill(x, y, x + w, y + h, bg);
					g.outline(x, y, w, h, edge);
				}
			}
			case GRADIENT_BORDER -> {
				int coreBg = !active ? argb(0xBB, shadeRgb(p.slotWellBg, 0.9f))
						: (danger ? lerpArgb(dangerFill, dangerHover, hoverAnim)
						: (primary ? lerpArgb(argb(245, shadeRgb(p.buttonSelectedBg, 0.72f)), hoverFill, 0.35f * hoverAnim)
						: lerpArgb(argb(242, shadeRgb(p.slotWellBg, 1.05f)), hoverFill, selected ? 0.35f : hoverAnim * 0.45f)));
				g.fill(x, y, x + w, y + h, coreBg);
				if (active && (primary || selected || hoverAnim > 0.15f)) {
					StudioAnimFx.drawSoftGlow(g, x, y, w, h, cfg.getAccentRgb(0.3f), Math.round(40 * Math.max(primary || selected ? 0.8f : 0.0f, hoverAnim)), 1);
				}
				if (danger) {
					g.outline(x, y, w, h, dangerColor());
				} else if (active) {
					StudioAnimFx.drawFlowingGradientBorder(g, x, y, w, h, primary || selected ? 255 : Math.round(145 + 110 * hoverAnim), primary || selected ? 1.35f : 0.8f);
				} else {
					g.outline(x, y, w, h, borderSubtle());
				}
				if (h >= 6) {
					g.fillGradient(x + 1, y + 1, x + w - 1, y + h / 2, 0x16FFFFFF, 0x00FFFFFF);
				}
			}
			case BEVEL_3D -> {
				int fill = danger ? lerpArgb(dangerFill, dangerHover, hoverAnim)
						: (primary ? lerpArgb(buttonSelectedBg(), hoverFill, 0.35f + 0.55f * hoverAnim)
						: (selected ? lerpArgb(buttonSelectedBg(), hoverFill, hoverAnim * 0.4f) : lerpArgb(buttonBg(), hoverFill, hoverAnim)));
				if (!active) fill = argb(0xBB, shadeRgb(p.buttonBg, 0.7f));
				g.fill(x, y, x + w, y + h, fill);

				int fillRgb = fill & 0xFFFFFF;
				int outer = argb(255, shadeRgb(p.borderSubtle, 0.38f));
				int hi = danger ? dangerColor()
						: (selected ? successColor()
						: (primary ? cfg.getAccentArgb(0.3f, 255)
						: lerpArgb(argb(255, shadeRgb(fillRgb, 1.55f)), borderBright(), 0.35f + 0.55f * hoverAnim)));
				int sh = argb(255, shadeRgb(fillRgb, 0.42f));

				g.outline(x, y, w, h, outer);
				if (w >= 4 && h >= 4) {
					if (pressAnim > 0.1f) {
						g.horizontalLine(x + 1, x + w - 2, y + 1, sh);
						g.verticalLine(x + 1, y + 1, y + h - 2, sh);
						g.horizontalLine(x + 1, x + w - 2, y + h - 2, hi);
						g.verticalLine(x + w - 2, y + 1, y + h - 2, hi);
					} else {
						g.horizontalLine(x + 1, x + w - 2, y + 1, hi);
						g.verticalLine(x + 1, y + 1, y + h - 2, lerpArgb(sh, hi, 0.75f));
						g.horizontalLine(x + 1, x + w - 2, y + h - 2, sh);
						g.verticalLine(x + w - 2, y + 1, y + h - 2, sh);
						g.fillGradient(x + 2, y + 2, x + w - 2, y + Math.max(3, h / 2), 0x16FFFFFF, 0x00FFFFFF);
					}
				}
			}
			case ROYAL_CREST -> {
				int fill = danger ? lerpArgb(dangerFill, dangerHover, hoverAnim)
						: (primary || selected ? lerpArgb(buttonSelectedBg(), hoverFill, hoverAnim * 0.65f)
						: lerpArgb(buttonBg(), hoverFill, hoverAnim));
				if (!active) fill = argb(0xBB, shadeRgb(p.buttonBg, 0.7f));
				g.fill(x, y, x + w, y + h, fill);
				if (primary && active) {
					drawAccentBarHorizontal(g, x + 2, y + 2, Math.max(1, w - 4), Math.max(1, h - 4), Math.round(135 + 45 * hoverAnim));
				}
				int outer = argb(255, shadeRgb(p.borderSubtle, 0.45f));
				int mid = danger ? dangerColor()
						: (active
						? (primary || selected ? cfg.getAccentArgb(0.5f, 240)
						: lerpArgb(borderSubtle(), borderBright(), Math.max(hoverAnim, 0.25f)))
						: argb(255, shadeRgb(p.borderSubtle, 0.6f)));
				g.outline(x, y, w, h, outer);
				if (w >= 4 && h >= 4) {
					g.outline(x + 1, y + 1, w - 2, h - 2, mid);
					if (pressAnim <= 0.1f && active) {
						g.horizontalLine(x + 2, x + w - 3, y + 1, danger ? dangerColor() : (primary || selected ? cfg.getAccentArgb(0.25f, 235) : argb(215, shadeRgb(p.borderBright, 1.25f))));
					}
				}
				if (w >= 14 && h >= 12 && (primary || selected || hoverAnim > 0.35f)) {
					int stud = primary || selected ? cfg.getAccentArgb(0.5f, 255) : borderBright();
					g.fill(x + 1, y + 1, x + 3, y + 3, stud);
					g.fill(x + w - 3, y + 1, x + w - 1, y + 3, stud);
					g.fill(x + 1, y + h - 3, x + 3, y + h - 1, stud);
					g.fill(x + w - 3, y + h - 3, x + w - 1, y + h - 1, stud);
				}
			}
			case SOFT_CARD -> {
				if (active && w >= 6 && h >= 6) {
					int shadowLayers = hoverAnim > 0.2f ? 3 : 2;
					StudioAnimFx.drawDropShadow(g, x, y, w, h, shadowLayers, Math.round(52 + 28 * hoverAnim));
				}
				int bg = danger ? lerpArgb(dangerFill, dangerHover, hoverAnim)
						: (primary ? lerpArgb(argb(245, cfg.getAccentRgb(0.25f)), hoverFill, 0.2f * hoverAnim)
						: (!active ? argb(0xAA, shadeRgb(p.buttonBg, 0.72f))
						: lerpArgb(argb(242, shadeRgb(p.buttonBg, 1.12f)), argb(248, shadeRgb(p.hoverGlow, 1.08f)), selected ? 0.65f : hoverAnim)));
				g.fill(x, y, x + w, y + h, bg);
				if (h >= 6) {
					g.horizontalLine(x + 1, x + w - 2, y, 0x26FFFFFF);
				}
				if (selected || (active && hoverAnim > 0.35f)) {
					drawAccentBarHorizontal(g, x, y + h - 2, w, 2, 230);
				} else if (danger) {
					g.horizontalLine(x, x + w - 1, y + h - 1, dangerColor());
				}
			}
			case MINIMAL_LINE -> {
				int bg = danger ? lerpArgb(0x22000000, dangerHover, hoverAnim * 0.55f)
						: lerpArgb(0x00000000, hoverFill, (selected ? 0.55f : 0.42f * hoverAnim));
				if ((bg >>> 24) > 2) {
					g.fill(x, y, x + w, y + h, bg);
				}
				int baseLineCol = danger ? dangerColor() : borderSubtle();
				g.horizontalLine(x + 1, x + w - 2, y + h - 1, baseLineCol);
				float prog = selected ? 1.0f : hoverAnim;
				if (active && prog > 0.03f) {
					int lw = Math.round((w - 2) * prog);
					int lx = x + (w - lw) / 2;
					if (danger) {
						g.fill(lx, y + h - 2, lx + lw, y + h, dangerColor());
					} else {
						drawAccentBarHorizontal(g, lx, y + h - 2, lw, 2, Math.round(245 * prog));
					}
				}
			}
			default -> {
				// Fallback to glass
				g.fill(x, y, x + w, y + h, baseFill);
				g.outline(x, y, w, h, borderSubtle());
			}
		}

		if (rippleT > 0.0f && rippleT < 1.0f) {
			StudioAnimFx.drawClickRipple(g, x, y, w, h, rippleRelX, rippleRelY, rippleT, rippleRgb);
		}
	}

	private static StudioThemeConfig.ButtonStyle resolveEffectiveButtonStyle(StudioThemeConfig.ButtonStyle override, StudioThemeConfig cfg) {
		if (override != null && override != StudioThemeConfig.ButtonStyle.THEME_AUTO) {
			return override;
		}
		if (override == StudioThemeConfig.ButtonStyle.THEME_AUTO) {
			StudioThemeConfig.UiTheme t = cfg.uiTheme == null ? StudioThemeConfig.UiTheme.DARK_STUDIO : cfg.uiTheme;
			return switch (t) {
				case ROYAL_NAVY -> StudioThemeConfig.ButtonStyle.ROYAL_CREST;
				case RETRO_FORGE -> StudioThemeConfig.ButtonStyle.BEVEL_3D;
				case ARCADE_QUEST -> StudioThemeConfig.ButtonStyle.NEON_CYBER;
				default -> StudioThemeConfig.ButtonStyle.GLASS;
			};
		}
		return cfg.effectiveButtonStyle();
	}

	public static void drawSliderControl(GuiGraphicsExtractor g, int x, int y, int w, int h, double ratio, boolean hovered) {
		drawSlotWell(g, x, y, w, h, hovered);
		StudioThemeConfig cfg = StudioThemeConfig.get();
		int fillW = Math.max(0, (int) Math.round((w - 2) * ratio));

		switch (theme()) {
			case RETRO_FORGE -> {
				// Track groove + chunky beveled brass thumb block
				if (fillW > 0) {
					drawAccentBarHorizontal(g, x + 1, y + 2, fillW, h - 4, hovered ? 205 : 160);
				}
				int thumbW = 6;
				int thumbX = x + 1 + (int) Math.round(Math.max(0, w - thumbW - 2) * ratio);
				g.fill(thumbX, y + 1, thumbX + thumbW, y + h - 1, borderBright());
				g.horizontalLine(thumbX, thumbX + thumbW - 1, y + 1, textPrimary());
				g.horizontalLine(thumbX, thumbX + thumbW - 1, y + h - 2, argb(255, shadeRgb(palette().borderSubtle, 0.4f)));
			}
			case ROYAL_NAVY -> {
				if (fillW > 0) {
					drawAccentBarHorizontal(g, x + 2, y + 2, Math.max(0, fillW - 2), h - 4, hovered ? 195 : 150);
					if (h >= 8) g.fillGradient(x + 2, y + 2, x + Math.max(2, fillW), y + h / 2, 0x26FFFFFF, 0x00FFFFFF);
				}
				int thumbX = x + 3 + (int) Math.round(Math.max(0, w - 8) * ratio);
				int cy = y + h / 2;
				int gold = borderBright();
				g.fill(thumbX, y + 2, thumbX + 3, y + h - 2, gold);
				g.fill(thumbX - 1, cy - 2, thumbX + 4, cy + 2, cfg.getAccentArgb((float) ratio, 255));
				g.fill(thumbX + 1, cy - 1, thumbX + 2, cy + 1, textPrimary());
			}
			case ARCADE_QUEST -> {
				// Segmented energy bar + neon thumb
				int segs = Math.max(6, (w - 4) / 6);
				int litSegs = (int) Math.round(segs * ratio);
				for (int i = 0; i < litSegs; i++) {
					int sx0 = x + 2 + (i * (w - 4)) / segs;
					int sx1 = Math.max(sx0 + 1, x + 2 + ((i + 1) * (w - 4)) / segs - 1);
					float st = segs <= 1 ? 0.0f : i / (float) (segs - 1);
					g.fill(sx0, y + 2, sx1, y + h - 2, cfg.getAccentArgb(st, hovered ? 220 : 180));
				}
				int thumbX = x + 2 + (int) Math.round(Math.max(0, w - 7) * ratio);
				if (hovered) {
					StudioAnimFx.drawSoftGlow(g, thumbX, y + 1, 3, h - 2, cfg.getAccentRgb((float) ratio), 90, 1);
				}
				g.fill(thumbX, y + 1, thumbX + 3, y + h - 1, cfg.getAccentArgb((float) ratio, 255));
				g.fill(thumbX + 1, y + 2, thumbX + 2, y + h - 2, 0xFFFFFFFF);
			}
			default -> {
				if (fillW > 0) {
					drawAccentBarHorizontal(g, x + 1, y + 1, fillW, h - 2, hovered ? 190 : 148);
					if (h >= 8) {
						g.fillGradient(x + 1, y + 1, x + 1 + fillW, y + h / 2, 0x2CFFFFFF, 0x00FFFFFF);
					}
					// Bright leading-edge spark
					int edgeX = x + Math.max(1, fillW - 1);
					g.fill(edgeX, y + 1, Math.min(x + w - 1, edgeX + 2), y + h - 1, 0x66FFFFFF);
				}
				int thumbX = x + 2 + (int) Math.round(Math.max(0, w - 7) * ratio);
				if (hovered) {
					StudioAnimFx.drawSoftGlow(g, thumbX, y + 1, 3, h - 2, cfg.getAccentRgb((float) ratio), 85, 1);
				}
				g.fill(thumbX, y + 1, thumbX + 3, y + h - 1, cfg.getAccentArgb((float) ratio, 255));
				g.fill(thumbX + 1, y + 2, thumbX + 2, y + h - 2, 0xFFFFFFFF);
			}
		}
	}

	public static void drawTogglePill(GuiGraphicsExtractor g, int px, int py, int pillW, int pillH, float knobAnim) {
		StudioThemeConfig cfg = StudioThemeConfig.get();
		int offTrack = argb(255, shadeRgb(palette().slotWellBg, 1.35f));
		if (knobAnim > 0.15f) {
			StudioAnimFx.drawSoftGlow(g, px, py, pillW, pillH, cfg.getAccentRgb(0.5f), Math.round(46 * knobAnim), 1);
		}
		// Rounded capsule track
		g.fill(px + 1, py, px + pillW - 1, py + pillH, offTrack);
		g.fill(px, py + 1, px + pillW, py + pillH - 1, offTrack);
		if (knobAnim > 0.02f) {
			drawAccentBarHorizontal(g, px + 1, py + 1, Math.max(1, pillW - 2), Math.max(1, pillH - 2), Math.round(235 * knobAnim));
		}
		int outlineCol = lerpArgb(borderBright(), cfg.getAccentArgb(0.5f, 255), knobAnim);

		switch (theme()) {
			case RETRO_FORGE -> {
				// Mechanical recessed switch box + chunky square metal latch
				g.outline(px, py, pillW, pillH, argb(255, shadeRgb(palette().borderSubtle, 0.45f)));
				int kx = px + 2 + Math.round((pillW - 12) * knobAnim);
				int latchCol = knobAnim > 0.5f ? successColor() : argb(255, palette().textSecondary);
				g.fill(kx, py + 2, kx + 8, py + pillH - 2, latchCol);
				g.horizontalLine(kx, kx + 7, py + 2, textPrimary());
				g.horizontalLine(kx, kx + 7, py + pillH - 3, argb(255, shadeRgb(latchCol & 0xFFFFFF, 0.45f)));
			}
			case ROYAL_NAVY -> {
				// Gilded frame with ivory/gold jewel knob
				g.outline(px, py, pillW, pillH, borderBright());
				int kx = px + 2 + Math.round((pillW - 12) * knobAnim);
				int knobCol = lerpArgb(argb(255, palette().textSecondary), argb(255, palette().borderBright), knobAnim);
				g.fill(kx, py + 3, kx + 8, py + pillH - 1, 0x3A000000);
				g.fill(kx, py + 2, kx + 8, py + pillH - 2, knobCol);
				g.outline(kx, py + 2, 8, pillH - 4, textPrimary());
			}
			case ARCADE_QUEST -> {
				// Neon chamfered capsule switch
				g.outline(px, py, pillW, pillH, outlineCol);
				int kx = px + 2 + Math.round((pillW - 12) * knobAnim);
				int knobCol = knobAnim > 0.5f ? 0xFFFFFFFF : argb(255, palette().textSecondary);
				g.fill(kx, py + 2, kx + 8, py + pillH - 2, knobCol);
				if (knobAnim > 0.5f) {
					g.fill(kx + 2, py + 4, kx + 6, py + pillH - 4, cfg.getAccentArgb(0.5f, 255));
				}
			}
			default -> {
				g.outline(px, py, pillW, pillH, outlineCol);
				int kx = px + 2 + Math.round((pillW - 12) * knobAnim);
				// Crisp knob shadow + specular dot
				g.fill(kx, py + 3, kx + 8, py + pillH - 1, 0x44000000);
				int knobCol = lerpArgb(argb(255, palette().textMuted), 0xFFFFFFFF, knobAnim);
				g.fill(kx, py + 2, kx + 8, py + pillH - 2, knobCol);
				g.fill(kx + 1, py + 3, kx + 3, py + 4, 0x66FFFFFF);
			}
		}
	}

	public static void drawHoverSweep(GuiGraphicsExtractor g, int x, int y, int w, int h, float hoverAnim) {
		StudioAnimFx.drawDiagonalSheen(g, x, y, w, h, hoverAnim, 2000L);
	}

	public static void drawAmbientEffects(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		StudioAnimFx.drawAmbientBackdrop(g, x, y, w, h);
	}

	private static void drawCornerFinials(GuiGraphicsExtractor g, int x, int y, int w, int h, int hi, int sh) {
		if (w < 14 || h < 14) return;
		g.fill(x, y, x + 4, y + 2, hi);
		g.fill(x, y, x + 2, y + 4, hi);
		g.fill(x + 2, y + 2, x + 3, y + 3, sh);

		g.fill(x + w - 4, y, x + w, y + 2, hi);
		g.fill(x + w - 2, y, x + w, y + 4, hi);
		g.fill(x + w - 3, y + 2, x + w - 2, y + 3, sh);

		g.fill(x, y + h - 2, x + 4, y + h, hi);
		g.fill(x, y + h - 4, x + 2, y + h, hi);

		g.fill(x + w - 4, y + h - 2, x + w, y + h, hi);
		g.fill(x + w - 2, y + h - 4, x + w, y + h, hi);
	}

	private static void drawRivets(GuiGraphicsExtractor g, int x, int y, int w, int h, int hi, int sh) {
		int[] rx = {x + 5, x + w - 7};
		int[] ry = {y + 5, y + h - 7};
		for (int px : rx) {
			for (int py : ry) {
				g.fill(px, py, px + 2, py + 2, sh);
				g.fill(px, py, px + 1, py + 1, hi);
			}
		}
	}

	private static void drawPixelCorners(GuiGraphicsExtractor g, int x, int y, int w, int h, int c1, int c2) {
		g.fill(x + 1, y + 1, x + 4, y + 2, c1);
		g.fill(x + 1, y + 1, x + 2, y + 4, c1);
		g.fill(x + w - 4, y + 1, x + w - 1, y + 2, c2);
		g.fill(x + w - 2, y + 1, x + w - 1, y + 4, c2);
		g.fill(x + 1, y + h - 2, x + 4, y + h - 1, c2);
		g.fill(x + 1, y + h - 4, x + 2, y + h - 1, c2);
		g.fill(x + w - 4, y + h - 2, x + w - 1, y + h - 1, c1);
		g.fill(x + w - 2, y + h - 4, x + w - 1, y + h - 1, c1);
	}

	public static void drawAccentBarHorizontal(GuiGraphicsExtractor g, int x, int y, int w, int h, int alpha) {
		if (w <= 0 || h <= 0) return;
		StudioThemeConfig cfg = StudioThemeConfig.get();
		if (cfg.accentMode == StudioThemeConfig.AccentMode.SOLID) {
			g.fill(x, y, x + w, y + h, cfg.getAccentArgb(0.0f, alpha));
			return;
		}
		int segments = Math.min(32, Math.max(4, w / 6));
		for (int i = 0; i < segments; i++) {
			int x0 = x + (i * w) / segments;
			int x1 = x + ((i + 1) * w) / segments;
			float t = segments <= 1 ? 0.0f : i / (float) (segments - 1);
			g.fill(x0, y, x1, y + h, cfg.getAccentArgb(t, alpha));
		}
	}

	public static void drawAccentOutline(GuiGraphicsExtractor g, int x, int y, int w, int h, int alpha) {
		if (w < 2 || h < 2) return;
		StudioThemeConfig cfg = StudioThemeConfig.get();
		if (cfg.accentMode == StudioThemeConfig.AccentMode.SOLID) {
			g.outline(x, y, w, h, cfg.getAccentArgb(0.0f, alpha));
			return;
		}
		drawAccentBarHorizontal(g, x, y, w, 1, alpha);
		drawAccentBarHorizontal(g, x, y + h - 1, w, 1, alpha);
		g.fill(x, y + 1, x + 1, y + h - 1, cfg.getAccentArgb(0.0f, alpha));
		g.fill(x + w - 1, y + 1, x + w, y + h - 1, cfg.getAccentArgb(1.0f, alpha));
	}

	public static void drawSectionHeader(GuiGraphicsExtractor g, Font font, String title, int x, int y, int w) {
		switch (theme()) {
			case ROYAL_NAVY -> {
				g.text(font, "◆", x, y, borderBright(), false);
				g.text(font, title, x + 9, y, textPrimary(), false);
				int lineX = x + Math.min(w, font.width(title) + 15);
				g.horizontalLine(x, x + Math.min(w, font.width(title) + 11), y + 11, borderBright());
				if (lineX < x + w) {
					g.horizontalLine(lineX, x + w, y + 11, argb(120, palette().borderSubtle));
				}
			}
			case RETRO_FORGE -> {
				String formatted = "[ " + title + " ]";
				g.text(font, formatted, x, y, borderBright(), true);
				g.fill(x, y + 11, x + w, y + 12, argb(200, shadeRgb(palette().borderSubtle, 0.45f)));
				g.fill(x, y + 12, x + w, y + 13, argb(150, palette().borderBright));
			}
			case ARCADE_QUEST -> {
				String formatted = "// " + title;
				g.text(font, formatted, x, y, textPrimary(), false);
				drawAccentBarHorizontal(g, x, y + 11, Math.min(w, 64), 2, 235);
				if (w > 64) {
					g.fill(x + 64, y + 12, x + w, y + 13, argb(110, palette().borderSubtle));
				}
			}
			default -> {
				g.text(font, title, x, y, textPrimary(), false);
				drawAccentBarHorizontal(g, x, y + 11, Math.min(w, 42), 2, 220);
				g.fill(x + Math.min(w, 42), y + 12, x + w, y + 13, (borderSubtle() & 0x00FFFFFF) | 0x66000000);
			}
		}
	}

	public static void drawEmbeddedTooltip(GuiGraphicsExtractor g, Font font, List<Component> lines, int x, int y, int maxWidth, int maxHeight) {
		if (lines == null || lines.isEmpty()) return;
		List<FormattedCharSequence> wrapped = new ArrayList<>();
		for (int i = 0; i < lines.size(); i++) {
			List<FormattedCharSequence> split = font.split(lines.get(i), Math.max(40, maxWidth - 12));
			if (split.isEmpty()) {
				wrapped.add(FormattedCharSequence.EMPTY);
			} else {
				wrapped.addAll(split);
			}
		}

		int lineHeight = 10;
		int maxLines = Math.max(1, (maxHeight - 12) / lineHeight);
		boolean truncated = wrapped.size() > maxLines;
		int drawCount = Math.min(wrapped.size(), maxLines);

		int contentW = 0;
		for (int i = 0; i < drawCount; i++) {
			contentW = Math.max(contentW, font.width(wrapped.get(i)));
		}
		int boxW = Math.min(maxWidth, Math.max(60, contentW + 12));
		int boxH = drawCount * lineHeight + 10 + (truncated ? 10 : 0);

		int tipBg = argb(0xF4, palette().slotWellBg);
		int tipInner = theme() == StudioThemeConfig.UiTheme.DARK_STUDIO ? StudioThemeConfig.get().getAccentArgb(0.4f, 195) : argb(0xCC, palette().borderBright);
		int tipOuter = argb(0xCC, shadeRgb(palette().windowBg, 0.45f));

		StudioAnimFx.drawDropShadow(g, x, y, boxW, boxH, 3, 75);
		g.fillGradient(x, y, x + boxW, y + boxH, argb(0xF6, shadeRgb(palette().slotWellBg, 1.18f)), tipBg);
		g.outline(x + 1, y + 1, boxW - 2, boxH - 2, tipInner);
		g.outline(x, y, boxW, boxH, tipOuter);
		drawAccentBarHorizontal(g, x + 2, y + 1, Math.max(1, boxW - 4), 1, 220);

		int ty = y + 6;
		for (int i = 0; i < drawCount; i++) {
			g.text(font, wrapped.get(i), x + 6, ty, textPrimary(), true);
			ty += lineHeight;
		}
		if (truncated) {
			g.text(font, "... +" + (wrapped.size() - drawCount) + " more lines", x + 6, ty, textMuted(), false);
		}
	}
}
