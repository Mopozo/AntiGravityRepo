package com.mopo.fabriclib.client.gui.widget;

import com.mopo.fabriclib.client.config.StudioThemeConfig;
import com.mopo.fabriclib.client.gui.StudioThemeRenderer;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public class StudioListWidget<T> extends AbstractWidget {
	public record Entry<T>(T data, Component primary, String secondary, int accentRgb, boolean highlighted) {
	}

	@FunctionalInterface
	public interface ContextMenuListener<T> {
		void onRightClickEntry(Entry<T> entry, int index, double mouseX, double mouseY);
	}

	private final int rowHeight;
	private final List<Entry<T>> entries = new ArrayList<>();
	private int selectedIndex = -1;
	private double scrollOffset = 0;
	private double visualScrollOffset = 0;
	private long lastFrameMs = 0L;
	private final Consumer<Entry<T>> onSelect;
	private ContextMenuListener<T> onContextMenu;
	private boolean draggingScrollbar = false;

	public StudioListWidget(int x, int y, int width, int height, int rowHeight, Consumer<Entry<T>> onSelect) {
		super(x, y, width, height, Component.literal("List"));
		this.rowHeight = rowHeight;
		this.onSelect = onSelect;
	}

	public void setEntries(List<Entry<T>> newEntries) {
		entries.clear();
		entries.addAll(newEntries);
		if (selectedIndex >= entries.size()) {
			selectedIndex = entries.isEmpty() ? -1 : entries.size() - 1;
		}
		clampScroll();
	}

	public List<Entry<T>> getEntries() {
		return entries;
	}

	public int getSelectedIndex() {
		return selectedIndex;
	}

	public void setSelectedIndex(int idx) {
		if (idx >= -1 && idx < entries.size()) {
			this.selectedIndex = idx;
		}
	}

	public void setOnContextMenu(ContextMenuListener<T> listener) {
		this.onContextMenu = listener;
	}

	public Entry<T> getSelected() {
		if (selectedIndex >= 0 && selectedIndex < entries.size()) {
			return entries.get(selectedIndex);
		}
		return null;
	}

	private int maxScroll() {
		return Math.max(0, entries.size() * rowHeight - (getHeight() - 4));
	}

	private void clampScroll() {
		scrollOffset = Math.clamp(scrollOffset, 0.0, maxScroll());
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		Font font = Minecraft.getInstance().font;
		int x = getX();
		int y = getY();
		int w = getWidth();
		int h = getHeight();

		StudioThemeRenderer.drawSlotWell(g, x, y, w, h, false);

		int innerX = x + 2;
		int innerY = y + 2;
		int innerW = w - (maxScroll() > 0 ? 9 : 4);
		int innerH = h - 4;

		int normalRowBg = StudioThemeRenderer.argb(0xBB, StudioThemeRenderer.palette().buttonBg);
		int highRowBg = StudioThemeRenderer.argb(0xCC, StudioThemeRenderer.shadeRgb(StudioThemeRenderer.palette().buttonSelectedBg, 0.85f));
		int hoverRowBg = StudioThemeRenderer.argb(0xDD, StudioThemeRenderer.palette().hoverGlow);
		int selRowBg = StudioThemeRenderer.argb(0xEE, StudioThemeRenderer.palette().buttonSelectedBg);

		long now = System.currentTimeMillis();
		float dt = lastFrameMs == 0L ? 0.016f : Math.clamp((now - lastFrameMs) / 1000.0f, 0.001f, 0.08f);
		lastFrameMs = now;
		if (StudioThemeRenderer.animEnabled() && !draggingScrollbar) {
			visualScrollOffset += (scrollOffset - visualScrollOffset) * Math.min(1.0f, dt * 16.0f);
			if (Math.abs(scrollOffset - visualScrollOffset) < 0.25) {
				visualScrollOffset = scrollOffset;
			}
		} else {
			visualScrollOffset = scrollOffset;
		}

		g.enableScissor(x + 1, y + 1, x + w - 1, y + h - 1);
		for (int i = 0; i < entries.size(); i++) {
			int ry = innerY + i * rowHeight - (int) Math.round(visualScrollOffset);
			if (ry + rowHeight < innerY || ry > innerY + innerH) {
				continue;
			}
			Entry<T> entry = entries.get(i);
			boolean selected = i == selectedIndex;
			boolean hovered = mouseX >= innerX && mouseX < innerX + innerW
					&& mouseY >= Math.max(innerY, ry) && mouseY < Math.min(innerY + innerH, ry + rowHeight - 2);

			int rowBg = selected ? selRowBg : (hovered ? hoverRowBg : (entry.highlighted() ? highRowBg : normalRowBg));
			g.fill(innerX, ry, innerX + innerW, ry + rowHeight - 2, rowBg);

			if (selected) {
				StudioThemeRenderer.drawAccentOutline(g, innerX, ry, innerW, rowHeight - 2, 235);
				g.fill(innerX, ry, innerX + 3, ry + rowHeight - 2, StudioThemeConfig.get().getAccentArgb(0.5f, 255));
			} else if (entry.accentRgb() >= 0) {
				g.fill(innerX, ry, innerX + 3, ry + rowHeight - 2, 0xFF000000 | (entry.accentRgb() & 0xFFFFFF));
			} else if (hovered) {
				g.outline(innerX, ry, innerW, rowHeight - 2, StudioThemeRenderer.borderBright());
				g.fill(innerX, ry + 1, innerX + 2, ry + rowHeight - 3, StudioThemeConfig.get().getAccentArgb(0.4f, 190));
			}

			int textX = innerX + 7;
			int textAvail = Math.max(20, innerW - 12);
			if (entry.secondary() != null && !entry.secondary().isEmpty() && rowHeight >= 22) {
				drawClippedComponent(g, font, entry.primary(), textX, ry + 3, textAvail, StudioThemeRenderer.textPrimary());
				String sec = font.plainSubstrByWidth(entry.secondary(), textAvail);
				g.text(font, sec, textX, ry + 13, StudioThemeRenderer.textMuted(), false);
			} else {
				int ty = ry + Math.max(2, (rowHeight - 2 - font.lineHeight) / 2) + 1;
				drawClippedComponent(g, font, entry.primary(), textX, ty, textAvail, StudioThemeRenderer.textPrimary());
			}
		}
		g.disableScissor();

		if (entries.isEmpty()) {
			g.centeredText(font, Component.literal("No entries"), x + w / 2, y + (h - font.lineHeight) / 2, StudioThemeRenderer.textMuted());
		}

		// Scrollbar
		int maxS = maxScroll();
		if (maxS > 0) {
			int sbX = x + w - 6;
			int sbY = y + 2;
			int sbH = h - 4;
			g.fill(sbX, sbY, sbX + 4, sbY + sbH, StudioThemeRenderer.argb(0x77, StudioThemeRenderer.palette().borderSubtle));
			int thumbH = Math.max(16, (int) ((innerH / (double) (entries.size() * rowHeight)) * sbH));
			int thumbY = sbY + (int) ((visualScrollOffset / maxS) * (sbH - thumbH));
			g.fill(sbX, thumbY, sbX + 4, thumbY + thumbH, StudioThemeConfig.get().getAccentArgb(0.5f, 230));
			g.fill(sbX + 1, thumbY + 1, sbX + 3, thumbY + thumbH - 1, 0x33FFFFFF);
		}
	}

	private static void drawClippedComponent(GuiGraphicsExtractor g, Font font, Component comp, int x, int y, int maxW, int color) {
		if (font.width(comp) <= maxW) {
			g.text(font, comp, x, y, color, false);
		} else {
			String trimmed = font.plainSubstrByWidth(comp.getString(), Math.max(4, maxW - 8)) + "..";
			g.text(font, trimmed, x, y, color, false);
		}
	}

	@Override
	protected boolean isValidClickButton(MouseButtonInfo info) {
		return info.button() == InputConstants.MOUSE_BUTTON_LEFT
				|| (onContextMenu != null && info.button() == InputConstants.MOUSE_BUTTON_RIGHT);
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean doubleClick) {
		if (!active || !visible) return;
		double mx = event.x();
		double my = event.y();
		int maxS = maxScroll();
		if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && maxS > 0 && mx >= getX() + getWidth() - 9) {
			draggingScrollbar = true;
			updateScrollFromMouse(my);
			return;
		}
		int innerY = getY() + 2;
		int idx = (int) ((my - innerY + scrollOffset) / rowHeight);
		if (idx >= 0 && idx < entries.size()) {
			selectedIndex = idx;
			if (onSelect != null) {
				onSelect.accept(entries.get(idx));
			}
			if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT && onContextMenu != null) {
				onContextMenu.onRightClickEntry(entries.get(idx), idx, mx, my);
			}
		}
	}

	private void updateScrollFromMouse(double mouseY) {
		int sbY = getY() + 2;
		int sbH = Math.max(1, getHeight() - 4);
		double ratio = Math.clamp((mouseY - sbY) / sbH, 0.0, 1.0);
		scrollOffset = ratio * maxScroll();
		clampScroll();
	}

	@Override
	protected void onDrag(MouseButtonEvent event, double dragX, double dragY) {
		if (draggingScrollbar) {
			updateScrollFromMouse(event.y());
		}
	}

	@Override
	public void onRelease(MouseButtonEvent event) {
		draggingScrollbar = false;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (!active || !visible || !isMouseOver(mouseX, mouseY)) return false;
		scrollOffset -= scrollY * Math.max(14, rowHeight * 0.75);
		clampScroll();
		return true;
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput narration) {
		defaultButtonNarrationText(narration);
	}
}
