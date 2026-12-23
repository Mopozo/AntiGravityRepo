package com.mopo.fabriclib.client.gui.widget;

import com.mopo.fabriclib.MopoFabricLib;
import com.mopo.fabriclib.client.config.StudioThemeConfig;
import com.mopo.fabriclib.client.gui.ScreenColorSampler;
import com.mopo.fabriclib.client.gui.StudioThemeRenderer;
import com.mopo.fabriclib.client.gui.StudioViewport;
import com.mopo.fabriclib.client.text.GradientEngine;
import com.mopo.fabriclib.client.util.ItemColorExtractor;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.util.Collection;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

public class StudioColorPicker extends AbstractWidget {
	public enum Mode {
		WHEEL("Wheel"),
		CHART("Chart"),
		BOX("Box"),
		HSB("HSB"),
		DROPPER("Pick");

		final String label;

		Mode(String label) {
			this.label = label;
		}
	}

	private static final int MODE_BAR_H = 13;
	private static final int MODE_GAP = 2;
	private static final int CHART_COLS = 12;
	private static final int CHART_ROWS = 7;
	private static final int[][] CHART_COLORS = buildChartColors();

	private static Mode preferredMode = Mode.WHEEL;

	// GPU-cached DynamicTextures so Wheel/Box/HSB/Hue/Value render in 1-3 blit quads instead of ~2,000 g.fill() calls/frame
	private static final int WHEEL_TEX_SIZE = 128;
	private static final int SV_TEX_SIZE = 64;
	private static final int BAR_TEX_H = 64;
	private static final int HSB_BAR_TEX_W = 64;

	private static final Identifier WHEEL_TEX_ID = Identifier.fromNamespaceAndPath(MopoFabricLib.MOD_ID, "studio_picker_wheel");
	private static final Identifier VAL_BAR_TEX_ID = Identifier.fromNamespaceAndPath(MopoFabricLib.MOD_ID, "studio_picker_val_bar");
	private static final Identifier SV_BOX_TEX_ID = Identifier.fromNamespaceAndPath(MopoFabricLib.MOD_ID, "studio_picker_sv_box");
	private static final Identifier HUE_BAR_TEX_ID = Identifier.fromNamespaceAndPath(MopoFabricLib.MOD_ID, "studio_picker_hue_bar");
	private static final Identifier HSB_HUE_TEX_ID = Identifier.fromNamespaceAndPath(MopoFabricLib.MOD_ID, "studio_picker_hsb_hue");
	private static final Identifier HSB_SAT_TEX_ID = Identifier.fromNamespaceAndPath(MopoFabricLib.MOD_ID, "studio_picker_hsb_sat");
	private static final Identifier HSB_BRI_TEX_ID = Identifier.fromNamespaceAndPath(MopoFabricLib.MOD_ID, "studio_picker_hsb_bri");

	private static DynamicTexture wheelTexture;
	private static int cachedWheelValBucket = -1;

	private static DynamicTexture valBarTexture;
	private static int cachedValBarKey = -1;

	private static DynamicTexture svBoxTexture;
	private static int cachedSvHueBucket = -1;

	private static DynamicTexture hueBarTexture;

	private static DynamicTexture hsbHueTexture;
	private static DynamicTexture hsbSatTexture;
	private static int cachedHsbSatKey = -1;
	private static DynamicTexture hsbBriTexture;
	private static int cachedHsbBriKey = -1;

	private float hue;
	private float sat;
	private float val;
	private int rgb;
	private final Consumer<Integer> onColorChanged;
	private Runnable onCommit;
	private Supplier<List<ItemColorExtractor.ExtractedColor>> itemColorSupplier;
	private List<ItemColorExtractor.ExtractedColor> cachedDropperColors = List.of();
	private long cachedDropperTimeMs = 0L;

	private int dragTarget = 0; // 0 = none, 1 = primary area (wheel/chart/SV), 2 = side bar (val/hue)

	public StudioColorPicker(int x, int y, int width, int height, int initialRgb, Consumer<Integer> onColorChanged) {
		super(x, y, width, height, Component.literal("Color Picker"));
		this.onColorChanged = onColorChanged;
		loadPreferredModeFromConfig();
		setRgb(initialRgb, false);
	}

	private static void loadPreferredModeFromConfig() {
		String saved = StudioThemeConfig.get().colorPickerMode;
		if (saved == null) return;
		for (Mode m : Mode.values()) {
			if (m.name().equalsIgnoreCase(saved)) {
				preferredMode = m;
				return;
			}
		}
	}

	public StudioColorPicker setOnCommit(Runnable onCommit) {
		this.onCommit = onCommit;
		return this;
	}

	public StudioColorPicker setItemColorSupplier(Supplier<List<ItemColorExtractor.ExtractedColor>> supplier) {
		this.itemColorSupplier = supplier;
		return this;
	}

	public StudioColorPicker setItemStackSupplier(Supplier<ItemStack> stackSupplier) {
		if (stackSupplier == null) {
			this.itemColorSupplier = null;
		} else {
			this.itemColorSupplier = () -> ItemColorExtractor.extractColors(stackSupplier.get());
		}
		return this;
	}

	public StudioColorPicker setItemStacksSupplier(Supplier<Collection<ItemStack>> stacksSupplier) {
		if (stacksSupplier == null) {
			this.itemColorSupplier = null;
		} else {
			this.itemColorSupplier = () -> ItemColorExtractor.extractColors(stacksSupplier.get());
		}
		return this;
	}

