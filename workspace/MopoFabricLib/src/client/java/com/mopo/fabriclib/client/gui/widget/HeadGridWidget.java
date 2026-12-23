package com.mopo.fabriclib.client.gui.widget;

import com.mopo.fabriclib.client.config.StudioThemeConfig;
import com.mopo.fabriclib.client.gui.StudioThemeRenderer;
import com.mopo.fabriclib.client.gui.StudioViewport;
import com.mopo.fabriclib.client.head.HeadDatabaseService;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Scrollable /headdb-style visual grid displaying 3D player heads with hover tooltips.
 */
public class HeadGridWidget extends AbstractWidget {
	@FunctionalInterface
	public interface ContextMenuListener {
		void onRightClickEntry(HeadDatabaseService.HeadEntry entry, double mouseX, double mouseY);
	}

	private final Consumer<HeadDatabaseService.HeadEntry> onSelect;
	private Consumer<HeadDatabaseService.HeadEntry> onRightClickEdit;
	private ContextMenuListener onContextMenu;
	private final Map<HeadDatabaseService.HeadEntry, ItemStack> iconCache = new IdentityHashMap<>();
	private List<HeadDatabaseService.HeadEntry> entries = new ArrayList<>();
	private HeadDatabaseService.HeadEntry selected = null;
	private String emptyMessage = "Type to search heads...";
	private double scrollOffset = 0;
	private boolean draggingScrollbar = false;

	public HeadGridWidget(int x, int y, int width, int height, Consumer<HeadDatabaseService.HeadEntry> onSelect) {
		super(x, y, width, height, Component.literal("Head Grid"));
		this.onSelect = onSelect;
	}

	public void setOnRightClickEdit(Consumer<HeadDatabaseService.HeadEntry> onRightClickEdit) {
		this.onRightClickEdit = onRightClickEdit;
	}

	public void setOnContextMenu(ContextMenuListener listener) {
		this.onContextMenu = listener;
	}

	public void setEntries(List<HeadDatabaseService.HeadEntry> entries) {
		this.entries = entries == null ? List.of() : new ArrayList<>(entries);
		this.iconCache.clear();
		this.scrollOffset = 0;
		clampScroll();
	}

	public void setSelected(HeadDatabaseService.HeadEntry entry) {
		this.selected = entry;
	}

	public void setEmptyMessage(String msg) {
		this.emptyMessage = msg == null ? "" : msg;
	}

	private record Metrics(int cols, int cellSize, int totalRows, int startX, int startY, int viewH, int maxScroll) {
	}

	private Metrics computeMetrics() {
		int padX = 3;
		int viewH = Math.max(18, getHeight() - 4);
		int cellSize = Math.clamp(Math.min(24, getWidth() - padX * 2), 18, 24);
		int availWNoSb = Math.max(cellSize, getWidth() - padX * 2);
		int colsNoSb = Math.max(1, availWNoSb / cellSize);
		int rowsNoSb = Math.max(1, (int) Math.ceil(Math.max(1, entries.size()) / (double) colsNoSb));
		boolean needsScroll = rowsNoSb * cellSize > viewH;

		int sbReserve = needsScroll ? 8 : 0;
		int availW = Math.max(cellSize, getWidth() - padX * 2 - sbReserve);
		int cols = Math.max(1, availW / cellSize);
		int totalRows = Math.max(1, (int) Math.ceil(Math.max(1, entries.size()) / (double) cols));
		int maxScroll = Math.max(0, totalRows * cellSize - viewH);
		int gridW = cols * cellSize;
		int usableW = getWidth() - sbReserve;
		int startX = getX() + Math.max(padX, (usableW - gridW) / 2);
		int startY = getY() + 2;
		return new Metrics(cols, cellSize, totalRows, startX, startY, viewH, maxScroll);
	}

	private void clampScroll() {
		scrollOffset = Math.clamp(scrollOffset, 0.0, computeMetrics().maxScroll());
	}

