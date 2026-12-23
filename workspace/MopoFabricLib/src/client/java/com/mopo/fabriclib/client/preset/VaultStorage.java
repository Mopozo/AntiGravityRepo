package com.mopo.fabriclib.client.preset;

import com.mopo.fabriclib.MopoFabricLib;
import com.mopo.fabriclib.util.ItemSnbtHelper;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public final class VaultStorage {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
	private static Path vaultPath = FabricLoader.getInstance()
			.getConfigDir()
			.resolve("mopofabriclib")
			.resolve("vault.json");

	public static synchronized void setVaultPath(Path path) {
		if (path != null) {
			vaultPath = path;
			data = null;
		}
	}

	public static class VaultData {
		public List<VaultFolder> folders = new ArrayList<>();
		public String activeFolderId;
		public String activePageId;
	}

	public static class VaultFolder {
		public String id;
		public String parentId;
		public String name;
		public List<VaultPage> pages = new ArrayList<>();
	}

	public static class VaultPage {
		public String id;
		public String name;
		public String category = "General";
		public int totalSlots = 27;
		public int gridCols = 9;
		public int gridRows = 3;
		public Map<Integer, String> items = new LinkedHashMap<>();
	}

	private static VaultData data = null;
	private static final Map<String, ItemStack> DECODE_CACHE = new HashMap<>();

	private VaultStorage() {
	}

	public static synchronized VaultData get() {
		if (data == null) {
			load();
		}
		return data;
	}

	public static synchronized void load() {
		VaultData loaded = null;
		if (Files.exists(vaultPath)) {
			try {
				loaded = GSON.fromJson(Files.readString(vaultPath, StandardCharsets.UTF_8), VaultData.class);
			} catch (Exception e) {
				MopoFabricLib.LOGGER.warn("Failed to load vault.json, creating fresh vault", e);
			}
		}
		if (loaded == null || loaded.folders == null) {
			loaded = new VaultData();
		}
		normalize(loaded);
		data = loaded;
		save();
	}

	private static void normalize(VaultData vault) {
		if (vault.folders.isEmpty()) {
			VaultFolder def = new VaultFolder();
			def.id = newId();
			def.name = "Default";
			VaultPage page = new VaultPage();
			page.id = newId();
			page.name = "Main Stash";
			page.category = "General";
			page.totalSlots = 27;
			page.gridCols = 9;
			page.gridRows = 3;
			def.pages.add(page);
			vault.folders.add(def);
		}
		for (VaultFolder f : vault.folders) {
			if (f.id == null || f.id.isBlank()) f.id = newId();
			if (f.name == null || f.name.isBlank()) f.name = "Folder";
			if (f.pages == null) f.pages = new ArrayList<>();
			for (VaultPage p : f.pages) {
				if (p.id == null || p.id.isBlank()) p.id = newId();
				if (p.name == null || p.name.isBlank()) p.name = "Page";
				if (p.category == null || p.category.isBlank()) p.category = "General";
				p.totalSlots = Math.clamp(p.totalSlots, 1, 540);
				p.gridCols = Math.clamp(p.gridCols, 1, 12);
				p.gridRows = Math.clamp(p.gridRows, 1, 8);
				if (p.items == null) p.items = new LinkedHashMap<>();
			}
		}
		for (VaultFolder f : vault.folders) {
			if (f.parentId != null && (f.parentId.isBlank() || f.parentId.equals(f.id) || findFolder(vault, f.parentId) == null)) {
				f.parentId = null;
			}
		}
		if (findFolder(vault, vault.activeFolderId) == null) {
			vault.activeFolderId = vault.folders.get(0).id;
		}
		VaultFolder activeF = findFolder(vault, vault.activeFolderId);
		if (activeF != null && findPage(activeF, vault.activePageId) == null) {
			vault.activePageId = activeF.pages.isEmpty() ? null : activeF.pages.get(0).id;
		}
	}

	public static synchronized void save() {
		if (data == null) return;
		try {
			Files.createDirectories(vaultPath.getParent());
			Files.writeString(vaultPath, GSON.toJson(data), StandardCharsets.UTF_8);
		} catch (IOException e) {
			MopoFabricLib.LOGGER.warn("Failed to save vault.json", e);
		}
	}

	public static VaultFolder getActiveFolder() {
		VaultData d = get();
		VaultFolder f = findFolder(d, d.activeFolderId);
		if (f == null && !d.folders.isEmpty()) {
			f = d.folders.get(0);
			d.activeFolderId = f.id;
		}
		return f;
	}

	public static VaultPage getActivePage() {
		VaultData d = get();
		VaultFolder f = getActiveFolder();
		if (f == null) return null;
		VaultPage p = findPage(f, d.activePageId);
		if (p == null && !f.pages.isEmpty()) {
			List<VaultPage> sorted = getSortedPages(f, null);
			p = sorted.get(0);
			d.activePageId = p.id;
		}
		return p;
	}

	public static void setActiveFolder(String folderId) {
		VaultData d = get();
		VaultFolder f = findFolder(d, folderId);
		if (f != null) {
			d.activeFolderId = f.id;
			List<VaultPage> sorted = getSortedPages(f, null);
			d.activePageId = sorted.isEmpty() ? null : sorted.get(0).id;
			save();
		}
	}

	public static void setActivePage(String pageId) {
		VaultData d = get();
		VaultFolder f = getActiveFolder();
		if (f != null && findPage(f, pageId) != null) {
			d.activePageId = pageId;
			save();
		}
	}

	public static List<String> getCategories(VaultFolder folder) {
		if (folder == null) return List.of();
		Set<String> cats = new LinkedHashSet<>();
		for (VaultPage p : folder.pages) {
			String cat = (p.category == null || p.category.isBlank()) ? "General" : p.category.trim();
			cats.add(cat);
		}
		return new ArrayList<>(cats);
	}

	public static List<VaultPage> getSortedPages(VaultFolder folder, String categoryFilter) {
		if (folder == null) return List.of();
		List<VaultPage> out = new ArrayList<>();
		boolean filterActive = categoryFilter != null && !categoryFilter.isBlank() && !"All".equalsIgnoreCase(categoryFilter);
		String needle = filterActive ? categoryFilter.trim() : null;
		for (VaultPage p : folder.pages) {
			String cat = (p.category == null || p.category.isBlank()) ? "General" : p.category.trim();
			if (!filterActive || cat.equalsIgnoreCase(needle)) {
				out.add(p);
			}
		}
		return out;
	}

	public static List<VaultFolder> getChildFolders(String parentId) {
		VaultData d = get();
		List<VaultFolder> out = new ArrayList<>();
		for (VaultFolder f : d.folders) {
			if ((parentId == null && f.parentId == null) || (parentId != null && parentId.equals(f.parentId))) {
				out.add(f);
			}
		}
		return out;
	}

	public static VaultFolder findFolderById(String folderId) {
		return findFolder(get(), folderId);
	}

	public static VaultFolder createFolder(String name) {
		return createSubfolder(null, name);
	}

	public static VaultFolder createSubfolder(String parentId, String name) {
		VaultData d = get();
		VaultFolder f = new VaultFolder();
		f.id = newId();
		f.parentId = (parentId != null && findFolder(d, parentId) != null) ? parentId : null;
		f.name = (name == null || name.isBlank()) ? "Folder " + (d.folders.size() + 1) : name.trim();
		d.folders.add(f);
		d.activeFolderId = f.id;
		d.activePageId = null;
		save();
		return f;
	}

	public static void renameFolder(String folderId, String newName) {
		VaultFolder f = findFolder(get(), folderId);
		if (f != null && newName != null && !newName.isBlank()) {
			f.name = newName.trim();
			save();
		}
	}

	public static boolean isDescendantFolder(String ancestorId, String candidateId) {
		if (ancestorId == null || candidateId == null) return false;
		VaultData d = get();
		String cur = candidateId;
		int guard = 0;
		while (cur != null && guard++ < 64) {
			if (ancestorId.equals(cur)) return true;
			VaultFolder f = findFolder(d, cur);
			cur = f == null ? null : f.parentId;
		}
		return false;
	}

	public static boolean moveFolder(String folderId, String targetParentId) {
		VaultData d = get();
		VaultFolder src = findFolder(d, folderId);
		if (src == null) return false;
		if (targetParentId != null) {
			if (findFolder(d, targetParentId) == null) return false;
			if (isDescendantFolder(folderId, targetParentId)) return false;
		}
		if ((src.parentId == null && targetParentId == null) || (src.parentId != null && src.parentId.equals(targetParentId))) {
			return false;
		}
		src.parentId = targetParentId;
		save();
		return true;
	}

	public static boolean reorderFolder(String folderId, String targetFolderId, boolean insertAfter) {
		VaultData d = get();
		VaultFolder src = findFolder(d, folderId);
		VaultFolder dst = findFolder(d, targetFolderId);
		if (src == null || dst == null || src == dst) return false;
		String newParentId = dst.parentId;
		if (newParentId != null && isDescendantFolder(folderId, newParentId)) {
			return false;
		}
		d.folders.remove(src);
		src.parentId = newParentId;
		int dstIdx = d.folders.indexOf(dst);
		if (dstIdx < 0) {
			d.folders.add(src);
		} else {
			d.folders.add(insertAfter ? dstIdx + 1 : dstIdx, src);
		}
		save();
		return true;
	}

	public static boolean reorderPage(String sourceFolderId, String pageId, String targetFolderId, String targetPageId, boolean insertAfter) {
		VaultData d = get();
		VaultFolder src = findFolder(d, sourceFolderId);
		VaultFolder dst = findFolder(d, targetFolderId);
		if (src == null || dst == null) return false;
		VaultPage page = findPage(src, pageId);
		VaultPage target = findPage(dst, targetPageId);
		if (page == null || target == null || page == target) return false;
		src.pages.remove(page);
		page.category = (target.category == null || target.category.isBlank()) ? "General" : target.category.trim();
		int idx = dst.pages.indexOf(target);
		if (idx < 0) {
			dst.pages.add(page);
		} else {
			dst.pages.add(insertAfter ? idx + 1 : idx, page);
		}
		d.activeFolderId = dst.id;
		d.activePageId = page.id;
		save();
		return true;
	}

	public static int mergeOrMoveCategory(String sourceFolderId, String sourceCategory, String targetFolderId, String targetCategory) {
		VaultData d = get();
		VaultFolder src = findFolder(d, sourceFolderId);
		VaultFolder dst = findFolder(d, targetFolderId);
		if (src == null || dst == null || sourceCategory == null || targetCategory == null || targetCategory.isBlank()) return 0;
		String cleanTarget = targetCategory.trim();
		if (src.id.equals(dst.id) && sourceCategory.equalsIgnoreCase(cleanTarget)) return 0;
		List<VaultPage> moving = new ArrayList<>();
		for (VaultPage p : src.pages) {
			if (sourceCategory.equalsIgnoreCase(p.category)) {
				moving.add(p);
			}
		}
		if (moving.isEmpty()) return 0;
		src.pages.removeAll(moving);
		for (VaultPage p : moving) {
			p.category = cleanTarget;
		}
		dst.pages.addAll(moving);
		d.activeFolderId = dst.id;
		d.activePageId = moving.get(0).id;
		save();
		return moving.size();
	}

	public static int reorderCategory(String sourceFolderId, String sourceCategory, String targetFolderId, String targetCategory, boolean insertAfter) {
		VaultData d = get();
		VaultFolder src = findFolder(d, sourceFolderId);
		VaultFolder dst = findFolder(d, targetFolderId);
		if (src == null || dst == null || sourceCategory == null || targetCategory == null) return 0;
		if (src.id.equals(dst.id) && sourceCategory.equalsIgnoreCase(targetCategory)) return 0;
		List<VaultPage> moving = new ArrayList<>();
		for (VaultPage p : src.pages) {
			if (sourceCategory.equalsIgnoreCase(p.category)) {
				moving.add(p);
			}
		}
		if (moving.isEmpty()) return 0;
		src.pages.removeAll(moving);

		int insertIdx = -1;
		for (int i = 0; i < dst.pages.size(); i++) {
			if (targetCategory.equalsIgnoreCase(dst.pages.get(i).category)) {
				if (!insertAfter) {
					insertIdx = i;
					break;
				}
				insertIdx = i + 1;
			}
		}
		if (insertIdx < 0 || insertIdx > dst.pages.size()) {
			dst.pages.addAll(moving);
		} else {
			dst.pages.addAll(insertIdx, moving);
		}
		d.activeFolderId = dst.id;
		d.activePageId = moving.get(0).id;
		save();
		return moving.size();
	}

	/**
	 * Deletes a folder/subfolder without deleting its children: direct child subfolders are promoted
	 * up one level (to this folder's parent or Root) and pages are moved into the parent (or another
	 * remaining folder when ungrouping a root folder).
	 */
	public static boolean deleteFolder(String folderId) {
		return ungroupFolder(folderId);
	}

	public static boolean ungroupFolder(String folderId) {
		VaultData d = get();
		VaultFolder target = findFolder(d, folderId);
		if (target == null || d.folders.size() <= 1) {
			return false;
		}
		String newParentId = target.parentId;
		VaultFolder parentFolder = newParentId != null ? findFolder(d, newParentId) : null;

		// Promote direct child folders up one level
		VaultFolder firstPromotedChild = null;
		for (VaultFolder f : d.folders) {
			if (target.id.equals(f.parentId)) {
				f.parentId = newParentId;
				if (firstPromotedChild == null) {
					firstPromotedChild = f;
				}
			}
		}

		// Preserve all pages inside this folder by moving them to parent (or another root/remaining folder)
		VaultFolder pageDest = parentFolder;
		if (pageDest == null) {
			for (VaultFolder f : d.folders) {
				if (f != target && f.parentId == null) {
					pageDest = f;
					break;
				}
			}
		}
		if (pageDest == null) {
			pageDest = firstPromotedChild;
		}
		if (pageDest == null) {
			for (VaultFolder f : d.folders) {
				if (f != target) {
					pageDest = f;
					break;
				}
			}
		}
		if (pageDest != null && !target.pages.isEmpty()) {
			pageDest.pages.addAll(target.pages);
			target.pages.clear();
		}

		boolean removed = d.folders.remove(target);
		if (removed) {
			if (target.id.equals(d.activeFolderId) && pageDest != null) {
				d.activeFolderId = pageDest.id;
			}
			normalize(d);
			save();
		}
		return removed;
	}

	public static int ungroupCategory(String folderId, String category) {
		VaultFolder f = findFolder(get(), folderId);
		if (f == null || category == null || "General".equalsIgnoreCase(category.trim())) {
			return 0;
		}
		int moved = 0;
		for (VaultPage p : f.pages) {
			if (category.equalsIgnoreCase(p.category)) {
				p.category = "General";
				moved++;
			}
		}
		if (moved > 0) {
			save();
		}
		return moved;
	}

	public static int countItemsInPage(VaultPage page) {
		return page == null || page.items == null ? 0 : page.items.size();
	}

	public static int countPagesInCategory(String folderId, String category) {
		VaultFolder f = findFolder(get(), folderId);
		if (f == null || category == null) return 0;
		int count = 0;
		for (VaultPage p : f.pages) {
			if (category.equalsIgnoreCase(p.category)) count++;
		}
		return count;
	}

	public static int countItemsInCategory(String folderId, String category) {
		VaultFolder f = findFolder(get(), folderId);
		if (f == null || category == null) return 0;
		int items = 0;
		for (VaultPage p : f.pages) {
			if (category.equalsIgnoreCase(p.category) && p.items != null) {
				items += p.items.size();
			}
		}
		return items;
	}

	public static int renameCategory(String folderId, String oldCategory, String newCategory) {
		VaultFolder f = findFolder(get(), folderId);
		if (f == null || oldCategory == null || newCategory == null || newCategory.isBlank()) return 0;
		String cleanNew = newCategory.trim();
		int changed = 0;
		for (VaultPage p : f.pages) {
			if (oldCategory.equalsIgnoreCase(p.category)) {
				p.category = cleanNew;
				changed++;
			}
		}
		if (changed > 0) save();
		return changed;
	}

	public static int deleteCategory(String folderId, String category) {
		VaultData d = get();
		VaultFolder f = findFolder(d, folderId);
		if (f == null || category == null) return 0;
		int before = f.pages.size();
		f.pages.removeIf(p -> category.equalsIgnoreCase(p.category));
		int removed = before - f.pages.size();
		if (removed > 0) {
			if (findPage(f, d.activePageId) == null) {
				List<VaultPage> sorted = getSortedPages(f, null);
				d.activePageId = sorted.isEmpty() ? null : sorted.get(0).id;
			}
			save();
		}
		return removed;
	}

	public static int moveCategory(String sourceFolderId, String category, String targetFolderId) {
		VaultData d = get();
		VaultFolder src = findFolder(d, sourceFolderId);
		VaultFolder dst = findFolder(d, targetFolderId);
		if (src == null || dst == null || src.id.equals(dst.id) || category == null) return 0;
		List<VaultPage> moving = new ArrayList<>();
		for (VaultPage p : src.pages) {
			if (category.equalsIgnoreCase(p.category)) {
				moving.add(p);
			}
		}
		if (moving.isEmpty()) return 0;
		src.pages.removeAll(moving);
		dst.pages.addAll(moving);
		d.activeFolderId = dst.id;
		d.activePageId = moving.get(0).id;
		save();
		return moving.size();
	}

	public static void renamePage(VaultPage page, String newName) {
		if (page != null && newName != null && !newName.isBlank()) {
			page.name = newName.trim();
			save();
		}
	}

	public static boolean movePage(String sourceFolderId, String pageId, String targetFolderId, String targetCategory) {
		VaultData d = get();
		VaultFolder src = findFolder(d, sourceFolderId);
		VaultFolder dst = findFolder(d, targetFolderId);
		if (src == null || dst == null) return false;
		VaultPage page = findPage(src, pageId);
		if (page == null) return false;
		String nextCat = (targetCategory == null || targetCategory.isBlank()) ? page.category : targetCategory.trim();
		if (src.id.equals(dst.id) && nextCat.equalsIgnoreCase(page.category)) {
			return false;
		}
		if (!src.id.equals(dst.id)) {
			src.pages.remove(page);
			dst.pages.add(page);
		}
		page.category = nextCat;
		d.activeFolderId = dst.id;
		d.activePageId = page.id;
		save();
		return true;
	}

	public static boolean moveOrSwapSlotItem(VaultPage sourcePage, int sourceSlot, VaultPage targetPage, int targetSlot, boolean copyOnly) {
		if (sourcePage == null || targetPage == null) return false;
		if (sourceSlot < 0 || sourceSlot >= sourcePage.totalSlots) return false;
		String srcSnbt = sourcePage.items.get(sourceSlot);
		if (srcSnbt == null || srcSnbt.isEmpty()) return false;

		int dstSlot = targetSlot;
		if (dstSlot < 0 || dstSlot >= targetPage.totalSlots) {
			dstSlot = findFirstEmptySlot(targetPage);
			if (dstSlot < 0) return false;
		}
		if (sourcePage == targetPage && sourceSlot == dstSlot) return false;

		String dstSnbt = targetPage.items.get(dstSlot);
		targetPage.items.put(dstSlot, srcSnbt);
		if (!copyOnly) {
			if (sourcePage == targetPage && dstSnbt != null && !dstSnbt.isEmpty()) {
				sourcePage.items.put(sourceSlot, dstSnbt);
			} else {
				sourcePage.items.remove(sourceSlot);
			}
		}
		save();
		return true;
	}

	public static VaultPage createPage(String folderId, String name, String category, int totalSlots, int gridCols, int gridRows) {
		VaultData d = get();
		VaultFolder f = findFolder(d, folderId);
		if (f == null) f = getActiveFolder();
		VaultPage p = new VaultPage();
		p.id = newId();
		p.name = (name == null || name.isBlank()) ? "Page " + (f.pages.size() + 1) : name.trim();
		p.category = (category == null || category.isBlank()) ? "General" : category.trim();
		p.totalSlots = Math.clamp(totalSlots, 1, 540);
		p.gridCols = Math.clamp(gridCols, 1, 12);
		p.gridRows = Math.clamp(gridRows, 1, 8);
		f.pages.add(p);
		d.activeFolderId = f.id;
		d.activePageId = p.id;
		save();
		return p;
	}

	public static void updatePage(VaultPage page, String name, String category, int totalSlots, int gridCols, int gridRows) {
		if (page == null) return;
		if (name != null && !name.isBlank()) page.name = name.trim();
		page.category = (category == null || category.isBlank()) ? "General" : category.trim();
		page.totalSlots = Math.clamp(totalSlots, 1, 540);
		page.gridCols = Math.clamp(gridCols, 1, 12);
		page.gridRows = Math.clamp(gridRows, 1, 8);
		page.items.entrySet().removeIf(e -> e.getKey() < 0 || e.getKey() >= page.totalSlots);
		save();
	}

	public static boolean deletePage(String folderId, String pageId) {
		VaultData d = get();
		VaultFolder f = findFolder(d, folderId);
		if (f == null) return false;
		boolean removed = f.pages.removeIf(p -> p.id.equals(pageId));
		if (removed) {
			List<VaultPage> sorted = getSortedPages(f, null);
			d.activePageId = sorted.isEmpty() ? null : sorted.get(0).id;
			save();
		}
		return removed;
	}

	public static boolean setSlotItem(VaultPage page, int slotIndex, ItemStack stack, HolderLookup.Provider registries) {
		if (page == null || slotIndex < 0 || slotIndex >= page.totalSlots) return false;
		if (stack == null || stack.isEmpty()) {
			return clearSlotItem(page, slotIndex);
		}
		Optional<String> snbt = ItemSnbtHelper.encodeItemStack(stack, registries);
		if (snbt.isEmpty()) return false;
		page.items.put(slotIndex, snbt.get());
		DECODE_CACHE.put(snbt.get(), stack.copy());
		save();
		return true;
	}

	public static boolean clearSlotItem(VaultPage page, int slotIndex) {
		if (page == null) return false;
		boolean changed = page.items.remove(slotIndex) != null;
		if (changed) save();
		return changed;
	}

	public static int findFirstEmptySlot(VaultPage page) {
		if (page == null) return -1;
		for (int i = 0; i < page.totalSlots; i++) {
			if (!page.items.containsKey(i)) return i;
		}
		return -1;
	}

	public static ItemStack getSlotItem(VaultPage page, int slotIndex, HolderLookup.Provider registries) {
		if (page == null) return ItemStack.EMPTY;
		String snbt = page.items.get(slotIndex);
		if (snbt == null || snbt.isEmpty()) return ItemStack.EMPTY;
		ItemStack cached = DECODE_CACHE.get(snbt);
		if (cached != null) return cached.copy();
		ItemStack decoded = ItemSnbtHelper.decodeItemStack(snbt, registries).result().orElse(ItemStack.EMPTY);
		if (!decoded.isEmpty()) {
			if (DECODE_CACHE.size() > 1000) DECODE_CACHE.clear();
			DECODE_CACHE.put(snbt, decoded.copy());
		}
		return decoded;
	}

	private static VaultFolder findFolder(VaultData d, String id) {
		if (id == null) return null;
		for (VaultFolder f : d.folders) {
			if (id.equals(f.id)) return f;
		}
		return null;
	}

	private static VaultPage findPage(VaultFolder f, String id) {
		if (id == null) return null;
		for (VaultPage p : f.pages) {
			if (id.equals(p.id)) return p;
		}
		return null;
	}

	private static String newId() {
		return UUID.randomUUID().toString().substring(0, 8);
	}
}
