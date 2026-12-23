package com.mopo.fabriclib.client.util;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.equipment.trim.ArmorTrim;
import net.minecraft.world.level.block.entity.BannerPatternLayers;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Extracts colors already present on one or more {@link ItemStack}s
 * (from Name/Lore components, Dye, Trim, Potion, Fireworks, Banners, Map, and item texture).
 */
public final class ItemColorExtractor {
	public record ExtractedColor(int rgb, String source) {
	}

	private static final int MAX_TEXTURE_COLORS = 10;
	private static final Map<Identifier, List<Integer>> TEXTURE_CACHE = new HashMap<>();

	private ItemColorExtractor() {
	}

	public static List<ExtractedColor> extractColors(ItemStack stack) {
		if (stack == null || stack.isEmpty()) {
			return List.of();
		}
		return extractColors(Collections.singletonList(stack));
	}

	public static List<ExtractedColor> extractColors(Collection<ItemStack> stacks) {
		if (stacks == null || stacks.isEmpty()) {
			return List.of();
		}
		Map<Integer, String> found = new LinkedHashMap<>();

		// Pass 1: Explicit metadata / component colors (highest relevance)
		for (ItemStack stack : stacks) {
			if (stack == null || stack.isEmpty()) continue;
			collectComponentColors(stack, found);
		}

		// Pass 2: Dominant colors from item texture(s)
		for (ItemStack stack : stacks) {
			if (stack == null || stack.isEmpty()) continue;
			List<Integer> texColors = getTexturePalette(stack);
			for (int rgb : texColors) {
				addColor(found, rgb, "Texture");
			}
		}

		if (found.isEmpty()) {
			return List.of();
		}
		List<ExtractedColor> result = new ArrayList<>(found.size());
		for (Map.Entry<Integer, String> entry : found.entrySet()) {
			result.add(new ExtractedColor(entry.getKey(), entry.getValue()));
		}
		return result;
	}

	public static void clearTextureCache() {
		TEXTURE_CACHE.clear();
	}

	private static void collectComponentColors(ItemStack stack, Map<Integer, String> out) {
		// Dyed color (Leather armor, Wolf armor, etc.)
		DyedItemColor dyed = stack.get(DataComponents.DYED_COLOR);
		if (dyed != null) {
			addColor(out, dyed.rgb(), "Dye");
		}

		// Custom Name & Item Name
		Component customName = stack.get(DataComponents.CUSTOM_NAME);
		if (customName != null) {
			collectComponentTextColors(customName, "Name", out);
		}
		Component itemName = stack.get(DataComponents.ITEM_NAME);
		if (itemName != null) {
			collectComponentTextColors(itemName, "Item Name", out);
		}

		// Lore lines
		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore != null) {
			List<Component> lines = lore.lines();
			for (int i = 0; i < lines.size(); i++) {
				collectComponentTextColors(lines.get(i), "Lore #" + (i + 1), out);
			}
		}

		// Armor Trim material color
		ArmorTrim trim = stack.get(DataComponents.TRIM);
		if (trim != null && trim.material() != null && trim.material().isBound()) {
			collectComponentTextColors(trim.material().value().description(), "Trim", out);
		}

		// Potion color
		PotionContents potion = stack.get(DataComponents.POTION_CONTENTS);
		if (potion != null) {
			if (potion.customColor().isPresent()) {
				addColor(out, potion.customColor().get(), "Potion");
			} else if (potion.potion().isPresent() || !potion.customEffects().isEmpty()) {
				addColor(out, potion.getColor(), "Potion");
			}
		}

		// Firework star / rocket colors
		FireworkExplosion explosion = stack.get(DataComponents.FIREWORK_EXPLOSION);
		if (explosion != null) {
			collectFireworkExplosionColors(explosion, out);
		}
		Fireworks fireworks = stack.get(DataComponents.FIREWORKS);
		if (fireworks != null) {
			for (FireworkExplosion exp : fireworks.explosions()) {
				collectFireworkExplosionColors(exp, out);
			}
		}

