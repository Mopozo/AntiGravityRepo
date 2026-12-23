package com.mopo.fabriclib.client.gui.widget;

import com.mopo.fabriclib.client.config.StudioThemeConfig;
import com.mopo.fabriclib.client.gui.StudioThemeRenderer;
import com.mopo.fabriclib.client.gui.StudioViewport;
import com.mopo.fabriclib.client.preset.VaultStorage;
import com.mopo.fabriclib.client.util.SafeItemRenderHelper;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.Collections;
import java.util.Set;
import java.util.function.Supplier;

public class VaultGridWidget extends AbstractWidget {
	@FunctionalInterface
	public interface SlotListener {
		void onSlotClicked(int slotIndex, int button, boolean doubleClick, boolean shiftDown);
	}

	@FunctionalInterface
	public interface PointerSlotListener {
		void onSlotMouseDown(int slotIndex, int button, boolean doubleClick, boolean shiftDown, boolean ctrlDown, double mouseX, double mouseY);
	}

	@FunctionalInterface
	public interface ExtendedPointerSlotListener {
		void onSlotMouseDown(int slotIndex, int button, boolean doubleClick, boolean shiftDown, boolean ctrlDown, boolean altDown, double mouseX, double mouseY);
	}

	@FunctionalInterface
	public interface DragStartListener {
		void onMouseDownSlot(int slotIndex, ItemStack stack, double mouseX, double mouseY);
	}

	private VaultStorage.VaultPage page;
	private final Supplier<HolderLookup.Provider> registriesSupplier;
	private final SlotListener onSlotClick;
	private PointerSlotListener pointerListener;
	private ExtendedPointerSlotListener extendedPointerListener;
	private DragStartListener dragStartListener;
	private int selectedSlot = -1;
	private int dropHighlightSlot = -1;
	private Set<Integer> multiHighlightSlots = Collections.emptySet();
	private Set<Integer> multiSelectedSlots = Collections.emptySet();
	private double scrollOffset = 0;
	private boolean draggingScrollbar = false;

	public VaultGridWidget(int x, int y, int width, int height,
	                       Supplier<HolderLookup.Provider> registriesSupplier,
	                       SlotListener onSlotClick) {
		super(x, y, width, height, Component.literal("Vault Grid"));
		this.registriesSupplier = registriesSupplier;
		this.onSlotClick = onSlotClick;
	}

	public void setPage(VaultStorage.VaultPage page) {
		this.page = page;
		if (page == null || selectedSlot >= page.totalSlots) {
			selectedSlot = -1;
		}
		clampScroll();
	}

	public VaultStorage.VaultPage getPage() {
		return page;
	}

	public int getSelectedSlot() {
		return selectedSlot;
	}

	public void setSelectedSlot(int slot) {
		this.selectedSlot = slot;
	}

	public void setDragStartListener(DragStartListener listener) {
		this.dragStartListener = listener;
	}

	public void setDropHighlightSlot(int slot) {
		this.dropHighlightSlot = slot;
	}

	public void setMultiHighlightSlots(Set<Integer> slots) {
		this.multiHighlightSlots = slots == null ? Collections.emptySet() : slots;
	}

	public void setMultiSelectedSlots(Set<Integer> slots) {
		this.multiSelectedSlots = slots == null ? Collections.emptySet() : slots;
	}

	public void setPointerListener(PointerSlotListener listener) {
		this.pointerListener = listener;
	}

	public void setExtendedPointerListener(ExtendedPointerSlotListener listener) {
		this.extendedPointerListener = listener;
	}

	public int getSlotAt(double mx, double my) {
		if (page == null || !isMouseOver(mx, my)) return -1;
		GridMetrics m = computeMetrics();
		if (m.maxScroll() > 0 && mx >= getX() + getWidth() - 9) return -1;
		if (mx < m.startX() || mx >= m.startX() + m.gridW() || my < m.startY() || my >= m.startY() + m.viewH()) {
			return -1;
		}
		int col = (int) Math.floor((mx - m.startX()) / m.cellSize());
		int row = (int) Math.floor((my - m.startY() + scrollOffset) / m.cellSize());
		if (col < 0 || col >= m.cols() || row < 0) return -1;
		int idx = row * m.cols() + col;
		return (idx >= 0 && idx < page.totalSlots) ? idx : -1;
	}

	private record GridMetrics(int cellSize, int gridW, int viewH, int startX, int startY,
	                           int cols, int totalRows, int maxScroll) {
	}

