package mopo.dungeons.command.subcommands;

import agent.agentLib.messages.Messages;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import mopo.dungeons.DungeonsPlugin;
import mopo.dungeons.command.DungeonSubcommand;

import java.util.List;

/**
 * {@code /dungeons status} - shows plugin version, loaded modules, and active player profile count.
 */
public final class StatusSubcommand implements DungeonSubcommand {
    @Override
    public String name() {
        return "status";
    }

    @Override
    public String permission() {
        return "dungeons.use";
    }

    @Override
    public String usage() {
        return "/dungeons status <dark_gray>Show plugin & module status</dark_gray>";
    }

    @Override
    public LiteralArgumentBuilder<CommandSourceStack> build(DungeonsPlugin plugin) {
        return Commands.literal("status")
            .requires(src -> src.getSender().hasPermission(permission()))
            .executes(ctx -> {
                List<String> moduleIds = plugin.getModuleRegistry().ids();
                String moduleList = moduleIds.isEmpty() ? "none" : String.join(", ", moduleIds);
                int profiles = plugin.getPlayerDataManager().activeCount();
                Messages.send(ctx.getSource().getSender(), plugin.getDungeonConfig().format(
                    "<green>v" + plugin.getPluginMeta().getVersion()
                        + "</green> <gray>|</gray> Modules (" + moduleIds.size() + "): <aqua>" + moduleList
                        + "</aqua> <gray>|</gray> Profiles: <yellow>" + profiles + "</yellow>"
                ));
                return Command.SINGLE_SUCCESS;
            });
    }
}
