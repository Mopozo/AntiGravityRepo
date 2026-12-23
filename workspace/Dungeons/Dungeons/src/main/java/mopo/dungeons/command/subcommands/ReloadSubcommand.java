package mopo.dungeons.command.subcommands;

import agent.agentLib.messages.Messages;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import mopo.dungeons.DungeonsPlugin;
import mopo.dungeons.command.DungeonSubcommand;

/**
 * {@code /dungeons reload} - reloads configuration and all registered modules.
 */
public final class ReloadSubcommand implements DungeonSubcommand {
    @Override
    public String name() {
        return "reload";
    }

    @Override
    public String permission() {
        return "dungeons.admin";
    }

    @Override
    public String usage() {
        return "/dungeons reload <dark_gray>Reload config and modules</dark_gray>";
    }

    @Override
    public LiteralArgumentBuilder<CommandSourceStack> build(DungeonsPlugin plugin) {
        return Commands.literal("reload")
            .requires(src -> src.getSender().hasPermission(permission()))
            .executes(ctx -> {
                plugin.reloadPlugin();
                Messages.send(ctx.getSource().getSender(), plugin.getDungeonConfig().format(
                    "<green>Reloaded configuration and " + plugin.getModuleRegistry().size() + " module(s).</green>"
                ));
                return Command.SINGLE_SUCCESS;
            });
    }
}
