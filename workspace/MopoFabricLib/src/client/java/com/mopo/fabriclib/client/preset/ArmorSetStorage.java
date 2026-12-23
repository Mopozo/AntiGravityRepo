package com.mopo.fabriclib.client.preset;

import com.mopo.fabriclib.MopoFabricLib;
import com.mopo.fabriclib.util.ItemSnbtHelper;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class ArmorSetStorage {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
	private static final Type LIST_TYPE = new TypeToken<List<SavedArmorSet>>() {}.getType();
	private static Path setsPath = FabricLoader.getInstance()
			.getConfigDir()
			.resolve("mopofabriclib")
			.resolve("armor-sets.json");

	public static synchronized void setSetsPath(Path path) {
		if (path != null) {
			setsPath = path;
			cached = null;
		}
	}

	public static class SavedArmorSet {
		public String id;
		public String name;
		public String headSnbt = "";
		public String chestSnbt = "";
		public String legsSnbt = "";
		public String feetSnbt = "";
		public String mainhandSnbt = "";
		public String offhandSnbt = "";
		public long updatedAt;
	}

	private static List<SavedArmorSet> cached = null;

	private ArmorSetStorage() {
	}

	public static synchronized List<SavedArmorSet> listSets() {
		if (cached == null) {
			load();
		}
		return new ArrayList<>(cached);
	}

	public static synchronized void load() {
		cached = new ArrayList<>();
		if (!Files.exists(setsPath)) {
			return;
		}
		try {
			List<SavedArmorSet> loaded = GSON.fromJson(Files.readString(setsPath, StandardCharsets.UTF_8), LIST_TYPE);
			if (loaded != null) {
				for (SavedArmorSet s : loaded) {
					if (s != null && s.name != null) {
						if (s.id == null || s.id.isBlank()) s.id = UUID.randomUUID().toString().substring(0, 8);
						if (s.headSnbt == null) s.headSnbt = "";
						if (s.chestSnbt == null) s.chestSnbt = "";
						if (s.legsSnbt == null) s.legsSnbt = "";
						if (s.feetSnbt == null) s.feetSnbt = "";
						if (s.mainhandSnbt == null) s.mainhandSnbt = "";
						if (s.offhandSnbt == null) s.offhandSnbt = "";
						cached.add(s);
					}
				}
			}
		} catch (Exception e) {
			MopoFabricLib.LOGGER.warn("Failed to load armor-sets.json", e);
		}
	}

	private static synchronized void write() {
		try {
			Files.createDirectories(setsPath.getParent());
			Files.writeString(setsPath, GSON.toJson(cached, LIST_TYPE), StandardCharsets.UTF_8);
		} catch (IOException e) {
			MopoFabricLib.LOGGER.warn("Failed to save armor-sets.json", e);
		}
	}

	public static synchronized SavedArmorSet saveSet(String name, ItemStack head, ItemStack chest, ItemStack legs, ItemStack feet, HolderLookup.Provider registries) {
		return saveSet(name, head, chest, legs, feet, ItemStack.EMPTY, ItemStack.EMPTY, registries);
	}

	public static synchronized SavedArmorSet saveSet(String name, ItemStack head, ItemStack chest, ItemStack legs, ItemStack feet,
	                                                 ItemStack mainhand, ItemStack offhand, HolderLookup.Provider registries) {
		if (cached == null) {
			load();
		}
		String clean = (name == null || name.isBlank()) ? "Armor Set " + (cached.size() + 1) : name.trim();
		SavedArmorSet target = null;
		for (SavedArmorSet s : cached) {
			if (s.name.equalsIgnoreCase(clean)) {
				target = s;
				break;
			}
		}
		if (target == null) {
			target = new SavedArmorSet();
			target.id = UUID.randomUUID().toString().substring(0, 8);
			cached.add(0, target);
		}
		target.name = clean;
		target.headSnbt = encodeOrEmpty(head, registries);
		target.chestSnbt = encodeOrEmpty(chest, registries);
		target.legsSnbt = encodeOrEmpty(legs, registries);
		target.feetSnbt = encodeOrEmpty(feet, registries);
		target.mainhandSnbt = encodeOrEmpty(mainhand, registries);
		target.offhandSnbt = encodeOrEmpty(offhand, registries);
		target.updatedAt = System.currentTimeMillis();
		write();
		return target;
	}

	private static String encodeOrEmpty(ItemStack stack, HolderLookup.Provider registries) {
		if (stack == null || stack.isEmpty()) return "";
		return ItemSnbtHelper.encodeItemStack(stack, registries).orElse("");
	}

	public static synchronized boolean deleteSet(String id) {
		if (cached == null) {
			load();
		}
		boolean removed = cached.removeIf(s -> id != null && id.equals(s.id));
		if (removed) {
			write();
		}
		return removed;
	}

	public static ItemStack decodePiece(String snbt, HolderLookup.Provider registries) {
		if (snbt == null || snbt.isBlank()) return ItemStack.EMPTY;
		return ItemSnbtHelper.decodeItemStack(snbt, registries).result().orElse(ItemStack.EMPTY);
	}
}
