package com.mopo.fabriclib.client.gui.widget;

import com.mopo.fabriclib.client.config.StudioThemeConfig;
import com.mopo.fabriclib.client.gui.StudioThemeRenderer;
import com.mopo.fabriclib.client.preset.VaultStorage;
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
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

public class VaultTreeWidget extends AbstractWidget {
	public enum NodeType {
		FOLDER,
		CATEGORY,
		PAGE
	}

	public enum DropPosition {
		NONE,
		BEFORE,
		INTO,
		AFTER
	}

	public record TreeNode(NodeType type, int depth, String folderId, String category, VaultStorage.VaultPage page,
	                       String label, String countBadge, boolean expanded, boolean selected) {
	}

	@FunctionalInterface
	public interface ContextMenuListener {
		void onRightClickNode(TreeNode node, double mouseX, double mouseY);
	}

	@FunctionalInterface
	public interface DragStartListener {
		void onMouseDownNode(TreeNode node, double mouseX, double mouseY);
	}

	private static final int ROW_H = 16;

	private final List<TreeNode> nodes = new ArrayList<>();
	private final Set<String> expandedFolders = new HashSet<>();
	private final Set<String> collapsedCategories = new HashSet<>();

	private String selectedCategoryKey = null;
	private String selectedCategoryName = "General";
	private NodeType lastSelectedType = NodeType.PAGE;
	private String lastSelectedFolderId = null;

	private double scrollOffset = 0;
	private boolean draggingScrollbar = false;
	private boolean initialAutoExpandDone = false;

	private TreeNode dropTargetHighlight = null;
	private DropPosition dropPosition = DropPosition.NONE;
	private boolean dropRootHighlight = false;
	private TreeNode pendingClickNode = null;
	private double pendingClickX = 0.0;
	private boolean pendingDoubleClick = false;

	private final Consumer<TreeNode> onNodeActivated;
	private ContextMenuListener contextMenuListener;
	private DragStartListener dragStartListener;

	public VaultTreeWidget(int x, int y, int width, int height, Consumer<TreeNode> onNodeActivated) {
		super(x, y, width, height, Component.literal("Vault Explorer"));
		this.onNodeActivated = onNodeActivated;
		VaultStorage.VaultFolder active = VaultStorage.getActiveFolder();
		if (active != null) {
			expandedFolders.add(active.id);
		}
	}

	public void setContextMenuListener(ContextMenuListener listener) {
		this.contextMenuListener = listener;
	}

	public void setDragStartListener(DragStartListener listener) {
		this.dragStartListener = listener;
	}

	public void setDropHighlight(TreeNode target, boolean rootHighlight) {
		setDropHighlight(target, target != null ? DropPosition.INTO : DropPosition.NONE, rootHighlight);
	}

	public void setDropHighlight(TreeNode target, DropPosition position, boolean rootHighlight) {
		this.dropTargetHighlight = target;
		this.dropPosition = target == null ? DropPosition.NONE : (position == null ? DropPosition.INTO : position);
		this.dropRootHighlight = rootHighlight;
	}

	public void cancelPendingActivation() {
		this.pendingClickNode = null;
		this.pendingDoubleClick = false;
	}

	public boolean isFolderExpanded(String folderId) {
		return folderId != null && expandedFolders.contains(folderId);
	}

	public boolean isCategoryExpanded(String folderId, String category) {
		return folderId != null && category != null && !collapsedCategories.contains(catKey(folderId, category));
	}

	public void scrollByPixels(double delta) {
		if (maxScroll() <= 0) return;
		scrollOffset += delta;
		clampScroll();
	}

	public DropPosition getDropPositionAt(double mouseY, TreeNode node) {
		if (node == null) return DropPosition.NONE;
		double relY = mouseY - (getY() + 2) + scrollOffset;
		double rowFrac = relY - Math.floor(relY / ROW_H) * ROW_H;
		if (rowFrac < 4.0) return DropPosition.BEFORE;
		if (rowFrac >= ROW_H - 4.0) return DropPosition.AFTER;
		return DropPosition.INTO;
	}

