package com.mopo.fabriclib.client.gui.widget;

import com.mopo.fabriclib.client.config.StudioThemeConfig;
import com.mopo.fabriclib.client.gui.StudioThemeRenderer;
import com.mopo.fabriclib.client.gui.StudioViewport;
import com.mopo.fabriclib.client.util.SafeItemRenderHelper;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.Collections;
import java.util.Set;

public class PlayerInventoryGridWidget extends AbstractWidget {
	@FunctionalInterface
	public interface SlotClickListener {
		void onSlotClick(int invSlot, int button, boolean doubleClick, boolean shiftDown);
	}

	@FunctionalInterface
	public interface PointerSlotListener {
		void onSlotMouseDown(int invSlot, int button, boolean doubleClick, boolean shiftDown, boolean ctrlDown, double mouseX, double mouseY);
	}

	@FunctionalInterface
	public interface DragStartListener {
		void onMouseDownSlot(int invSlot, ItemStack stack, double mouseX, double mouseY);
	}

	private static final int COLS = 9;
	private static final int ROWS = 4; // 3 main rows (9..35) + 1 hotbar row (0..8)
	private static final int HOTBAR_GAP = 4;

	private final SlotClickListener clickListener;
	private PointerSlotListener pointerListener;
	private DragStartListener dragStartListener;

	private int selectedSlot = -1;
	private int dropHighlightSlot = -1;
	private Set<Integer> multiHighlightSlots = Collections.emptySet();

	public PlayerInventoryGridWidget(int x, int y, int width, int height, SlotClickListener clickListener) {
		super(x, y, width, height, Component.literal("Player Inventory"));
		this.clickListener = clickListener;
	}

	public void setDragStartListener(DragStartListener listener) {
		this.dragStartListener = listener;
	}

	public void setSelectedSlot(int slot) {
		this.selectedSlot = slot;
	}

	public void setDropHighlightSlot(int slot) {
		this.dropHighlightSlot = slot;
	}

	public void setMultiHighlightSlots(Set<Integer> slots) {
		this.multiHighlightSlots = slots == null ? Collections.emptySet() : slots;
	}

	public void setPointerListener(PointerSlotListener listener) {
		this.pointerListener = listener;
	}

	private record GridMetrics(int cellSize, int startX, int startY) {
		int cellY(int row) {
			return startY + row * cellSize + (row == 3 ? HOTBAR_GAP : 0);
		}
	}

	private GridMetrics computeMetrics() {
		int padX = 3;
		int padY = 3;
		int availW = Math.max(24, getWidth() - padX * 2);
		int availH = Math.max(24, getHeight() - HOTBAR_GAP - padY * 2);
		int cellSize = Math.clamp(Math.min(availW / COLS, availH / ROWS), 12, 22);
		int gridW = COLS * cellSize;
		int gridH = ROWS * cellSize + HOTBAR_GAP;
		int startX = getX() + Math.max(padX, (getWidth() - gridW) / 2);
		int startY = getY() + Math.max(padY, (getHeight() - gridH) / 2);
		return new GridMetrics(cellSize, startX, startY);
	}

	private static int visualCellToInvSlot(int row, int col) {
		if (row == 3) {
			return col; // Hotbar: 0..8
		}
		return 9 + row * COLS + col; // Main inventory: 9..35
	}

