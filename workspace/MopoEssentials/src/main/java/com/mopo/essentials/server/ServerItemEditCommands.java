package com.mopo.essentials.server;

import com.mopo.essentials.config.ServerEditorConfig;
import com.mojang.brigadier.arguments.BoolArgumentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

/**
 * Registers server-side administrative commands for MopoEssentials.
 */
public final class ServerItemEditCommands {
	private ServerItemEditCommands() {
	}

	/**
	 * Registers the {@code /mopoitemedit} command tree (reload, requireop, status).
	 */
	public static void registerCommands() {
		CommandRegistrationCallback.EVENT.register((dispatcher, buildContext, selection) -> {
			dispatcher.register(Commands.literal("mopoessentials")
					.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
					.then(Commands.literal("reload").executes(ctx -> {
						ServerEditorConfig.load();
						ctx.getSource().sendSuccess(() -> Component.literal("Reloaded MopoEssentials server config."), true);
						return 1;
					}))
					.then(Commands.literal("requireop")
							.then(Commands.argument("enabled", BoolArgumentType.bool()).executes(ctx -> {
								boolean enabled = BoolArgumentType.getBool(ctx, "enabled");
								ServerEditorConfig.get().requireOp = enabled;
								ServerEditorConfig.save();
								ctx.getSource().sendSuccess(() -> Component.literal("MopoEssentials requireOp set to " + enabled), true);
								return 1;
							})))
					.executes(ctx -> {
						ServerEditorConfig cfg = ServerEditorConfig.get();
						ctx.getSource().sendSuccess(() -> Component.literal(
								"MopoEssentials: requireOp=" + cfg.requireOp
										+ ", opLevel=" + cfg.opPermissionLevel
										+ ", allowCreativeAlways=" + cfg.allowCreativeAlways
										+ ", allowPluginBridge=" + cfg.allowPluginBridge
						), false);
						return 1;
					}));
		});
	}
}
