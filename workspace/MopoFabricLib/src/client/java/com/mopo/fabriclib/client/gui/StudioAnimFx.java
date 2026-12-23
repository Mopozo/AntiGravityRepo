package com.mopo.fabriclib.client.gui;

import com.mopo.fabriclib.client.config.StudioThemeConfig;
import com.mopo.fabriclib.client.config.ThemePalette;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Pure static, zero-allocation GPU-friendly animation and visual FX primitives for Studio GUIs.
 * Only emits batched fill, fillGradient, outline, and line primitives with paired scissor guards.
 */
public final class StudioAnimFx {
	private StudioAnimFx() {
	}

	public static float animScale() {
		return StudioThemeConfig.get().effectiveAnimationLevel().intensity();
	}

	public static boolean enabled() {
		return StudioThemeConfig.get().effectiveAnimationLevel().enabled();
	}

	public static float easeOutCubic(float t) {
		float c = Math.clamp(t, 0.0f, 1.0f);
		float inv = 1.0f - c;
		return 1.0f - inv * inv * inv;
	}

	public static float easeOutExpo(float t) {
		float c = Math.clamp(t, 0.0f, 1.0f);
		return c >= 1.0f ? 1.0f : 1.0f - (float) Math.pow(2.0, -10.0 * c);
	}

	public static float easeOutBack(float t) {
		float c = Math.clamp(t, 0.0f, 1.0f);
		float c1 = 1.15f; // gentle AAA ~1.04x overshoot
		float c3 = c1 + 1.0f;
		float p = c - 1.0f;
		return 1.0f + c3 * p * p * p + c1 * p * p;
	}

	public static float smoothstep(float t) {
		float c = Math.clamp(t, 0.0f, 1.0f);
		return c * c * (3.0f - 2.0f * c);
	}

	public static float pulse01(double periodMs, double phase) {
		if (!enabled() || periodMs <= 0.0) {
			return 0.5f;
		}
		double rad = (System.currentTimeMillis() / periodMs) * (Math.PI * 2.0) + phase;
		return (float) (0.5 + 0.5 * Math.sin(rad));
	}

	/**
	 * Draws a stepped soft outer drop shadow beneath floating windows, cards, buttons, and menus.
	 */
	public static void drawDropShadow(GuiGraphicsExtractor g, int x, int y, int w, int h, int layers, int maxAlpha) {
		if (w <= 0 || h <= 0 || layers <= 0 || maxAlpha <= 0) {
			return;
		}
		int n = Math.min(layers, 6);
		for (int i = n; i >= 1; i--) {
			float frac = (float) (n - i + 1) / (float) (n + 1);
			int a = Math.clamp(Math.round(maxAlpha * frac * frac), 1, 200);
			int spread = i;
			int dropY = Math.max(1, (i + 1) / 2);
			g.fill(x - spread + 1, y - spread + 1 + dropY, x + w + spread - 1, y + h + spread - 1 + dropY, (a << 24));
		}
	}

	/**
	 * Draws a layered translucent outer glow halo tinted by an RGB color.
	 */
	public static void drawSoftGlow(GuiGraphicsExtractor g, int x, int y, int w, int h, int rgb, int alpha, int spread) {
		if (w <= 0 || h <= 0 || alpha <= 0 || spread <= 0) {
			return;
		}
		int cleanRgb = rgb & 0xFFFFFF;
		int layers = Math.min(spread, 4);
		for (int i = layers; i >= 1; i--) {
			float frac = (float) (layers - i + 1) / (float) (layers + 1);
			int a = Math.clamp(Math.round(alpha * frac * 0.72f), 1, 220);
			g.outline(x - i, y - i, w + i * 2, h + i * 2, (a << 24) | cleanRgb);
		}
	}