	public static Mode getPreferredMode() {
		loadPreferredModeFromConfig();
		return preferredMode;
	}

	public static void setPreferredMode(Mode mode) {
		if (mode != null && preferredMode != mode) {
			preferredMode = mode;
			StudioThemeConfig.get().colorPickerMode = mode.name();
			StudioThemeConfig.save();
		}
	}

	public int getRgb() {
		return rgb;
	}

	public void setRgb(int newRgb, boolean notify) {
		this.rgb = newRgb & 0xFFFFFF;
		float[] hsb = GradientEngine.rgbToHsb(this.rgb);
		this.hue = hsb[0];
		this.sat = hsb[1];
		this.val = hsb[2];
		if (notify && onColorChanged != null) {
			onColorChanged.accept(this.rgb);
		}
	}

	private void recomputeRgb() {
		this.rgb = GradientEngine.hsbToRgb(hue, sat, val);
		if (onColorChanged != null) {
			onColorChanged.accept(this.rgb);
		}
	}

	private static int[][] buildChartColors() {
		int[][] grid = new int[CHART_ROWS][CHART_COLS];
		// Row 0: Neutrals, grayscale ramp, and skin/leather browns
		grid[0] = new int[]{
				0xFFFFFF, 0xE2E8F0, 0xCBD5E1, 0x94A3B8, 0x64748B, 0x475569,
				0x334155, 0x1E293B, 0x000000, 0xFFE0BD, 0xC68642, 0x6F4222
		};
		// Row 1: Minecraft / Studio vivid accents
		grid[1] = new int[]{
				0xFF3B30, 0xFF5555, 0xFF9500, 0xFFAA00, 0xFFD166, 0xFFFF55,
				0x55FF55, 0x34C759, 0x00C7BE, 0x55FFFF, 0x5B8CFF, 0xC05BFF
		};
		// Rows 2..6: 12 hues x 5 lightness/saturation levels
		float[] sats = {0.36f, 0.65f, 0.94f, 0.95f, 0.95f};
		float[] vals = {1.00f, 0.98f, 0.96f, 0.72f, 0.44f};
		for (int r = 0; r < 5; r++) {
			for (int c = 0; c < CHART_COLS; c++) {
				float h = c / (float) CHART_COLS;
				grid[r + 2][c] = GradientEngine.hsbToRgb(h, sats[r], vals[r]);
			}
		}
		return grid;
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		int x = getX();
		int y = getY();
		int w = getWidth();
		int h = getHeight();

		renderModeBar(g, x, y, w, mouseX, mouseY);

		int cy = y + MODE_BAR_H + MODE_GAP;
		int ch = Math.max(20, h - MODE_BAR_H - MODE_GAP);

		switch (preferredMode) {
			case WHEEL -> renderWheelMode(g, x, cy, w, ch);
			case CHART -> renderChartMode(g, x, cy, w, ch, mouseX, mouseY);
			case BOX -> renderBoxMode(g, x, cy, w, ch);
			case HSB -> renderHsbMode(g, x, cy, w, ch);
			case DROPPER -> renderDropperMode(g, x, cy, w, ch, mouseX, mouseY);
		}
	}

	private void renderModeBar(GuiGraphicsExtractor g, int x, int y, int w, int mouseX, int mouseY) {
		Font font = Minecraft.getInstance().font;
		Mode[] modes = Mode.values();
		int gap = 2;
		int tabW = Math.max(18, (w - gap * (modes.length - 1)) / modes.length);
		for (int i = 0; i < modes.length; i++) {
			Mode m = modes[i];
			int tx = x + i * (tabW + gap);
			int tw = (i == modes.length - 1) ? Math.max(tabW, (x + w) - tx) : tabW;
			boolean sel = preferredMode == m;
			boolean hov = mouseX >= tx && mouseX < tx + tw && mouseY >= y && mouseY < y + MODE_BAR_H;
			int bg = sel ? StudioThemeRenderer.buttonSelectedBg() : (hov ? StudioThemeRenderer.hoverGlow() : StudioThemeRenderer.buttonBg());
			g.fill(tx, y, tx + tw, y + MODE_BAR_H, bg);
			if (sel) {
				StudioThemeRenderer.drawAccentOutline(g, tx, y, tw, MODE_BAR_H, 235);
			} else {
				g.outline(tx, y, tw, MODE_BAR_H, hov ? StudioThemeRenderer.borderBright() : StudioThemeRenderer.borderSubtle());
			}
			String lbl = m.label;
			int lw = font.width(lbl);
			int maxTxtW = Math.max(8, tw - 4);
			if (lw > maxTxtW) {
				float sc = Math.max(0.62f, maxTxtW / (float) lw);
				g.pose().pushMatrix();
				g.pose().translate(tx + tw / 2.0f, y + (MODE_BAR_H - font.lineHeight * sc) / 2.0f + 0.5f);
				g.pose().scale(sc, sc);
				g.centeredText(font, Component.literal(lbl), 0, 0, sel ? StudioThemeRenderer.textPrimary() : StudioThemeRenderer.textSecondary());
				g.pose().popMatrix();
			} else {
				g.centeredText(font, Component.literal(lbl), tx + tw / 2, y + (MODE_BAR_H - font.lineHeight) / 2 + 1,
						sel ? StudioThemeRenderer.textPrimary() : StudioThemeRenderer.textSecondary());
			}
		}
	}

