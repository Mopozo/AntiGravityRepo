package com.mopo.fabriclib.client.gui.widget;

import com.mopo.fabriclib.client.config.StudioThemeConfig;
import com.mopo.fabriclib.client.gui.StudioThemeRenderer;
import com.mopo.fabriclib.client.gui.StudioViewport;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Scrollable visual catalog of all registered Minecraft blocks and items.
 */
public class ItemCatalogGridWidget extends AbstractWidget {
	public enum Category {
		ALL("All"),
		BLOCKS("Blocks"),
		GEAR("Gear & Tools"),
		FOOD("Food & Potions"),
		OTHER("Items");

		public final String label;

		Category(String label) {
			this.label = label;
		}
	}

	private record CatalogEntry(Item item, ItemStack icon, String idStr, String nameStr,
	                            String idLower, String nameLower, Category category) {
	}

	private static List<CatalogEntry> cachedCatalog = null;

	private final Consumer<Item> onSelect;
	private List<CatalogEntry> filtered = new ArrayList<>();
	private Category activeCategory = Category.ALL;
	private String searchQuery = "";
	private Item selectedItem = Items.AIR;
	private double scrollOffset = 0.0;
	private boolean draggingScrollbar = false;

	public ItemCatalogGridWidget(int x, int y, int width, int height, Consumer<Item> onSelect) {
		super(x, y, width, height, Component.literal("Block & Item Catalog"));
		this.onSelect = onSelect;
		ensureCatalogBuilt();
		applyFilter();
	}

	private static synchronized void ensureCatalogBuilt() {
		if (cachedCatalog != null) return;
		List<CatalogEntry> built = new ArrayList<>(1600);
		for (Item item : BuiltInRegistries.ITEM) {
			if (item == Items.AIR) continue;
			Identifier key = BuiltInRegistries.ITEM.getKey(item);
			ItemStack stack = item.getDefaultInstance();
			String name = item.getName(stack).getString();
			Category cat = classify(item, stack);
			built.add(new CatalogEntry(
					item,
					stack,
					key.toString(),
					name,
					key.toString().toLowerCase(Locale.ROOT),
					name.toLowerCase(Locale.ROOT),
					cat
			));
		}
		built.sort(Comparator.comparing(CatalogEntry::nameLower));
		cachedCatalog = built;
	}

	private static Category classify(Item item, ItemStack stack) {
		if (item instanceof BlockItem) {
			return Category.BLOCKS;
		}
		if (stack.has(DataComponents.EQUIPPABLE)
				|| stack.has(DataComponents.TOOL)
				|| stack.has(DataComponents.WEAPON)
				|| stack.has(DataComponents.PIERCING_WEAPON)
				|| stack.has(DataComponents.KINETIC_WEAPON)
				|| item == Items.BOW
				|| item == Items.CROSSBOW
				|| item == Items.TRIDENT
				|| item == Items.MACE
				|| item == Items.SHIELD
				|| item == Items.ELYTRA) {
			return Category.GEAR;
		}
		if (stack.has(DataComponents.FOOD) || stack.has(DataComponents.POTION_CONTENTS)) {
			return Category.FOOD;
		}
		return Category.OTHER;
	}

	public void setFilter(Category category, String query) {
		this.activeCategory = category == null ? Category.ALL : category;
		this.searchQuery = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
		this.scrollOffset = 0.0;
		applyFilter();
	}

	public void setSelectedItem(Item item) {
		this.selectedItem = item == null ? Items.AIR : item;
	}

	public int getResultCount() {
		return filtered.size();
	}

	private void applyFilter() {
		String[] tokens = searchQuery.isEmpty() ? new String[0] : searchQuery.split("\\s+");
		List<CatalogEntry> out = new ArrayList<>();
		for (CatalogEntry entry : cachedCatalog) {
			if (activeCategory != Category.ALL && entry.category() != activeCategory) {
				continue;
			}
			boolean match = true;
			for (String tok : tokens) {
				if (!entry.nameLower().contains(tok) && !entry.idLower().contains(tok)) {
					match = false;
					break;
				}
			}
			if (match) {
				out.add(entry);
			}
		}
		this.filtered = out;
		clampScroll();
	}

	private record Metrics(int cols, int cellSize, int totalRows, int startX, int startY, int viewH, int maxScroll) {
	}