	public void ensureFolderExpanded(String folderId) {
		if (folderId != null) {
			expandedFolders.add(folderId);
		}
	}

	public void expandAll() {
		for (VaultStorage.VaultFolder f : VaultStorage.get().folders) {
			expandedFolders.add(f.id);
		}
		collapsedCategories.clear();
		rebuildTree();
	}

	public void collapseAll() {
		expandedFolders.clear();
		collapsedCategories.clear();
		rebuildTree();
	}

	public void ensureCategoryExpanded(String folderId, String category) {
		if (folderId != null && category != null) {
			collapsedCategories.remove(catKey(folderId, category));
		}
	}

	public String getSelectedCategoryForFolder(String folderId) {
		if (selectedCategoryKey == null || folderId == null) return "General";
		String prefix = folderId + "::";
		if (selectedCategoryKey.startsWith(prefix)) {
			return selectedCategoryName;
		}
		return "General";
	}

	public TreeNode getSelectedNode() {
		for (TreeNode n : nodes) {
			if (n.selected()) return n;
		}
		return null;
	}

	public void rebuildTree() {
		nodes.clear();
		VaultStorage.VaultFolder activeFolder = VaultStorage.getActiveFolder();
		VaultStorage.VaultPage activePage = VaultStorage.getActivePage();
		if (!initialAutoExpandDone && activeFolder != null && expandedFolders.isEmpty()) {
			expandedFolders.add(activeFolder.id);
			initialAutoExpandDone = true;
		}

		for (VaultStorage.VaultFolder root : VaultStorage.getChildFolders(null)) {
			appendFolderRecursive(root, 0, activeFolder, activePage);
		}
		clampScroll();
	}

	private void appendFolderRecursive(VaultStorage.VaultFolder folder, int depth,
	                                   VaultStorage.VaultFolder activeFolder, VaultStorage.VaultPage activePage) {
		boolean fExp = expandedFolders.contains(folder.id);
		boolean fSel = lastSelectedType == NodeType.FOLDER
				? folder.id.equals(lastSelectedFolderId)
				: (activeFolder != null && folder.id.equals(activeFolder.id) && activePage == null);
		List<VaultStorage.VaultFolder> children = VaultStorage.getChildFolders(folder.id);
		String badge = children.isEmpty() ? Integer.toString(folder.pages.size())
				: (folder.pages.size() + "+" + children.size() + "f");

		nodes.add(new TreeNode(NodeType.FOLDER, depth, folder.id, null, null, folder.name, badge, fExp, fSel));
		if (!fExp) return;

		for (VaultStorage.VaultFolder child : children) {
			appendFolderRecursive(child, depth + 1, activeFolder, activePage);
		}

		List<String> cats = VaultStorage.getCategories(folder);
		for (String cat : cats) {
			String ck = catKey(folder.id, cat);
			boolean cExp = !collapsedCategories.contains(ck);
			List<VaultStorage.VaultPage> catPages = VaultStorage.getSortedPages(folder, cat);
			boolean cSel = lastSelectedType == NodeType.CATEGORY && ck.equals(selectedCategoryKey);
			nodes.add(new TreeNode(NodeType.CATEGORY, depth + 1, folder.id, cat, null, cat, Integer.toString(catPages.size()), cExp, cSel));
			if (!cExp) continue;

			for (VaultStorage.VaultPage page : catPages) {
				boolean pSel = lastSelectedType == NodeType.PAGE && activePage != null && page.id.equals(activePage.id);
				nodes.add(new TreeNode(NodeType.PAGE, depth + 2, folder.id, cat, page, page.name,
						page.items.size() + "/" + page.totalSlots, false, pSel));
			}
		}
	}

	public TreeNode getNodeAt(double mouseX, double mouseY) {
		if (!isMouseOver(mouseX, mouseY)) return null;
		if (maxScroll() > 0 && mouseX >= getX() + getWidth() - 9) return null;
		int idx = (int) ((mouseY - (getY() + 2) + scrollOffset) / ROW_H);
		if (idx >= 0 && idx < nodes.size()) {
			return nodes.get(idx);
		}
		return null;
	}