	private static void ensureWheelTexture(Minecraft mc, float val) {
		int bucket = Math.clamp(Math.round(val * 255.0f), 0, 255);
		if (wheelTexture == null) {
			wheelTexture = new DynamicTexture("mopo_picker_wheel", WHEEL_TEX_SIZE, WHEEL_TEX_SIZE, true);
			mc.getTextureManager().register(WHEEL_TEX_ID, wheelTexture);
			cachedWheelValBucket = -1;
		}
		if (cachedWheelValBucket == bucket) return;
		cachedWheelValBucket = bucket;
		NativeImage img = wheelTexture.getPixels();
		if (img == null) return;
		float wheelVal = 0.25f + 0.75f * (bucket / 255.0f);
		float half = (WHEEL_TEX_SIZE - 1) * 0.5f;
		float rad = half - 1.0f;
		for (int py = 0; py < WHEEL_TEX_SIZE; py++) {
			double dy = py - half;
			for (int px = 0; px < WHEEL_TEX_SIZE; px++) {
				double dx = px - half;
				double dist = Math.sqrt(dx * dx + dy * dy);
				if (dist <= rad + 0.75) {
					float s = (float) Math.min(1.0, dist / Math.max(1.0, rad));
					double angle = Math.atan2(dy, dx);
					float hRatio = (float) ((angle / (2.0 * Math.PI) + 1.0) % 1.0);
					int cellRgb = GradientEngine.hsbToRgb(hRatio, s, wheelVal);
					int alpha = dist <= rad - 0.5 ? 255 : Math.clamp((int) Math.round((rad + 0.75 - dist) / 1.25 * 255.0), 0, 255);
					img.setPixel(px, py, (alpha << 24) | cellRgb);
				} else {
					img.setPixel(px, py, 0x00000000);
				}
			}
		}
		wheelTexture.upload();
	}

	private static void ensureValBarTexture(Minecraft mc, float hue, float sat) {
		int hBucket = Math.clamp(Math.round(hue * 360.0f), 0, 360);
		int sBucket = Math.clamp(Math.round(sat * 100.0f), 0, 100);
		int key = (hBucket << 8) | sBucket;
		if (valBarTexture == null) {
			valBarTexture = new DynamicTexture("mopo_picker_val_bar", 1, BAR_TEX_H, true);
			mc.getTextureManager().register(VAL_BAR_TEX_ID, valBarTexture);
			cachedValBarKey = -1;
		}
		if (cachedValBarKey == key) return;
		cachedValBarKey = key;
		NativeImage img = valBarTexture.getPixels();
		if (img == null) return;
		for (int vy = 0; vy < BAR_TEX_H; vy++) {
			float vRatio = 1.0f - (vy / (float) (BAR_TEX_H - 1));
			int vRgb = GradientEngine.hsbToRgb(hue, sat, vRatio);
			img.setPixel(0, vy, 0xFF000000 | vRgb);
		}
		valBarTexture.upload();
	}

	private static void ensureSvBoxTexture(Minecraft mc, float hue) {
		int hBucket = Math.clamp(Math.round(hue * 360.0f), 0, 360);
		if (svBoxTexture == null) {
			svBoxTexture = new DynamicTexture("mopo_picker_sv_box", SV_TEX_SIZE, SV_TEX_SIZE, true);
			mc.getTextureManager().register(SV_BOX_TEX_ID, svBoxTexture);
			cachedSvHueBucket = -1;
		}
		if (cachedSvHueBucket == hBucket) return;
		cachedSvHueBucket = hBucket;
		NativeImage img = svBoxTexture.getPixels();
		if (img == null) return;
		for (int py = 0; py < SV_TEX_SIZE; py++) {
			float v = 1.0f - (py / (float) (SV_TEX_SIZE - 1));
			for (int px = 0; px < SV_TEX_SIZE; px++) {
				float s = px / (float) (SV_TEX_SIZE - 1);
				int cellRgb = GradientEngine.hsbToRgb(hue, s, v);
				img.setPixel(px, py, 0xFF000000 | cellRgb);
			}
		}
		svBoxTexture.upload();
	}

	private static void ensureHueBarTexture(Minecraft mc) {
		if (hueBarTexture != null) return;
		hueBarTexture = new DynamicTexture("mopo_picker_hue_bar", 1, BAR_TEX_H, true);
		mc.getTextureManager().register(HUE_BAR_TEX_ID, hueBarTexture);
		NativeImage img = hueBarTexture.getPixels();
		if (img == null) return;
		for (int hy = 0; hy < BAR_TEX_H; hy++) {
			float hRatio = hy / (float) (BAR_TEX_H - 1);
			int hRgb = GradientEngine.hsbToRgb(hRatio, 1.0f, 1.0f);
			img.setPixel(0, hy, 0xFF000000 | hRgb);
		}
		hueBarTexture.upload();
	}

	private static void ensureHsbHueTexture(Minecraft mc) {
		if (hsbHueTexture != null) return;
		hsbHueTexture = new DynamicTexture("mopo_picker_hsb_hue", HSB_BAR_TEX_W, 1, true);
		mc.getTextureManager().register(HSB_HUE_TEX_ID, hsbHueTexture);
		NativeImage img = hsbHueTexture.getPixels();
		if (img == null) return;
		for (int hx = 0; hx < HSB_BAR_TEX_W; hx++) {
			float hRatio = hx / (float) (HSB_BAR_TEX_W - 1);
			img.setPixel(hx, 0, 0xFF000000 | GradientEngine.hsbToRgb(hRatio, 1.0f, 1.0f));
		}
		hsbHueTexture.upload();
	}