	/**
	 * Draws a smooth animated 2-color gradient perimeter running continuously clockwise around a rectangle.
	 */
	public static void drawFlowingGradientBorder(GuiGraphicsExtractor g, int x, int y, int w, int h, int alpha, float speedMul) {
		if (w < 2 || h < 2 || alpha <= 0) {
			return;
		}
		StudioThemeConfig cfg = StudioThemeConfig.get();
		int c1 = cfg.activePalette().accent1 & 0xFFFFFF;
		int c2 = cfg.activePalette().accent2 & 0xFFFFFF;
		float scale = animScale();
		double phase = (enabled() && speedMul > 0.0f)
				? ((System.currentTimeMillis() * speedMul * Math.max(0.45f, scale)) % 3600.0) / 3600.0
				: 0.0;

		int segH = Math.clamp(w / 12, 4, 12);
		int segV = Math.clamp(h / 10, 3, 6);
		int a = Math.clamp(alpha, 0, 255) << 24;

		// Top edge (left -> right)
		for (int i = 0; i < segH; i++) {
			int x0 = x + (i * w) / segH;
			int x1 = x + ((i + 1) * w) / segH;
			if (x1 > x0) {
				float pos = 0.25f * (i / (float) segH);
				int col = sampleWaveRgb(c1, c2, pos + (float) phase);
				g.fill(x0, y, x1, y + 1, a | col);
			}
		}
		// Right edge (top -> bottom)
		for (int i = 0; i < segV; i++) {
			int y0 = y + (i * h) / segV;
			int y1 = y + ((i + 1) * h) / segV;
			if (y1 > y0) {
				float pos = 0.25f + 0.25f * (i / (float) segV);
				int col = sampleWaveRgb(c1, c2, pos + (float) phase);
				g.fill(x + w - 1, y0, x + w, y1, a | col);
			}
		}
		// Bottom edge (right -> left)
		for (int i = 0; i < segH; i++) {
			int x1 = x + w - (i * w) / segH;
			int x0 = x + w - ((i + 1) * w) / segH;
			if (x1 > x0) {
				float pos = 0.50f + 0.25f * (i / (float) segH);
				int col = sampleWaveRgb(c1, c2, pos + (float) phase);
				g.fill(x0, y + h - 1, x1, y + h, a | col);
			}
		}
		// Left edge (bottom -> top)
		for (int i = 0; i < segV; i++) {
			int y1 = y + h - (i * h) / segV;
			int y0 = y + h - ((i + 1) * h) / segV;
			if (y1 > y0) {
				float pos = 0.75f + 0.25f * (i / (float) segV);
				int col = sampleWaveRgb(c1, c2, pos + (float) phase);
				g.fill(x, y0, x + 1, y1, a | col);
			}
		}
	}

	private static int sampleWaveRgb(int c1, int c2, float phase) {
		float wrapped = phase - (float) Math.floor(phase);
		float wave = Math.abs(wrapped * 2.0f - 1.0f);
		return StudioThemeConfig.lerpRgb(c1, c2, smoothstep(wave));
	}

	/**
	 * Expanding layered click ripple centered at (relX, relY) inside the rectangle.
	 */
	public static void drawClickRipple(GuiGraphicsExtractor g, int x, int y, int w, int h,
	                                   float relX, float relY, float rippleT, int colorRgb) {
		if (!enabled() || rippleT <= 0.0f || rippleT >= 1.0f || w < 6 || h < 4) {
			return;
		}
		float eased = easeOutCubic(rippleT);
		float cx = x + Math.clamp(relX, 0.0f, 1.0f) * w;
		float cy = y + Math.clamp(relY, 0.0f, 1.0f) * h;
		float maxR = Math.max(w, h) * 0.95f;
		float rx = Math.max(2.0f, eased * maxR);
		float ry = Math.max(2.0f, eased * maxR * 0.72f);

		int fade = Math.round((1.0f - rippleT) * 78.0f * Math.min(1.25f, animScale()));
		if (fade <= 1) {
			return;
		}
		int rgb = colorRgb & 0xFFFFFF;

		g.enableScissor(x, y, x + w, y + h);
		int x0 = Math.round(cx - rx);
		int y0 = Math.round(cy - ry);
		int x1 = Math.round(cx + rx);
		int y1 = Math.round(cy + ry);
		g.fill(x0, y0, x1, y1, (fade << 24) | rgb);

		int innerFade = Math.min(115, fade + 24);
		int irx = Math.round(rx * 0.58f);
		int iry = Math.round(ry * 0.58f);
		if (irx > 1 && iry > 1) {
			g.fill(Math.round(cx - irx), Math.round(cy - iry), Math.round(cx + irx), Math.round(cy + iry), (innerFade << 24) | 0xFFFFFF);
		}
		g.disableScissor();
	}