	private int maxScroll() {
		return Math.max(0, nodes.size() * ROW_H - (getHeight() - 4));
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

		g.fill(x, y, x + w, y + h, 0xCC101219);
		g.outline(x, y, w, h, dropRootHighlight ? StudioThemeConfig.get().getAccentArgb(0.5f, 240) : StudioThemeRenderer.borderSubtle());

		int maxS = maxScroll();
		int innerX = x + 2;
		int innerY = y + 2;
		int innerW = w - (maxS > 0 ? 9 : 4);
		int innerH = h - 4;

		g.enableScissor(x + 1, y + 1, x + w - 1, y + h - 1);
		for (int i = 0; i < nodes.size(); i++) {
			int ry = innerY + i * ROW_H - (int) Math.round(scrollOffset);
			if (ry + ROW_H < innerY || ry > innerY + innerH) continue;

			TreeNode node = nodes.get(i);
			boolean isDropTarget = dropTargetHighlight != null && sameTarget(node, dropTargetHighlight);
			boolean hovered = mouseX >= innerX && mouseX < innerX + innerW
					&& mouseY >= Math.max(innerY, ry) && mouseY < Math.min(innerY + innerH, ry + ROW_H);

			if (isDropTarget && dropPosition == DropPosition.INTO) {
				g.fill(innerX, ry, innerX + innerW, ry + ROW_H - 1, 0xEE2B3A55);
				StudioThemeRenderer.drawAccentOutline(g, innerX, ry, innerW, ROW_H - 1, 255);
			} else if (node.selected()) {
				g.fill(innerX, ry, innerX + innerW, ry + ROW_H - 1, 0xEE222A3D);
				g.fill(innerX, ry, innerX + 2, ry + ROW_H - 1, StudioThemeConfig.get().getAccentArgb(0.5f, 255));
			} else if (hovered) {
				g.fill(innerX, ry, innerX + innerW, ry + ROW_H - 1, 0xBB1B202E);
			}

			int indent = 3 + node.depth() * 9;
			for (int d = 1; d <= node.depth(); d++) {
				int gx = innerX + 3 + (d - 1) * 9 + 3;
				g.verticalLine(gx, ry, ry + ROW_H, 0x443E465E);
				if (d == node.depth()) {
					g.horizontalLine(gx, gx + 4, ry + ROW_H / 2, 0x553E465E);
				}
			}

			int ix = innerX + indent;
			int textY = ry + (ROW_H - font.lineHeight) / 2 + 1;

			if (node.type() == NodeType.FOLDER || node.type() == NodeType.CATEGORY) {
				String arrow = node.expanded() ? "v" : ">";
				g.text(font, arrow, ix, textY, StudioThemeRenderer.textMuted(), false);
				ix += 7;
				drawFolderIcon(g, ix, ry + 4, node.type() == NodeType.FOLDER ? 0xFFFFD166 : 0xFF5BC8FF);
				ix += 11;
			} else {
				drawPageIcon(g, ix, ry + 3, node.selected() ? StudioThemeConfig.get().getAccentArgb(0.5f, 255) : 0xFF9AA5BE);
				ix += 10;
			}

			int badgeW = font.width(node.countBadge());
			int availLabelW = Math.max(12, (innerX + innerW - badgeW - 6) - ix);
			String clipped = font.plainSubstrByWidth(node.label(), availLabelW);
			if (!clipped.equals(node.label()) && availLabelW > 12) {
				clipped = font.plainSubstrByWidth(node.label(), availLabelW - 6) + "..";
			}
			int labelCol = node.type() == NodeType.FOLDER
					? StudioThemeRenderer.textPrimary()
					: (node.type() == NodeType.CATEGORY ? 0xFFBCE3FF : (node.selected() ? 0xFFFFFFFF : StudioThemeRenderer.textSecondary()));
			g.text(font, clipped, ix, textY, labelCol, false);

			g.text(font, node.countBadge(), innerX + innerW - badgeW - 3, textY, StudioThemeRenderer.textMuted(), false);

			if (isDropTarget && (dropPosition == DropPosition.BEFORE || dropPosition == DropPosition.AFTER)) {
				int lineY = dropPosition == DropPosition.BEFORE ? ry : (ry + ROW_H - 2);
				int accent = StudioThemeConfig.get().getAccentArgb(0.5f, 255);
				int lineX0 = innerX + indent;
				g.fill(lineX0, lineY, innerX + innerW - 2, lineY + 2, accent);
				g.fill(lineX0 - 2, lineY - 1, lineX0 + 1, lineY + 3, 0xFFFFFFFF);
			}
		}
		g.disableScissor();

		if (dropRootHighlight) {
			g.fill(x + 2, y + h - 14, x + w - 2, y + h - 2, 0xDD1A2233);
			g.centeredText(font, Component.literal("Drop to move to Root"), x + w / 2, y + h - 12, 0xFF99E2FF);
		}

		if (maxS > 0) {
			int sbX = x + w - 6;
			int sbY = y + 2;
			int sbH = h - 4;
			g.fill(sbX, sbY, sbX + 4, sbY + sbH, 0x661E2230);
			int thumbH = Math.max(14, (int) ((innerH / (double) (nodes.size() * ROW_H)) * sbH));
			int thumbY = sbY + (int) ((scrollOffset / maxS) * (sbH - thumbH));
			g.fill(sbX, thumbY, sbX + 4, thumbY + thumbH, StudioThemeConfig.get().getAccentArgb(0.5f, 220));
		}
	}