	private static void ensureHsbSatTexture(Minecraft mc, float hue, float val) {
		int hBucket = Math.clamp(Math.round(hue * 360.0f), 0, 360);
		int vBucket = Math.clamp(Math.round(val * 100.0f), 0, 100);
		int key = (hBucket << 8) | vBucket;
		if (hsbSatTexture == null) {
			hsbSatTexture = new DynamicTexture("mopo_picker_hsb_sat", HSB_BAR_TEX_W, 1, true);
			mc.getTextureManager().register(HSB_SAT_TEX_ID, hsbSatTexture);
			cachedHsbSatKey = -1;
		}
		if (cachedHsbSatKey == key) return;
		cachedHsbSatKey = key;
		NativeImage img = hsbSatTexture.getPixels();
		if (img == null) return;
		float safeVal = Math.max(0.15f, val);
		for (int sx = 0; sx < HSB_BAR_TEX_W; sx++) {
			float sRatio = sx / (float) (HSB_BAR_TEX_W - 1);
			img.setPixel(sx, 0, 0xFF000000 | GradientEngine.hsbToRgb(hue, sRatio, safeVal));
		}
		hsbSatTexture.upload();
	}

	private static void ensureHsbBriTexture(Minecraft mc, float hue, float sat) {
		int hBucket = Math.clamp(Math.round(hue * 360.0f), 0, 360);
		int sBucket = Math.clamp(Math.round(sat * 100.0f), 0, 100);
		int key = (hBucket << 8) | sBucket;
		if (hsbBriTexture == null) {
			hsbBriTexture = new DynamicTexture("mopo_picker_hsb_bri", HSB_BAR_TEX_W, 1, true);
			mc.getTextureManager().register(HSB_BRI_TEX_ID, hsbBriTexture);
			cachedHsbBriKey = -1;
		}
		if (cachedHsbBriKey == key) return;
		cachedHsbBriKey = key;
		NativeImage img = hsbBriTexture.getPixels();
		if (img == null) return;
		for (int bx = 0; bx < HSB_BAR_TEX_W; bx++) {
			float vRatio = bx / (float) (HSB_BAR_TEX_W - 1);
			img.setPixel(bx, 0, 0xFF000000 | GradientEngine.hsbToRgb(hue, sat, vRatio));
		}
		hsbBriTexture.upload();
	}

	private List<ItemColorExtractor.ExtractedColor> getDropperColorsCached(boolean forceRefresh) {
		if (itemColorSupplier == null) return List.of();
		long now = System.currentTimeMillis();
		if (forceRefresh || now - cachedDropperTimeMs > 200L) {
			List<ItemColorExtractor.ExtractedColor> fresh = itemColorSupplier.get();
			cachedDropperColors = fresh == null ? List.of() : fresh;
			cachedDropperTimeMs = now;
		}
		return cachedDropperColors;
	}

	private void renderWheelMode(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		Minecraft mc = Minecraft.getInstance();
		int valBarW = 14;
		int gap = 6;
		int wheelAreaW = Math.max(24, w - valBarW - gap);
		int radius = Math.max(10, Math.min(wheelAreaW, h) / 2 - 2);
		int cx = x + wheelAreaW / 2;
		int cy = y + h / 2;

		g.fill(x, y, x + wheelAreaW, y + h, StudioThemeRenderer.slotWellBg());
		g.outline(x, y, wheelAreaW, h, StudioThemeRenderer.borderSubtle());

		// Live current color swatch in top-left corner of wheel box
		int sw = Math.min(12, Math.max(8, wheelAreaW / 8));
		g.fill(x + 3, y + 3, x + 3 + sw, y + 3 + sw, 0xFF000000 | rgb);
		g.outline(x + 3, y + 3, sw, sw, StudioThemeRenderer.borderBright());

		// GPU-cached circular Hue/Saturation wheel (single textured quad!)
		ensureWheelTexture(mc, val);
		int diameter = radius * 2;
		g.blit(RenderPipelines.GUI_TEXTURED, WHEEL_TEX_ID, cx - radius, cy - radius, 0.0f, 0.0f, diameter, diameter, WHEEL_TEX_SIZE, WHEEL_TEX_SIZE, WHEEL_TEX_SIZE, WHEEL_TEX_SIZE);

		// Wheel crosshair for current (hue, sat)
		double selAngle = hue * 2.0 * Math.PI;
		int curX = cx + (int) Math.round(Math.cos(selAngle) * sat * radius);
		int curY = cy + (int) Math.round(Math.sin(selAngle) * sat * radius);
		g.outline(curX - 3, curY - 3, 7, 7, 0xFFFFFFFF);
		g.outline(curX - 2, curY - 2, 5, 5, 0xFF000000);

		// Vertical Brightness / Value bar on right (single textured quad!)
		int vx = x + wheelAreaW + gap;
		ensureValBarTexture(mc, hue, sat);
		g.blit(RenderPipelines.GUI_TEXTURED, VAL_BAR_TEX_ID, vx, y, 0.0f, 0.0f, valBarW, h, 1, BAR_TEX_H, 1, BAR_TEX_H);
		g.outline(vx, y, valBarW, h, StudioThemeRenderer.borderBright());

		int valY = y + Math.round((1.0f - val) * (h - 1));
		g.fill(vx - 1, valY - 1, vx + valBarW + 1, valY + 2, 0xFFFFFFFF);
		g.outline(vx - 1, valY - 1, valBarW + 2, 3, 0xFF000000);
	}

