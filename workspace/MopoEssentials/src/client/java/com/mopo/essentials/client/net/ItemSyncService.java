package com.mopo.essentials.client.net;

import com.mopo.essentials.network.ItemEditPayloads;
import com.google.gson.JsonObject;
import com.mopo.fabriclib.client.net.ClientItemSyncHelper;
import com.mopo.fabriclib.client.util.SafeItemRenderHelper;
import com.mopo.fabriclib.util.ItemSnbtHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;

import java.util.Optional;

public final class ItemSyncService {
	public enum SyncMode {
		FABRIC_SERVER("Fabric Server", 0x5EE88A),
		PLUGIN_BRIDGE("Plugin Bridge", 0x5BC8FF),
		CREATIVE_CLIENT("Creative Sync", 0xFFD166),
		LOCAL_ONLY("Survival (No Bridge)", 0xFF7070);

		private final String label;
		private final int color;

		SyncMode(String label, int color) {
			this.label = label;
			this.color = color;
		}

		public String label() {
			return label;
		}

		public int color() {
			return color;
		}
	}

	public record SyncResult(boolean success, String message) {
	}

	private static String lastRemoteMessage = "";
	private static long lastRemoteMessageTime = 0L;
	private static boolean bridgeCanEdit = false;
	private static boolean bridgeCanVaultGrab = false;

	public static final String VAULT_ADMIN_PERMISSION = "Mopo.Essentials.Survival.VaultAdmin";

	private ItemSyncService() {
	}

	public static SyncMode getSyncMode(Minecraft mc) {
		if (ClientPlayNetworking.canSend(ItemEditPayloads.ApplyItemPayload.TYPE)) {
			return SyncMode.FABRIC_SERVER;
		}
		if (ClientPlayNetworking.canSend(ItemEditPayloads.PluginBridgePayload.TYPE)) {
			return SyncMode.PLUGIN_BRIDGE;
		}
		if (mc.player != null && mc.player.isCreative()) {
			return SyncMode.CREATIVE_CLIENT;
		}
		return SyncMode.LOCAL_ONLY;
	}

	public static boolean canGrabItems(Minecraft mc) {
		SyncMode mode = getSyncMode(mc);
		if (mode == SyncMode.CREATIVE_CLIENT) {
			return true;
		}
		return (mode == SyncMode.FABRIC_SERVER || mode == SyncMode.PLUGIN_BRIDGE) && bridgeCanEdit;
	}

	/**
	 * Checks whether the player may grab items from the Vault.
	 * Creative mode is always allowed; Survival requires server confirmation of OP or {@value #VAULT_ADMIN_PERMISSION}.
	 */
	public static boolean canGrabFromVault(Minecraft mc) {
		if (mc.player == null) {
			return false;
		}
		if (mc.player.isCreative()) {
			return true;
		}
		SyncMode mode = getSyncMode(mc);
		return (mode == SyncMode.FABRIC_SERVER || mode == SyncMode.PLUGIN_BRIDGE) && bridgeCanVaultGrab;
	}

	public static SyncResult grabItem(Minecraft mc, ItemStack stack, boolean preferFreeSlot) {
		LocalPlayer player = mc.player;
		if (player == null || mc.gameMode == null) {
			return new SyncResult(false, "Not in world.");
		}
		if (stack == null || stack.isEmpty()) {
			return new SyncResult(false, "Selected vault slot is empty.");
		}
		if (!canGrabFromVault(mc)) {
			return new SyncResult(false, "Survival Vault grab requires OP or " + VAULT_ADMIN_PERMISSION + ".");
		}
		int freeSlot = preferFreeSlot ? player.getInventory().getFreeSlot() : -1;
		int targetSlot = freeSlot >= 0 ? freeSlot : player.getInventory().getSelectedSlot();
		ItemStack copy = SafeItemRenderHelper.forDisplay(stack).copy();

		if (ClientPlayNetworking.canSend(ItemEditPayloads.ApplyItemPayload.TYPE)) {
			if (!player.isCreative()) {
				HolderLookup.Provider registries = player.registryAccess();
				Optional<String> snbt = ItemSnbtHelper.encodeItemStack(copy, registries);
				if (snbt.isEmpty()) {
					return new SyncResult(false, "Could not serialize item for vault grab.");
				}
				JsonObject json = new JsonObject();
				json.addProperty("action", "vault_grab");
				json.addProperty("vault_grab", true);
				json.addProperty("slot", preferFreeSlot ? -2 : targetSlot);
				json.addProperty("selected_hotbar", player.getInventory().getSelectedSlot());
				json.addProperty("count", copy.getCount());
				json.addProperty("item_snbt", snbt.get());
				ClientPlayNetworking.send(new ItemEditPayloads.PluginBridgePayload(json.toString()));
				return new SyncResult(true, "Requested Vault grab via Fabric server.");
			}
			player.getInventory().setItem(targetSlot, copy);
			ClientPlayNetworking.send(new ItemEditPayloads.ApplyItemPayload(targetSlot, copy));
			return new SyncResult(true, "Grabbed item into slot " + (targetSlot + 1) + " via Fabric server.");
		}

		if (ClientPlayNetworking.canSend(ItemEditPayloads.PluginBridgePayload.TYPE)) {
			HolderLookup.Provider registries = player.registryAccess();
			Optional<String> snbt = ItemSnbtHelper.encodeItemStack(copy, registries);
			if (snbt.isEmpty()) {
				return new SyncResult(false, "Could not serialize item for plugin bridge.");
			}
			JsonObject json = new JsonObject();
			json.addProperty("action", "vault_grab");
			json.addProperty("vault_grab", true);
			json.addProperty("slot", preferFreeSlot ? -2 : targetSlot);
			json.addProperty("selected_hotbar", player.getInventory().getSelectedSlot());
			json.addProperty("count", copy.getCount());
			json.addProperty("item_snbt", snbt.get());
			json.addProperty("give_command", ItemSnbtHelper.buildGiveCommand(copy, registries));
			if (player.isCreative()) {
				player.getInventory().setItem(targetSlot, copy);
			}
			ClientPlayNetworking.send(new ItemEditPayloads.PluginBridgePayload(json.toString()));
			return new SyncResult(true, "Requested Vault grab via server plugin bridge.");
		}

		if (ClientItemSyncHelper.applyCreativeSlot(mc, targetSlot, copy)) {
			return new SyncResult(true, "Grabbed item in Creative mode!");
		}
		if (player.isCreative()) {
			return new SyncResult(false, "Unsupported slot for Creative grab: " + targetSlot);
		}

		return new SyncResult(false, "Survival Vault grab requires OP or " + VAULT_ADMIN_PERMISSION + ".");
	}