	private static boolean sameTarget(TreeNode a, TreeNode b) {
		if (a.type() != b.type()) return false;
		return switch (a.type()) {
			case FOLDER -> a.folderId().equals(b.folderId());
			case CATEGORY -> a.folderId().equals(b.folderId()) && a.category().equalsIgnoreCase(b.category());
			case PAGE -> a.page() != null && b.page() != null && a.page().id.equals(b.page().id);
		};
	}

	private static void drawFolderIcon(GuiGraphicsExtractor g, int x, int y, int argb) {
		g.fill(x, y, x + 4, y + 2, argb);
		g.fill(x, y + 2, x + 9, y + 8, argb);
		g.fill(x + 1, y + 3, x + 8, y + 7, (argb & 0x00FFFFFF) | 0xCC000000);
	}

	private static void drawPageIcon(GuiGraphicsExtractor g, int x, int y, int argb) {
		g.outline(x, y, 7, 9, argb);
		g.fill(x + 2, y + 3, x + 5, y + 4, argb);
		g.fill(x + 2, y + 5, x + 5, y + 6, argb);
	}

	@Override
	protected boolean isValidClickButton(MouseButtonInfo info) {
		return info.button() == InputConstants.MOUSE_BUTTON_LEFT || info.button() == InputConstants.MOUSE_BUTTON_RIGHT;
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean doubleClick) {
		if (!active || !visible) return;
		double mx = event.x();
		double my = event.y();
		boolean leftClick = event.button() == InputConstants.MOUSE_BUTTON_LEFT;
		boolean rightClick = event.button() == InputConstants.MOUSE_BUTTON_RIGHT;

		if (leftClick && maxScroll() > 0 && mx >= getX() + getWidth() - 9) {
			draggingScrollbar = true;
			updateScrollFromMouse(my);
			return;
		}
		TreeNode node = getNodeAt(mx, my);
		if (node == null) {
			boolean overScrollbar = maxScroll() > 0 && mx >= getX() + getWidth() - 9;
			if (rightClick && !overScrollbar && contextMenuListener != null) {
				contextMenuListener.onRightClickNode(null, mx, my);
			}
			return;
		}

		if (rightClick) {
			selectNode(node, mx, false);
			if (contextMenuListener != null) {
				contextMenuListener.onRightClickNode(node, mx, my);
			}
			return;
		}

		if (leftClick) {
			int arrowLeft = getX() + 2 + 3 + node.depth() * 9;
			boolean clickedChevron = (node.type() == NodeType.FOLDER || node.type() == NodeType.CATEGORY)
					&& mx >= arrowLeft - 2 && mx <= arrowLeft + 9;
			if (clickedChevron) {
				toggleExpandOnly(node);
				return;
			}
			// Do NOT rebuild/collapse on mouse-down so dragging works smoothly like File Explorer!
			pendingClickNode = node;
			pendingClickX = mx;
			pendingDoubleClick = doubleClick;
			if (dragStartListener != null) {
				dragStartListener.onMouseDownNode(node, mx, my);
			}
		}
	}

