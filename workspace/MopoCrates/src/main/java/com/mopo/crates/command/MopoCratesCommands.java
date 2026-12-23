package com.mopo.crates.command;

import agent.agentLib.commands.CommandFallbacks;
import agent.agentLib.messages.Messages;
import agent.agentLib.tabComplete.TabComplete;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mopo.crates.MopoCratesPlugin;
import com.mopo.crates.gui.CrateBrowserGui;
import com.mopo.crates.gui.CrateEditorGui;
import com.mopo.crates.gui.CrateRewardPreviewGui;
import com.mopo.crates.model.CrateDefinition;
import com.mopo.crates.model.PlacedCrate;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public final class MopoCratesCommands {
    private MopoCratesCommands() {
    }

    public static void register(MopoCratesPlugin plugin) {
        plugin.getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event ->
                event.registrar().register(
                        Commands.literal("crates")
                                .requires(src -> src.getSender().hasPermission("mopocrates.use"))
                                .executes(ctx -> {
                                    CommandSender sender = ctx.getSource().getSender();
                                    if (sender instanceof Player p && p.hasPermission("mopocrates.admin")) {
                                        new CrateBrowserGui(plugin).open(p);
                                        return Command.SINGLE_SUCCESS;
                                    }
                                    if (sender instanceof Player p) {
                                        showKeys(plugin, p, p);
                                    } else {
                                        sendHelp(sender);
                                    }
                                    return Command.SINGLE_SUCCESS;
                                })
                                .then(Commands.literal("keys")
                                        .executes(ctx -> {
                                            Player p = CommandFallbacks.requirePlayer(ctx.getSource());
                                            if (p == null) return Command.SINGLE_SUCCESS;
                                            showKeys(plugin, p, p);
                                            return Command.SINGLE_SUCCESS;
                                        })
                                        .then(Commands.argument("player", StringArgumentType.word())
                                                .requires(src -> src.getSender().hasPermission("mopocrates.admin"))
                                                .suggests((ctx, b) -> TabComplete.suggest(b,
                                                        Bukkit.getOnlinePlayers().stream().map(Player::getName).toList()))
                                                .executes(ctx -> {
                                                    String name = StringArgumentType.getString(ctx, "player");
                                                    Player target = Bukkit.getPlayerExact(name);
                                                    if (target == null) {
                                                        Messages.send(ctx.getSource().getSender(), "<red>Player not found: " + name);
                                                        return Command.SINGLE_SUCCESS;
                                                    }
                                                    showKeys(plugin, ctx.getSource().getSender(), target);
                                                    return Command.SINGLE_SUCCESS;
                                                })))
                                .then(Commands.literal("preview")
                                        .executes(CommandFallbacks.usage("<red>Usage: <yellow>/crates preview <crate>"))
                                        .then(Commands.argument("crate", StringArgumentType.word())
                                                .suggests((ctx, b) -> TabComplete.suggest(b,
                                                        plugin.registry().getCrates().stream().map(c -> c.id).toList()))
                                                .executes(ctx -> {
                                                    Player p = CommandFallbacks.requirePlayer(ctx.getSource());
                                                    if (p == null) return Command.SINGLE_SUCCESS;
                                                    String id = StringArgumentType.getString(ctx, "crate");
                                                    CrateDefinition c = plugin.registry().getCrate(id).orElse(null);
                                                    if (c == null) {
                                                        Messages.send(p, "<red>Crate not found: <yellow>" + id);
                                                        return Command.SINGLE_SUCCESS;
                                                    }
                                                    new CrateRewardPreviewGui(plugin, c).open(p);
                                                    return Command.SINGLE_SUCCESS;
                                                })))
                                .then(buildAdminNode(plugin))
                                .then(CommandFallbacks.invalidSubcommand(MopoCratesCommands::sendHelp))
                                .build(),
                        "MopoCrates main command",
                        List.of("crate", "mopocrates")
                )
        );
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<io.papermc.paper.command.brigadier.CommandSourceStack> buildAdminNode(MopoCratesPlugin plugin) {
        return Commands.literal("admin")
                .requires(src -> src.getSender().hasPermission("mopocrates.admin"))
                .executes(CommandFallbacks.help(MopoCratesCommands::sendAdminHelp))
                .then(Commands.literal("gui").executes(ctx -> {
                    Player p = CommandFallbacks.requirePlayer(ctx.getSource());
                    if (p == null) return Command.SINGLE_SUCCESS;
                    new CrateBrowserGui(plugin).open(p);
                    return Command.SINGLE_SUCCESS;
                }))
                .then(Commands.literal("list").executes(ctx -> {
                    CommandSender s = ctx.getSource().getSender();
                    Messages.send(s, "<gold><bold>MopoCrates <gray>(" + plugin.registry().getCrates().size() + "):");
                    for (CrateDefinition c : plugin.registry().getCrates()) {
                        Messages.send(s, "<dark_gray>- <yellow>" + c.id + " <gray>(" + c.keyMode + ", " + c.rewards.size() + " rewards, model: " + c.modelId + ")");
                    }
                    return Command.SINGLE_SUCCESS;
                }))
                .then(Commands.literal("create")
                        .executes(CommandFallbacks.usage("<red>Usage: <yellow>/crates admin create <id>"))
                        .then(Commands.argument("id", StringArgumentType.word()).executes(ctx -> {
                            CommandSender s = ctx.getSource().getSender();
                            String id = StringArgumentType.getString(ctx, "id").toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_\\-]", "_");
                            if (plugin.registry().getCrate(id).isPresent()) {
                                Messages.send(s, "<red>Crate already exists: <yellow>" + id);
                                return Command.SINGLE_SUCCESS;
                            }
                            CrateDefinition c = new CrateDefinition(id, "<gold><bold>" + id);
                            plugin.registry().putCrate(c);
                            plugin.dataStore().saveCrateAsync(c);
                            Messages.send(s, "<green>Created crate <yellow>" + id + "<green>!");
                            if (s instanceof Player p) new CrateEditorGui(plugin, c).open(p);
                            return Command.SINGLE_SUCCESS;
                        })))
                .then(Commands.literal("edit")
                        .executes(CommandFallbacks.usage("<red>Usage: <yellow>/crates admin edit <crate>"))
                        .then(Commands.argument("crate", StringArgumentType.word())
                                .suggests((ctx, b) -> TabComplete.suggest(b,
                                        plugin.registry().getCrates().stream().map(c -> c.id).toList()))
                                .executes(ctx -> {
                                    Player p = CommandFallbacks.requirePlayer(ctx.getSource());
                                    if (p == null) return Command.SINGLE_SUCCESS;
                                    String id = StringArgumentType.getString(ctx, "crate");
                                    CrateDefinition c = plugin.registry().getCrate(id).orElse(null);
                                    if (c == null) {
                                        Messages.send(p, "<red>Crate not found: <yellow>" + id);
                                        return Command.SINGLE_SUCCESS;
                                    }
                                    new CrateEditorGui(plugin, c).open(p);
                                    return Command.SINGLE_SUCCESS;
                                })))
                .then(Commands.literal("delete")
                        .executes(CommandFallbacks.usage("<red>Usage: <yellow>/crates admin delete <crate>"))
                        .then(Commands.argument("crate", StringArgumentType.word())
                                .suggests((ctx, b) -> TabComplete.suggest(b,
                                        plugin.registry().getCrates().stream().map(c -> c.id).toList()))
                                .executes(ctx -> {
                                    CommandSender s = ctx.getSource().getSender();
                                    String id = StringArgumentType.getString(ctx, "crate");
                                    CrateDefinition removed = plugin.registry().removeCrate(id);
                                    if (removed == null) {
                                        Messages.send(s, "<red>Crate not found: <yellow>" + id);
                                        return Command.SINGLE_SUCCESS;
                                    }
                                    plugin.dataStore().deleteCrateAsync(removed.id);
                                    Messages.send(s, "<green>Deleted crate <yellow>" + removed.id + "<green>.");
                                    return Command.SINGLE_SUCCESS;
                                })))
                .then(Commands.literal("info")
                        .executes(CommandFallbacks.usage("<red>Usage: <yellow>/crates admin info <crate>"))
                        .then(Commands.argument("crate", StringArgumentType.word())
                                .suggests((ctx, b) -> TabComplete.suggest(b,
                                        plugin.registry().getCrates().stream().map(c -> c.id).toList()))
                                .executes(ctx -> {
                                    CommandSender s = ctx.getSource().getSender();
                                    String id = StringArgumentType.getString(ctx, "crate");
                                    CrateDefinition c = plugin.registry().getCrate(id).orElse(null);
                                    if (c == null) {
                                        Messages.send(s, "<red>Crate not found: <yellow>" + id);
                                        return Command.SINGLE_SUCCESS;
                                    }
                                    Messages.send(s, "<gold><bold>" + c.id + " <dark_gray>(" + c.displayName + "<dark_gray>)");
                                    Messages.send(s, "<gray>KeyMode: <yellow>" + c.keyMode + " <gray>| Cooldown: <yellow>" + c.cooldownSeconds + "s");
                                    Messages.send(s, "<gray>Model: <aqua>" + c.modelId + " <gray>| Anim: <light_purple>" + c.animationId);
                                    Messages.send(s, "<gray>Effects: <gold>" + c.idleEffectId + "<gray> / " + c.openEffectId + " / " + c.winEffectId);
                                    Messages.send(s, "<gray>Rewards: <green>" + c.rewards.size());
                                    return Command.SINGLE_SUCCESS;
                                })))
                .then(Commands.literal("place")
                        .executes(CommandFallbacks.usage("<red>Usage: <yellow>/crates admin place <crate>"))
                        .then(Commands.argument("crate", StringArgumentType.word())
                                .suggests((ctx, b) -> TabComplete.suggest(b,
                                        plugin.registry().getCrates().stream().map(c -> c.id).toList()))
                                .executes(ctx -> {
                                    Player p = CommandFallbacks.requirePlayer(ctx.getSource());
                                    if (p == null) return Command.SINGLE_SUCCESS;
                                    String id = StringArgumentType.getString(ctx, "crate");
                                    CrateDefinition c = plugin.registry().getCrate(id).orElse(null);
                                    if (c == null) {
                                        Messages.send(p, "<red>Crate not found: <yellow>" + id);
                                        return Command.SINGLE_SUCCESS;
                                    }
                                    plugin.placeCrateAt(c.id, p.getLocation());
                                    Messages.send(p, "<green>Placed crate <yellow>" + c.id + " <green>at your location!");
                                    return Command.SINGLE_SUCCESS;
                                })))
                .then(Commands.literal("remove").executes(ctx -> {
                    Player p = CommandFallbacks.requirePlayer(ctx.getSource());
                    if (p == null) return Command.SINGLE_SUCCESS;
                    PlacedCrate nearest = null;
                    double bestSq = 25.0;
                    for (PlacedCrate pc : plugin.registry().getPlacedCrates()) {
                        var loc = pc.toLocation();
                        if (loc == null || !loc.getWorld().equals(p.getWorld())) continue;
                        double dSq = loc.distanceSquared(p.getLocation());
                        if (dSq < bestSq) {
                            bestSq = dSq;
                            nearest = pc;
                        }
                    }
                    if (nearest == null) {
                        Messages.send(p, "<red>No placed crate found within 5 blocks.");
                        return Command.SINGLE_SUCCESS;
                    }
                    plugin.registry().removePlacedCrate(nearest.id);
                    plugin.renderer().removePlacedPermanently(nearest.id);
                    plugin.dataStore().savePlacedCratesAsync(plugin.registry());
                    Messages.send(p, "<green>Removed placed crate <yellow>" + nearest.crateId + "<green>.");
                    return Command.SINGLE_SUCCESS;
                }))
                .then(Commands.literal("givekey")
                        .executes(CommandFallbacks.usage("<red>Usage: <yellow>/crates admin givekey <player> <crate> [amount] [physical|virtual]"))
                        .then(Commands.argument("player", StringArgumentType.word())
                                .suggests((ctx, b) -> TabComplete.suggest(b,
                                        Bukkit.getOnlinePlayers().stream().map(Player::getName).toList()))
                                .executes(CommandFallbacks.usage("<red>Usage: <yellow>/crates admin givekey <player> <crate> [amount] [physical|virtual]"))
                                .then(Commands.argument("crate", StringArgumentType.word())
                                        .suggests((ctx, b) -> TabComplete.suggest(b,
                                                plugin.registry().getCrates().stream().map(c -> c.id).toList()))
                                        .executes(ctx -> giveKey(plugin, ctx.getSource().getSender(),
                                                StringArgumentType.getString(ctx, "player"),
                                                StringArgumentType.getString(ctx, "crate"), 1, "physical"))
                                        .then(Commands.argument("amount", IntegerArgumentType.integer(1, 640))
                                                .executes(ctx -> giveKey(plugin, ctx.getSource().getSender(),
                                                        StringArgumentType.getString(ctx, "player"),
                                                        StringArgumentType.getString(ctx, "crate"),
                                                        IntegerArgumentType.getInteger(ctx, "amount"), "physical"))
                                                .then(Commands.argument("type", StringArgumentType.word())
                                                        .suggests((ctx, b) -> TabComplete.suggest(b, List.of("physical", "virtual")))
                                                        .executes(ctx -> giveKey(plugin, ctx.getSource().getSender(),
                                                                StringArgumentType.getString(ctx, "player"),
                                                                StringArgumentType.getString(ctx, "crate"),
                                                                IntegerArgumentType.getInteger(ctx, "amount"),
                                                                StringArgumentType.getString(ctx, "type"))))))))
                .then(Commands.literal("open")
                        .executes(CommandFallbacks.usage("<red>Usage: <yellow>/crates admin open <player> <crate>"))
                        .then(Commands.argument("player", StringArgumentType.word())
                                .suggests((ctx, b) -> TabComplete.suggest(b,
                                        Bukkit.getOnlinePlayers().stream().map(Player::getName).toList()))
                                .then(Commands.argument("crate", StringArgumentType.word())
                                        .suggests((ctx, b) -> TabComplete.suggest(b,
                                                plugin.registry().getCrates().stream().map(c -> c.id).toList()))
                                        .executes(ctx -> {
                                            CommandSender s = ctx.getSource().getSender();
                                            Player target = Bukkit.getPlayerExact(StringArgumentType.getString(ctx, "player"));
                                            if (target == null) {
                                                Messages.send(s, "<red>Player not found.");
                                                return Command.SINGLE_SUCCESS;
                                            }
                                            CrateDefinition c = plugin.registry().getCrate(StringArgumentType.getString(ctx, "crate")).orElse(null);
                                            if (c == null) {
                                                Messages.send(s, "<red>Crate not found.");
                                                return Command.SINGLE_SUCCESS;
                                            }
                                            plugin.openingService().tryOpenCrate(target, c, null, true);
                                            Messages.send(s, "<green>Forced opening <yellow>" + c.id + "<green> for <white>" + target.getName());
                                            return Command.SINGLE_SUCCESS;
                                        }))))
                .then(Commands.literal("resetpresets").executes(ctx -> {
                    String summary = plugin.dataStore().resetBuiltInPresets(plugin.registry());
                    plugin.renderer().spawnAllLoadedChunks();
                    Messages.send(ctx.getSource().getSender(),
                            "<green>Reset built-in presets (<yellow>" + summary + "<green>). Custom user entries were preserved.");
                    return Command.SINGLE_SUCCESS;
                }))
                .then(Commands.literal("reload").executes(ctx -> {
                    plugin.reloadAll();
                    Messages.send(ctx.getSource().getSender(), "<green>Reloaded MopoCrates!");
                    return Command.SINGLE_SUCCESS;
                }))
                .then(CommandFallbacks.invalidSubcommand(MopoCratesCommands::sendAdminHelp));
    }

    private static int giveKey(MopoCratesPlugin plugin, CommandSender sender, String playerName, String crateId, int amount, String type) {
        Player target = Bukkit.getPlayerExact(playerName);
        if (target == null) {
            Messages.send(sender, "<red>Player not found: <yellow>" + playerName);
            return Command.SINGLE_SUCCESS;
        }
        CrateDefinition crate = plugin.registry().getCrate(crateId).orElse(null);
        if (crate == null) {
            Messages.send(sender, "<red>Crate not found: <yellow>" + crateId);
            return Command.SINGLE_SUCCESS;
        }
        if ("virtual".equalsIgnoreCase(type)) {
            plugin.keyStorage().addKeys(target.getUniqueId(), crate.id, amount);
            Messages.send(sender, "<green>Gave <yellow>" + amount + "x <green>virtual <aqua>" + crate.id + " <green>key(s) to <white>" + target.getName());
            Messages.send(target, "<green>You received <yellow>" + amount + "x <green>virtual " + crate.keyDisplayName + "<green>!");
        } else {
            target.getInventory().addItem(plugin.openingService().createPhysicalKey(crate, amount));
            Messages.send(sender, "<green>Gave <yellow>" + amount + "x <green>physical <aqua>" + crate.id + " <green>key(s) to <white>" + target.getName());
            Messages.send(target, "<green>You received <yellow>" + amount + "x " + crate.keyDisplayName + "<green>!");
        }
        return Command.SINGLE_SUCCESS;
    }

    private static void showKeys(MopoCratesPlugin plugin, CommandSender viewer, Player target) {
        Map<String, Integer> keys = plugin.keyStorage().getAllKeys(target.getUniqueId());
        Messages.send(viewer, "<gold><bold>Virtual Crate Keys <dark_gray>(" + target.getName() + "):");
        if (keys.isEmpty()) {
            Messages.send(viewer, "<gray>None.");
            return;
        }
        for (Map.Entry<String, Integer> e : keys.entrySet()) {
            Messages.send(viewer, "<dark_gray>- <yellow>" + e.getKey() + "<gray>: <green>" + e.getValue());
        }
    }

    private static void sendHelp(CommandSender s) {
        Messages.send(s, "<gold><bold>MopoCrates Commands:");
        Messages.send(s, "<yellow>/crates keys <gray>- View your virtual crate keys");
        Messages.send(s, "<yellow>/crates preview <crate> <gray>- Preview crate rewards");
        if (s.hasPermission("mopocrates.admin")) {
            sendAdminHelp(s);
        }
    }

    private static void sendAdminHelp(CommandSender s) {
        Messages.send(s, "<yellow>/crates admin gui|list|create|edit|delete|info|place|remove|givekey|open|resetpresets|reload");
    }
}