	/**
	 * Crisp multi-strip diagonal glass sheen sweeping smoothly across a rectangle.
	 */
	public static void drawDiagonalSheen(GuiGraphicsExtractor g, int x, int y, int w, int h, float intensity, long periodMs) {
		if (!enabled() || intensity <= 0.03f || w < 14 || h < 6 || periodMs <= 0L) {
			return;
		}
		float scale = Math.min(1.35f, animScale());
		double raw = (System.currentTimeMillis() % periodMs) / (double) periodMs;
		// Travel quickly across, then pause subtly before next sweep
		if (raw > 0.72) {
			return;
		}
		float prog = (float) (raw / 0.72);
		int sheenSpan = Math.min(28, Math.max(14, w / 3));
		int centerX = x - sheenSpan + Math.round((w + sheenSpan * 2) * prog);
		int slant = Math.min(14, Math.max(4, h / 2));

		g.enableScissor(x + 1, y + 1, x + w - 1, y + h - 1);
		int strips = 4;
		for (int s = 0; s < strips; s++) {
			float st = (s + 0.5f) / strips;
			int sy0 = y + (s * h) / strips;
			int sy1 = y + ((s + 1) * h) / strips;
			int ox = Math.round((0.5f - st) * slant);
			int cx = centerX + ox;

			int softA = Math.clamp(Math.round(20 * intensity * scale), 1, 90);
			int coreA = Math.clamp(Math.round(38 * intensity * scale), 1, 130);
			g.fill(cx - 9, sy0, cx + 9, sy1, (softA << 24) | 0xFFFFFF);
			g.fill(cx - 3, sy0, cx + 3, sy1, (coreA << 24) | 0xFFFFFF);
		}
		g.disableScissor();
	}

	/**
	 * Atmospheric vertical vignette backdrop with subtle accent corner glow wash.
	 * Intentionally does NOT call g.blurBeforeThisStratum() because Screen.extractBackground already blurs once.
	 */
	public static void drawScreenBackdrop(GuiGraphicsExtractor g, int screenW, int screenH, float openT) {
		float t = Math.clamp(openT, 0.0f, 1.0f);
		int topA = Math.round(0x88 * t);
		int botA = Math.round(0xBC * t);
		g.fillGradient(0, 0, screenW, screenH, (topA << 24) | 0x05070D, (botA << 24) | 0x070912);

		if (t > 0.1f) {
			StudioThemeConfig cfg = StudioThemeConfig.get();
			int c1 = cfg.activePalette().accent1 & 0xFFFFFF;
			int c2 = cfg.activePalette().accent2 & 0xFFFFFF;
			int glowA = Math.round(0x16 * t * Math.min(1.3f, Math.max(0.45f, animScale())));
			if (glowA > 0) {
				g.fillGradient(0, 0, screenW, Math.max(1, screenH / 2), (glowA << 24) | c1, 0x00000000);
				g.fillGradient(0, screenH / 2, screenW, screenH, 0x00000000, (glowA << 24) | c2);
			}
		}
	}