	private void renderChartMode(GuiGraphicsExtractor g, int x, int y, int w, int h, int mouseX, int mouseY) {
		g.fill(x, y, x + w, y + h, StudioThemeRenderer.slotWellBg());
		g.outline(x, y, w, h, StudioThemeRenderer.borderSubtle());

		int pad = 3;
		int innerW = Math.max(12, w - pad * 2);
		int innerH = Math.max(12, h - pad * 2);
		int gap = 1;
		int hoveredRgb = -1;

		for (int r = 0; r < CHART_ROWS; r++) {
			int cy0 = y + pad + (r * innerH) / CHART_ROWS;
			int cy1 = y + pad + ((r + 1) * innerH) / CHART_ROWS - (r < CHART_ROWS - 1 ? gap : 0);
			if (cy1 <= cy0) cy1 = cy0 + 1;
			for (int c = 0; c < CHART_COLS; c++) {
				int cx0 = x + pad + (c * innerW) / CHART_COLS;
				int cx1 = x + pad + ((c + 1) * innerW) / CHART_COLS - (c < CHART_COLS - 1 ? gap : 0);
				if (cx1 <= cx0) cx1 = cx0 + 1;
				int col = CHART_COLORS[r][c];
				g.fill(cx0, cy0, cx1, cy1, 0xFF000000 | col);
				boolean isSel = col == rgb;
				boolean isHov = mouseX >= cx0 && mouseX < cx1 && mouseY >= cy0 && mouseY < cy1;
				if (isHov) {
					hoveredRgb = col;
					g.outline(cx0, cy0, cx1 - cx0, cy1 - cy0, 0xFFFFFFFF);
				} else if (isSel) {
					g.outline(cx0, cy0, cx1 - cx0, cy1 - cy0, StudioThemeConfig.get().getAccentArgb(0.5f, 255));
				}
			}
		}

		if (hoveredRgb >= 0) {
			Font font = Minecraft.getInstance().font;
			g.setTooltipForNextFrame(font, Component.literal(GradientEngine.formatHex(hoveredRgb)),
					StudioViewport.toScreenX(g, mouseX), StudioViewport.toScreenY(g, mouseY));
		}
	}

	private void renderBoxMode(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		Minecraft mc = Minecraft.getInstance();
		int hueBarW = 14;
		int gap = 6;
		int svW = Math.max(20, w - hueBarW - gap);
		int svH = h;

		// GPU-cached 2D Saturation/Value square (single textured quad!)
		ensureSvBoxTexture(mc, hue);
		g.blit(RenderPipelines.GUI_TEXTURED, SV_BOX_TEX_ID, x, y, 0.0f, 0.0f, svW, svH, SV_TEX_SIZE, SV_TEX_SIZE, SV_TEX_SIZE, SV_TEX_SIZE);
		g.outline(x, y, svW, svH, StudioThemeRenderer.borderBright());

		// SV selector crosshair
		int curX = x + Math.round(sat * (svW - 1));
		int curY = y + Math.round((1.0f - val) * (svH - 1));
		g.outline(curX - 3, curY - 3, 7, 7, 0xFFFFFFFF);
		g.outline(curX - 2, curY - 2, 5, 5, 0xFF000000);

		// GPU-cached vertical Hue bar (single textured quad!)
		int hx = x + svW + gap;
		ensureHueBarTexture(mc);
		g.blit(RenderPipelines.GUI_TEXTURED, HUE_BAR_TEX_ID, hx, y, 0.0f, 0.0f, hueBarW, svH, 1, BAR_TEX_H, 1, BAR_TEX_H);
		g.outline(hx, y, hueBarW, svH, StudioThemeRenderer.borderBright());

		int hueY = y + Math.round(hue * (svH - 1));
		g.fill(hx - 1, hueY - 1, hx + hueBarW + 1, hueY + 2, 0xFFFFFFFF);
		g.outline(hx - 1, hueY - 1, hueBarW + 2, 3, 0xFF000000);
	}

