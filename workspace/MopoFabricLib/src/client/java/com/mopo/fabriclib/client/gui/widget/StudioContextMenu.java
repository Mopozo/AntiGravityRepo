package com.mopo.fabriclib.client.gui.widget;

import com.mopo.fabriclib.client.gui.StudioAnimFx;
import com.mopo.fabriclib.client.gui.StudioThemeRenderer;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Reusable floating right-click context menu with theme styling, separators, disabled rows,
 * danger actions, and automatic screen/panel bounds clamping.
 */
public class StudioContextMenu {
	public record Entry(String label, boolean danger, boolean separator, boolean enabled, Runnable action) {
	}

	private static final int ROW_H = 16;
	private static final int SEP_H = 6;

	private final List<Entry> entries = new ArrayList<>();
	private int x;
	private int y;
	private int w = 136;
	private boolean open = false;
	private long openAnimStartMs = 0L;

	public StudioContextMenu add(String label, Runnable action) {
		entries.add(new Entry(label, false, false, true, action));
		return this;
	}

	public StudioContextMenu add(String label, boolean enabled, Runnable action) {
		entries.add(new Entry(label, false, false, enabled, action));
		return this;
	}

	public StudioContextMenu addDanger(String label, Runnable action) {
		entries.add(new Entry(label, true, false, true, action));
		return this;
	}

	public StudioContextMenu addDanger(String label, boolean enabled, Runnable action) {
		entries.add(new Entry(label, true, false, enabled, action));
		return this;
	}

	public StudioContextMenu addSeparator() {
		if (!entries.isEmpty() && !entries.get(entries.size() - 1).separator()) {
			entries.add(new Entry("", false, true, false, null));
		}
		return this;
	}

	public boolean isOpen() {
		return open && !entries.isEmpty();
	}

	public void close() {
		this.open = false;
		this.entries.clear();
	}

	public void openAt(double mx, double my, int minX, int minY, int maxX, int maxY, Font font) {
		while (!entries.isEmpty() && entries.get(entries.size() - 1).separator()) {
			entries.remove(entries.size() - 1);
		}
		if (entries.isEmpty()) {
			this.open = false;
			return;
		}
		int maxTextW = 90;
		if (font != null) {
			for (Entry e : entries) {
				if (!e.separator()) {
					maxTextW = Math.max(maxTextW, font.width(e.label()));
				}
			}
		}
		this.w = Math.clamp(maxTextW + 18, 126, Math.max(126, maxX - minX - 4));
		int totalH = totalHeight();
		this.x = Math.clamp((int) Math.round(mx), minX, Math.max(minX, maxX - w));
		this.y = Math.clamp((int) Math.round(my), minY, Math.max(minY, maxY - totalH));
		this.open = true;
		this.openAnimStartMs = System.currentTimeMillis();
	}

	private int totalHeight() {
		int h = 4;
		for (Entry e : entries) {
			h += e.separator() ? SEP_H : ROW_H;
		}
		return h;
	}

	public void render(GuiGraphicsExtractor g, Font font, int mouseX, int mouseY) {
		if (!isOpen()) return;
		int totalH = totalHeight();
		float popT = StudioThemeRenderer.animEnabled()
				? StudioAnimFx.easeOutBack(Math.clamp((System.currentTimeMillis() - openAnimStartMs) / 130.0f, 0.0f, 1.0f))
				: 1.0f;
		float scale = 0.94f + 0.06f * popT;

		g.pose().pushMatrix();
		if (Math.abs(scale - 1.0f) > 0.002f) {
			g.pose().translate(x, y);
			g.pose().scale(scale, scale);
			g.pose().translate(-x, -y);
		}

		StudioAnimFx.drawDropShadow(g, x, y, w, totalH, 3, 88);
		g.fillGradient(x, y, x + w, y + totalH,
				StudioThemeRenderer.argb(0xF6, StudioThemeRenderer.shadeRgb(StudioThemeRenderer.palette().slotWellBg, 1.15f)),
				StudioThemeRenderer.argb(0xF6, StudioThemeRenderer.palette().slotWellBg));
		StudioThemeRenderer.drawAccentOutline(g, x, y, w, totalH, 245);

		int curY = y + 2;
		for (Entry e : entries) {
			if (e.separator()) {
				g.horizontalLine(x + 4, x + w - 5, curY + SEP_H / 2, StudioThemeRenderer.borderSubtle());
				curY += SEP_H;
				continue;
			}
			boolean hov = e.enabled()
					&& mouseX >= x + 2 && mouseX < x + w - 2
					&& mouseY >= curY && mouseY < curY + ROW_H;
			if (hov) {
				int hovBg = e.danger()
						? StudioThemeRenderer.argb(0xDD, StudioThemeRenderer.shadeRgb(StudioThemeRenderer.palette().dangerColor, 0.45f))
						: StudioThemeRenderer.hoverGlow();
				g.fill(x + 2, curY, x + w - 2, curY + ROW_H - 1, hovBg);
				int pipCol = e.danger() ? StudioThemeRenderer.dangerColor() : StudioThemeRenderer.argb(255, StudioThemeRenderer.palette().accent1);
				g.fill(x + 2, curY + 1, x + 4, curY + ROW_H - 2, pipCol);
			}
			int col = !e.enabled()
					? StudioThemeRenderer.textMuted()
					: (e.danger() ? StudioThemeRenderer.dangerColor() : StudioThemeRenderer.textPrimary());
			String text = font.plainSubstrByWidth(e.label(), Math.max(20, w - 12));
			g.text(font, text, x + 7, curY + 4, col, false);
			curY += ROW_H;
		}
		g.pose().popMatrix();
	}

	/**
	 * Handles a click while the menu is open. Returns {@code true} if the event was consumed.
	 * Right-clicks outside the menu close it and return {@code false} so a new menu can open at the target.
	 */
	public boolean handleMouseClicked(MouseButtonEvent event) {
		if (!isOpen()) return false;
		double mx = event.x();
		double my = event.y();
		int totalH = totalHeight();
		if (mx >= x && mx < x + w && my >= y && my < y + totalH) {
			int curY = y + 2;
			Entry clicked = null;
			for (Entry e : entries) {
				int rowH = e.separator() ? SEP_H : ROW_H;
				if (!e.separator() && my >= curY && my < curY + rowH) {
					clicked = e;
					break;
				}
				curY += rowH;
			}
			close();
			if (clicked != null && clicked.enabled() && clicked.action() != null) {
				clicked.action().run();
			}
			return true;
		}
		close();
		return event.button() != InputConstants.MOUSE_BUTTON_RIGHT;
	}

	public boolean handleKeyPressed(KeyEvent event) {
		if (!isOpen()) return false;
		if (event.key() == InputConstants.KEY_ESCAPE) {
			close();
			return true;
		}
		return false;
	}
}
