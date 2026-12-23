package com.mopo.essentials.plugin.bridge;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mopo.essentials.plugin.api.SoundTrackData;
import com.mopo.essentials.plugin.sound.SoundPlaybackService;
import com.mopo.essentials.plugin.sound.SoundTrackRepository;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.plugin.messaging.PluginMessageListener;

import java.nio.charset.StandardCharsets;
import java.util.Optional;

/**
 * Handles raw UTF-8 JSON plugin messages on {@code mopoessentials:plugin_bridge}.
 */
public final class PluginBridgeHandler implements PluginMessageListener {
	public static final String CHANNEL = "mopoessentials:plugin_bridge";
	public static final String PERM_VAULT_ADMIN = "Mopo.Essentials.Survival.VaultAdmin";
	public static final String PERM_USE = "mopoessentials.use";
	public static final String PERM_SOUND_PLAY = "mopoessentials.sound.play";
	public static final String PERM_SOUND_MANAGE = "mopoessentials.sound.manage";

	private final JavaPlugin plugin;
	private final SoundTrackRepository repo;
	private final SoundPlaybackService playback;
	private int maxStackSize;
	private boolean allowSoundUploads;

	public PluginBridgeHandler(JavaPlugin plugin, SoundTrackRepository repo, SoundPlaybackService playback, int maxStackSize, boolean allowSoundUploads) {
		this.plugin = plugin;
		this.repo = repo;
		this.playback = playback;
		this.maxStackSize = maxStackSize;
		this.allowSoundUploads = allowSoundUploads;
	}

	public void updateConfig(int maxStackSize, boolean allowSoundUploads) {
		this.maxStackSize = maxStackSize;
		this.allowSoundUploads = allowSoundUploads;
	}

	@Override
	public void onPluginMessageReceived(String channel, Player player, byte[] message) {
		if (!CHANNEL.equals(channel)) return;
		JsonObject res = new JsonObject();
		res.addProperty("bridge", "paper");
		try {
			JsonObject req = JsonParser.parseString(new String(message, StandardCharsets.UTF_8)).getAsJsonObject();
			String action = req.has("action") ? req.get("action").getAsString() : "";
			switch (action) {
				case "ping" -> {
					playback.markModded(player);
					res.addProperty("ok", true);
					res.addProperty("can_edit", canEdit(player));
					res.addProperty("can_vault_grab", canGrabVault(player));
					res.addProperty("can_manage_sounds", canManageSounds(player));
					res.addProperty("message", "MopoEssentials Paper bridge connected.");
				}
				case "apply_item", "give_item", "vault_grab" -> handleItemAction(player, action, req, res);
				case "list_sound_tracks" -> {
					JsonArray arr = new JsonArray();
					for (SoundTrackData t : repo.getAll()) {
						JsonObject o = new JsonObject();
						o.addProperty("id", t.id);
						o.addProperty("name", t.name);
						o.addProperty("clips", t.clips.size());
						o.addProperty("duration", t.totalDurationSec());
						arr.add(o);
					}
					res.addProperty("action", "sound_tracks_list");
					res.add("tracks", arr);
				}
				case "get_sound_track" -> {
					String key = req.has("track") ? req.get("track").getAsString() : "";
					Optional<SoundTrackData> found = repo.find(key);
					res.addProperty("action", "sound_track_data");
					if (found.isPresent()) {
						res.addProperty("ok", true);
						res.addProperty("track_json", repo.toJson(found.get()));
					} else {
						res.addProperty("ok", false);
						res.addProperty("message", "Track not found: " + key);
					}
				}
				case "save_sound_track" -> {
					if (!allowSoundUploads || !canManageSounds(player)) {
						res.addProperty("ok", false);
						res.addProperty("message", "Missing permission: " + PERM_SOUND_MANAGE);
					} else if (req.has("track_json")) {
						SoundTrackData data = repo.fromJson(req.get("track_json").getAsString());
						if (data != null) {
							if (data.author == null || data.author.isBlank()) {
								data.author = player.getName();
							}
							repo.save(data);
							res.addProperty("ok", true);
							res.addProperty("message", "Saved track \"" + data.name + "\" to server.");
						} else {
							res.addProperty("ok", false);
							res.addProperty("message", "Invalid sound track JSON.");
						}
					}
				}
				case "delete_sound_track" -> {
					if (!canManageSounds(player)) {
						res.addProperty("ok", false);
						res.addProperty("message", "Missing permission: " + PERM_SOUND_MANAGE);
					} else {
						String key = req.has("track") ? req.get("track").getAsString() : "";
						boolean ok = repo.delete(key);
						res.addProperty("ok", ok);
						res.addProperty("message", ok ? "Deleted track." : "Track not found.");
					}
				}
				case "play_sound_track" -> {
					if (!canPlaySounds(player)) {
						res.addProperty("ok", false);
						res.addProperty("message", "Missing permission: " + PERM_SOUND_PLAY);
					} else {
						String key = req.has("track") ? req.get("track").getAsString() : "";
						Optional<SoundTrackData> found = repo.find(key);
						if (found.isPresent()) {
							playback.playForPlayer(player, found.get(), 1.0f, 1.0f);
							res.addProperty("ok", true);
							res.addProperty("message", "Playing \"" + found.get().name + "\".");
						} else {
							res.addProperty("ok", false);
							res.addProperty("message", "Track not found: " + key);
						}
					}
				}
				default -> {
					res.addProperty("ok", false);
					res.addProperty("message", "Unknown bridge action: " + action);
				}
			}
		} catch (Exception e) {
			res.addProperty("ok", false);
			res.addProperty("message", "Bridge error: " + e.getMessage());
		}
		player.sendPluginMessage(plugin, CHANNEL, res.toString().getBytes(StandardCharsets.UTF_8));
	}