	/**
	 * Clipped ambient aurora washes and theme-specific floating particles inside a Studio window.
	 */
	public static void drawAmbientBackdrop(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		float scale = animScale();
		if (scale <= 0.01f || w < 40 || h < 40) {
			return;
		}
		ThemePalette p = StudioThemeConfig.get().activePalette();
		StudioThemeConfig.UiTheme theme = StudioThemeConfig.get().uiTheme == null
				? StudioThemeConfig.UiTheme.DARK_STUDIO : StudioThemeConfig.get().uiTheme;

		int ix = x + 2;
		int iy = y + 2;
		int iw = w - 4;
		int ih = h - 4;

		g.enableScissor(ix, iy, ix + iw, iy + ih);

		// Subtle breathing top/bottom aurora washes (SUBTLE+)
		float breath1 = pulse01(5200.0, 0.0);
		float breath2 = pulse01(6400.0, 2.1);
		int auroraA1 = Math.clamp(Math.round((10 + 9 * breath1) * Math.min(1.35f, scale)), 2, 34);
		int auroraA2 = Math.clamp(Math.round((9 + 8 * breath2) * Math.min(1.35f, scale)), 2, 32);
		g.fillGradient(ix, iy, ix + iw, iy + ih / 3, (auroraA1 << 24) | (p.accent1 & 0xFFFFFF), 0x00000000);
		g.fillGradient(ix, iy + (ih * 2) / 3, ix + iw, iy + ih, 0x00000000, (auroraA2 << 24) | (p.accent2 & 0xFFFFFF));

		// Theme-specific floating ambient particles (FULL+)
		if (scale >= 0.99f) {
			long now = System.currentTimeMillis();
			boolean overdrive = scale > 1.2f;
			int count = overdrive ? 24 : 16;

			switch (theme) {
				case DARK_STUDIO -> {
					for (int i = 0; i < count; i++) {
						float seedX = fract(i * 0.6180339f);
						float seedY = fract(i * 0.3819660f + 0.13f);
						float speed = 0.012f + (i % 4) * 0.0045f;
						float pyNorm = fract(seedY - (now * 0.001f * speed));
						float sway = (float) Math.sin(now / (1400.0 + i * 110.0) + i * 1.9) * 10.0f;
						int px = ix + Math.round(seedX * iw + sway);
						int py = iy + Math.round(pyNorm * ih);
						float fadeEdge = Math.min(1.0f, Math.min(pyNorm * 4.0f, (1.0f - pyNorm) * 4.0f));
						int col = (i % 2 == 0) ? p.accent1 : p.accent2;
						int haloA = Math.round(22 * fadeEdge * Math.min(1.25f, scale));
						int coreA = Math.round(68 * fadeEdge * Math.min(1.25f, scale));
						if (coreA > 3) {
							g.fill(px - 1, py - 1, px + 3, py + 3, (haloA << 24) | (col & 0xFFFFFF));
							g.fill(px, py, px + 2, py + 2, (coreA << 24) | StudioThemeConfig.lerpRgb(col, 0xFFFFFF, 0.45f));
						}
					}
				}
				case ROYAL_NAVY -> {
					int gold = p.borderBright & 0xFFFFFF;
					for (int i = 0; i < count; i++) {
						float seedX = fract(i * 0.7548776f);
						float seedY = fract(i * 0.5698402f);
						float speed = 0.009f + (i % 3) * 0.0035f;
						float pyNorm = fract(seedY - (now * 0.001f * speed));
						float sway = (float) Math.sin(now / (1600.0 + i * 95.0) + i) * 7.0f;
						int px = ix + Math.round(seedX * iw + sway);
						int py = iy + Math.round(pyNorm * ih);
						float twinkle = 0.45f + 0.55f * pulse01(900.0 + i * 80.0, i * 1.1);
						int a = Math.round(78 * twinkle);
						g.fill(px - 1, py - 1, px + 2, py + 2, ((a / 3) << 24) | gold);
						g.fill(px, py, px + 1, py + 1, (a << 24) | 0xFFF4CE);
					}
					// Pulsing gilded corner diamond glints
					int glintA = Math.round(95 + 135 * pulse01(1300.0, 0.0));
					int gc = (glintA << 24) | gold;
					g.fill(x + 2, y + 2, x + 4, y + 4, gc);
					g.fill(x + w - 4, y + 2, x + w - 2, y + 4, gc);
				}
				case RETRO_FORGE -> {
					// Warm bottom hearth glow
					int hearthA = Math.round(14 + 10 * pulse01(2400.0, 0.7));
					g.fillGradient(ix, iy + ih - ih / 3, ix + iw, iy + ih, 0x00000000, (hearthA << 24) | 0xE5722A);
					for (int i = 0; i < count; i++) {
						float seedX = fract(i * 0.4655712f);
						float seedY = fract(i * 0.6823278f);
						float speed = 0.022f + (i % 4) * 0.009f;
						float pyNorm = fract(seedY - (now * 0.001f * speed));
						float sway = (float) Math.sin(now / (750.0 + i * 60.0) + i * 2.3) * 8.0f;
						int px = ix + Math.round(seedX * iw + sway);
						int py = iy + Math.round(pyNorm * ih);
						float life = Math.min(1.0f, pyNorm * 2.2f);
						int col = StudioThemeConfig.lerpRgb(0xFF4B1F, 0xFFD266, pyNorm);
						int a = Math.round(108 * life);
						if (a > 6) {
							g.fill(px - 1, py - 1, px + 2, py + 2, ((a / 4) << 24) | col);
							g.fill(px, py, px + 1, py + 1, (a << 24) | col);
						}
					}
				}
				case ARCADE_QUEST -> {
					// Traveling neon laser scan bar
					double scanProg = (now % 3400L) / 3400.0;
					int scanY = iy + (int) Math.round(ih * scanProg);
					int scanA = Math.round(28 * Math.min(1.3f, scale));
					g.fill(ix, scanY - 1, ix + iw, scanY + 2, (scanA << 24) | (p.accent1 & 0xFFFFFF));
					g.horizontalLine(ix, ix + iw - 1, scanY, (Math.min(130, scanA * 3) << 24) | 0xFFFFFF);

					// Multi-color pulsing pixel stars
					int[] cols = {p.accent1, p.borderBright, p.accent2, p.successColor, p.dangerColor};
					for (int i = 0; i < count; i++) {
						float seedX = fract(i * 0.6180339f + 0.07f);
						float seedY = fract(i * 0.2718281f + 0.19f);
						int px = ix + Math.round(seedX * (iw - 6) + 3);
						int py = iy + Math.round(seedY * (ih - 6) + 3);
						float wave = pulse01(780.0 + (i % 5) * 140.0, i * 1.4);
						int a = Math.round(45 + 165 * wave);
						int c = cols[i % cols.length] & 0xFFFFFF;
						g.fill(px, py, px + 2, py + 2, (a << 24) | c);
					}
				}
			}
		}

		g.disableScissor();
	}