	public int getSlotAt(double mouseX, double mouseY) {
		if (!isMouseOver(mouseX, mouseY)) return -1;
		GridMetrics m = computeMetrics();
		int col = (int) Math.floor((mouseX - m.startX()) / m.cellSize());
		if (col < 0 || col >= COLS) return -1;

		for (int row = 0; row < ROWS; row++) {
			int cy = m.cellY(row);
			if (mouseY >= cy && mouseY < cy + m.cellSize()) {
				return visualCellToInvSlot(row, col);
			}
		}
		return -1;
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		Minecraft mc = Minecraft.getInstance();
		Font font = mc.font;
		int x = getX();
		int y = getY();
		int w = getWidth();
		int h = getHeight();

		g.fill(x, y, x + w, y + h, 0xCC0F1219);
		g.outline(x, y, w, h, StudioThemeRenderer.borderSubtle());

		if (mc.player == null) {
			g.centeredText(font, Component.literal("Join a world to view inventory"), x + w / 2, y + h / 2 - 4, StudioThemeRenderer.textMuted());
			return;
		}

		Inventory inv = mc.player.getInventory();
		int heldHotbar = inv.getSelectedSlot();
		GridMetrics m = computeMetrics();

		g.enableScissor(x + 1, y + 1, x + w - 1, y + h - 1);
		int divY = m.cellY(3) - HOTBAR_GAP / 2;
		g.horizontalLine(m.startX(), m.startX() + COLS * m.cellSize() - 1, divY, 0x55454E66);

		ItemStack hoveredStack = ItemStack.EMPTY;
		for (int row = 0; row < ROWS; row++) {
			int cy = m.cellY(row);
			for (int col = 0; col < COLS; col++) {
				int invSlot = visualCellToInvSlot(row, col);
				int cx = m.startX() + col * m.cellSize();

				boolean isHover = mouseX >= cx && mouseX < cx + m.cellSize() && mouseY >= cy && mouseY < cy + m.cellSize()
						&& mouseX >= x + 1 && mouseX < x + w - 1 && mouseY >= y + 1 && mouseY < y + h - 1;
				boolean isSel = invSlot == selectedSlot;
				boolean isDrop = invSlot == dropHighlightSlot || multiHighlightSlots.contains(invSlot);
				boolean isHeld = invSlot == heldHotbar;

				int bg = isDrop ? 0xEE2B3A55 : (isSel ? 0xEE222A3D : (isHover ? 0xEE1B2233 : 0xCC161923));
				g.fill(cx + 1, cy + 1, cx + m.cellSize() - 1, cy + m.cellSize() - 1, bg);
				if (isDrop || isSel) {
					StudioThemeRenderer.drawAccentOutline(g, cx + 1, cy + 1, m.cellSize() - 2, m.cellSize() - 2, 245);
				} else if (isHover) {
					g.outline(cx + 1, cy + 1, m.cellSize() - 2, m.cellSize() - 2, StudioThemeConfig.get().getAccentArgb(0.5f, 210));
				} else {
					g.outline(cx + 1, cy + 1, m.cellSize() - 2, m.cellSize() - 2,
							isHeld ? 0xAAFFD166 : StudioThemeRenderer.borderSubtle());
				}

				ItemStack stack = inv.getItem(invSlot);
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
						int ix = cx + (m.cellSize() - 16) / 2;
						int iy = cy + (m.cellSize() - 16) / 2;
						g.item(displayStack, ix, iy);
						g.itemDecorations(font, displayStack, ix, iy);
					}
					if (isHover) {
						hoveredStack = displayStack;
					}
				}
			}
		}
		g.disableScissor();

		if (!hoveredStack.isEmpty()) {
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
		if (!active || !visible) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;

		int slot = getSlotAt(event.x(), event.y());
		if (slot < 0) return;

		selectedSlot = slot;
		if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && dragStartListener != null) {
			ItemStack stack = mc.player.getInventory().getItem(slot);
			if (!stack.isEmpty()) {
				dragStartListener.onMouseDownSlot(slot, stack, event.x(), event.y());
			}
		}
		if (pointerListener != null) {
			pointerListener.onSlotMouseDown(slot, event.button(), doubleClick, event.hasShiftDown(), event.hasControlDown(), event.x(), event.y());
		} else if (clickListener != null) {
			clickListener.onSlotClick(slot, event.button(), doubleClick, event.hasShiftDown());
		}
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput narration) {
		defaultButtonNarrationText(narration);
	}
}