	private void handleItemAction(Player player, String action, JsonObject req, JsonObject res) {
		boolean isVaultGrab = "vault_grab".equals(action)
				|| (req.has("vault_grab") && req.get("vault_grab").getAsBoolean());
		boolean allowed = isVaultGrab ? canGrabVault(player) : canEdit(player);
		if (!allowed) {
			res.addProperty("ok", false);
			res.addProperty("can_vault_grab", canGrabVault(player));
			res.addProperty("message", isVaultGrab
					? "Survival Vault grab requires OP or " + PERM_VAULT_ADMIN + "."
					: "Missing permission: " + PERM_USE);
			return;
		}
		int slot = req.has("slot") ? req.get("slot").getAsInt() : (("give_item".equals(action) || isVaultGrab) ? -2 : -1);
		String giveCmd = req.has("give_command") ? req.get("give_command").getAsString() : "";
		String itemArg = giveCmd.replaceFirst("^/give\\s+@s\\s+", "");
		int count = req.has("count") ? req.get("count").getAsInt() : 1;
		int trailingSpace = itemArg.lastIndexOf(' ');
		if (trailingSpace > 0 && itemArg.substring(trailingSpace + 1).matches("\\d+")) {
			count = Integer.parseInt(itemArg.substring(trailingSpace + 1));
			itemArg = itemArg.substring(0, trailingSpace);
		}
		ItemStack item = Bukkit.getItemFactory().createItemStack(itemArg);
		item.setAmount(Math.max(1, Math.min(maxStackSize, count)));
		int targetSlot;
		if (slot == -2) {
			int empty = player.getInventory().firstEmpty();
			targetSlot = empty >= 0 ? empty : player.getInventory().getHeldItemSlot();
		} else {
			targetSlot = slot < 0 ? player.getInventory().getHeldItemSlot() : slot;
		}
		player.getInventory().setItem(targetSlot, item);
		res.addProperty("ok", true);
		res.addProperty("message", (isVaultGrab || "give_item".equals(action))
				? "Grabbed item via MopoEssentials plugin!"
				: "Applied item via MopoEssentials plugin!");
	}

	private static boolean canEdit(Player player) {
		return player.getGameMode() == GameMode.CREATIVE || player.isOp() || player.hasPermission(PERM_USE);
	}

	private static boolean canGrabVault(Player player) {
		return player.getGameMode() == GameMode.CREATIVE || player.isOp() || player.hasPermission(PERM_VAULT_ADMIN);
	}

	private static boolean canManageSounds(Player player) {
		return player.isOp() || player.hasPermission(PERM_SOUND_MANAGE);
	}

	private static boolean canPlaySounds(Player player) {
		return player.isOp() || player.hasPermission(PERM_SOUND_PLAY);
	}
}
