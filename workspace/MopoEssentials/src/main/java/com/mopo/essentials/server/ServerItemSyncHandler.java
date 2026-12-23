package com.mopo.essentials.server;

import com.mopo.essentials.config.ServerEditorConfig;
import com.mopo.essentials.network.ItemEditPayloads;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mopo.fabriclib.util.ItemSnbtHelper;
import com.mojang.serialization.DataResult;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * Handles server-side item sync and plugin bridge packet receivers.
 */
public final class ServerItemSyncHandler {
	private ServerItemSyncHandler() {
	}

	/**
	 * Registers server play packet receivers for item edits and plugin bridge messages.
	 */
	public static void registerReceivers() {
		ServerPlayNetworking.registerGlobalReceiver(ItemEditPayloads.ApplyItemPayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			if (!ServerEditorConfig.get().canEdit(player)) {
				context.responseSender().sendPacket(new ItemEditPayloads.ApplyResultPayload(
						false, "You do not have permission to edit items on this server."
				));
				return;
			}
			ItemStack incoming = payload.stack().copy();
			int maxCount = Math.max(1, ServerEditorConfig.get().maxStackSizeLimit);
			if (!incoming.isEmpty() && incoming.getCount() > maxCount) {
				incoming.setCount(maxCount);
			}
			boolean applied = applyToPlayerSlot(player, payload.slot(), incoming);
			context.responseSender().sendPacket(new ItemEditPayloads.ApplyResultPayload(
					applied,
					applied ? "Applied item changes on server." : "Invalid inventory slot: " + payload.slot()
			));
		});

		ServerPlayNetworking.registerGlobalReceiver(ItemEditPayloads.PluginBridgePayload.TYPE, (payload, context) -> {
			if (!ServerEditorConfig.get().allowPluginBridge) {
				return;
			}
			ServerPlayer player = context.player();
			JsonObject response = new JsonObject();
			try {
				JsonObject req = JsonParser.parseString(payload.json()).getAsJsonObject();
				String action = req.has("action") ? req.get("action").getAsString() : "";
				if ("ping".equals(action)) {
					response.addProperty("ok", true);
					response.addProperty("bridge", "fabric");
					response.addProperty("can_edit", ServerEditorConfig.get().canEdit(player));
					response.addProperty("can_vault_grab", ServerEditorConfig.get().canGrabVault(player));
					response.addProperty("message", "Fabric bridge ready");
				} else if ("apply_item".equals(action) || "give_item".equals(action) || "vault_grab".equals(action)) {
					boolean isVaultGrab = "vault_grab".equals(action)
							|| (req.has("vault_grab") && req.get("vault_grab").getAsBoolean());
					boolean allowed = isVaultGrab
							? ServerEditorConfig.get().canGrabVault(player)
							: ServerEditorConfig.get().canEdit(player);
					if (!allowed) {
						response.addProperty("ok", false);
						response.addProperty("can_vault_grab", ServerEditorConfig.get().canGrabVault(player));
						response.addProperty("message", isVaultGrab
								? "Survival Vault grab requires OP or " + ServerEditorConfig.VAULT_ADMIN_PERMISSION + "."
								: "Permission denied by server config.");
					} else {
						int defaultSlot = ("give_item".equals(action) || isVaultGrab) ? -2 : -1;
						int slot = req.has("slot") ? req.get("slot").getAsInt() : defaultSlot;
						String snbt = req.has("item_snbt") ? req.get("item_snbt").getAsString() : "";
						DataResult<ItemStack> parsed = ItemSnbtHelper.decodeItemStack(snbt, player.registryAccess());
						if (parsed.result().isPresent()) {
							ItemStack stack = parsed.result().get();
							int maxCount = Math.max(1, ServerEditorConfig.get().maxStackSizeLimit);
							if (!stack.isEmpty() && stack.getCount() > maxCount) {
								stack.setCount(maxCount);
							}
							boolean ok = applyToPlayerSlot(player, slot, stack);
							response.addProperty("ok", ok);
							response.addProperty("message", ok
									? ((isVaultGrab || "give_item".equals(action)) ? "Grabbed item via bridge." : "Applied item via bridge.")
									: "Invalid slot " + slot);
						} else {
							response.addProperty("ok", false);
							response.addProperty("message", parsed.error().map(DataResult.Error::message).orElse("Failed to parse SNBT"));
						}
					}
				} else {
					response.addProperty("ok", false);
					response.addProperty("message", "Unknown bridge action: " + action);
				}
			} catch (Exception e) {
				response.addProperty("ok", false);
				response.addProperty("message", "Bridge error: " + e.getMessage());
			}
			context.responseSender().sendPacket(new ItemEditPayloads.PluginBridgePayload(response.toString()));
		});
	}

	/**
	 * Writes an item stack into the target player inventory slot (-1 = selected, -2 = first free).
	 */
	public static boolean applyToPlayerSlot(ServerPlayer player, int invSlot, ItemStack stack) {
		Inventory inv = player.getInventory();
		int targetSlot;
		if (invSlot == -2) {
			int free = inv.getFreeSlot();
			targetSlot = free >= 0 ? free : inv.getSelectedSlot();
		} else {
			targetSlot = invSlot < 0 ? inv.getSelectedSlot() : invSlot;
		}
		if (targetSlot < 0 || targetSlot >= inv.getContainerSize()) {
			return false;
		}
		inv.setItem(targetSlot, stack);
		inv.setChanged();
		player.inventoryMenu.broadcastChanges();
		return true;
	}
}