	/**
	 * Renders a sleek animated status footer bar with a pulsing status indicator dot,
	 * entrance shimmer on new messages, and a 6-second accent decay progress line.
	 */
	public static void drawAnimatedFooterBar(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h,
	                                         String message, boolean error, long statusTimestampMs) {
		long now = System.currentTimeMillis();
		long age = statusTimestampMs > 0L ? Math.max(0L, now - statusTimestampMs) : 10000L;

		g.fill(x, y, x + w, y + h, StudioThemeRenderer.footerBg());
		g.horizontalLine(x, x + w - 1, y, StudioThemeRenderer.borderSubtle());

		int statusRgb = error ? StudioThemeRenderer.palette().dangerColor
				: (age <= 6000L ? StudioThemeRenderer.palette().successColor : StudioThemeRenderer.palette().accent1);

		// 6-second decay progress line along top edge
		if (age < 6000L && w > 8) {
			float rem = 1.0f - (age / 6000.0f);
			int barW = Math.round(w * rem);
			if (barW > 0) {
				if (error) {
					g.fill(x, y, x + barW, y + 1, StudioThemeRenderer.argb(210, statusRgb));
				} else {
					StudioThemeRenderer.drawAccentBarHorizontal(g, x, y, barW, 1, 215);
				}
			}
		}

		// Left-to-right entrance shimmer on fresh status message (< 500ms)
		if (enabled() && age < 500L && w > 24) {
			float shimT = easeOutCubic(age / 500.0f);
			int shimX = x + Math.round(w * shimT) - 24;
			int shimA = Math.round((1.0f - shimT) * 52.0f);
			g.enableScissor(x, y + 1, x + w, y + h);
			g.fill(shimX, y + 1, shimX + 48, y + h, (shimA << 24) | (statusRgb & 0xFFFFFF));
			g.disableScissor();
		}

		// Pulsing status indicator dot
		float dotPulse = pulse01(age < 6000L ? 900.0 : 2600.0, 0.0);
		int dotX = x + 8;
		int dotY = y + (h - 4) / 2;
		int haloA = Math.round((35 + 55 * dotPulse) * (age < 6000L ? 1.0f : 0.45f));
		g.fill(dotX - 1, dotY - 1, dotX + 5, dotY + 5, (haloA << 24) | (statusRgb & 0xFFFFFF));
		g.fill(dotX, dotY, dotX + 4, dotY + 4, StudioThemeRenderer.argb(255, statusRgb));

		int msgColor = error ? StudioThemeRenderer.dangerColor()
				: (age <= 6000L ? StudioThemeRenderer.successColor() : StudioThemeRenderer.textSecondary());
		String safeMsg = message == null ? "" : message;
		g.text(font, font.plainSubstrByWidth(safeMsg, Math.max(20, w - 26)), x + 17, y + Math.max(2, (h - font.lineHeight) / 2 + 1), msgColor, false);
	}

