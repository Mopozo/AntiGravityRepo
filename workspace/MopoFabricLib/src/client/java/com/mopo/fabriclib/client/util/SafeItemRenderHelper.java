package com.mopo.fabriclib.client.util;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.MissingItemModel;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.Equippable;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Provides safe display copies of {@link ItemStack}s whose custom resource-pack visual components
 * ({@code item_model}, {@code equippable.asset_id}, {@code tooltip_style}) are currently missing
 * because the resource pack is unloaded.
 *
 * <p>Stored SNBT remains completely intact so custom textures automatically return as soon as the
 * resource pack is re-enabled, while UI slots and previews cleanly display the base item instead of
 * a missing-texture checkerboard.</p>
 */
public final class SafeItemRenderHelper {
	private static ResourceManager lastResourceManager = null;
	private static final Map<Identifier, Boolean> EQUIP_ASSET_CACHE = new HashMap<>();
	private static final Map<Identifier, Boolean> TOOLTIP_STYLE_CACHE = new HashMap<>();

	private SafeItemRenderHelper() {
	}

	private static void ensureCacheCurrent(Minecraft mc) {
		ResourceManager rm = mc.getResourceManager();
		if (rm != lastResourceManager) {
			lastResourceManager = rm;
			EQUIP_ASSET_CACHE.clear();
			TOOLTIP_STYLE_CACHE.clear();
		}
	}

	public static boolean isItemModelMissing(Minecraft mc, Identifier modelId) {
		if (mc == null || modelId == null || mc.getModelManager() == null) return false;
		return mc.getModelManager().getItemModel(modelId) instanceof MissingItemModel;
	}

	private static boolean isEquipmentAssetLoaded(Minecraft mc, Identifier assetId) {
		if (mc == null || assetId == null) return true;
		ensureCacheCurrent(mc);
		return EQUIP_ASSET_CACHE.computeIfAbsent(assetId, id -> {
			ResourceManager rm = mc.getResourceManager();
			if (rm == null) return true;
			Identifier path = Identifier.fromNamespaceAndPath(id.getNamespace(), "equipment/" + id.getPath() + ".json");
			return rm.getResource(path).isPresent();
		});
	}

	private static boolean isTooltipStyleLoaded(Minecraft mc, Identifier styleId) {
		if (mc == null || styleId == null) return true;
		ensureCacheCurrent(mc);
		return TOOLTIP_STYLE_CACHE.computeIfAbsent(styleId, id -> {
			ResourceManager rm = mc.getResourceManager();
			if (rm == null) return true;
			Identifier bgPath = Identifier.fromNamespaceAndPath(id.getNamespace(), "textures/gui/sprites/tooltip/" + id.getPath() + "_background.png");
			return rm.getResource(bgPath).isPresent();
		});
	}

	/**
	 * Returns {@code true} if the stack references a custom resource-pack item model, equipment
	 * asset, or tooltip style that is not present in the currently loaded resource packs.
	 */
	public static boolean hasMissingResourcePackAssets(ItemStack stack) {
		if (stack == null || stack.isEmpty()) return false;
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.getModelManager() == null) return false;

		Identifier itemModel = stack.get(DataComponents.ITEM_MODEL);
		if (itemModel != null && isItemModelMissing(mc, itemModel)) {
			return true;
		}
		Equippable eq = stack.get(DataComponents.EQUIPPABLE);
		if (eq != null && eq.assetId().isPresent() && !isEquipmentAssetLoaded(mc, eq.assetId().get().identifier())) {
			return true;
		}
		Identifier tipStyle = stack.get(DataComponents.TOOLTIP_STYLE);
		return tipStyle != null && !isTooltipStyleLoaded(mc, tipStyle);
	}

	/**
	 * Returns the original {@link ItemStack} unchanged when all its visual assets are loaded
	 * (zero allocations), or a display-only copy falling back to the base item's model/equipment/
	 * tooltip style whenever a custom resource-pack asset is currently missing.
	 */
	public static ItemStack forDisplay(ItemStack stack) {
		if (stack == null || stack.isEmpty()) return stack;
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.getModelManager() == null) return stack;

		Identifier itemModel = stack.get(DataComponents.ITEM_MODEL);
		boolean missingModel = itemModel != null && isItemModelMissing(mc, itemModel);

		Equippable eq = stack.get(DataComponents.EQUIPPABLE);
		boolean missingEquip = eq != null && eq.assetId().isPresent()
				&& !isEquipmentAssetLoaded(mc, eq.assetId().get().identifier());

		Identifier tipStyle = stack.get(DataComponents.TOOLTIP_STYLE);
		boolean missingTip = tipStyle != null && !isTooltipStyleLoaded(mc, tipStyle);

		if (!missingModel && !missingEquip && !missingTip) {
			return stack;
		}

		ItemStack safe = stack.copy();
		if (missingModel) {
			Identifier defModel = stack.getItem().components().get(DataComponents.ITEM_MODEL);
			if (defModel == null) {
				defModel = BuiltInRegistries.ITEM.getKey(stack.getItem());
			}
			safe.set(DataComponents.ITEM_MODEL, defModel);
		}
		if (missingEquip) {
			Equippable defEq = stack.getItem().components().get(DataComponents.EQUIPPABLE);
			if (defEq != null) {
				safe.set(DataComponents.EQUIPPABLE, defEq);
			} else {
				safe.set(DataComponents.EQUIPPABLE, new Equippable(
						eq.slot(), eq.equipSound(), Optional.empty(), eq.cameraOverlay(),
						eq.allowedEntities(), eq.dispensable(), eq.swappable(),
						eq.damageOnHurt(), eq.equipOnInteract(), eq.canBeSheared(), eq.shearingSound()
				));
			}
		}
		if (missingTip) {
			Identifier defTip = stack.getItem().components().get(DataComponents.TOOLTIP_STYLE);
			if (defTip != null) {
				safe.set(DataComponents.TOOLTIP_STYLE, defTip);
			} else {
				safe.remove(DataComponents.TOOLTIP_STYLE);
			}
		}
		return safe;
	}
}