	private ItemStack getIcon(HeadDatabaseService.HeadEntry entry) {
		return iconCache.computeIfAbsent(entry, HeadDatabaseService::createHeadStack);
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		Font font = Minecraft.getInstance().font;
		int x = getX();
		int y = getY();
		int w = getWidth();
		int h = getHeight();

		g.fill(x, y, x + w, y + h, 0xCC101219);
		g.outline(x, y, w, h, StudioThemeRenderer.borderSubtle());

		if (entries.isEmpty()) {
			g.centeredText(font, Component.literal(emptyMessage), x + w / 2, y + (h - font.lineHeight) / 2, StudioThemeRenderer.textMuted());
			return;
		}

		clampScroll();
		Metrics m = computeMetrics();
		int scrollPx = (int) Math.round(scrollOffset);

		HeadDatabaseService.HeadEntry hoveredEntry = null;

		g.enableScissor(x + 1, y + 1, x + w - 1, y + h - 1);
		for (int i = 0; i < entries.size(); i++) {
			int r = i / m.cols();
			int c = i % m.cols();
			int cx = m.startX() + c * m.cellSize();
			int cy = m.startY() + r * m.cellSize() - scrollPx;

			if (cy + m.cellSize() < m.startY() || cy > m.startY() + m.viewH()) {
				continue;
			}

			HeadDatabaseService.HeadEntry entry = entries.get(i);
			boolean isHover = mouseX >= cx && mouseX < cx + m.cellSize()
					&& mouseY >= Math.max(m.startY(), cy) && mouseY < Math.min(m.startY() + m.viewH(), cy + m.cellSize());
			boolean isSel = selected != null && entry.id != null && entry.id.equals(selected.id);

			int bg = isSel ? 0xEE232B3D : (isHover ? 0xEE1F2638 : 0xCC151822);
			g.fill(cx + 1, cy + 1, cx + m.cellSize() - 1, cy + m.cellSize() - 1, bg);
			if (isSel) {
				StudioThemeRenderer.drawAccentOutline(g, cx + 1, cy + 1, m.cellSize() - 2, m.cellSize() - 2, 255);
			} else if (isHover) {
				g.outline(cx + 1, cy + 1, m.cellSize() - 2, m.cellSize() - 2, StudioThemeConfig.get().getAccentArgb(0.5f, 225));
			} else {
				g.outline(cx + 1, cy + 1, m.cellSize() - 2, m.cellSize() - 2,
						entry.saved ? 0xAA4CD98A : StudioThemeRenderer.borderSubtle());
			}

			ItemStack icon = getIcon(entry);
			int itemX = cx + (m.cellSize() - 16) / 2;
			int itemY = cy + (m.cellSize() - 16) / 2;
			g.item(icon, itemX, itemY);

			if (entry.saved) {
				g.fill(cx + m.cellSize() - 5, cy + 2, cx + m.cellSize() - 2, cy + 5, 0xFF5EE88A);
			}

			if (isHover) {
				hoveredEntry = entry;
			}
		}
		g.disableScissor();

		if (m.maxScroll() > 0) {
			int sbX = x + w - 6;
			int sbY = y + 2;
			int sbH = h - 4;
			g.fill(sbX, sbY, sbX + 4, sbY + sbH, 0x661E2230);
			int totalH = m.totalRows() * m.cellSize();
			int thumbH = Math.max(14, (int) ((m.viewH() / (double) totalH) * sbH));
			int thumbY = sbY + (int) ((scrollOffset / m.maxScroll()) * (sbH - thumbH));
			g.fill(sbX, thumbY, sbX + 4, thumbY + thumbH, StudioThemeConfig.get().getAccentArgb(0.5f, 225));
		}

		if (hoveredEntry != null) {
			List<Component> tip = new ArrayList<>();
			tip.add(Component.literal(hoveredEntry.name).withStyle(ChatFormatting.WHITE));
			if (hoveredEntry.category != null && !hoveredEntry.category.isBlank()) {
				tip.add(Component.literal("Category: " + hoveredEntry.category).withStyle(ChatFormatting.AQUA));
			}
			if (hoveredEntry.tags != null && !hoveredEntry.tags.isBlank()) {
				tip.add(Component.literal("Tags: " + hoveredEntry.tags).withStyle(ChatFormatting.GRAY));
			}
			if (hoveredEntry.saved) {
				tip.add(Component.literal("Saved locally").withStyle(ChatFormatting.GREEN));
			}
			if (onContextMenu != null) {
				tip.add(Component.literal("Left-Click: Select  •  Right-Click: Options Menu").withStyle(ChatFormatting.YELLOW));
			} else if (onRightClickEdit != null) {
				tip.add(Component.literal("Left-Click: Equip  •  Right-Click: Edit in Skin Editor").withStyle(ChatFormatting.YELLOW));
			} else {
				tip.add(Component.literal("Click to load into Head Skin Editor").withStyle(ChatFormatting.YELLOW));
			}
			g.setTooltipForNextFrame(font, tip, Optional.empty(), StudioViewport.toScreenX(g, mouseX), StudioViewport.toScreenY(g, mouseY));
		}
	}

	@Override
	protected boolean isValidClickButton(MouseButtonInfo info) {
		return info.button() == InputConstants.MOUSE_BUTTON_LEFT
				|| ((onRightClickEdit != null || onContextMenu != null) && info.button() == InputConstants.MOUSE_BUTTON_RIGHT);
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean doubleClick) {
		if (!active || !visible || entries.isEmpty()) return;
		Metrics m = computeMetrics();
		double mx = event.x();
		double my = event.y();

		if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && m.maxScroll() > 0 && mx >= getX() + getWidth() - 9) {
			draggingScrollbar = true;
			updateScrollFromMouse(my, m);
			return;
		}

		if (mx < m.startX() || mx >= m.startX() + m.cols() * m.cellSize() || my < m.startY() || my >= m.startY() + m.viewH()) {
			return;
		}
		int col = (int) Math.floor((mx - m.startX()) / m.cellSize());
		int row = (int) Math.floor((my - m.startY() + scrollOffset) / m.cellSize());
		if (col < 0 || col >= m.cols() || row < 0) return;
		int idx = row * m.cols() + col;
		if (idx >= 0 && idx < entries.size()) {
			selected = entries.get(idx);
			if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
				if (onContextMenu != null) {
					onContextMenu.onRightClickEntry(selected, mx, my);
				} else if (onRightClickEdit != null) {
					onRightClickEdit.accept(selected);
				}
			} else if (onSelect != null) {
				onSelect.accept(selected);
			}
		}
	}

	private void updateScrollFromMouse(double my, Metrics m) {
		double ratio = Math.clamp((my - (getY() + 2)) / Math.max(1.0, getHeight() - 4), 0.0, 1.0);
		scrollOffset = ratio * m.maxScroll();
		clampScroll();
	}

	@Override
	protected void onDrag(MouseButtonEvent event, double dragX, double dragY) {
		if (draggingScrollbar) {
			updateScrollFromMouse(event.y(), computeMetrics());
		}
	}

	@Override
	public void onRelease(MouseButtonEvent event) {
		draggingScrollbar = false;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (!active || !visible || !isMouseOver(mouseX, mouseY)) return false;
		Metrics m = computeMetrics();
		if (m.maxScroll() <= 0) return false;
		scrollOffset -= scrollY * 24.0;
		clampScroll();
		return true;
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput narration) {
		defaultButtonNarrationText(narration);
	}
}
