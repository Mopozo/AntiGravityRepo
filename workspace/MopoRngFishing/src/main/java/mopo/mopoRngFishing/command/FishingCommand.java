package mopo.mopoRngFishing.command;

import agent.agentLib.commands.CommandFallbacks;
import agent.agentLib.messages.Messages;
import agent.agentLib.tabComplete.TabComplete;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.tree.LiteralCommandNode;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.command.brigadier.argument.ArgumentTypes;
import io.papermc.paper.command.brigadier.argument.resolvers.selector.PlayerSelectorArgumentResolver;
import mopo.mopoRngFishing.MopoRngFishing;
import mopo.mopoRngFishing.gui.FishingHubGui;
import mopo.mopoRngFishing.gui.LootPoolEditorGui;
import mopo.mopoRngFishing.gui.LootPoolViewGui;
import mopo.mopoRngFishing.gui.RebirthGui;
import mopo.mopoRngFishing.gui.RingsGui;
import mopo.mopoRngFishing.gui.SkillTreeGui;
import mopo.mopoRngFishing.manager.LootPoolManager;
import mopo.mopoRngFishing.model.EffectiveStats;
import mopo.mopoRngFishing.model.FishingDrop;
import mopo.mopoRngFishing.model.Mutation;
import mopo.mopoRngFishing.model.PlayerData;
import mopo.mopoRngFishing.model.StatType;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class FishingCommand {

    private FishingCommand() {}

    public static LiteralCommandNode<CommandSourceStack> build(MopoRngFishing plugin) {
        return Commands.literal("fishing")
                .requires(src -> src.getSender().hasPermission("moporngfishing.use"))
                .executes(ctx -> {
                    if (ctx.getSource().getSender() instanceof Player player) {
                        new FishingHubGui(plugin).open(player);
                    } else {
                        sendPlayerHelp(ctx.getSource().getSender());
                    }
                    return Command.SINGLE_SUCCESS;
                })
                .then(Commands.literal("help")
                        .executes(CommandFallbacks.help(FishingCommand::sendPlayerHelp)))
                .then(Commands.literal("stats")
                        .executes(ctx -> {
                            Player player = CommandFallbacks.requirePlayer(ctx.getSource());
                            if (player != null) {
                                sendStats(plugin, player, player);
                            }
                            return Command.SINGLE_SUCCESS;
                        })
                        .then(Commands.argument("target", ArgumentTypes.player())
                                .executes(ctx -> {
                                    Player target = ctx.getArgument("target", PlayerSelectorArgumentResolver.class).resolve(ctx.getSource()).getFirst();
                                    sendStats(plugin, ctx.getSource().getSender(), target);
                                    return Command.SINGLE_SUCCESS;
                                })))
                .then(Commands.literal("skills")
                        .requires(src -> src.getSender().hasPermission("moporngfishing.skills"))
                        .executes(ctx -> {
                            Player player = CommandFallbacks.requirePlayer(ctx.getSource());
                            if (player != null) {
                                new SkillTreeGui(plugin).open(player);
                            }
                            return Command.SINGLE_SUCCESS;
                        })
                        .then(CommandFallbacks.invalidSubcommand(s -> Messages.send(s, "<red>Usage: <yellow>/fishing skills"))))
                .then(Commands.literal("rings")
                        .requires(src -> src.getSender().hasPermission("moporngfishing.rings"))
                        .executes(ctx -> {
                            Player player = CommandFallbacks.requirePlayer(ctx.getSource());
                            if (player != null) {
                                new RingsGui(plugin, player.getUniqueId(), player.getName()).open(player);
                            }
                            return Command.SINGLE_SUCCESS;
                        })
                        .then(CommandFallbacks.invalidSubcommand(s -> Messages.send(s, "<red>Usage: <yellow>/fishing rings"))))
                .then(Commands.literal("rebirth")
                        .requires(src -> src.getSender().hasPermission("moporngfishing.rebirth"))
                        .executes(ctx -> {
                            Player player = CommandFallbacks.requirePlayer(ctx.getSource());
                            if (player != null) {
                                new RebirthGui(plugin).open(player);
                            }
                            return Command.SINGLE_SUCCESS;
                        })
                        .then(Commands.literal("confirm")
                                .executes(ctx -> {
                                    Player player = CommandFallbacks.requirePlayer(ctx.getSource());
                                    if (player != null) {
                                        plugin.getRebirthManager().tryRebirth(player);
                                    }
                                    return Command.SINGLE_SUCCESS;
                                }))
                        .then(CommandFallbacks.invalidSubcommand(s -> Messages.send(s, "<red>Usage: <yellow>/fishing rebirth [confirm]"))))
                .then(Commands.literal("drops")
                        .executes(ctx -> {
                            Player player = CommandFallbacks.requirePlayer(ctx.getSource());
                            if (player != null) {
                                new LootPoolViewGui(plugin).open(player);
                            }
                            return Command.SINGLE_SUCCESS;
                        })
                        .then(CommandFallbacks.invalidSubcommand(s -> Messages.send(s, "<red>Usage: <yellow>/fishing drops"))))
                .then(Commands.literal("sell")
                        .requires(src -> src.getSender().hasPermission("moporngfishing.sell"))
                        .executes(ctx -> {
                            Player player = CommandFallbacks.requirePlayer(ctx.getSource());
                            if (player != null) {
                                plugin.getEconomyManager().sellAll(player);
                            }
                            return Command.SINGLE_SUCCESS;
                        })
                        .then(Commands.literal("hand").executes(ctx -> {
                            Player player = CommandFallbacks.requirePlayer(ctx.getSource());
                            if (player != null) {
                                plugin.getEconomyManager().sellHand(player);
                            }
                            return Command.SINGLE_SUCCESS;
                        }))
                        .then(Commands.literal("all").executes(ctx -> {
                            Player player = CommandFallbacks.requirePlayer(ctx.getSource());
                            if (player != null) {
                                plugin.getEconomyManager().sellAll(player);
                            }
                            return Command.SINGLE_SUCCESS;
                        }))
                        .then(CommandFallbacks.invalidSubcommand(s -> Messages.send(s, "<red>Usage: <yellow>/fishing sell [hand|all]"))))
                .then(buildAdminLiteral(plugin))
                .then(CommandFallbacks.invalidSubcommand(FishingCommand::sendPlayerHelp))
                .build();
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildAdminLiteral(MopoRngFishing plugin) {
        List<String> statKeys = Arrays.stream(StatType.values()).map(StatType::getKey).toList();

        return Commands.literal("admin")
                .requires(src -> src.getSender().hasPermission("moporngfishing.admin"))
                .executes(CommandFallbacks.help(FishingCommand::sendAdminHelp))
                .then(Commands.literal("help").executes(CommandFallbacks.help(FishingCommand::sendAdminHelp)))
                .then(Commands.literal("reload").executes(ctx -> {
                    plugin.reloadAll();
                    Messages.send(ctx.getSource().getSender(), "<green>MopoRngFishing reloaded successfully!");
                    return Command.SINGLE_SUCCESS;
                }))
                .then(Commands.literal("pool")
                        .executes(ctx -> {
                            Player player = CommandFallbacks.requirePlayer(ctx.getSource());
                            if (player != null) {
                                new LootPoolEditorGui(plugin).open(player);
                            }
                            return Command.SINGLE_SUCCESS;
                        })
                        .then(buildPoolAddLiteral(plugin, "add"))
                        .then(buildPoolAddLiteral(plugin, "create"))
                        .then(Commands.literal("remove")
                                .executes(CommandFallbacks.usage("/fishing admin pool remove <id>"))
                                .then(Commands.argument("id", StringArgumentType.word())
                                        .suggests((c, b) -> TabComplete.suggest(b, plugin.getLootPoolManager().getDropIds()))
                                        .executes(ctx -> {
                                            String id = StringArgumentType.getString(ctx, "id");
                                            if (plugin.getLootPoolManager().removeDrop(id)) {
                                                Messages.send(ctx.getSource().getSender(), "<green>Removed drop <white>" + id + "<green>.");
                                            } else {
                                                Messages.send(ctx.getSource().getSender(), "<red>Drop not found: <white>" + id);
                                            }
                                            return Command.SINGLE_SUCCESS;
                                        })))
                        .then(Commands.literal("setweight")
                                .executes(CommandFallbacks.usage("/fishing admin pool setweight <id> <weight>"))
                                .then(Commands.argument("id", StringArgumentType.word())
                                        .suggests((c, b) -> TabComplete.suggest(b, plugin.getLootPoolManager().getDropIds()))
                                        .executes(CommandFallbacks.usage("/fishing admin pool setweight <id> <weight>"))
                                        .then(Commands.argument("weight", DoubleArgumentType.doubleArg(0))
                                                .executes(ctx -> {
                                                    FishingDrop drop = plugin.getLootPoolManager().getDrop(StringArgumentType.getString(ctx, "id"));
                                                    if (drop == null) {
                                                        Messages.send(ctx.getSource().getSender(), "<red>Drop not found.");
                                                        return Command.SINGLE_SUCCESS;
                                                    }
                                                    drop.setWeight(DoubleArgumentType.getDouble(ctx, "weight"));
                                                    plugin.getLootPoolManager().updateDrop(drop);
                                                    Messages.send(ctx.getSource().getSender(), "<green>Updated weight of <white>" + drop.getId() + "<green> to <white>" + drop.getWeight());
                                                    return Command.SINGLE_SUCCESS;
                                                }))))
                        .then(Commands.literal("setsell")
                                .executes(CommandFallbacks.usage("/fishing admin pool setsell <id> <value>"))
                                .then(Commands.argument("id", StringArgumentType.word())
                                        .suggests((c, b) -> TabComplete.suggest(b, plugin.getLootPoolManager().getDropIds()))
                                        .executes(CommandFallbacks.usage("/fishing admin pool setsell <id> <value>"))
                                        .then(Commands.argument("value", DoubleArgumentType.doubleArg(0))
                                                .executes(ctx -> {
                                                    FishingDrop drop = plugin.getLootPoolManager().getDrop(StringArgumentType.getString(ctx, "id"));
                                                    if (drop == null) {
                                                        Messages.send(ctx.getSource().getSender(), "<red>Drop not found.");
                                                        return Command.SINGLE_SUCCESS;
                                                    }
                                                    drop.setSellValue(DoubleArgumentType.getDouble(ctx, "value"));
                                                    plugin.getLootPoolManager().updateDrop(drop);
                                                    Messages.send(ctx.getSource().getSender(), "<green>Updated sell value of <white>" + drop.getId() + "<green> to <gold>" + plugin.getEconomyManager().format(drop.getSellValue()));
                                                    return Command.SINGLE_SUCCESS;
                                                }))))
                        .then(Commands.literal("setexp")
                                .executes(CommandFallbacks.usage("/fishing admin pool setexp <id> <exp>"))
                                .then(Commands.argument("id", StringArgumentType.word())
                                        .suggests((c, b) -> TabComplete.suggest(b, plugin.getLootPoolManager().getDropIds()))
                                        .executes(CommandFallbacks.usage("/fishing admin pool setexp <id> <exp>"))
                                        .then(Commands.argument("exp", DoubleArgumentType.doubleArg(0))
                                                .executes(ctx -> {
                                                    FishingDrop drop = plugin.getLootPoolManager().getDrop(StringArgumentType.getString(ctx, "id"));
                                                    if (drop == null) {
                                                        Messages.send(ctx.getSource().getSender(), "<red>Drop not found.");
                                                        return Command.SINGLE_SUCCESS;
                                                    }
                                                    drop.setExpReward(DoubleArgumentType.getDouble(ctx, "exp"));
                                                    plugin.getLootPoolManager().updateDrop(drop);
                                                    Messages.send(ctx.getSource().getSender(), "<green>Updated EXP of <white>" + drop.getId() + "<green> to <light_purple>" + drop.getExpReward());
                                                    return Command.SINGLE_SUCCESS;
                                                }))))
                        .then(Commands.literal("setrarity")
                                .executes(CommandFallbacks.usage("/fishing admin pool setrarity <id> <rarity>"))
                                .then(Commands.argument("id", StringArgumentType.word())
                                        .suggests((c, b) -> TabComplete.suggest(b, plugin.getLootPoolManager().getDropIds()))
                                        .executes(CommandFallbacks.usage("/fishing admin pool setrarity <id> <rarity>"))
                                        .then(Commands.argument("rarity", StringArgumentType.word())
                                                .suggests((c, b) -> TabComplete.suggest(b, plugin.getRarityManager().getIds()))
                                                .executes(ctx -> {
                                                    FishingDrop drop = plugin.getLootPoolManager().getDrop(StringArgumentType.getString(ctx, "id"));
                                                    String rarityId = StringArgumentType.getString(ctx, "rarity");
                                                    if (drop == null || !plugin.getRarityManager().exists(rarityId)) {
                                                        Messages.send(ctx.getSource().getSender(), "<red>Drop or rarity not found.");
                                                        return Command.SINGLE_SUCCESS;
                                                    }
                                                    drop.setRarityId(rarityId);
                                                    plugin.getLootPoolManager().updateDrop(drop);
                                                    Messages.send(ctx.getSource().getSender(), "<green>Updated rarity of <white>" + drop.getId() + "<green> to " + plugin.getRarityManager().getRarity(rarityId).getDisplayName());
                                                    return Command.SINGLE_SUCCESS;
                                                }))))
                        .then(Commands.literal("setmutation")
                                .executes(CommandFallbacks.usage("/fishing admin pool setmutation <id> <mutation|random>"))
                                .then(Commands.argument("id", StringArgumentType.word())
                                        .suggests((c, b) -> TabComplete.suggest(b, plugin.getLootPoolManager().getDropIds()))
                                        .executes(CommandFallbacks.usage("/fishing admin pool setmutation <id> <mutation|random>"))
                                        .then(Commands.argument("mutation", StringArgumentType.word())
                                                .suggests((c, b) -> {
                                                    List<String> list = new ArrayList<>();
                                                    list.add("random");
                                                    list.addAll(plugin.getMutationManager().getIds());
                                                    return TabComplete.suggest(b, list);
                                                })
                                                .executes(ctx -> {
                                                    FishingDrop drop = plugin.getLootPoolManager().getDrop(StringArgumentType.getString(ctx, "id"));
                                                    String mutId = StringArgumentType.getString(ctx, "mutation");
                                                    if (drop == null) {
                                                        Messages.send(ctx.getSource().getSender(), "<red>Drop not found.");
                                                        return Command.SINGLE_SUCCESS;
                                                    }
                                                    if (!mutId.equalsIgnoreCase("random") && !plugin.getMutationManager().exists(mutId)) {
                                                        Messages.send(ctx.getSource().getSender(), "<red>Unknown mutation: <white>" + mutId + "<red>. Valid: <yellow>random, " + String.join(", ", plugin.getMutationManager().getIds()));
                                                        return Command.SINGLE_SUCCESS;
                                                    }
                                                    drop.setForcedMutationId(mutId.equalsIgnoreCase("random") ? null : mutId);
                                                    plugin.getLootPoolManager().updateDrop(drop);
                                                    Messages.send(ctx.getSource().getSender(), "<green>Updated mutation of <white>" + drop.getId() + "<green> to <aqua>" + mutId);
                                                    return Command.SINGLE_SUCCESS;
                                                }))))
                        .then(CommandFallbacks.invalidSubcommand(FishingCommand::sendPoolHelp)))
                .then(Commands.literal("player")
                        .executes(CommandFallbacks.usage("/fishing admin player <target> <stats|setstat|addstat|setlevel|setexp|addexp|setrebirth|setdropcount|reset|openrings>"))
                        .then(Commands.argument("target", ArgumentTypes.player())
                                .executes(CommandFallbacks.help(FishingCommand::sendPlayerAdminHelp))
                                .then(Commands.literal("stats").executes(ctx -> {
                                    Player target = ctx.getArgument("target", PlayerSelectorArgumentResolver.class).resolve(ctx.getSource()).getFirst();
                                    sendStats(plugin, ctx.getSource().getSender(), target);
                                    return Command.SINGLE_SUCCESS;
                                }))
                                .then(Commands.literal("setstat")
                                        .executes(CommandFallbacks.usage("/fishing admin player <target> setstat <stat> <value>"))
                                        .then(Commands.argument("stat", StringArgumentType.word())
                                                .suggests((c, b) -> TabComplete.suggest(b, statKeys))
                                                .executes(CommandFallbacks.usage("/fishing admin player <target> setstat <stat> <value>"))
                                                .then(Commands.argument("value", DoubleArgumentType.doubleArg())
                                                        .executes(ctx -> {
                                                            Player target = ctx.getArgument("target", PlayerSelectorArgumentResolver.class).resolve(ctx.getSource()).getFirst();
                                                            StatType stat = StatType.fromKey(StringArgumentType.getString(ctx, "stat"));
                                                            if (stat == null) {
                                                                Messages.send(ctx.getSource().getSender(), "<red>Unknown stat. Valid: <yellow>" + String.join(", ", statKeys));
                                                                return Command.SINGLE_SUCCESS;
                                                            }
                                                            double val = DoubleArgumentType.getDouble(ctx, "value");
                                                            PlayerData data = plugin.getPlayerDataManager().get(target);
                                                            data.setStat(stat, val);
                                                            plugin.getPlayerDataManager().save(data, true);
                                                            Messages.send(ctx.getSource().getSender(), "<green>Set " + target.getName() + "'s base " + stat.getDisplayName() + " to <white>" + val);
                                                            return Command.SINGLE_SUCCESS;
                                                        }))))
                                .then(Commands.literal("addstat")
                                        .executes(CommandFallbacks.usage("/fishing admin player <target> addstat <stat> <value>"))
                                        .then(Commands.argument("stat", StringArgumentType.word())
                                                .suggests((c, b) -> TabComplete.suggest(b, statKeys))
                                                .executes(CommandFallbacks.usage("/fishing admin player <target> addstat <stat> <value>"))
                                                .then(Commands.argument("value", DoubleArgumentType.doubleArg())
                                                        .executes(ctx -> {
                                                            Player target = ctx.getArgument("target", PlayerSelectorArgumentResolver.class).resolve(ctx.getSource()).getFirst();
                                                            StatType stat = StatType.fromKey(StringArgumentType.getString(ctx, "stat"));
                                                            if (stat == null) {
                                                                Messages.send(ctx.getSource().getSender(), "<red>Unknown stat. Valid: <yellow>" + String.join(", ", statKeys));
                                                                return Command.SINGLE_SUCCESS;
                                                            }
                                                            double delta = DoubleArgumentType.getDouble(ctx, "value");
                                                            PlayerData data = plugin.getPlayerDataManager().get(target);
                                                            data.addStat(stat, delta);
                                                            plugin.getPlayerDataManager().save(data, true);
                                                            Messages.send(ctx.getSource().getSender(), "<green>Added <white>" + delta + "<green> to " + target.getName() + "'s base " + stat.getDisplayName() + ".");
                                                            return Command.SINGLE_SUCCESS;
                                                        }))))
                                .then(Commands.literal("setlevel")
                                        .executes(CommandFallbacks.usage("/fishing admin player <target> setlevel <level>"))
                                        .then(Commands.argument("level", IntegerArgumentType.integer(1))
                                                .executes(ctx -> {
                                                    Player target = ctx.getArgument("target", PlayerSelectorArgumentResolver.class).resolve(ctx.getSource()).getFirst();
                                                    int lvl = IntegerArgumentType.getInteger(ctx, "level");
                                                    PlayerData data = plugin.getPlayerDataManager().get(target);
                                                    data.setLevel(lvl);
                                                    plugin.getPlayerDataManager().save(data, true);
                                                    Messages.send(ctx.getSource().getSender(), "<green>Set " + target.getName() + "'s level to <yellow>" + lvl);
                                                    return Command.SINGLE_SUCCESS;
                                                })))
                                .then(Commands.literal("setexp")
                                        .executes(CommandFallbacks.usage("/fishing admin player <target> setexp <exp>"))
                                        .then(Commands.argument("exp", DoubleArgumentType.doubleArg(0))
                                                .executes(ctx -> {
                                                    Player target = ctx.getArgument("target", PlayerSelectorArgumentResolver.class).resolve(ctx.getSource()).getFirst();
                                                    double exp = DoubleArgumentType.getDouble(ctx, "exp");
                                                    PlayerData data = plugin.getPlayerDataManager().get(target);
                                                    data.setExp(exp);
                                                    plugin.getPlayerDataManager().save(data, true);
                                                    Messages.send(ctx.getSource().getSender(), "<green>Set " + target.getName() + "'s EXP to <light_purple>" + exp);
                                                    return Command.SINGLE_SUCCESS;
                                                })))
                                .then(Commands.literal("addexp")
                                        .executes(CommandFallbacks.usage("/fishing admin player <target> addexp <exp>"))
                                        .then(Commands.argument("exp", DoubleArgumentType.doubleArg(0))
                                                .executes(ctx -> {
                                                    Player target = ctx.getArgument("target", PlayerSelectorArgumentResolver.class).resolve(ctx.getSource()).getFirst();
                                                    double exp = DoubleArgumentType.getDouble(ctx, "exp");
                                                    plugin.getPlayerDataManager().addExp(target, exp);
                                                    Messages.send(ctx.getSource().getSender(), "<green>Gave " + target.getName() + " <light_purple>" + exp + " EXP");
                                                    return Command.SINGLE_SUCCESS;
                                                })))
                                .then(Commands.literal("setrebirth")
                                        .executes(CommandFallbacks.usage("/fishing admin player <target> setrebirth <tier>"))
                                        .then(Commands.argument("tier", IntegerArgumentType.integer(0))
                                                .executes(ctx -> {
                                                    Player target = ctx.getArgument("target", PlayerSelectorArgumentResolver.class).resolve(ctx.getSource()).getFirst();
                                                    int tier = IntegerArgumentType.getInteger(ctx, "tier");
                                                    PlayerData data = plugin.getPlayerDataManager().get(target);
                                                    data.setRebirths(tier);
                                                    plugin.getPlayerDataManager().save(data, true);
                                                    Messages.send(ctx.getSource().getSender(), "<green>Set " + target.getName() + "'s rebirths to <gold>" + tier);
                                                    return Command.SINGLE_SUCCESS;
                                                })))
                                .then(Commands.literal("setdropcount")
                                        .executes(CommandFallbacks.usage("/fishing admin player <target> setdropcount <dropId> <count>"))
                                        .then(Commands.argument("dropId", StringArgumentType.word())
                                                .suggests((c, b) -> TabComplete.suggest(b, plugin.getLootPoolManager().getDropIds()))
                                                .executes(CommandFallbacks.usage("/fishing admin player <target> setdropcount <dropId> <count>"))
                                                .then(Commands.argument("count", IntegerArgumentType.integer(0))
                                                        .executes(ctx -> {
                                                            Player target = ctx.getArgument("target", PlayerSelectorArgumentResolver.class).resolve(ctx.getSource()).getFirst();
                                                            String dropId = StringArgumentType.getString(ctx, "dropId");
                                                            int count = IntegerArgumentType.getInteger(ctx, "count");
                                                            PlayerData data = plugin.getPlayerDataManager().get(target);
                                                            data.setDropCount(dropId, count);
                                                            plugin.getPlayerDataManager().save(data, true);
                                                            Messages.send(ctx.getSource().getSender(), "<green>Set " + target.getName() + "'s caught count for <white>" + dropId + "<green> to <white>" + count);
                                                            return Command.SINGLE_SUCCESS;
                                                        }))))
                                .then(Commands.literal("reset").executes(ctx -> {
                                    Player target = ctx.getArgument("target", PlayerSelectorArgumentResolver.class).resolve(ctx.getSource()).getFirst();
                                    PlayerData data = plugin.getPlayerDataManager().get(target);
                                    data.resetProgress();
                                    plugin.getPlayerDataManager().save(data, true);
                                    Messages.send(ctx.getSource().getSender(), "<yellow>Reset fishing data for " + target.getName() + ".");
                                    return Command.SINGLE_SUCCESS;
                                }))
                                .then(Commands.literal("openrings").executes(ctx -> {
                                    Player admin = CommandFallbacks.requirePlayer(ctx.getSource());
                                    if (admin == null) return Command.SINGLE_SUCCESS;
                                    Player target = ctx.getArgument("target", PlayerSelectorArgumentResolver.class).resolve(ctx.getSource()).getFirst();
                                    new RingsGui(plugin, target.getUniqueId(), target.getName()).open(admin);
                                    return Command.SINGLE_SUCCESS;
                                }))
                                .then(CommandFallbacks.invalidSubcommand(FishingCommand::sendPlayerAdminHelp))))
                .then(Commands.literal("rod")
                        .executes(CommandFallbacks.help(FishingCommand::sendRodHelp))
                        .then(Commands.literal("set")
                                .executes(ctx -> {
                                    Player player = CommandFallbacks.requirePlayer(ctx.getSource());
                                    if (player != null) {
                                        SetRodCommand.convertHeldRod(plugin, player, null);
                                    }
                                    return Command.SINGLE_SUCCESS;
                                })
                                .then(Commands.argument("customName", StringArgumentType.greedyString())
                                        .executes(ctx -> {
                                            Player player = CommandFallbacks.requirePlayer(ctx.getSource());
                                            if (player != null) {
                                                SetRodCommand.convertHeldRod(plugin, player, StringArgumentType.getString(ctx, "customName"));
                                            }
                                            return Command.SINGLE_SUCCESS;
                                        })))
                        .then(Commands.literal("give")
                                .executes(CommandFallbacks.usage("/fishing admin rod give <target> [customName]"))
                                .then(Commands.argument("target", ArgumentTypes.player())
                                        .executes(ctx -> {
                                            Player target = ctx.getArgument("target", PlayerSelectorArgumentResolver.class).resolve(ctx.getSource()).getFirst();
                                            SetRodCommand.givePluginRod(plugin, ctx.getSource().getSender(), target, null);
                                            return Command.SINGLE_SUCCESS;
                                        })
                                        .then(Commands.argument("customName", StringArgumentType.greedyString())
                                                .executes(ctx -> {
                                                    Player target = ctx.getArgument("target", PlayerSelectorArgumentResolver.class).resolve(ctx.getSource()).getFirst();
                                                    SetRodCommand.givePluginRod(plugin, ctx.getSource().getSender(), target, StringArgumentType.getString(ctx, "customName"));
                                                    return Command.SINGLE_SUCCESS;
                                                }))))
                        .then(Commands.literal("setskill")
                                .executes(CommandFallbacks.usage("/fishing admin rod setskill <skillId> <tier>"))
                                .then(Commands.argument("skillId", StringArgumentType.word())
                                        .suggests((c, b) -> TabComplete.suggest(b, plugin.getRodSkillManager().getNodeIds()))
                                        .executes(CommandFallbacks.usage("/fishing admin rod setskill <skillId> <tier>"))
                                        .then(Commands.argument("tier", IntegerArgumentType.integer(0))
                                                .executes(ctx -> {
                                                    Player player = CommandFallbacks.requirePlayer(ctx.getSource());
                                                    if (player == null) return Command.SINGLE_SUCCESS;
                                                    ItemStack hand = player.getInventory().getItemInMainHand();
                                                    if (!plugin.getRodSkillManager().isFishingRod(hand)) {
                                                        Messages.send(player, "<red>Hold a fishing rod.");
                                                        return Command.SINGLE_SUCCESS;
                                                    }
                                                    String skillId = StringArgumentType.getString(ctx, "skillId");
                                                    if (plugin.getRodSkillManager().getNode(skillId) == null) {
                                                        Messages.send(player, "<red>Unknown skill: <white>" + skillId + "<red>. Valid: <yellow>" + String.join(", ", plugin.getRodSkillManager().getNodeIds()));
                                                        return Command.SINGLE_SUCCESS;
                                                    }
                                                    int tier = IntegerArgumentType.getInteger(ctx, "tier");
                                                    plugin.getRodSkillManager().setTier(hand, skillId, tier);
                                                    Messages.send(player, "<green>Set rod skill <white>" + skillId + "<green> to Tier <white>" + tier);
                                                    return Command.SINGLE_SUCCESS;
                                                }))))
                        .then(Commands.literal("reset").executes(ctx -> {
                            Player player = CommandFallbacks.requirePlayer(ctx.getSource());
                            if (player == null) return Command.SINGLE_SUCCESS;
                            ItemStack hand = player.getInventory().getItemInMainHand();
                            if (!plugin.getRodSkillManager().isFishingRod(hand)) {
                                Messages.send(player, "<red>Hold a fishing rod.");
                                return Command.SINGLE_SUCCESS;
                            }
                            plugin.getRodSkillManager().resetSkills(hand);
                            Messages.send(player, "<yellow>Reset all skill tree tiers on held rod.");
                            return Command.SINGLE_SUCCESS;
                        }))
                        .then(CommandFallbacks.invalidSubcommand(FishingCommand::sendRodHelp)))
                .then(Commands.literal("ring")
                        .executes(CommandFallbacks.help(FishingCommand::sendRingHelp))
                        .then(SetRingCommand.buildCreateLiteral(plugin))
                        .then(SetRingCommand.buildSetLiteral(plugin))
                        .then(Commands.literal("list").executes(ctx -> {
                            List<String> ids = plugin.getRingManager().getPresetIds();
                            Messages.send(ctx.getSource().getSender(), "<light_purple>Ring Presets (" + ids.size() + "): <white>" + (ids.isEmpty() ? "none" : String.join(", ", ids)));
                            return Command.SINGLE_SUCCESS;
                        }))
                        .then(Commands.literal("info")
                                .executes(CommandFallbacks.usage("/fishing admin ring info <hand|ringId>"))
                                .then(Commands.argument("target", StringArgumentType.word())
                                        .suggests((c, b) -> {
                                            List<String> options = new ArrayList<>();
                                            options.add("hand");
                                            options.addAll(plugin.getRingManager().getPresetIds());
                                            return TabComplete.suggest(b, options);
                                        })
                                        .executes(ctx -> {
                                            SetRingCommand.sendRingInfo(plugin, ctx.getSource().getSender(), StringArgumentType.getString(ctx, "target"));
                                            return Command.SINGLE_SUCCESS;
                                        })))
                        .then(Commands.literal("give")
                                .executes(CommandFallbacks.usage("/fishing admin ring give <target> <ringId>"))
                                .then(Commands.argument("target", ArgumentTypes.player())
                                        .executes(CommandFallbacks.usage("/fishing admin ring give <target> <ringId>"))
                                        .then(Commands.argument("ringId", StringArgumentType.word())
                                                .suggests((c, b) -> TabComplete.suggest(b, plugin.getRingManager().getPresetIds()))
                                                .executes(ctx -> {
                                                    Player target = ctx.getArgument("target", PlayerSelectorArgumentResolver.class).resolve(ctx.getSource()).getFirst();
                                                    String ringId = StringArgumentType.getString(ctx, "ringId");
                                                    ItemStack ring = plugin.getRingManager().createRingItem(ringId);
                                                    if (ring == null) {
                                                        Messages.send(ctx.getSource().getSender(), "<red>Ring preset not found: <white>" + ringId);
                                                        return Command.SINGLE_SUCCESS;
                                                    }
                                                    target.getInventory().addItem(ring);
                                                    Messages.send(ctx.getSource().getSender(), "<green>Gave ring <white>" + ringId + "<green> to " + target.getName() + ".");
                                                    return Command.SINGLE_SUCCESS;
                                                }))))
                        .then(Commands.literal("delete")
                                .executes(CommandFallbacks.usage("/fishing admin ring delete <ringId>"))
                                .then(Commands.argument("ringId", StringArgumentType.word())
                                        .suggests((c, b) -> TabComplete.suggest(b, plugin.getRingManager().getPresetIds()))
                                        .executes(ctx -> {
                                            String ringId = StringArgumentType.getString(ctx, "ringId");
                                            if (plugin.getRingManager().deletePreset(ringId)) {
                                                Messages.send(ctx.getSource().getSender(), "<green>Deleted ring preset <white>" + ringId + "<green>.");
                                            } else {
                                                Messages.send(ctx.getSource().getSender(), "<red>Ring preset not found.");
                                            }
                                            return Command.SINGLE_SUCCESS;
                                        })))
                        .then(Commands.literal("edit")
                                .executes(CommandFallbacks.usage("/fishing admin ring edit <hand|ringId> <attribute> <value>"))
                                .then(Commands.argument("target", StringArgumentType.word())
                                        .suggests((c, b) -> {
                                            List<String> options = new ArrayList<>();
                                            options.add("hand");
                                            options.addAll(plugin.getRingManager().getPresetIds());
                                            return TabComplete.suggest(b, options);
                                        })
                                        .executes(CommandFallbacks.usage("/fishing admin ring edit <hand|ringId> <attribute> <value>"))
                                        .then(Commands.argument("attribute", StringArgumentType.word())
                                                .suggests((c, b) -> TabComplete.suggest(b, SetRingCommand.RING_ATTRIBUTES))
                                                .executes(CommandFallbacks.usage("/fishing admin ring edit <hand|ringId> <attribute> <value>"))
                                                .then(Commands.argument("value", StringArgumentType.greedyString())
                                                        .executes(ctx -> {
                                                            String targetId = StringArgumentType.getString(ctx, "target");
                                                            String attr = StringArgumentType.getString(ctx, "attribute");
                                                            String value = StringArgumentType.getString(ctx, "value");
                                                            if (targetId.equalsIgnoreCase("hand")) {
                                                                Player player = CommandFallbacks.requirePlayer(ctx.getSource());
                                                                if (player != null) {
                                                                    SetRingCommand.applyAttributeEdit(plugin, player, attr, value);
                                                                }
                                                            } else {
                                                                SetRingCommand.applyPresetAttributeEdit(plugin, ctx.getSource().getSender(), targetId, attr, value);
                                                            }
                                                            return Command.SINGLE_SUCCESS;
                                                        })))))
                        .then(CommandFallbacks.invalidSubcommand(FishingCommand::sendRingHelp)))
                .then(Commands.literal("mutation")
                        .executes(CommandFallbacks.help(FishingCommand::sendMutationHelp))
                        .then(Commands.literal("list").executes(ctx -> {
                            Messages.send(ctx.getSource().getSender(), "<#AA00FF><bold>Mutations:");
                            for (Mutation m : plugin.getMutationManager().getAll()) {
                                Messages.send(ctx.getSource().getSender(), "<gray>• " + m.getDisplayName()
                                        + " <dark_gray>(" + m.getId() + ") <gray>W:<white>" + m.getWeight()
                                        + " <gray>Sell:<gold>" + m.getSellMultiplier() + "x <gray>EXP:<light_purple>" + m.getExpMultiplier() + "x");
                            }
                            return Command.SINGLE_SUCCESS;
                        }))
                        .then(Commands.literal("create")
                                .executes(CommandFallbacks.usage("/fishing admin mutation create <id> <weight> <sellMult> <expMult> <glow> <displayName>"))
                                .then(Commands.argument("id", StringArgumentType.word())
                                        .executes(CommandFallbacks.usage("/fishing admin mutation create <id> <weight> <sellMult> <expMult> <glow> <displayName>"))
                                        .then(Commands.argument("weight", DoubleArgumentType.doubleArg(0))
                                                .executes(CommandFallbacks.usage("/fishing admin mutation create <id> <weight> <sellMult> <expMult> <glow> <displayName>"))
                                                .then(Commands.argument("sellMult", DoubleArgumentType.doubleArg(0))
                                                        .executes(CommandFallbacks.usage("/fishing admin mutation create <id> <weight> <sellMult> <expMult> <glow> <displayName>"))
                                                        .then(Commands.argument("expMult", DoubleArgumentType.doubleArg(0))
                                                                .executes(CommandFallbacks.usage("/fishing admin mutation create <id> <weight> <sellMult> <expMult> <glow> <displayName>"))
                                                                .then(Commands.argument("glow", BoolArgumentType.bool())
                                                                        .executes(CommandFallbacks.usage("/fishing admin mutation create <id> <weight> <sellMult> <expMult> <glow> <displayName>"))
                                                                        .then(Commands.argument("displayName", StringArgumentType.greedyString())
                                                                                .executes(ctx -> {
                                                                                    String id = StringArgumentType.getString(ctx, "id");
                                                                                    double weight = DoubleArgumentType.getDouble(ctx, "weight");
                                                                                    double sell = DoubleArgumentType.getDouble(ctx, "sellMult");
                                                                                    double exp = DoubleArgumentType.getDouble(ctx, "expMult");
                                                                                    boolean glow = BoolArgumentType.getBool(ctx, "glow");
                                                                                    String displayName = StringArgumentType.getString(ctx, "displayName");
                                                                                    if (plugin.getMutationManager().createMutation(id, weight, sell, exp, glow, displayName)) {
                                                                                        Messages.send(ctx.getSource().getSender(), "<green>Created mutation <white>" + LootPoolManager.sanitizeId(id) + "<green>!");
                                                                                    } else {
                                                                                        Messages.send(ctx.getSource().getSender(), "<red>Mutation already exists or invalid ID: <white>" + id);
                                                                                    }
                                                                                    return Command.SINGLE_SUCCESS;
                                                                                }))))))))
                        .then(Commands.literal("edit")
                                .executes(CommandFallbacks.usage("/fishing admin mutation edit <id> <weight|sellmult|expmult|displayname|prefix|glow> <value>"))
                                .then(Commands.argument("id", StringArgumentType.word())
                                        .suggests((c, b) -> TabComplete.suggest(b, plugin.getMutationManager().getIds()))
                                        .executes(CommandFallbacks.usage("/fishing admin mutation edit <id> <weight|sellmult|expmult|displayname|prefix|glow> <value>"))
                                        .then(Commands.argument("field", StringArgumentType.word())
                                                .suggests((c, b) -> TabComplete.suggest(b, List.of("weight", "sellmult", "expmult", "displayname", "prefix", "glow")))
                                                .executes(CommandFallbacks.usage("/fishing admin mutation edit <id> <field> <value>"))
                                                .then(Commands.argument("value", StringArgumentType.greedyString())
                                                        .executes(ctx -> {
                                                            String id = StringArgumentType.getString(ctx, "id");
                                                            String field = StringArgumentType.getString(ctx, "field");
                                                            String value = StringArgumentType.getString(ctx, "value");
                                                            try {
                                                                if (plugin.getMutationManager().editMutation(id, field, value)) {
                                                                    Messages.send(ctx.getSource().getSender(), "<green>Updated mutation <white>" + id + "<green> (<aqua>" + field + "<green> = <white>" + value + "<green>).");
                                                                } else {
                                                                    Messages.send(ctx.getSource().getSender(), "<red>Mutation or field not found.");
                                                                }
                                                            } catch (NumberFormatException ex) {
                                                                Messages.send(ctx.getSource().getSender(), "<red>Invalid numeric value: <white>" + value);
                                                            }
                                                            return Command.SINGLE_SUCCESS;
                                                        })))))
                        .then(Commands.literal("delete")
                                .executes(CommandFallbacks.usage("/fishing admin mutation delete <id>"))
                                .then(Commands.argument("id", StringArgumentType.word())
                                        .suggests((c, b) -> TabComplete.suggest(b, plugin.getMutationManager().getIds()))
                                        .executes(ctx -> {
                                            String id = StringArgumentType.getString(ctx, "id");
                                            if (plugin.getMutationManager().deleteMutation(id)) {
                                                Messages.send(ctx.getSource().getSender(), "<green>Deleted mutation <white>" + id + "<green>.");
                                            } else {
                                                Messages.send(ctx.getSource().getSender(), "<red>Cannot delete mutation (missing or 'none'): <white>" + id);
                                            }
                                            return Command.SINGLE_SUCCESS;
                                        })))
                        .then(Commands.literal("setweight")
                                .executes(CommandFallbacks.usage("/fishing admin mutation setweight <id> <weight>"))
                                .then(Commands.argument("id", StringArgumentType.word())
                                        .suggests((c, b) -> TabComplete.suggest(b, plugin.getMutationManager().getIds()))
                                        .executes(CommandFallbacks.usage("/fishing admin mutation setweight <id> <weight>"))
                                        .then(Commands.argument("weight", DoubleArgumentType.doubleArg(0))
                                                .executes(ctx -> {
                                                    String id = StringArgumentType.getString(ctx, "id");
                                                    double w = DoubleArgumentType.getDouble(ctx, "weight");
                                                    if (plugin.getMutationManager().setWeight(id, w)) {
                                                        Messages.send(ctx.getSource().getSender(), "<green>Updated mutation <white>" + id + "<green> weight to <white>" + w);
                                                    } else {
                                                        Messages.send(ctx.getSource().getSender(), "<red>Mutation not found.");
                                                    }
                                                    return Command.SINGLE_SUCCESS;
                                                }))))
                        .then(Commands.literal("setmult")
                                .executes(CommandFallbacks.usage("/fishing admin mutation setmult <id> <sellMult> <expMult>"))
                                .then(Commands.argument("id", StringArgumentType.word())
                                        .suggests((c, b) -> TabComplete.suggest(b, plugin.getMutationManager().getIds()))
                                        .executes(CommandFallbacks.usage("/fishing admin mutation setmult <id> <sellMult> <expMult>"))
                                        .then(Commands.argument("sellMult", DoubleArgumentType.doubleArg(0))
                                                .executes(CommandFallbacks.usage("/fishing admin mutation setmult <id> <sellMult> <expMult>"))
                                                .then(Commands.argument("expMult", DoubleArgumentType.doubleArg(0))
                                                        .executes(ctx -> {
                                                            String id = StringArgumentType.getString(ctx, "id");
                                                            double sell = DoubleArgumentType.getDouble(ctx, "sellMult");
                                                            double exp = DoubleArgumentType.getDouble(ctx, "expMult");
                                                            if (plugin.getMutationManager().setMultipliers(id, sell, exp)) {
                                                                Messages.send(ctx.getSource().getSender(), "<green>Updated mutation <white>" + id + "<green> multipliers.");
                                                            } else {
                                                                Messages.send(ctx.getSource().getSender(), "<red>Mutation not found.");
                                                            }
                                                            return Command.SINGLE_SUCCESS;
                                                        })))))
                        .then(CommandFallbacks.invalidSubcommand(FishingCommand::sendMutationHelp)))
                .then(CommandFallbacks.invalidSubcommand(FishingCommand::sendAdminHelp));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildPoolAddLiteral(MopoRngFishing plugin, String literal) {
        String usage = "/fishing admin pool " + literal + " <id> <weight> <sellValue> <exp> <rarity>";
        return Commands.literal(literal)
                .executes(CommandFallbacks.usage(usage))
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(CommandFallbacks.usage(usage))
                        .then(Commands.argument("weight", DoubleArgumentType.doubleArg(0))
                                .executes(CommandFallbacks.usage(usage))
                                .then(Commands.argument("sellValue", DoubleArgumentType.doubleArg(0))
                                        .executes(CommandFallbacks.usage(usage))
                                        .then(Commands.argument("exp", DoubleArgumentType.doubleArg(0))
                                                .executes(CommandFallbacks.usage(usage))
                                                .then(Commands.argument("rarity", StringArgumentType.word())
                                                        .suggests((c, b) -> TabComplete.suggest(b, plugin.getRarityManager().getIds()))
                                                        .executes(ctx -> {
                                                            Player player = CommandFallbacks.requirePlayer(ctx.getSource());
                                                            if (player == null) return Command.SINGLE_SUCCESS;
                                                            ItemStack hand = player.getInventory().getItemInMainHand();
                                                            if (hand.getType().isAir()) {
                                                                Messages.send(player, "<red>Hold an item in your main hand.");
                                                                return Command.SINGLE_SUCCESS;
                                                            }
                                                            String id = LootPoolManager.sanitizeId(StringArgumentType.getString(ctx, "id"));
                                                            if (plugin.getLootPoolManager().getDrop(id) != null) {
                                                                Messages.send(player, "<red>A drop with ID <white>" + id + "<red> already exists.");
                                                                return Command.SINGLE_SUCCESS;
                                                            }
                                                            String rarityId = StringArgumentType.getString(ctx, "rarity");
                                                            if (!plugin.getRarityManager().exists(rarityId)) {
                                                                Messages.send(player, "<red>Unknown rarity: <white>" + rarityId + "<red>. Valid: <yellow>" + String.join(", ", plugin.getRarityManager().getIds()));
                                                                return Command.SINGLE_SUCCESS;
                                                            }
                                                            ItemStack copy = hand.clone();
                                                            copy.setAmount(1);
                                                            FishingDrop drop = new FishingDrop(
                                                                    id, copy,
                                                                    DoubleArgumentType.getDouble(ctx, "weight"),
                                                                    DoubleArgumentType.getDouble(ctx, "sellValue"),
                                                                    DoubleArgumentType.getDouble(ctx, "exp"),
                                                                    rarityId,
                                                                    null
                                                            );
                                                            plugin.getLootPoolManager().addDrop(drop);
                                                            Messages.send(player, "<green>Added fishing drop <white>" + id + "<green>!");
                                                            return Command.SINGLE_SUCCESS;
                                                        }))))));
    }

    private static void sendPlayerHelp(CommandSender sender) {
        Messages.send(sender, "<aqua><bold>=== MopoRngFishing Commands ===</bold></aqua>");
        Messages.send(sender, "<yellow>/fishing <dark_gray>- <gray>Open the Fishing Hub");
        Messages.send(sender, "<yellow>/fishing stats [player] <dark_gray>- <gray>View fishing stats");
        Messages.send(sender, "<yellow>/fishing skills <dark_gray>(/skills) - <gray>Open held rod skill tree");
        Messages.send(sender, "<yellow>/fishing rings <dark_gray>(/rings) - <gray>Open your rings GUI");
        Messages.send(sender, "<yellow>/fishing rebirth [confirm] <dark_gray>(/rebirth) - <gray>View or perform rebirth");
        Messages.send(sender, "<yellow>/fishing drops <dark_gray>- <gray>View the fishing loot pool");
        Messages.send(sender, "<yellow>/fishing sell [hand|all] <dark_gray>(/sellfish) - <gray>Sell caught fish");
        if (sender.hasPermission("moporngfishing.admin")) {
            Messages.send(sender, "<red>/fishing admin <dark_gray>- <gray>Show admin commands");
        }
    }

    private static void sendAdminHelp(CommandSender sender) {
        Messages.send(sender, "<red><bold>=== MopoRngFishing Admin Commands ===</bold></red>");
        Messages.send(sender, "<yellow>/fishing admin pool <dark_gray>- <gray>Open loot pool editor GUI / edit drops");
        Messages.send(sender, "<yellow>/fishing admin player <target> <...> <dark_gray>- <gray>Manage player stats/progress");
        Messages.send(sender, "<yellow>/fishing admin rod <set|give|setskill|reset> <dark_gray>- <gray>Manage plugin rods");
        Messages.send(sender, "<yellow>/fishing admin ring <create|set|edit|info|list|give|delete> <dark_gray>- <gray>Manage rings");
        Messages.send(sender, "<yellow>/fishing admin mutation <create|edit|delete|list|setweight|setmult> <dark_gray>- <gray>Manage mutations");
        Messages.send(sender, "<yellow>/fishing admin reload <dark_gray>- <gray>Reload config and pools");
        Messages.send(sender, "<yellow>/setrod [customName] <dark_gray>| <yellow>/setring <dark_gray>- <gray>Standalone editors");
    }

    private static void sendPoolHelp(CommandSender sender) {
        Messages.send(sender, "<red><bold>=== Admin Pool Usage ===</bold></red>");
        Messages.send(sender, "<yellow>/fishing admin pool <dark_gray>- <gray>Open loot pool editor GUI");
        Messages.send(sender, "<yellow>/fishing admin pool add <id> <weight> <sellValue> <exp> <rarity>");
        Messages.send(sender, "<yellow>/fishing admin pool remove <id>");
        Messages.send(sender, "<yellow>/fishing admin pool setweight <id> <weight>");
        Messages.send(sender, "<yellow>/fishing admin pool setsell <id> <value>");
        Messages.send(sender, "<yellow>/fishing admin pool setexp <id> <exp>");
        Messages.send(sender, "<yellow>/fishing admin pool setrarity <id> <rarity>");
        Messages.send(sender, "<yellow>/fishing admin pool setmutation <id> <mutation|random>");
    }

    private static void sendPlayerAdminHelp(CommandSender sender) {
        Messages.send(sender, "<red><bold>=== Admin Player Usage ===</bold></red>");
        Messages.send(sender, "<yellow>/fishing admin player <target> <stats|reset|openrings>");
        Messages.send(sender, "<yellow>/fishing admin player <target> <setstat|addstat> <stat> <value>");
        Messages.send(sender, "<yellow>/fishing admin player <target> <setlevel|setrebirth> <value>");
        Messages.send(sender, "<yellow>/fishing admin player <target> <setexp|addexp> <value>");
        Messages.send(sender, "<yellow>/fishing admin player <target> setdropcount <dropId> <count>");
    }

    private static void sendRodHelp(CommandSender sender) {
        Messages.send(sender, "<red><bold>=== Admin Rod Usage ===</bold></red>");
        Messages.send(sender, "<yellow>/fishing admin rod set [customName] <dark_gray>- <gray>Convert held rod to plugin rod");
        Messages.send(sender, "<yellow>/fishing admin rod give <target> [customName] <dark_gray>- <gray>Give a plugin rod");
        Messages.send(sender, "<yellow>/fishing admin rod setskill <skillId> <tier>");
        Messages.send(sender, "<yellow>/fishing admin rod reset");
    }

    private static void sendRingHelp(CommandSender sender) {
        Messages.send(sender, "<red><bold>=== Admin Ring Usage ===</bold></red>");
        Messages.send(sender, "<yellow>/fishing admin ring create [id] [material] [displayName]");
        Messages.send(sender, "<yellow>/fishing admin ring set <id> <luck> <luckMult> <speed> <expMult> <sellMult> <mutationLuck> [displayName]");
        Messages.send(sender, "<yellow>/fishing admin ring edit <hand|ringId> <attribute> <value>");
        Messages.send(sender, "<yellow>/fishing admin ring info <hand|ringId>");
        Messages.send(sender, "<yellow>/fishing admin ring list");
        Messages.send(sender, "<yellow>/fishing admin ring give <target> <ringId>");
        Messages.send(sender, "<yellow>/fishing admin ring delete <ringId>");
    }

    private static void sendMutationHelp(CommandSender sender) {
        Messages.send(sender, "<red><bold>=== Admin Mutation Usage ===</bold></red>");
        Messages.send(sender, "<yellow>/fishing admin mutation list");
        Messages.send(sender, "<yellow>/fishing admin mutation create <id> <weight> <sellMult> <expMult> <glow> <displayName>");
        Messages.send(sender, "<yellow>/fishing admin mutation edit <id> <weight|sellmult|expmult|displayname|prefix|glow> <value>");
        Messages.send(sender, "<yellow>/fishing admin mutation delete <id>");
        Messages.send(sender, "<yellow>/fishing admin mutation setweight <id> <weight>");
        Messages.send(sender, "<yellow>/fishing admin mutation setmult <id> <sellMult> <expMult>");
    }

    private static void sendStats(MopoRngFishing plugin, CommandSender viewer, Player target) {
        PlayerData data = plugin.getPlayerDataManager().get(target);
        EffectiveStats stats = plugin.getStatsCalculator().calculate(target);
        double reqExp = plugin.getPlayerDataManager().getRequiredExp(data.getLevel());

        Messages.send(viewer, "<aqua><bold>=== " + target.getName() + "'s Fishing Stats ===</bold></aqua>");
        Messages.send(viewer, "<gray>Level: <yellow>" + data.getLevel() + " <dark_gray>(" + Messages.numberFormat(data.getExp()) + "/" + Messages.numberFormat(reqExp) + " EXP) <dark_gray>| <gray>Rebirths: <gold>" + data.getRebirths());
        Messages.send(viewer, "<gray>Final Luck (Pool Luck): <aqua><bold>" + Messages.numberFormat(stats.finalLuck()) + "</bold></aqua> <dark_gray>(Power " + Messages.numberFormat(plugin.getLootPoolManager().getLuckPower()) + "x)");
        Messages.send(viewer, "<gray>Total Base Luck: <green>" + Messages.numberFormat(stats.totalBaseLuck()) + " <dark_gray>(Player " + Messages.numberFormat(stats.playerBaseLuck())
                + ", Perm " + Messages.numberFormat(stats.permLuck())
                + ", Ring " + Messages.numberFormat(stats.ringLuck())
                + ", Rod " + Messages.numberFormat(stats.rodLuck()) + ")");
        Messages.send(viewer, "<gray>Luck Multiplier: <green>" + Messages.numberFormat(stats.luckMultiplier()) + "x <dark_gray>(+" + Messages.numberFormat(stats.luckMultFlatBonus()) + " flat luck)");
        Messages.send(viewer, "<gray>Fishing Speed: <yellow>" + Messages.numberFormat(stats.fishingSpeed()) + " <dark_gray>(Perm " + Messages.numberFormat(stats.permSpeed())
                + ", Ring " + Messages.numberFormat(stats.ringSpeed())
                + ", Rod " + Messages.numberFormat(stats.rodSpeed()) + ")");
        Messages.send(viewer, "<gray>Mutation Luck: <light_purple>" + Messages.numberFormat(stats.mutationLuck()) + " <dark_gray>| <gray>Double Catch: <white>" + Messages.numberFormat(stats.doubleCatchChance() * 100) + "%");
        Messages.send(viewer, "<gray>EXP Mult: <aqua>" + Messages.numberFormat(stats.expMultiplier()) + "x <dark_gray>| <gray>Sell Mult: <gold>" + Messages.numberFormat(stats.sellMultiplier()) + "x");
    }
}
