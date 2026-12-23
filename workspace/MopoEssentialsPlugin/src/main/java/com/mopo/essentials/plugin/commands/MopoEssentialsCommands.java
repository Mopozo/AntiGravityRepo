package com.mopo.essentials.plugin.commands;

import agent.agentLib.commands.CommandFallbacks;
import agent.agentLib.tabComplete.TabComplete;
import com.mopo.essentials.plugin.api.SoundTrackData;
import com.mopo.essentials.plugin.bridge.PluginBridgeHandler;
import com.mopo.essentials.plugin.sound.SoundPlaybackService;
import com.mopo.essentials.plugin.sound.SoundTrackRepository;
import com.mojang.brigadier.arguments.StringArgumentType;
import io.papermc.paper.command.brigadier.Commands;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.Optional;

/**
 * Brigadier command tree for {@code /mopoessentials}.
 */
public final class MopoEssentialsCommands {
	private MopoEssentialsCommands() {
	}

	public static void register(Commands registrar, SoundTrackRepository repo, SoundPlaybackService playback, Runnable onReload) {
		registrar.register(
				Commands.literal("mopoessentials")
						.then(Commands.literal("reload")
								.requires(src -> src.getSender().isOp() || src.getSender().hasPermission("mopoessentials.admin"))
								.executes(ctx -> {
									onReload.run();
									ctx.getSource().getSender().sendMessage("Reloaded MopoEssentials plugin config & tracks.");
									return 1;
								}))
						.then(Commands.literal("sound")
								.then(Commands.literal("list")
										.requires(src -> src.getSender().isOp() || src.getSender().hasPermission(PluginBridgeHandler.PERM_SOUND_PLAY))
										.executes(ctx -> {
											var names = repo.getTrackNames();
											ctx.getSource().getSender().sendMessage("Sound Tracks (" + names.size() + "): " + String.join(", ", names));
											return 1;
										}))
								.then(Commands.literal("stop")
										.requires(src -> src.getSender().isOp() || src.getSender().hasPermission(PluginBridgeHandler.PERM_SOUND_PLAY))
										.executes(ctx -> {
											if (ctx.getSource().getSender() instanceof Player p) {
												playback.stopAllFor(p);
												p.sendMessage("Stopped active Sound Studio playbacks.");
											}
											return 1;
										})
										.then(Commands.argument("player", StringArgumentType.word())
												.suggests((ctx, b) -> TabComplete.suggest(b, Bukkit.getOnlinePlayers().stream().map(Player::getName).toList()))
												.executes(ctx -> {
													Player target = Bukkit.getPlayerExact(StringArgumentType.getString(ctx, "player"));
													if (target != null) {
														playback.stopAllFor(target);
														ctx.getSource().getSender().sendMessage("Stopped sounds for " + target.getName() + ".");
													}
													return 1;
												})))
								.then(Commands.literal("play")
										.requires(src -> src.getSender().isOp() || src.getSender().hasPermission(PluginBridgeHandler.PERM_SOUND_PLAY))
										.then(Commands.argument("track", StringArgumentType.word())
												.suggests((ctx, b) -> TabComplete.suggest(b, repo.getTrackNames()))
												.executes(ctx -> {
													String name = StringArgumentType.getString(ctx, "track");
													Optional<SoundTrackData> found = repo.find(name);
													if (found.isEmpty()) {
														ctx.getSource().getSender().sendMessage("Track not found: " + name);
														return 0;
													}
													if (ctx.getSource().getSender() instanceof Player p) {
														playback.playForPlayer(p, found.get(), 1.0f, 1.0f);
														p.sendMessage("Playing \"" + found.get().name + "\".");
													}
													return 1;
												})
												.then(Commands.argument("player", StringArgumentType.word())
														.suggests((ctx, b) -> TabComplete.suggest(b, Bukkit.getOnlinePlayers().stream().map(Player::getName).toList()))
														.executes(ctx -> {
															String name = StringArgumentType.getString(ctx, "track");
															String pName = StringArgumentType.getString(ctx, "player");
															Optional<SoundTrackData> found = repo.find(name);
															Player target = Bukkit.getPlayerExact(pName);
															if (found.isEmpty() || target == null) {
																ctx.getSource().getSender().sendMessage("Track or player not found.");
																return 0;
															}
															playback.playForPlayer(target, found.get(), 1.0f, 1.0f);
															ctx.getSource().getSender().sendMessage("Playing \"" + found.get().name + "\" for " + target.getName() + ".");
															return 1;
														}))))
								.then(Commands.literal("delete")
										.requires(src -> src.getSender().isOp() || src.getSender().hasPermission(PluginBridgeHandler.PERM_SOUND_MANAGE))
										.then(Commands.argument("track", StringArgumentType.word())
												.suggests((ctx, b) -> TabComplete.suggest(b, repo.getTrackNames()))
												.executes(ctx -> {
													String name = StringArgumentType.getString(ctx, "track");
													boolean ok = repo.delete(name);
													ctx.getSource().getSender().sendMessage(ok ? "Deleted track \"" + name + "\"." : "Track not found: " + name);
													return ok ? 1 : 0;
												})))
								.executes(CommandFallbacks.usage("Usage: /mopoessentials sound <list|play|stop|delete>")))
						.executes(CommandFallbacks.usage("Usage: /mopoessentials <sound|reload>"))
						.build(),
				"MopoEssentials main command",
				java.util.List.of("me", "mopo")
		);
	}
}