	private void renderHsbMode(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		Minecraft mc = Minecraft.getInstance();
		Font font = mc.font;
		g.fill(x, y, x + w, y + h, StudioThemeRenderer.slotWellBg());
		g.outline(x, y, w, h, StudioThemeRenderer.borderSubtle());

		int pad = 4;
		int innerX = x + pad;
		int innerW = Math.max(20, w - pad * 2);
		boolean showHeader = h >= 68;
		int topY = y + pad;
		if (showHeader) {
			int swSize = 10;
			g.fill(innerX, topY, innerX + swSize, topY + swSize, 0xFF000000 | rgb);
			g.outline(innerX, topY, swSize, swSize, StudioThemeRenderer.borderBright());
			String summary = GradientEngine.formatHex(rgb) + "  H:" + Math.round(hue * 360.0f) + " S:" + Math.round(sat * 100.0f) + " B:" + Math.round(val * 100.0f);
			int tx = innerX + swSize + 4;
			int availText = Math.max(12, (innerX + innerW) - tx);
			g.text(font, font.plainSubstrByWidth(summary, availText), tx, topY + 1, StudioThemeRenderer.textSecondary(), false);
			topY += 13;
		}

		int rowsH = Math.max(30, (y + h - pad) - topY);
		int rowGap = rowsH >= 52 ? 4 : 2;
		int rowH = Math.max(8, (rowsH - rowGap * 2) / 3);
		boolean inlineLabels = rowH < 17;
		int labelW = inlineLabels ? 12 : 0;
		int barX = innerX + labelW;
		int barW = Math.max(16, innerW - labelW);

		ensureHsbHueTexture(mc);
		ensureHsbSatTexture(mc, hue, val);
		ensureHsbBriTexture(mc, hue, sat);

		String[] shortLbls = {"H", "S", "B"};
		String[] fullLbls = {
				"Hue " + Math.round(hue * 360.0f) + "°",
				"Sat " + Math.round(sat * 100.0f) + "%",
				"Bri " + Math.round(val * 100.0f) + "%"
		};
		Identifier[] texIds = {HSB_HUE_TEX_ID, HSB_SAT_TEX_ID, HSB_BRI_TEX_ID};
		float[] ratios = {hue, sat, val};

		for (int i = 0; i < 3; i++) {
			int ry = topY + i * (rowH + rowGap);
			int barY;
			int barH;
			if (inlineLabels) {
				barY = ry;
				barH = rowH;
				g.text(font, shortLbls[i], innerX, ry + Math.max(0, (rowH - font.lineHeight) / 2 + 1), StudioThemeRenderer.textSecondary(), false);
			} else {
				g.text(font, fullLbls[i], innerX, ry, StudioThemeRenderer.textSecondary(), false);
				barY = ry + 9;
				barH = Math.max(7, rowH - 9);
			}

			g.blit(RenderPipelines.GUI_TEXTURED, texIds[i], barX, barY, 0.0f, 0.0f, barW, barH, HSB_BAR_TEX_W, 1, HSB_BAR_TEX_W, 1);
			g.outline(barX, barY, barW, barH, StudioThemeRenderer.borderBright());

			int knobX = barX + Math.round(Math.clamp(ratios[i], 0.0f, 1.0f) * (barW - 1));
			g.fill(knobX - 1, barY - 1, knobX + 2, barY + barH + 1, 0xFFFFFFFF);
			g.outline(knobX - 1, barY - 1, 3, barH + 2, 0xFF000000);
		}
	}

	private void renderDropperMode(GuiGraphicsExtractor g, int x, int y, int w, int h, int mouseX, int mouseY) {
		Font font = Minecraft.getInstance().font;
		g.fill(x, y, x + w, y + h, StudioThemeRenderer.slotWellBg());
		g.outline(x, y, w, h, StudioThemeRenderer.borderSubtle());

		int pad = 3;
		int btnH = Math.min(15, Math.max(12, h / 4));
		int bx = x + pad;
		int by = y + pad;
		int bw = Math.max(12, w - pad * 2);
		boolean btnHov = mouseX >= bx && mouseX < bx + bw && mouseY >= by && mouseY < by + btnH;
		boolean sampling = ScreenColorSampler.isActive();
		int btnBg = sampling
				? StudioThemeRenderer.buttonSelectedBg()
				: (btnHov ? StudioThemeRenderer.hoverGlow() : StudioThemeRenderer.buttonBg());
		g.fill(bx, by, bx + bw, by + btnH, btnBg);
		if (sampling || btnHov) {
			StudioThemeRenderer.drawAccentOutline(g, bx, by, bw, btnH, 235);
		} else {
			g.outline(bx, by, bw, btnH, StudioThemeRenderer.borderBright());
		}
		String btnLbl = sampling ? "Picking Pixel..." : "Pick From Screen";
		int lw = font.width(btnLbl);
		int maxTxtW = Math.max(12, bw - 6);
		if (lw > maxTxtW) {
			float sc = Math.max(0.62f, maxTxtW / (float) lw);
			g.pose().pushMatrix();
			g.pose().translate(bx + bw / 2.0f, by + (btnH - font.lineHeight * sc) / 2.0f + 0.5f);
			g.pose().scale(sc, sc);
			g.centeredText(font, Component.literal(btnLbl), 0, 0, StudioThemeRenderer.textPrimary());
			g.pose().popMatrix();
		} else {
			g.centeredText(font, Component.literal(btnLbl), bx + bw / 2, by + (btnH - font.lineHeight) / 2 + 1,
					StudioThemeRenderer.textPrimary());
		}
		if (btnHov) {
			g.setTooltipForNextFrame(font, Component.literal("Sample any pixel from the item preview or screen"),
					StudioViewport.toScreenX(g, mouseX), StudioViewport.toScreenY(g, mouseY));
		}

		// Item colors swatch grid
		int gridY = by + btnH + 3;
		int gridH = (y + h - pad) - gridY;
		if (gridH < 8) return;

		List<ItemColorExtractor.ExtractedColor> colors = getDropperColorsCached(false);
		if (colors.isEmpty()) {
			String hint = "No item colors found";
			g.centeredText(font, Component.literal(font.plainSubstrByWidth(hint, bw)),
					x + w / 2, gridY + Math.max(0, (gridH - font.lineHeight) / 2), StudioThemeRenderer.textMuted());
			return;
		}

		int cols = Math.max(4, Math.min(8, bw / 14));
		int gap = 2;
		int cellW = Math.max(8, (bw - gap * (cols - 1)) / cols);
		int rows = Math.max(1, (int) Math.ceil(colors.size() / (double) cols));
		int maxVisibleRows = Math.max(1, (gridH + gap) / 10);
		int useRows = Math.min(rows, maxVisibleRows);
		int cellH = Math.max(8, Math.min(18, (gridH - gap * (useRows - 1)) / useRows));
		int maxVisible = cols * useRows;

		ItemColorExtractor.ExtractedColor hovered = null;
		for (int i = 0; i < Math.min(colors.size(), maxVisible); i++) {
			ItemColorExtractor.ExtractedColor ec = colors.get(i);
			int r = i / cols;
			int c = i % cols;
			int sx0 = bx + c * (cellW + gap);
			int sy0 = gridY + r * (cellH + gap);
			int sx1 = Math.min(bx + bw, sx0 + cellW);
			int sy1 = Math.min(y + h - pad, sy0 + cellH);
			g.fill(sx0, sy0, sx1, sy1, 0xFF000000 | ec.rgb());
			boolean isHov = mouseX >= sx0 && mouseX < sx1 && mouseY >= sy0 && mouseY < sy1;
			boolean isSel = (ec.rgb() & 0xFFFFFF) == (rgb & 0xFFFFFF);
			if (isHov) {
				hovered = ec;
				g.outline(sx0, sy0, sx1 - sx0, sy1 - sy0, 0xFFFFFFFF);
			} else if (isSel) {
				g.outline(sx0, sy0, sx1 - sx0, sy1 - sy0, StudioThemeConfig.get().getAccentArgb(0.5f, 255));
			} else {
				g.outline(sx0, sy0, sx1 - sx0, sy1 - sy0, 0x55000000);
			}
		}

		if (hovered != null) {
			String tip = GradientEngine.formatHex(hovered.rgb()) + " • " + hovered.source();
			g.setTooltipForNextFrame(font, Component.literal(tip),
					StudioViewport.toScreenX(g, mouseX), StudioViewport.toScreenY(g, mouseY));
		}
	}

