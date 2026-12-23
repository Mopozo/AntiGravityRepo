package com.mopo.fabriclib.config;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permission;
import net.minecraft.server.permissions.Permissions;

public final class ModPermissionHelper {
	private ModPermissionHelper() {
	}

	public static boolean hasPermission(ServerPlayer player, int opPermissionLevel, boolean allowCreativeAlways, boolean requireOp) {
		if (player == null) return false;
		if (allowCreativeAlways && player.isCreative()) {
			return true;
		}
		if (!requireOp) {
			return true;
		}
		Permission required = switch (opPermissionLevel) {
			case 1 -> Permissions.COMMANDS_MODERATOR;
			case 3 -> Permissions.COMMANDS_ADMIN;
			case 4 -> Permissions.COMMANDS_OWNER;
			default -> Permissions.COMMANDS_GAMEMASTER;
		};
		return player.permissions().hasPermission(required);
	}
}