	public static SyncResult applyItem(Minecraft mc, int invSlot, ItemStack stack) {
		LocalPlayer player = mc.player;
		if (player == null || mc.gameMode == null) {
			return new SyncResult(false, "Not in world.");
		}
		int targetSlot = invSlot < 0 ? player.getInventory().getSelectedSlot() : invSlot;
		ItemStack copy = stack.copy();

		if (ClientPlayNetworking.canSend(ItemEditPayloads.ApplyItemPayload.TYPE)) {
			player.getInventory().setItem(targetSlot, copy);
			ClientPlayNetworking.send(new ItemEditPayloads.ApplyItemPayload(targetSlot, copy));
			return new SyncResult(true, "Sent item update to Fabric server.");
		}

		if (ClientPlayNetworking.canSend(ItemEditPayloads.PluginBridgePayload.TYPE)) {
			HolderLookup.Provider registries = player.registryAccess();
			Optional<String> snbt = ItemSnbtHelper.encodeItemStack(copy, registries);
			if (snbt.isEmpty()) {
				return new SyncResult(false, "Could not serialize empty item for plugin bridge.");
			}
			JsonObject json = new JsonObject();
			json.addProperty("action", "apply_item");
			json.addProperty("slot", targetSlot);
			json.addProperty("selected_hotbar", player.getInventory().getSelectedSlot());
			json.addProperty("item_snbt", snbt.get());
			json.addProperty("give_command", ItemSnbtHelper.buildGiveCommand(copy, registries));
			player.getInventory().setItem(targetSlot, copy);
			ClientPlayNetworking.send(new ItemEditPayloads.PluginBridgePayload(json.toString()));
			return new SyncResult(true, "Sent item update to server plugin bridge.");
		}

		if (ClientItemSyncHelper.applyCreativeSlot(mc, targetSlot, copy)) {
			return new SyncResult(true, "Applied item via Creative slot sync.");
		}
		if (player.isCreative()) {
			return new SyncResult(false, "Unsupported slot for Creative sync: " + targetSlot);
		}

		return new SyncResult(false, "Survival multiplayer requires the server mod or bridge plugin. Use Copy /give!");
	}

	public static int toCreativeContainerSlot(int invSlot) {
		return ClientItemSyncHelper.toCreativeContainerSlot(invSlot);
	}

	public static void sendBridgePing() {
		if (ClientPlayNetworking.canSend(ItemEditPayloads.PluginBridgePayload.TYPE)) {
			JsonObject ping = new JsonObject();
			ping.addProperty("action", "ping");
			ClientPlayNetworking.send(new ItemEditPayloads.PluginBridgePayload(ping.toString()));
		}
	}

	public static void onBridgePingResponse(boolean canEdit, boolean canVaultGrab) {
		bridgeCanEdit = canEdit;
		bridgeCanVaultGrab = canVaultGrab;
	}

	public static void resetBridgePermissions() {
		bridgeCanEdit = false;
		bridgeCanVaultGrab = false;
	}

	public static void onRemoteStatus(String message) {
		lastRemoteMessage = message;
		lastRemoteMessageTime = System.currentTimeMillis();
	}

	public static String getRecentRemoteMessage() {
		if (System.currentTimeMillis() - lastRemoteMessageTime < 5000L) {
			return lastRemoteMessage;
		}
		return "";
	}
}
