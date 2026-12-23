package com.mopo.essentials.config;

import com.mopo.fabriclib.config.ModPermissionHelper;
import com.mopo.fabriclib.storage.JsonStorage;
import net.minecraft.server.level.ServerPlayer;

import java.nio.file.Path;

public class ServerEditorConfig {
	private static final Path CONFIG_PATH = JsonStorage.configFile("MopoEssentials-server.json");

	public static final String VAULT_ADMIN_PERMISSION = "Mopo.Essentials.Survival.VaultAdmin";

	public boolean requireOp = true;
	public int opPermissionLevel = 2;
	public boolean allowCreativeAlways = true;
	public boolean allowPluginBridge = true;
	public int maxStackSizeLimit = 99;

	private static ServerEditorConfig instance = new ServerEditorConfig();

	public static ServerEditorConfig get() {
		return instance;
	}

	public static void load() {
		LegacyDataMigrator.migrateServerConfig();
		instance = JsonStorage.loadOrDefault(CONFIG_PATH, ServerEditorConfig.class, ServerEditorConfig::new);
		save();
	}

	public static void save() {
		JsonStorage.save(CONFIG_PATH, instance);
	}

	public boolean canEdit(ServerPlayer player) {
		return ModPermissionHelper.hasPermission(player, opPermissionLevel, allowCreativeAlways, requireOp);
	}

	/**
	 * Checks whether a player can grab items from the Vault.
	 * Creative mode is always allowed; Survival/Adventure require OP or {@value #VAULT_ADMIN_PERMISSION}.
	 */
	public boolean canGrabVault(ServerPlayer player) {
		if (player.isCreative()) {
			return true;
		}
		if (ModPermissionHelper.hasPermission(player, opPermissionLevel, false, true)) {
			return true;
		}
		return checkOptionalFabricPermission(player, VAULT_ADMIN_PERMISSION);
	}

	private static boolean checkOptionalFabricPermission(ServerPlayer player, String node) {
		try {
			Class<?> perms = Class.forName("me.lucko.fabric.api.permissions.v0.Permissions");
			java.lang.reflect.Method check = perms.getMethod("check", net.minecraft.world.entity.Entity.class, String.class, boolean.class);
			Object result = check.invoke(null, player, node, false);
			return Boolean.TRUE.equals(result);
		} catch (ReflectiveOperationException ignored) {
			return false;
		}
	}
}