	private void handlePointer(double mouseX, double mouseY) {
		int x = getX();
		int cy = getY() + MODE_BAR_H + MODE_GAP;
		int w = getWidth();
		int ch = Math.max(20, getHeight() - MODE_BAR_H - MODE_GAP);

		switch (preferredMode) {
			case WHEEL -> handleWheelPointer(x, cy, w, ch, mouseX, mouseY);
			case CHART -> handleChartPointer(x, cy, w, ch, mouseX, mouseY);
			case BOX -> handleBoxPointer(x, cy, w, ch, mouseX, mouseY);
			case HSB -> handleHsbPointer(x, cy, w, ch, mouseX, mouseY);
			case DROPPER -> handleDropperPointer(x, cy, w, ch, mouseX, mouseY);
		}
	}

	private void handleHsbPointer(int x, int y, int w, int h, double mouseX, double mouseY) {
		int pad = 4;
		int innerX = x + pad;
		int innerW = Math.max(20, w - pad * 2);
		boolean showHeader = h >= 68;
		int topY = y + pad + (showHeader ? 13 : 0);
		int rowsH = Math.max(30, (y + h - pad) - topY);
		int rowGap = rowsH >= 52 ? 4 : 2;
		int rowH = Math.max(8, (rowsH - rowGap * 2) / 3);
		boolean inlineLabels = rowH < 17;
		int barX = innerX + (inlineLabels ? 12 : 0);
		int barW = Math.max(16, innerW - (inlineLabels ? 12 : 0));

		if (dragTarget == 0) {
			if (mouseX < barX - 3 || mouseX > barX + barW + 3) return;
			for (int i = 0; i < 3; i++) {
				int ry = topY + i * (rowH + rowGap);
				if (mouseY >= ry - 1 && mouseY <= ry + rowH + 1) {
					dragTarget = i + 1;
					break;
				}
			}
		}
		if (dragTarget == 0) return;

		float ratio = (float) Math.clamp((mouseX - barX) / Math.max(1.0, barW - 1), 0.0, 1.0);
		if (dragTarget == 1) {
			hue = Math.min(0.9999f, ratio);
		} else if (dragTarget == 2) {
			sat = ratio;
		} else if (dragTarget == 3) {
			val = ratio;
		}
		recomputeRgb();
	}

	private void handleDropperPointer(int x, int y, int w, int h, double mouseX, double mouseY) {
		int pad = 3;
		int btnH = Math.min(15, Math.max(12, h / 4));
		int bx = x + pad;
		int by = y + pad;
		int bw = Math.max(12, w - pad * 2);

		if (mouseX >= bx && mouseX < bx + bw && mouseY >= by && mouseY < by + btnH) {
			dragTarget = 0;
			ScreenColorSampler.beginSampling(picked -> {
				setRgb(picked, true);
				if (onCommit != null) {
					onCommit.run();
				}
			}, null);
			return;
		}

		int gridY = by + btnH + 3;
		int gridH = (y + h - pad) - gridY;
		if (gridH < 8 || mouseY < gridY || mouseY >= y + h - pad || mouseX < bx || mouseX >= bx + bw) {
			return;
		}
		List<ItemColorExtractor.ExtractedColor> colors = getDropperColorsCached(true);
		if (colors.isEmpty()) return;

		int cols = Math.max(4, Math.min(8, bw / 14));
		int gap = 2;
		int cellW = Math.max(8, (bw - gap * (cols - 1)) / cols);
		int rows = Math.max(1, (int) Math.ceil(colors.size() / (double) cols));
		int maxVisibleRows = Math.max(1, (gridH + gap) / 10);
		int useRows = Math.min(rows, maxVisibleRows);
		int cellH = Math.max(8, Math.min(18, (gridH - gap * (useRows - 1)) / useRows));
		int maxVisible = cols * useRows;

		for (int i = 0; i < Math.min(colors.size(), maxVisible); i++) {
			int r = i / cols;
			int c = i % cols;
			int sx0 = bx + c * (cellW + gap);
			int sy0 = gridY + r * (cellH + gap);
			int sx1 = Math.min(bx + bw, sx0 + cellW);
			int sy1 = Math.min(y + h - pad, sy0 + cellH);
			if (mouseX >= sx0 && mouseX < sx1 && mouseY >= sy0 && mouseY < sy1) {
				dragTarget = 1;
				setRgb(colors.get(i).rgb(), true);
				return;
			}
		}
	}

