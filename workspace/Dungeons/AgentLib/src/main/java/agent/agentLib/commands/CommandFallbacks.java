package agent.agentLib.commands;

import agent.agentLib.messages.Messages;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.function.Consumer;

public final class CommandFallbacks {

    private CommandFallbacks() {}

    public static Command<CommandSourceStack> usage(String usageMessage) {
        return ctx -> {
            Messages.send(ctx.getSource().getSender(), "<red>Usage: <yellow>" + usageMessage);
            return Command.SINGLE_SUCCESS;
        };
    }

    public static Command<CommandSourceStack> help(Consumer<CommandSender> helpSender) {
        return ctx -> {
            helpSender.accept(ctx.getSource().getSender());
            return Command.SINGLE_SUCCESS;
        };
    }

    public static RequiredArgumentBuilder<CommandSourceStack, String> invalidSubcommand(Consumer<CommandSender> fallback) {
        return Commands.argument("invalid", StringArgumentType.greedyString())
                .suggests((ctx, builder) -> builder.buildFuture())
                .executes(ctx -> {
                    fallback.accept(ctx.getSource().getSender());
                    return Command.SINGLE_SUCCESS;
                });
    }

    public static Player requirePlayer(CommandSourceStack source) {
        if (source.getSender() instanceof Player player) {
            return player;
        }
        Messages.send(source.getSender(), "<red>This command can only be used by players.");
        return null;
    }
}
