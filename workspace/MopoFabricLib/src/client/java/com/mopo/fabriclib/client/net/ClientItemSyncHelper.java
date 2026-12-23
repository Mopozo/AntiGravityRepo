package com.mopo.fabriclib.client.net;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;

public final class ClientItemSyncHelper {
	private ClientItemSyncHelper() {
	}

	public static int toCreativeContainerSlot(int invSlot) {
		if (invSlot >= 0 && invSlot <= 8) {
			return InventoryMenu.USE_ROW_SLOT_START + invSlot; // 36..44
		}
		if (invSlot >= 9 && invSlot <= 35) {
			return invSlot;
		}
		if (invSlot == 36) return 8; // feet
		if (invSlot == 37) return 7; // legs
		if (invSlot == 38) return 6; // chest
		if (invSlot == 39) return 5; // head
		if (invSlot == Inventory.SLOT_OFFHAND) {
			return InventoryMenu.SHIELD_SLOT; // 45
		}
		return -1;
	}

	public static boolean applyCreativeSlot(Minecraft mc, int invSlot, ItemStack stack) {
		LocalPlayer player = mc == null ? null : mc.player;
		if (player == null || mc.gameMode == null || !player.isCreative()) {
			return false;
		}
		int containerSlot = toCreativeContainerSlot(invSlot);
		if (containerSlot < 0) {
			return false;
		}
		ItemStack copy = stack == null ? ItemStack.EMPTY : stack.copy();
		player.getInventory().setItem(invSlot, copy);
		mc.gameMode.handleCreativeModeItemAdd(copy, containerSlot);
		return true;
	}
}