	private void handleWheelPointer(int x, int y, int w, int h, double mouseX, double mouseY) {
		int valBarW = 14;
		int gap = 6;
		int wheelAreaW = Math.max(24, w - valBarW - gap);
		int vx = x + wheelAreaW + gap;
		int radius = Math.max(10, Math.min(wheelAreaW, h) / 2 - 2);
		int cx = x + wheelAreaW / 2;
		int cy = y + h / 2;

		if (dragTarget == 1) {
			double dx = mouseX - cx;
			double dy = mouseY - cy;
			double dist = Math.sqrt(dx * dx + dy * dy);
			sat = (float) Math.clamp(dist / Math.max(1.0, radius), 0.0, 1.0);
			double angle = Math.atan2(dy, dx);
			hue = (float) ((angle / (2.0 * Math.PI) + 1.0) % 1.0);
			if (val <= 0.01f && sat > 0.02f) {
				val = 1.0f;
			}
			recomputeRgb();
		} else if (dragTarget == 2) {
			val = 1.0f - (float) Math.clamp((mouseY - y) / Math.max(1.0, h - 1), 0.0, 1.0);
			recomputeRgb();
		} else if (mouseX >= x && mouseX <= x + wheelAreaW && mouseY >= y && mouseY <= y + h) {
			dragTarget = 1;
			handleWheelPointer(x, y, w, h, mouseX, mouseY);
		} else if (mouseX >= vx - 2 && mouseX <= vx + valBarW + 2 && mouseY >= y && mouseY <= y + h) {
			dragTarget = 2;
			handleWheelPointer(x, y, w, h, mouseX, mouseY);
		}
	}

	private void handleChartPointer(int x, int y, int w, int h, double mouseX, double mouseY) {
		int pad = 3;
		int innerW = Math.max(12, w - pad * 2);
		int innerH = Math.max(12, h - pad * 2);
		if (mouseX < x + pad || mouseX >= x + pad + innerW || mouseY < y + pad || mouseY >= y + pad + innerH) {
			return;
		}
		dragTarget = 1;
		int c = Math.clamp((int) (((mouseX - (x + pad)) * CHART_COLS) / innerW), 0, CHART_COLS - 1);
		int r = Math.clamp((int) (((mouseY - (y + pad)) * CHART_ROWS) / innerH), 0, CHART_ROWS - 1);
		setRgb(CHART_COLORS[r][c], true);
	}

	private void handleBoxPointer(int x, int y, int w, int h, double mouseX, double mouseY) {
		int hueBarW = 14;
		int gap = 6;
		int svW = Math.max(20, w - hueBarW - gap);
		int hx = x + svW + gap;

		if (dragTarget == 1) {
			sat = (float) Math.clamp((mouseX - x) / Math.max(1.0, svW - 1), 0.0, 1.0);
			val = 1.0f - (float) Math.clamp((mouseY - y) / Math.max(1.0, h - 1), 0.0, 1.0);
			recomputeRgb();
		} else if (dragTarget == 2) {
			hue = (float) Math.clamp((mouseY - y) / Math.max(1.0, h - 1), 0.0, 0.9999);
			recomputeRgb();
		} else if (mouseX >= x && mouseX <= x + svW && mouseY >= y && mouseY <= y + h) {
			dragTarget = 1;
			handleBoxPointer(x, y, w, h, mouseX, mouseY);
		} else if (mouseX >= hx - 2 && mouseX <= hx + hueBarW + 2 && mouseY >= y && mouseY <= y + h) {
			dragTarget = 2;
			handleBoxPointer(x, y, w, h, mouseX, mouseY);
		}
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean doubleClick) {
		if (!active || !visible) return;
		double mx = event.x();
		double my = event.y();

		// Check mode tab strip
		int x = getX();
		int y = getY();
		int w = getWidth();
		if (my >= y && my <= y + MODE_BAR_H) {
			Mode[] modes = Mode.values();
			int gap = 2;
			int tabW = Math.max(18, (w - gap * (modes.length - 1)) / modes.length);
			for (int i = 0; i < modes.length; i++) {
				int tx = x + i * (tabW + gap);
				int tw = (i == modes.length - 1) ? Math.max(tabW, (x + w) - tx) : tabW;
				if (mx >= tx && mx < tx + tw) {
					setPreferredMode(modes[i]);
					dragTarget = 0;
					return;
				}
			}
			return;
		}

		dragTarget = 0;
		handlePointer(mx, my);
	}

	@Override
	protected void onDrag(MouseButtonEvent event, double dragX, double dragY) {
		if (active && dragTarget != 0) {
			handlePointer(event.x(), event.y());
		}
	}

	@Override
	public void onRelease(MouseButtonEvent event) {
		boolean committed = dragTarget != 0;
		dragTarget = 0;
		if (committed && onCommit != null) {
			onCommit.run();
		}
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput narration) {
		defaultButtonNarrationText(narration);
	}
}