	private Metrics computeMetrics() {
		int padX = 3;
		int viewH = Math.max(18, getHeight() - 4);
		int cellSize = Math.clamp(Math.min(24, getWidth() - padX * 2), 18, 24);
		int availWNoSb = Math.max(cellSize, getWidth() - padX * 2);
		int colsNoSb = Math.max(1, availWNoSb / cellSize);
		int rowsNoSb = Math.max(1, (int) Math.ceil(Math.max(1, filtered.size()) / (double) colsNoSb));
		boolean needsScroll = rowsNoSb * cellSize > viewH;

		int sbReserve = needsScroll ? 8 : 0;
		int availW = Math.max(cellSize, getWidth() - padX * 2 - sbReserve);
		int cols = Math.max(1, availW / cellSize);
		int totalRows = Math.max(1, (int) Math.ceil(Math.max(1, filtered.size()) / (double) cols));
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

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		Font font = Minecraft.getInstance().font;
		int x = getX();
		int y = getY();
		int w = getWidth();
		int h = getHeight();

		g.fill(x, y, x + w, y + h, 0xCC101219);
		g.outline(x, y, w, h, StudioThemeRenderer.borderSubtle());

		if (filtered.isEmpty()) {
			g.centeredText(font, Component.literal("No matching blocks or items."), x + w / 2, y + (h - font.lineHeight) / 2, StudioThemeRenderer.textMuted());
			return;
		}

		clampScroll();
		Metrics m = computeMetrics();
		int scrollPx = (int) Math.round(scrollOffset);
		CatalogEntry hovered = null;

		g.enableScissor(x + 1, y + 1, x + w - 1, y + h - 1);
		for (int i = 0; i < filtered.size(); i++) {
			int r = i / m.cols();
			int c = i % m.cols();
			int cx = m.startX() + c * m.cellSize();
			int cy = m.startY() + r * m.cellSize() - scrollPx;

			if (cy + m.cellSize() < m.startY() || cy > m.startY() + m.viewH()) {
				continue;
			}

			CatalogEntry entry = filtered.get(i);
			boolean isHover = mouseX >= cx && mouseX < cx + m.cellSize()
					&& mouseY >= Math.max(m.startY(), cy) && mouseY < Math.min(m.startY() + m.viewH(), cy + m.cellSize());
			boolean isSel = entry.item() == selectedItem;

			int bg = isSel ? 0xEE232B3D : (isHover ? 0xEE1F2638 : 0xCC151822);
			g.fill(cx + 1, cy + 1, cx + m.cellSize() - 1, cy + m.cellSize() - 1, bg);
			if (isSel) {
				StudioThemeRenderer.drawAccentOutline(g, cx + 1, cy + 1, m.cellSize() - 2, m.cellSize() - 2, 255);
			} else if (isHover) {
				g.outline(cx + 1, cy + 1, m.cellSize() - 2, m.cellSize() - 2, StudioThemeConfig.get().getAccentArgb(0.5f, 225));
			} else {
				g.outline(cx + 1, cy + 1, m.cellSize() - 2, m.cellSize() - 2, StudioThemeRenderer.borderSubtle());
			}

			int itemX = cx + (m.cellSize() - 16) / 2;
			int itemY = cy + (m.cellSize() - 16) / 2;
			g.item(entry.icon(), itemX, itemY);

			if (isHover) {
				hovered = entry;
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

		if (hovered != null) {
			List<Component> tip = List.of(
					Component.literal(hovered.nameStr()).withStyle(ChatFormatting.WHITE),
					Component.literal(hovered.idStr()).withStyle(ChatFormatting.GRAY),
					Component.literal("Category: " + hovered.category().label).withStyle(ChatFormatting.AQUA),
					Component.literal("Click to set item material").withStyle(ChatFormatting.YELLOW)
			);
			g.setTooltipForNextFrame(font, tip, Optional.empty(), StudioViewport.toScreenX(g, mouseX), StudioViewport.toScreenY(g, mouseY));
		}
	}

	@Override
	protected boolean isValidClickButton(MouseButtonInfo info) {
		return info.button() == InputConstants.MOUSE_BUTTON_LEFT;
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean doubleClick) {
		if (!active || !visible || filtered.isEmpty()) return;
		Metrics m = computeMetrics();
		double mx = event.x();
		double my = event.y();

		if (m.maxScroll() > 0 && mx >= getX() + getWidth() - 9) {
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
		if (idx >= 0 && idx < filtered.size()) {
			Item chosen = filtered.get(idx).item();
			selectedItem = chosen;
			if (onSelect != null) {
				onSelect.accept(chosen);
			}
		}
	}

	private void updateScrollFromMouse(double mouseY, Metrics m) {
		int sbY = getY() + 2;
		int sbH = Math.max(1, getHeight() - 4);
		double ratio = Math.clamp((mouseY - sbY) / sbH, 0.0, 1.0);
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
		scrollOffset -= scrollY * 24.0 * 1.8;
		clampScroll();
		return true;
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput narration) {
		defaultButtonNarrationText(narration);
	}
}