	/**
	 * Draws a holographic recessed showcase pedestal behind the Live Preview item, complete with
	 * breathing aura halo, glowing floor platform, orbiting sparkles, and mutate/apply shockwave rings.
	 */
	public static void drawItemShowcasePedestal(GuiGraphicsExtractor g, int sx, int sy, int size,
	                                            int auraRgb, float hoverT, long mutatePulseMs, long successBurstMs) {
		if (size < 16) {
			return;
		}
		long now = System.currentTimeMillis();
		float scale = animScale();
		int cleanAura = auraRgb & 0xFFFFFF;
		int cx = sx + size / 2;
		int cy = sy + size / 2;

		// Soft outer aura halo behind the showcase chamber
		int outerGlowA = Math.round((24 + 28 * hoverT + 14 * pulse01(2400.0, 0.4)) * Math.min(1.25f, Math.max(0.35f, scale)));
		drawSoftGlow(g, sx, sy, size, size, cleanAura, outerGlowA, 2);

		// Recessed pedestal chamber
		StudioThemeRenderer.drawSlotWell(g, sx, sy, size, size, hoverT > 0.1f);
		g.enableScissor(sx + 1, sy + 1, sx + size - 1, sy + size - 1);

		// Vertical chamber lighting gradient
		int topGlow = (Math.round(18 + 16 * hoverT) << 24) | cleanAura;
		int botGlow = (Math.round(34 + 22 * hoverT) << 24) | cleanAura;
		g.fillGradient(sx + 1, sy + 1, sx + size - 1, cy, topGlow, 0x00000000);
		g.fillGradient(sx + 1, cy, sx + size - 1, sy + size - 1, 0x00000000, botGlow);

		// Breathing centered radial-feel aura plates behind the item
		float breath = pulse01(2000.0, 0.0);
		int rOuter = Math.round(size * (0.34f + 0.04f * breath + 0.03f * hoverT));
		int rInner = Math.round(rOuter * 0.62f);
		int auraA = Math.round((20 + 18 * breath + 18 * hoverT) * Math.min(1.3f, Math.max(0.4f, scale)));
		g.fill(cx - rOuter, cy - rOuter, cx + rOuter, cy + rOuter, (auraA << 24) | cleanAura);
		g.fill(cx - rInner, cy - rInner, cx + rInner, cy + rInner, ((Math.min(110, auraA * 2)) << 24) | StudioThemeConfig.lerpRgb(cleanAura, 0xFFFFFF, 0.35f));

		// Glowing floor ellipse platform
		int platY = sy + size - 7;
		int platW = Math.round(size * 0.62f);
		g.fill(cx - platW / 2, platY, cx + platW / 2, platY + 3, (Math.round(52 + 30 * hoverT) << 24) | cleanAura);
		g.fill(cx - platW / 3, platY + 1, cx + platW / 3, platY + 2, (Math.round(115 + 45 * breath) << 24) | 0xFFFFFF);

		// Subtle corner glass ticks
		int tickA = Math.round(110 + 90 * hoverT);
		int tickCol = (tickA << 24) | cleanAura;
		g.horizontalLine(sx + 2, sx + 7, sy + 2, tickCol);
		g.verticalLine(sx + 2, sy + 2, sy + 7, tickCol);
		g.horizontalLine(sx + size - 8, sx + size - 3, sy + 2, tickCol);
		g.verticalLine(sx + size - 3, sy + 2, sy + 7, tickCol);

		// Orbiting micro-sparkles (FULL+)
		if (scale >= 0.99f) {
			int orbCount = scale > 1.2f ? 10 : 6;
			double baseAng = (now / 2600.0) * (Math.PI * 2.0);
			float rx = size * 0.39f;
			float ry = size * 0.24f;
			for (int i = 0; i < orbCount; i++) {
				double ang = baseAng + (i * Math.PI * 2.0) / orbCount;
				int ox = cx + (int) Math.round(Math.cos(ang) * rx);
				int oy = cy + 3 + (int) Math.round(Math.sin(ang) * ry);
				float depth = (float) (0.5 + 0.5 * Math.sin(ang));
				int oa = Math.round((55 + 145 * depth) * Math.min(1.2f, scale));
				int sparkCol = (i % 2 == 0) ? 0xFFFFFF : StudioThemeConfig.lerpRgb(cleanAura, 0xFFFFFF, 0.4f);
				g.fill(ox, oy, ox + (depth > 0.65f ? 2 : 1), oy + (depth > 0.65f ? 2 : 1), (oa << 24) | sparkCol);
			}
		}

		// Expanding mutate shockwave ring (< 420ms)
		if (enabled() && mutatePulseMs > 0L) {
			long mAge = now - mutatePulseMs;
			if (mAge >= 0L && mAge < 420L) {
				float mt = easeOutCubic(mAge / 420.0f);
				int rr = Math.max(4, Math.round(size * 0.58f * mt));
				int ra = Math.round((1.0f - mt) * 200.0f);
				g.outline(cx - rr, cy - rr, rr * 2, rr * 2, (ra << 24) | cleanAura);
			}
		}

		// Emerald celebratory ring on Apply success (< 550ms)
		if (enabled() && successBurstMs > 0L) {
			long sAge = now - successBurstMs;
			if (sAge >= 0L && sAge < 550L) {
				float st = easeOutCubic(sAge / 550.0f);
				int rr = Math.max(4, Math.round(size * 0.64f * st));
				int ra = Math.round((1.0f - st) * 225.0f);
				int okRgb = StudioThemeRenderer.palette().successColor & 0xFFFFFF;
				g.outline(cx - rr, cy - rr, rr * 2, rr * 2, (ra << 24) | okRgb);
				if (st < 0.7f) {
					int fillA = Math.round((0.7f - st) * 58.0f);
					g.fill(sx + 1, sy + 1, sx + size - 1, sy + size - 1, (fillA << 24) | okRgb);
				}
			}
		}

		g.disableScissor();
	}

	private static float fract(float v) {
		return v - (float) Math.floor(v);
	}
}