	private void toggleExpandOnly(TreeNode node) {
		if (node.type() == NodeType.FOLDER) {
			if (expandedFolders.contains(node.folderId())) expandedFolders.remove(node.folderId());
			else expandedFolders.add(node.folderId());
			rebuildTree();
		} else if (node.type() == NodeType.CATEGORY) {
			String ck = catKey(node.folderId(), node.category());
			if (collapsedCategories.contains(ck)) collapsedCategories.remove(ck);
			else collapsedCategories.add(ck);
			rebuildTree();
		}
	}

	public void completePendingActivation() {
		TreeNode node = pendingClickNode;
		double mx = pendingClickX;
		boolean dbl = pendingDoubleClick;
		pendingClickNode = null;
		pendingDoubleClick = false;
		if (node == null) return;
		selectNode(node, mx, dbl);
		if (onNodeActivated != null) {
			onNodeActivated.accept(node);
		}
	}

	private void selectNode(TreeNode node, double mx, boolean allowToggleExpand) {
		switch (node.type()) {
			case FOLDER -> {
				VaultStorage.VaultFolder activeF = VaultStorage.getActiveFolder();
				boolean wasSelected = lastSelectedType == NodeType.FOLDER && node.folderId().equals(lastSelectedFolderId);
				boolean wasActive = activeF != null && activeF.id.equals(node.folderId());
				lastSelectedType = NodeType.FOLDER;
				lastSelectedFolderId = node.folderId();
				selectedCategoryKey = null;
				VaultStorage.setActiveFolder(node.folderId());
				if (allowToggleExpand && (wasSelected || wasActive || mx < getX() + 18 + node.depth() * 9)) {
					if (expandedFolders.contains(node.folderId())) expandedFolders.remove(node.folderId());
					else expandedFolders.add(node.folderId());
				} else {
					expandedFolders.add(node.folderId());
				}
			}
			case CATEGORY -> {
				VaultStorage.setActiveFolder(node.folderId());
				String ck = catKey(node.folderId(), node.category());
				boolean wasSelected = lastSelectedType == NodeType.CATEGORY && ck.equals(selectedCategoryKey);
				lastSelectedType = NodeType.CATEGORY;
				lastSelectedFolderId = node.folderId();
				selectedCategoryKey = ck;
				selectedCategoryName = node.category();
				if (allowToggleExpand && (wasSelected || mx < getX() + 24 + node.depth() * 9)) {
					if (collapsedCategories.contains(ck)) collapsedCategories.remove(ck);
					else collapsedCategories.add(ck);
				} else {
					collapsedCategories.remove(ck);
				}
			}
			case PAGE -> {
				VaultStorage.setActiveFolder(node.folderId());
				VaultStorage.setActivePage(node.page().id);
				lastSelectedType = NodeType.PAGE;
				lastSelectedFolderId = node.folderId();
				selectedCategoryKey = catKey(node.folderId(), node.category());
				selectedCategoryName = node.category();
			}
		}
		rebuildTree();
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
		completePendingActivation();
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (!active || !visible || !isMouseOver(mouseX, mouseY)) return false;
		scrollOffset -= scrollY * ROW_H * 1.5;
		clampScroll();
		return true;
	}

	private static String catKey(String folderId, String cat) {
		return folderId + "::" + cat.toLowerCase();
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput narration) {
		defaultButtonNarrationText(narration);
	}
}
