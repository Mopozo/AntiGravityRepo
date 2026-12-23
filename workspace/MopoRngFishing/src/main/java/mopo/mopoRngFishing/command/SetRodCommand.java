package mopo.mopoRngFishing.command;

import agent.agentLib.commands.CommandFallbacks;
import agent.agentLib.messages.Messages;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.tree.LiteralCommandNode;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.command.brigadier.argument.ArgumentTypes;
import io.papermc.paper.command.brigadier.argument.resolvers.selector.PlayerSelectorArgumentResolver;
import mopo.mopoRngFishing.MopoRngFishing;
import org.bukkit.Sound;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

public final class SetRodCommand {

    private SetRodCommand() {}

    public static LiteralCommandNode<CommandSourceStack> build(MopoRngFishing plugin) {
        return Commands.literal("setrod")
                .requires(src -> src.getSender().hasPermission("moporngfishing.admin.setrod")
                        || src.getSender().hasPermission("moporngfishing.admin"))
                .executes(ctx -> {
                    Player player = CommandFallbacks.requirePlayer(ctx.getSource());
                    if (player == null) {
                        return Command.SINGLE_SUCCESS;
                    }
                    convertHeldRod(plugin, player, null);
                    return Command.SINGLE_SUCCESS;
                })
                .then(Commands.literal("help")
                        .executes(CommandFallbacks.help(SetRodCommand::sendUsage)))
                .then(Commands.literal("give")
                        .executes(CommandFallbacks.usage("/setrod give <player> [customName]"))
                        .then(Commands.argument("target", ArgumentTypes.player())
                                .executes(ctx -> {
                                    Player target = ctx.getArgument("target", PlayerSelectorArgumentResolver.class)
                                            .resolve(ctx.getSource()).getFirst();
                                    givePluginRod(plugin, ctx.getSource().getSender(), target, null);
                                    return Command.SINGLE_SUCCESS;
                                })
                                .then(Commands.argument("customName", StringArgumentType.greedyString())
                                        .executes(ctx -> {
                                            Player target = ctx.getArgument("target", PlayerSelectorArgumentResolver.class)
                                                    .resolve(ctx.getSource()).getFirst();
                                            String name = StringArgumentType.getString(ctx, "customName");
                                            givePluginRod(plugin, ctx.getSource().getSender(), target, name);
                                            return Command.SINGLE_SUCCESS;
                                        }))))
                .then(Commands.argument("customName", StringArgumentType.greedyString())
                        .executes(ctx -> {
                            Player player = CommandFallbacks.requirePlayer(ctx.getSource());
                            if (player == null) {
                                return Command.SINGLE_SUCCESS;
                            }
                            String name = StringArgumentType.getString(ctx, "customName");
                            convertHeldRod(plugin, player, name);
                            return Command.SINGLE_SUCCESS;
                        }))
                .build();
    }

    public static void convertHeldRod(MopoRngFishing plugin, Player player, String customName) {
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (!plugin.getRodSkillManager().makePluginRod(hand, customName)) {
            Messages.send(player, "<red>You must hold a fishing rod in your main hand.");
            sendUsage(player);
            return;
        }
        Messages.send(player, "<green>Converted your held fishing rod into a <aqua>MopoRngFishing Rod<green>!");
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.4f);
    }

    public static void givePluginRod(MopoRngFishing plugin, CommandSender sender, Player target, String customName) {
        ItemStack rod = plugin.getRodSkillManager().createPluginRod(customName);
        var leftover = target.getInventory().addItem(rod);
        for (ItemStack drop : leftover.values()) {
            target.getWorld().dropItemNaturally(target.getLocation(), drop);
        }
        Messages.send(sender, "<green>Gave a <aqua>MopoRngFishing Rod<green> to <white>" + target.getName() + "<green>.");
        Messages.send(target, "<green>You received a <aqua>MopoRngFishing Rod<green>!");
    }

    public static void sendUsage(CommandSender sender) {
        Messages.send(sender, "<aqua><bold>=== /setrod Usage ===</bold></aqua>");
        Messages.send(sender, "<yellow>/setrod [customName] <dark_gray>- <gray>Convert held fishing rod into the plugin rod");
        Messages.send(sender, "<yellow>/setrod give <player> [customName] <dark_gray>- <gray>Give a new plugin rod to a player");
    }
}
