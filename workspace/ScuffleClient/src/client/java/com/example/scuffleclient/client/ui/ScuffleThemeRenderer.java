package com.example.scuffleclient.client.ui;

import com.example.scuffleclient.client.config.ScuffleConfig;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class ScuffleThemeRenderer {
	public enum UiTheme {
		SKYGENS_BLEND("Skygens Blend"),
		ROYAL_NAVY("Royal Navy"),
		RETRO_FORGE("Retro Forge"),
		ARCADE_QUEST("Arcade Quest");

		public final String label;
		UiTheme(String label) { this.label = label; }

		public static UiTheme fromName(String raw) {
			if (raw == null) return SKYGENS_BLEND;
			for (UiTheme t : values()) {
				if (t.name().equalsIgnoreCase(raw) || t.label.equalsIgnoreCase(raw)) {
					return t;
				}
			}
			return switch (raw.toLowerCase()) {
				case "royal_navy", "royal" -> ROYAL_NAVY;
				case "retro_forge", "retro" -> RETRO_FORGE;
				case "arcade_quest", "arcade" -> ARCADE_QUEST;
				default -> SKYGENS_BLEND;
			};
		}
	}

	private ScuffleThemeRenderer() {}

	public static UiTheme theme() {
		return UiTheme.fromName(ScuffleConfig.get().uiTheme);
	}

	public static boolean animEnabled() {
		return ScuffleConfig.get().menuAnimations;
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

	public static int greenAccent() {
		return ScuffleConfig.get().accentArgb();
	}

	public static int purpleAccent() {
		return ScuffleConfig.get().secondaryArgb();
	}

	public static int windowBg() {
		return switch (theme()) {
			case ROYAL_NAVY -> 0xE80F1828;
			case RETRO_FORGE -> 0xEC1B191E;
			case ARCADE_QUEST -> 0xE80B0816;
			case SKYGENS_BLEND -> 0xEA0C0818;
		};
	}

	public static int panelBg() {
		return switch (theme()) {
			case ROYAL_NAVY -> 0xDF16243B;
			case RETRO_FORGE -> 0xDF28252B;
			case ARCADE_QUEST -> 0xDF130E24;
			case SKYGENS_BLEND -> 0xDF150F29;
		};
	}

	public static int borderSubtle() {
		return switch (theme()) {
			case ROYAL_NAVY -> 0xFF8A6B33;
			case RETRO_FORGE -> 0xFF6B5340;
			case ARCADE_QUEST -> 0xFF5B21B6;
			case SKYGENS_BLEND -> 0xFF4C1D95;
		};
	}

	public static int borderBright() {
		return switch (theme()) {
			case ROYAL_NAVY -> 0xFFE5B85C;
			case RETRO_FORGE -> 0xFFD99B52;
			case ARCADE_QUEST -> greenAccent();
			case SKYGENS_BLEND -> greenAccent();
		};
	}

	public static int buttonBg() {
		return switch (theme()) {
			case ROYAL_NAVY -> 0xEC1E3454;
			case RETRO_FORGE -> 0xEC322D36;
			case ARCADE_QUEST -> 0xEC1A1130;
			case SKYGENS_BLEND -> 0xEC1D1338;
		};
	}

	public static int buttonHoverBg() {
		return switch (theme()) {
			case ROYAL_NAVY -> 0xF52A4B78;
			case RETRO_FORGE -> 0xF5453E4A;
			case ARCADE_QUEST -> 0xF52A1B4D;
			case SKYGENS_BLEND -> 0xF52B1B54;
		};
	}

	public static int primaryButtonBg() {
		return switch (theme()) {
			case ROYAL_NAVY -> 0xF22D588A;
			case RETRO_FORGE -> 0xF22E6B3E;
			case ARCADE_QUEST, SKYGENS_BLEND -> argb(0xEE, shadeRgb(greenAccent(), 0.72f));
		};
	}

	public static int primaryHoverBg() {
		return switch (theme()) {
			case ROYAL_NAVY -> 0xFA3D73B0;
			case RETRO_FORGE -> 0xFA3B8A50;
			case ARCADE_QUEST, SKYGENS_BLEND -> argb(0xFA, greenAccent());
		};
	}

	public static int textPrimary() {
		return 0xFFF4F6FB;
	}

	public static int textSecondary() {
		return switch (theme()) {
			case ROYAL_NAVY -> 0xFFC5D2E8;
			case RETRO_FORGE -> 0xFFD4C9BA;
			case ARCADE_QUEST, SKYGENS_BLEND -> 0xFFD8B4FE;
		};
	}

	public static int textMuted() {
		return 0xFF8C86A3;
	}

	public static void drawBackdrop(GuiGraphicsExtractor g, int width, int height, boolean translucent) {
		int top = switch (theme()) {
			case ROYAL_NAVY -> translucent ? 0xA6080E18 : 0xFF080E18;
			case RETRO_FORGE -> translucent ? 0xA6121014 : 0xFF121014;
			case ARCADE_QUEST, SKYGENS_BLEND -> translucent ? 0xA607050F : 0xFF07050F;
		};
		int bot = switch (theme()) {
			case ROYAL_NAVY -> translucent ? 0xC8111D30 : 0xFF111D30;
			case RETRO_FORGE -> translucent ? 0xC81F1C22 : 0xFF1F1C22;
			case ARCADE_QUEST, SKYGENS_BLEND -> translucent ? 0xC8140C28 : 0xFF140C28;
		};
		g.fillGradient(0, 0, width, height, top, bot);
		if (theme() == UiTheme.ARCADE_QUEST) {
			drawCyberGrid(g, 0, 0, width, height);
		}
	}

	public static void drawWindowFrame(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		int bg = windowBg();
		int sub = borderSubtle();
		int bri = borderBright();
		switch (theme()) {
			case ROYAL_NAVY -> {
				g.fill(x, y, x + w, y + h, bg);
				g.outline(x, y, w, h, sub);
				g.horizontalLine(x + 1, x + w - 2, y + 1, bri);
				drawCornerFinials(g, x + 1, y + 1, w - 2, h - 2, bri, 0xFF080E18);
			}
			case RETRO_FORGE -> {
				g.fill(x, y, x + w, y + h, bg);
				int hi = argb(180, shadeRgb(bg, 1.55f));
				int sh = argb(220, shadeRgb(bg, 0.45f));
				g.outline(x, y, w, h, sh);
				g.horizontalLine(x + 1, x + w - 2, y + 1, hi);
				g.outline(x + 2, y + 2, w - 4, h - 4, sub);
			}
			case ARCADE_QUEST -> {
				g.fill(x, y, x + w, y + h, bg);
				drawGradientOutline(g, x, y, w, h, purpleAccent(), greenAccent());
			}
			case SKYGENS_BLEND -> {
				// Smooth, clean glassmorphic Skygens Purple & Green window
				g.fill(x, y, x + w, y + h, 0xEB0E0A1B);
				g.outline(x, y, w, h, argb(190, purpleAccent()));
				drawGradientBar(g, x + 1, y + 1, w - 2, 2, purpleAccent(), greenAccent());
			}
		}
	}

	public static void drawButtonFrame(
		GuiGraphicsExtractor g,
		int x,
		int y,
		int w,
		int h,
		boolean primary,
		boolean selected,
		boolean active,
		float hoverAnim,
		float pressAnim
	) {
		int base = primary ? primaryButtonBg() : buttonBg();
		int hover = primary ? primaryHoverBg() : buttonHoverBg();
		int fill = !active
			? argb(0x99, shadeRgb(buttonBg(), 0.65f))
			: lerpArgb(base, hover, selected ? Math.max(0.55f, hoverAnim) : hoverAnim);

		if (pressAnim > 0.1f && active) {
			fill = argb(0xFA, shadeRgb(fill, 0.84f));
		}
		g.fill(x, y, x + w, y + h, fill);

		int edge = !active
			? 0xFF3E3A52
			: (primary || selected
				? lerpArgb(purpleAccent(), greenAccent(), 0.5f + 0.5f * hoverAnim)
				: lerpArgb(borderSubtle(), borderBright(), hoverAnim));

		g.outline(x, y, w, h, edge);
		if (active && w >= 8 && h >= 8 && pressAnim <= 0.1f) {
			g.horizontalLine(x + 1, x + w - 2, y + 1, 0x22FFFFFF);
		}
	}

	public static void drawHoverSweep(GuiGraphicsExtractor g, int x, int y, int w, int h, float hoverAnim) {
		if (!animEnabled() || hoverAnim <= 0.05f || w < 12 || h < 6) return;
		double cycle = (System.currentTimeMillis() % 1300L) / 1300.0;
		int sweepX = x + 2 + (int) ((w - 12) * cycle);
		int sweepW = Math.min(10, (x + w - 2) - sweepX);
		if (sweepW > 0) {
			int alpha = Math.round(34 * hoverAnim);
			g.fill(sweepX, y + 1, sweepX + sweepW, y + h - 1, (alpha << 24) | 0xFFFFFF);
		}
	}

	public static void drawTogglePill(GuiGraphicsExtractor g, int px, int py, int pillW, int pillH, float knobAnim) {
		int offTrack = 0xFF140E24;
		g.fill(px, py, px + pillW, py + pillH, offTrack);
		if (knobAnim > 0.02f) {
			int fillW = Math.max(2, Math.round(pillW * knobAnim));
			drawGradientBar(g, px, py, fillW, pillH, purpleAccent(), greenAccent());
		}
		int border = lerpArgb(borderSubtle(), borderBright(), knobAnim);
		g.outline(px, py, pillW, pillH, border);
		int kx = px + 2 + Math.round((pillW - 10) * knobAnim);
		int knobCol = lerpArgb(0xFF94A3B8, 0xFFFFFFFF, knobAnim);
		g.fill(kx, py + 2, kx + 6, py + pillH - 2, knobCol);
	}

	public static void drawSectionHeader(GuiGraphicsExtractor g, Font font, String title, int x, int y, int w) {
		int accent = borderBright();
		g.text(font, "◆ " + title, x, y, textPrimary(), false);
		drawGradientBar(g, x, y + 11, Math.min(w, 80), 2, purpleAccent(), accent);
		if (w > 80) {
			g.horizontalLine(x + 80, x + w, y + 12, argb(120, borderSubtle()));
		}
	}

	private static void drawCyberGrid(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		if (w < 24 || h < 24) return;
		g.enableScissor(x, y, x + w, y + h);
		int step = 28;
		int gridCol = argb(20, purpleAccent());
		long scroll = animEnabled() ? (System.currentTimeMillis() / 85L) % step : 0;
		for (int gx = x + (int) scroll; gx < x + w; gx += step) {
			g.verticalLine(gx, y, y + h, gridCol);
		}
		for (int gy = y; gy < y + h; gy += step) {
			g.horizontalLine(x, x + w, gy, gridCol);
		}
		int scanCol = argb(16, 0x000000);
		for (int sy = y + 1; sy < y + h; sy += 4) {
			g.horizontalLine(x, x + w, sy, scanCol);
		}
		g.disableScissor();
	}

	private static void drawAmbientEffects(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		if (!animEnabled()) return;
		long now = System.currentTimeMillis();
		int[][] pts = {
			{x + 8, y + 6}, {x + w - 10, y + 6},
			{x + 8, y + h - 8}, {x + w - 10, y + h - 8}
		};
		int[] cols = {greenAccent(), purpleAccent(), purpleAccent(), greenAccent()};
		for (int i = 0; i < pts.length; i++) {
			double wave = 0.5 + 0.5 * Math.sin(now / 420.0 + i * 1.5);
			int a = (int) Math.round(70 + 185 * wave);
			g.fill(pts[i][0], pts[i][1], pts[i][0] + 2, pts[i][1] + 2, (a << 24) | (cols[i] & 0xFFFFFF));
		}
	}

	private static void drawCornerFinials(GuiGraphicsExtractor g, int x, int y, int w, int h, int hi, int sh) {
		if (w < 14 || h < 14) return;
		g.fill(x, y, x + 5, y + 2, hi);
		g.fill(x, y, x + 2, y + 5, hi);
		g.fill(x + 2, y + 2, x + 3, y + 3, sh);

		g.fill(x + w - 5, y, x + w, y + 2, hi);
		g.fill(x + w - 2, y, x + w, y + 5, hi);
		g.fill(x + w - 3, y + 2, x + w - 2, y + 3, sh);

		g.fill(x, y + h - 2, x + 5, y + h, hi);
		g.fill(x, y + h - 5, x + 2, y + h, hi);

		g.fill(x + w - 5, y + h - 2, x + w, y + h, hi);
		g.fill(x + w - 2, y + h - 5, x + w, y + h, hi);
	}

	private static void drawRivets(GuiGraphicsExtractor g, int x, int y, int w, int h, int hi, int sh) {
		if (w < 18 || h < 18) return;
		int[] rx = {x + 4, x + w - 6};
		int[] ry = {y + 4, y + h - 6};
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

	public static void drawGradientBar(GuiGraphicsExtractor g, int x, int y, int w, int h, int c1, int c2) {
		if (w <= 0 || h <= 0) return;
		int segs = Math.min(24, Math.max(4, w / 6));
		for (int i = 0; i < segs; i++) {
			int x0 = x + (i * w) / segs;
			int x1 = x + ((i + 1) * w) / segs;
			float t = segs <= 1 ? 0.0f : i / (float) (segs - 1);
			g.fill(x0, y, x1, y + h, lerpArgb(c1, c2, t));
		}
	}

	private static void drawGradientOutline(GuiGraphicsExtractor g, int x, int y, int w, int h, int c1, int c2) {
		drawGradientBar(g, x, y, w, 1, c1, c2);
		drawGradientBar(g, x, y + h - 1, w, 1, c2, c1);
		g.fill(x, y + 1, x + 1, y + h - 1, c1);
		g.fill(x + w - 1, y + 1, x + w, y + h - 1, c2);
	}
}