	private GridMetrics computeMetrics() {
		if (page == null) {
			return new GridMetrics(20, 0, 0, getX(), getY(), 1, 1, 0);
		}
		int cols = Math.max(1, page.gridCols);
		int visRows = Math.max(1, page.gridRows);
		int totalRows = Math.max(1, (int) Math.ceil(page.totalSlots / (double) cols));

		int innerPad = 3;
		int availH = Math.max(16, getHeight() - innerPad * 2);
		int availWNoSb = Math.max(16, getWidth() - innerPad * 2);
		int cellNoSb = Math.clamp(Math.min(availWNoSb / cols, availH / visRows), 12, 28);
		int viewHNoSb = Math.min(availH, visRows * cellNoSb);
		boolean needsScroll = totalRows * cellNoSb > viewHNoSb;

		int sbReserve = needsScroll ? 8 : 0;
		int availW = Math.max(16, getWidth() - innerPad * 2 - sbReserve);
		int cellSize = Math.clamp(Math.min(availW / cols, availH / visRows), 12, 28);

		int gridW = cols * cellSize;
		int viewH = Math.min(availH, visRows * cellSize);
		int totalH = totalRows * cellSize;
		int maxScroll = Math.max(0, totalH - viewH);
		if (maxScroll > 0 && sbReserve == 0) {
			sbReserve = 8;
			availW = Math.max(16, getWidth() - innerPad * 2 - sbReserve);
			cellSize = Math.clamp(Math.min(availW / cols, availH / visRows), 12, 28);
			gridW = cols * cellSize;
			viewH = Math.min(availH, visRows * cellSize);
			totalH = totalRows * cellSize;
			maxScroll = Math.max(0, totalH - viewH);
		}

		int usableW = getWidth() - sbReserve;
		int startX = getX() + Math.max(innerPad, (usableW - gridW) / 2);
		int startY = getY() + Math.max(innerPad, (getHeight() - viewH) / 2);
		return new GridMetrics(cellSize, gridW, viewH, startX, startY, cols, totalRows, maxScroll);
	}

	private void clampScroll() {
		GridMetrics m = computeMetrics();
		scrollOffset = Math.clamp(scrollOffset, 0.0, m.maxScroll());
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

		if (page == null) {
			g.centeredText(font, Component.literal("No page selected — click + Page to create one"),
					x + w / 2, y + (h - font.lineHeight) / 2, StudioThemeRenderer.textMuted());
			return;
		}

		clampScroll();
		GridMetrics m = computeMetrics();
		HolderLookup.Provider registries = registriesSupplier.get();

		int hoveredSlot = -1;
		ItemStack hoveredStack = ItemStack.EMPTY;

		int scX0 = Math.max(x + 1, m.startX() - 1);
		int scY0 = Math.max(y + 1, m.startY() - 1);
		int scX1 = Math.min(x + w - (m.maxScroll() > 0 ? 8 : 1), m.startX() + m.gridW() + 1);
		int scY1 = Math.min(y + h - 1, m.startY() + m.viewH() + 1);
		if (scX1 <= scX0 || scY1 <= scY0) return;

		g.enableScissor(scX0, scY0, scX1, scY1);
		int totalCells = m.totalRows() * m.cols();
		int scrollPx = (int) Math.round(scrollOffset);

		for (int cell = 0; cell < totalCells; cell++) {
			int r = cell / m.cols();
			int c = cell % m.cols();
			int cx = m.startX() + c * m.cellSize();
			int cy = m.startY() + r * m.cellSize() - scrollPx;

			if (cy + m.cellSize() < m.startY() || cy > m.startY() + m.viewH()) {
				continue;
			}

			boolean inPage = cell < page.totalSlots;
			if (!inPage) {
				g.fill(cx + 1, cy + 1, cx + m.cellSize() - 1, cy + m.cellSize() - 1, 0x440B0C10);
				g.outline(cx + 1, cy + 1, m.cellSize() - 2, m.cellSize() - 2, 0x44222634);
				continue;
			}

			boolean isHover = mouseX >= cx && mouseX < cx + m.cellSize()
					&& mouseY >= Math.max(scY0, cy) && mouseY < Math.min(scY1, cy + m.cellSize())
					&& mouseX >= scX0 && mouseX < scX1;
			boolean isSel = cell == selectedSlot;
			boolean isMultiSel = multiSelectedSlots.contains(cell);
			boolean isDrop = cell == dropHighlightSlot || multiHighlightSlots.contains(cell);

			int slotBg = isDrop ? 0xEE2C3B58
					: (isMultiSel ? 0xEE1F324D : (isSel ? 0xEE232B3D : (isHover ? 0xEE1E2433 : 0xDD151822)));
			g.fill(cx + 1, cy + 1, cx + m.cellSize() - 1, cy + m.cellSize() - 1, slotBg);
			if (isDrop || isSel || isMultiSel) {
				StudioThemeRenderer.drawAccentOutline(g, cx + 1, cy + 1, m.cellSize() - 2, m.cellSize() - 2, isMultiSel ? 255 : 240);
			} else {
				g.outline(cx + 1, cy + 1, m.cellSize() - 2, m.cellSize() - 2,
						isHover ? StudioThemeConfig.get().getAccentArgb(0.5f, 210) : StudioThemeRenderer.borderSubtle());
			}
			if (isMultiSel) {
				g.fill(cx + 2, cy + 2, cx + 5, cy + 5, StudioThemeConfig.get().getAccentArgb(0.6f, 255));
			}

			ItemStack stack = VaultStorage.getSlotItem(page, cell, registries);
			if (!stack.isEmpty()) {
				ItemStack displayStack = SafeItemRenderHelper.forDisplay(stack);
				if (m.cellSize() < 18) {
					float scale = Math.max(0.5f, (m.cellSize() - 2) / 16.0f);
					float off = (m.cellSize() - 16.0f * scale) * 0.5f;
					g.pose().pushMatrix();
					g.pose().translate(cx + off, cy + off);
					g.pose().scale(scale, scale);
					g.item(displayStack, 0, 0);
					g.itemDecorations(font, displayStack, 0, 0);
					g.pose().popMatrix();
				} else {
					int itemX = cx + (m.cellSize() - 16) / 2;
					int itemY = cy + (m.cellSize() - 16) / 2;
					g.item(displayStack, itemX, itemY);
					g.itemDecorations(font, displayStack, itemX, itemY);
				}
				if (isHover) {
					hoveredSlot = cell;
					hoveredStack = displayStack;
				}
			}
		}
		g.disableScissor();

		// Scrollbar if totalSlots > visible grid capacity
		if (m.maxScroll() > 0) {
			int sbX = x + w - 7;
			int sbY = m.startY();
			int sbH = m.viewH();
			g.fill(sbX, sbY, sbX + 4, sbY + sbH, 0x661E2230);
			int totalH = m.totalRows() * m.cellSize();
			int thumbH = Math.max(14, (int) ((m.viewH() / (double) totalH) * sbH));
			int thumbY = sbY + (int) ((scrollOffset / m.maxScroll()) * (sbH - thumbH));
			g.fill(sbX, thumbY, sbX + 4, thumbY + thumbH, StudioThemeConfig.get().getAccentArgb(0.5f, 225));
		}

		if (hoveredSlot >= 0 && !hoveredStack.isEmpty()) {
			g.setTooltipForNextFrame(font, hoveredStack, StudioViewport.toScreenX(g, mouseX), StudioViewport.toScreenY(g, mouseY));
		}
	}