		// Dye / Banner / Map / Entity color components
		addDyeColor(out, stack.get(DataComponents.BASE_COLOR), "Base Color");
		addDyeColor(out, stack.get(DataComponents.DYE), "Dye");
		BannerPatternLayers banner = stack.get(DataComponents.BANNER_PATTERNS);
		if (banner != null) {
			for (BannerPatternLayers.Layer layer : banner.layers()) {
				addDyeColor(out, layer.color(), "Banner");
			}
		}
		addDyeColor(out, stack.get(DataComponents.WOLF_COLLAR), "Collar");
		addDyeColor(out, stack.get(DataComponents.CAT_COLLAR), "Collar");
		addDyeColor(out, stack.get(DataComponents.SHEEP_COLOR), "Wool");
		addDyeColor(out, stack.get(DataComponents.SHULKER_COLOR), "Shulker");
		addDyeColor(out, stack.get(DataComponents.TROPICAL_FISH_BASE_COLOR), "Fish");
		addDyeColor(out, stack.get(DataComponents.TROPICAL_FISH_PATTERN_COLOR), "Fish");
	}

	private static void collectFireworkExplosionColors(FireworkExplosion explosion, Map<Integer, String> out) {
		for (int c : explosion.colors()) {
			addColor(out, c, "Firework");
		}
		for (int c : explosion.fadeColors()) {
			addColor(out, c, "Firework Fade");
		}
	}

	private static void collectComponentTextColors(Component comp, String source, Map<Integer, String> out) {
		if (comp == null) return;
		TextColor tc = comp.getStyle().getColor();
		if (tc != null) {
			addColor(out, tc.getValue(), source);
		}
		for (Component sib : comp.getSiblings()) {
			collectComponentTextColors(sib, source, out);
		}
	}

	private static void addDyeColor(Map<Integer, String> out, DyeColor dye, String source) {
		if (dye != null) {
			addColor(out, dye.getTextureDiffuseColor(), source);
		}
	}

	private static void addColor(Map<Integer, String> out, int rgb, String source) {
		out.putIfAbsent(rgb & 0xFFFFFF, source);
	}

	private static List<Integer> getTexturePalette(ItemStack stack) {
		Identifier itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
		if (itemId == null) return List.of();
		return TEXTURE_CACHE.computeIfAbsent(itemId, ItemColorExtractor::extractTexturePalette);
	}

	private static List<Integer> extractTexturePalette(Identifier itemId) {
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.getResourceManager() == null) {
			return List.of();
		}
		Identifier[] candidates = {
				Identifier.fromNamespaceAndPath(itemId.getNamespace(), "textures/item/" + itemId.getPath() + ".png"),
				Identifier.fromNamespaceAndPath(itemId.getNamespace(), "textures/block/" + itemId.getPath() + ".png")
		};
		for (Identifier texId : candidates) {
			Optional<Resource> resOpt = mc.getResourceManager().getResource(texId);
			if (resOpt.isEmpty()) continue;
			try (InputStream is = resOpt.get().open(); NativeImage img = NativeImage.read(is)) {
				return extractDominantColors(img, MAX_TEXTURE_COLORS);
			} catch (Exception ignored) {
			}
		}
		return List.of();
	}

	private static List<Integer> extractDominantColors(NativeImage img, int maxColors) {
		int w = img.getWidth();
		int h = img.getHeight();
		// Count pixel frequencies (bucketed slightly to merge near-identical pixels, keeping representative exact color)
		Map<Integer, int[]> buckets = new HashMap<>();
		for (int py = 0; py < h; py++) {
			for (int px = 0; px < w; px++) {
				int argb = img.getPixel(px, py);
				int a = (argb >>> 24) & 0xFF;
				if (a < 128) continue;
				int rgb = argb & 0xFFFFFF;
				int r = (rgb >> 16) & 0xFF;
				int g = (rgb >> 8) & 0xFF;
				int b = rgb & 0xFF;
				int key = ((r >> 4) << 8) | ((g >> 4) << 4) | (b >> 4);
				int[] entry = buckets.get(key);
				if (entry == null) {
					buckets.put(key, new int[]{1, rgb});
				} else {
					entry[0]++;
				}
			}
		}
		if (buckets.isEmpty()) {
			return List.of();
		}
		List<int[]> sorted = new ArrayList<>(buckets.values());
		sorted.sort(Comparator.comparingInt((int[] e) -> e[0]).reversed());

		List<Integer> picked = new ArrayList<>(maxColors);
		for (int[] e : sorted) {
			int rgb = e[1];
			if (isDistinctEnough(rgb, picked, 26)) {
				picked.add(rgb);
				if (picked.size() >= maxColors) break;
			}
		}
		return Collections.unmodifiableList(picked);
	}

	private static boolean isDistinctEnough(int rgb, List<Integer> existing, int minDist) {
		int r1 = (rgb >> 16) & 0xFF;
		int g1 = (rgb >> 8) & 0xFF;
		int b1 = rgb & 0xFF;
		int minSq = minDist * minDist;
		for (int other : existing) {
			int dr = r1 - ((other >> 16) & 0xFF);
			int dg = g1 - ((other >> 8) & 0xFF);
			int db = b1 - (other & 0xFF);
			if (dr * dr + dg * dg + db * db < minSq) {
				return false;
			}
		}
		return true;
	}
}
