package mopo.dungeons.command;

import agent.agentLib.commands.CommandFallbacks;
import agent.agentLib.messages.Messages;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import mopo.dungeons.DungeonsPlugin;
import org.bukkit.command.CommandSender;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Root Brigadier command hub for {@code /dungeons} (alias: {@code /dungeon}).
 */
public final class DungeonCommands {
    private final DungeonsPlugin plugin;
    private final Map<String, DungeonSubcommand> subcommands = new LinkedHashMap<>();

    public DungeonCommands(DungeonsPlugin plugin) {
        this.plugin = plugin;
    }

    public void registerSubcommand(DungeonSubcommand subcommand) {
        String key = subcommand.name().toLowerCase();
        if (subcommands.containsKey(key)) {
            throw new IllegalArgumentException("DungeonSubcommand already registered: " + key);
        }
        subcommands.put(key, subcommand);
    }

    public Collection<DungeonSubcommand> all() {
        return Collections.unmodifiableCollection(subcommands.values());
    }

    public void register(Commands registrar) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("dungeons")
            .requires(src -> src.getSender().hasPermission("dungeons.use"))
            .executes(ctx -> {
                sendHelp(ctx.getSource().getSender());
                return Command.SINGLE_SUCCESS;
            })
            .then(Commands.literal("help")
                .executes(ctx -> {
                    sendHelp(ctx.getSource().getSender());
                    return Command.SINGLE_SUCCESS;
                })
            );

        for (DungeonSubcommand subcommand : subcommands.values()) {
            root.then(subcommand.build(plugin));
        }

        root.then(CommandFallbacks.invalidSubcommand(sender ->
            Messages.send(sender, plugin.getDungeonConfig().format(
                "<red>Unknown subcommand. Use <yellow>/dungeons help</yellow>."
            ))
        ));

        registrar.register(root.build(), "Dungeons main command", List.of("dungeon"));
    }

    public void sendHelp(CommandSender sender) {
        String prefix = plugin.getDungeonConfig().getPrefix();
        Messages.send(sender, prefix + "<gold>Commands:</gold>");
        Messages.send(sender, "<gray> - </gray><yellow>/dungeons help</yellow> <dark_gray>Show this help menu</dark_gray>");
        for (DungeonSubcommand subcommand : subcommands.values()) {
            String perm = subcommand.permission();
            if (perm != null && !perm.isBlank() && !sender.hasPermission(perm)) {
                continue;
            }
            Messages.send(sender, "<gray> - </gray><yellow>" + subcommand.usage() + "</yellow>");
        }
    }
}