	@Override
	protected boolean isValidClickButton(MouseButtonInfo info) {
		return info.button() == InputConstants.MOUSE_BUTTON_LEFT
				|| info.button() == InputConstants.MOUSE_BUTTON_RIGHT
				|| info.button() == InputConstants.MOUSE_BUTTON_MIDDLE;
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean doubleClick) {
		if (!active || !visible || page == null) return;
		GridMetrics m = computeMetrics();
		double mx = event.x();
		double my = event.y();
		boolean leftClick = event.button() == InputConstants.MOUSE_BUTTON_LEFT;

		if (leftClick && m.maxScroll() > 0 && mx >= getX() + getWidth() - 9) {
			draggingScrollbar = true;
			updateScrollFromMouse(my, m);
			return;
		}

		if (mx < m.startX() || mx >= m.startX() + m.gridW() || my < m.startY() || my >= m.startY() + m.viewH()) {
			return;
		}

		int col = (int) Math.floor((mx - m.startX()) / m.cellSize());
		int row = (int) Math.floor((my - m.startY() + scrollOffset) / m.cellSize());
		if (col < 0 || col >= m.cols() || row < 0) return;
		int idx = row * m.cols() + col;
		if (idx >= 0 && idx < page.totalSlots) {
			selectedSlot = idx;
			if (leftClick && !event.hasAltDown() && dragStartListener != null) {
				ItemStack st = VaultStorage.getSlotItem(page, idx, registriesSupplier.get());
				if (!st.isEmpty()) {
					dragStartListener.onMouseDownSlot(idx, st, mx, my);
				}
			}
			if (extendedPointerListener != null) {
				extendedPointerListener.onSlotMouseDown(idx, event.button(), doubleClick, event.hasShiftDown(), event.hasControlDown(), event.hasAltDown(), mx, my);
			} else if (pointerListener != null) {
				pointerListener.onSlotMouseDown(idx, event.button(), doubleClick, event.hasShiftDown(), event.hasControlDown(), mx, my);
			} else if (onSlotClick != null) {
				onSlotClick.onSlotClicked(idx, event.button(), doubleClick, event.hasShiftDown());
			}
		}
	}

	private void updateScrollFromMouse(double mouseY, GridMetrics m) {
		double ratio = Math.clamp((mouseY - m.startY()) / Math.max(1.0, m.viewH()), 0.0, 1.0);
		scrollOffset = ratio * m.maxScroll();
		clampScroll();
	}

	@Override
	protected void onDrag(MouseButtonEvent event, double dragX, double dragY) {
		if (draggingScrollbar && page != null) {
			updateScrollFromMouse(event.y(), computeMetrics());
		}
	}

	@Override
	public void onRelease(MouseButtonEvent event) {
		draggingScrollbar = false;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (!active || !visible || page == null || !isMouseOver(mouseX, mouseY)) return false;
		GridMetrics m = computeMetrics();
		if (m.maxScroll() <= 0) return false;
		scrollOffset -= scrollY * Math.max(16, m.cellSize());
		clampScroll();
		return true;
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput narration) {
		defaultButtonNarrationText(narration);
	}
}
