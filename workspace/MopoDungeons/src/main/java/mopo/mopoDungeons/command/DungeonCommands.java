package mopo.mopoDungeons.command;

import agent.agentLib.commands.CommandFallbacks;
import agent.agentLib.messages.Messages;
import agent.agentLib.tabComplete.TabComplete;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import mopo.mopoDungeons.MopoDungeons;
import mopo.mopoDungeons.gui.DungeonSelectorGui;
import mopo.mopoDungeons.gui.MasterDungeonAdminGui;
import mopo.mopoDungeons.gui.SchematicBrowserGui;
import mopo.mopoDungeons.instance.DungeonRun;
import mopo.mopoDungeons.model.DungeonDefinition;
import mopo.mopoDungeons.model.FloorDefinition;
import mopo.mopoDungeons.party.Party;
import mopo.mopoDungeons.structure.StructureRepository;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class DungeonCommands {

    private DungeonCommands() {}

    public static LiteralArgumentBuilder<CommandSourceStack> build(MopoDungeons plugin) {
        return Commands.literal("mopodungeons")
                .executes(ctx -> {
                    Player p = CommandFallbacks.requirePlayer(ctx.getSource());
                    if (p == null) return 0;
                    new DungeonSelectorGui(plugin).open(p);
                    return 1;
                })
                .then(Commands.literal("play").executes(ctx -> {
                    Player p = CommandFallbacks.requirePlayer(ctx.getSource());
                    if (p == null) return 0;
                    new DungeonSelectorGui(plugin).open(p);
                    return 1;
                }))
                .then(Commands.literal("leave").executes(ctx -> {
                    Player p = CommandFallbacks.requirePlayer(ctx.getSource());
                    if (p == null) return 0;
                    if (plugin.getRunManager().getRun(p) == null) {
                        Messages.send(p, "<red>You are not currently inside a dungeon run.");
                        return 0;
                    }
                    plugin.getRunManager().leaveRun(p);
                    return 1;
                }))
                .then(Commands.literal("start")
                        .executes(CommandFallbacks.usage("<gold>Usage: /md start <dungeon> [floor]"))
                        .then(Commands.argument("dungeon", StringArgumentType.word())
                                .suggests((ctx, b) -> TabComplete.suggest(b, plugin.getStorage().getDungeonsMap().keySet()))
                                .executes(ctx -> startRun(plugin, ctx.getSource(), StringArgumentType.getString(ctx, "dungeon"), null))
                                .then(Commands.argument("floor", StringArgumentType.word())
                                        .suggests((ctx, b) -> {
                                            DungeonDefinition d = plugin.getStorage().getDungeon(StringArgumentType.getString(ctx, "dungeon"));
                                            return TabComplete.suggest(b, d != null ? d.getFloors().keySet() : List.of());
                                        })
                                        .executes(ctx -> startRun(plugin, ctx.getSource(),
                                                StringArgumentType.getString(ctx, "dungeon"),
                                                StringArgumentType.getString(ctx, "floor"))))))
                .then(buildParty(plugin))
                .then(buildAdmin(plugin, "admin"))
                .then(Commands.literal("editor")
                        .requires(src -> src.getSender().hasPermission("mopodungeons.admin"))
                        .executes(ctx -> {
                            Player p = CommandFallbacks.requirePlayer(ctx.getSource());
                            if (p == null) return 0;
                            new MasterDungeonAdminGui(plugin).open(p);
                            return 1;
                        }))
                .then(StructureCommands.build(plugin, "structure"));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildParty(MopoDungeons plugin) {
        return Commands.literal("party")
                .executes(CommandFallbacks.usage("<gold>Usage: /md party <create|invite|accept|leave|kick|disband|info>"))
                .then(Commands.literal("create").executes(ctx -> {
                    Player p = CommandFallbacks.requirePlayer(ctx.getSource());
                    if (p == null) return 0;
                    plugin.getPartyManager().createParty(p);
                    Messages.send(p, "<green>Party created! Invite friends with <white>/md party invite <player><green>.");
                    return 1;
                }))
                .then(Commands.literal("invite")
                        .then(Commands.argument("player", StringArgumentType.word())
                                .suggests((ctx, b) -> TabComplete.suggest(b, Bukkit.getOnlinePlayers().stream().map(Player::getName).toList()))
                                .executes(ctx -> {
                                    Player p = CommandFallbacks.requirePlayer(ctx.getSource());
                                    if (p == null) return 0;
                                    Player target = Bukkit.getPlayerExact(StringArgumentType.getString(ctx, "player"));
                                    if (target == null) {
                                        Messages.send(p, "<red>Player not found.");
                                        return 0;
                                    }
                                    if (plugin.getPartyManager().invite(p, target)) {
                                        Messages.send(p, "<green>Invited <white>" + target.getName() + " <green>to your party.");
                                        Messages.send(target, "<gold>" + p.getName() + " <gray>invited you to a dungeon party! Run <white>/md party accept " + p.getName());
                                        return 1;
                                    }
                                    Messages.send(p, "<red>Could not invite that player.");
                                    return 0;
                                })))
                .then(Commands.literal("accept")
                        .then(Commands.argument("player", StringArgumentType.word())
                                .suggests((ctx, b) -> TabComplete.suggest(b, Bukkit.getOnlinePlayers().stream().map(Player::getName).toList()))
                                .executes(ctx -> {
                                    Player p = CommandFallbacks.requirePlayer(ctx.getSource());
                                    if (p == null) return 0;
                                    Player inviter = Bukkit.getPlayerExact(StringArgumentType.getString(ctx, "player"));
                                    if (inviter == null || !plugin.getPartyManager().acceptInvite(p, inviter)) {
                                        Messages.send(p, "<red>No valid invite from that player.");
                                        return 0;
                                    }
                                    return 1;
                                })))
                .then(Commands.literal("leave").executes(ctx -> {
                    Player p = CommandFallbacks.requirePlayer(ctx.getSource());
                    if (p == null) return 0;
                    plugin.getPartyManager().leaveParty(p.getUniqueId());
                    Messages.send(p, "<yellow>You left your party.");
                    return 1;
                }))
                .then(Commands.literal("kick")
                        .then(Commands.argument("player", StringArgumentType.word())
                                .executes(ctx -> {
                                    Player p = CommandFallbacks.requirePlayer(ctx.getSource());
                                    if (p == null) return 0;
                                    Player target = Bukkit.getPlayerExact(StringArgumentType.getString(ctx, "player"));
                                    if (target == null || !plugin.getPartyManager().kick(p, target.getUniqueId())) {
                                        Messages.send(p, "<red>Could not kick that player.");
                                        return 0;
                                    }
                                    return 1;
                                })))
                .then(Commands.literal("disband").executes(ctx -> {
                    Player p = CommandFallbacks.requirePlayer(ctx.getSource());
                    if (p == null) return 0;
                    if (!plugin.getPartyManager().disband(p)) {
                        Messages.send(p, "<red>You are not the leader of a party.");
                        return 0;
                    }
                    return 1;
                }))
                .then(Commands.literal("info").executes(ctx -> {
                    Player p = CommandFallbacks.requirePlayer(ctx.getSource());
                    if (p == null) return 0;
                    Party party = plugin.getPartyManager().getParty(p.getUniqueId());
                    if (party == null) {
                        Messages.send(p, "<gray>You are not in a party.");
                        return 1;
                    }
                    List<String> names = new ArrayList<>();
                    for (UUID id : party.getMembers()) {
                        Player mp = Bukkit.getPlayer(id);
                        String nm = mp != null ? mp.getName() : id.toString().substring(0, 8);
                        names.add(party.isLeader(id) ? "<gold>★" + nm : "<white>" + nm);
                    }
                    Messages.send(p, "<gold>Party (" + party.size() + "): " + String.join("<gray>, ", names));
                    return 1;
                }));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildAdmin(MopoDungeons plugin, String name) {
        return Commands.literal(name)
                .requires(src -> src.getSender().hasPermission("mopodungeons.admin"))
                .executes(ctx -> {
                    Player p = CommandFallbacks.requirePlayer(ctx.getSource());
                    if (p == null) return 0;
                    new MasterDungeonAdminGui(plugin).open(p);
                    return 1;
                })
                .then(Commands.literal("reload").executes(ctx -> {
                    plugin.reloadAll();
                    Messages.send(ctx.getSource().getSender(), "<green>MopoDungeons reloaded.");
                    return 1;
                }))
                .then(Commands.literal("schematics").executes(ctx -> {
                    Player p = CommandFallbacks.requirePlayer(ctx.getSource());
                    if (p == null) return 0;
                    new SchematicBrowserGui(plugin, null, null).open(p);
                    return 1;
                }))
                .then(Commands.literal("create")
                        .then(Commands.argument("id", StringArgumentType.word())
                                .executes(ctx -> {
                                    String id = StructureRepository.sanitizeName(StringArgumentType.getString(ctx, "id"));
                                    if (id.isEmpty() || plugin.getStorage().getDungeon(id) != null) {
                                        Messages.send(ctx.getSource().getSender(), "<red>Invalid or duplicate dungeon ID.");
                                        return 0;
                                    }
                                    DungeonDefinition d = new DungeonDefinition(id, "<gold>" + id);
                                    plugin.getStorage().getDungeonsMap().put(id, d);
                                    plugin.getStorage().saveDungeon(d, false);
                                    Messages.send(ctx.getSource().getSender(), "<green>Created dungeon <white>" + id + "<green>.");
                                    return 1;
                                })))
                .then(Commands.literal("delete")
                        .then(Commands.argument("id", StringArgumentType.word())
                                .suggests((ctx, b) -> TabComplete.suggest(b, plugin.getStorage().getDungeonsMap().keySet()))
                                .executes(ctx -> {
                                    String id = StringArgumentType.getString(ctx, "id");
                                    boolean ok = plugin.getStorage().deleteDungeon(id);
                                    Messages.send(ctx.getSource().getSender(), ok
                                            ? "<green>Deleted dungeon <white>" + id + "<green>."
                                            : "<red>Dungeon not found: " + id);
                                    return ok ? 1 : 0;
                                })))
                .then(Commands.literal("stopall").executes(ctx -> {
                    int count = plugin.getRunManager().getActiveRuns().size();
                    for (DungeonRun run : new ArrayList<>(plugin.getRunManager().getActiveRuns())) {
                        plugin.getRunManager().endRun(run, true);
                    }
                    Messages.send(ctx.getSource().getSender(), "<yellow>Stopped " + count + " active run(s).");
                    return 1;
                }));
    }

    private static int startRun(MopoDungeons plugin, CommandSourceStack src, String dungeonId, String floorId) {
        Player p = CommandFallbacks.requirePlayer(src);
        if (p == null) return 0;
        DungeonDefinition dungeon = plugin.getStorage().getDungeon(dungeonId);
        if (dungeon == null) {
            Messages.send(p, "<red>Dungeon not found: " + dungeonId);
            return 0;
        }
        FloorDefinition floor = floorId != null ? dungeon.getFloor(floorId) : dungeon.getFirstFloor();
        if (floor == null) {
            Messages.send(p, "<red>Floor not found.");
            return 0;
        }
        return plugin.getRunManager().startRun(p, dungeon, floor) ? 1 : 0;
    }
}
