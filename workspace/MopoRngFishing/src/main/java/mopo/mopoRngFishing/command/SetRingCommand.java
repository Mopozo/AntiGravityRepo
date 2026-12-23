package mopo.mopoRngFishing.command;

import agent.agentLib.AgentLib;
import agent.agentLib.commands.CommandFallbacks;
import agent.agentLib.items.CreateItem;
import agent.agentLib.items.Items;
import agent.agentLib.messages.Messages;
import agent.agentLib.tabComplete.TabComplete;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.tree.LiteralCommandNode;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.command.brigadier.argument.ArgumentTypes;
import io.papermc.paper.command.brigadier.argument.resolvers.selector.PlayerSelectorArgumentResolver;
import mopo.mopoRngFishing.MopoRngFishing;
import mopo.mopoRngFishing.manager.LootPoolManager;
import mopo.mopoRngFishing.model.RingAttributes;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

public final class SetRingCommand {

    public static final List<String> RING_ATTRIBUTES = List.of(
            "luck", "luckmult", "speed", "expmult", "sellmult", "mutationluck", "name", "material", "glow"
    );

    private SetRingCommand() {}

    public static LiteralCommandNode<CommandSourceStack> build(MopoRngFishing plugin) {
        return Commands.literal("setring")
                .requires(src -> src.getSender().hasPermission("moporngfishing.admin.setring")
                        || src.getSender().hasPermission("moporngfishing.admin"))
                .executes(ctx -> {
                    Player player = CommandFallbacks.requirePlayer(ctx.getSource());
                    if (player != null) {
                        startInteractiveSetup(plugin, player);
                    }
                    return Command.SINGLE_SUCCESS;
                })
                .then(Commands.literal("help")
                        .executes(CommandFallbacks.help(SetRingCommand::sendUsage)))
                .then(buildCreateLiteral(plugin))
                .then(buildSetLiteral(plugin))
                .then(Commands.literal("edit")
                        .executes(CommandFallbacks.usage("/setring edit <" + String.join("|", RING_ATTRIBUTES) + "> <value>"))
                        .then(Commands.argument("attribute", StringArgumentType.word())
                                .suggests((ctx, builder) -> TabComplete.suggest(builder, RING_ATTRIBUTES))
                                .executes(CommandFallbacks.usage("/setring edit <attribute> <value>"))
                                .then(Commands.argument("value", StringArgumentType.greedyString())
                                        .executes(ctx -> {
                                            Player player = CommandFallbacks.requirePlayer(ctx.getSource());
                                            if (player == null) {
                                                return Command.SINGLE_SUCCESS;
                                            }
                                            applyAttributeEdit(plugin, player,
                                                    StringArgumentType.getString(ctx, "attribute"),
                                                    StringArgumentType.getString(ctx, "value"));
                                            return Command.SINGLE_SUCCESS;
                                        }))))
                .then(Commands.literal("editpreset")
                        .executes(CommandFallbacks.usage("/setring editpreset <ringId> <attribute> <value>"))
                        .then(Commands.argument("ringId", StringArgumentType.word())
                                .suggests((ctx, builder) -> TabComplete.suggest(builder, plugin.getRingManager().getPresetIds()))
                                .executes(CommandFallbacks.usage("/setring editpreset <ringId> <attribute> <value>"))
                                .then(Commands.argument("attribute", StringArgumentType.word())
                                        .suggests((ctx, builder) -> TabComplete.suggest(builder, RING_ATTRIBUTES))
                                        .executes(CommandFallbacks.usage("/setring editpreset <ringId> <attribute> <value>"))
                                        .then(Commands.argument("value", StringArgumentType.greedyString())
                                                .executes(ctx -> {
                                                    applyPresetAttributeEdit(plugin, ctx.getSource().getSender(),
                                                            StringArgumentType.getString(ctx, "ringId"),
                                                            StringArgumentType.getString(ctx, "attribute"),
                                                            StringArgumentType.getString(ctx, "value"));
                                                    return Command.SINGLE_SUCCESS;
                                                })))))
                .then(Commands.literal("info")
                        .executes(ctx -> {
                            Player player = CommandFallbacks.requirePlayer(ctx.getSource());
                            if (player != null) {
                                sendRingInfo(plugin, player, "hand");
                            }
                            return Command.SINGLE_SUCCESS;
                        })
                        .then(Commands.argument("ringId", StringArgumentType.word())
                                .suggests((ctx, builder) -> {
                                    List<String> options = new ArrayList<>();
                                    options.add("hand");
                                    options.addAll(plugin.getRingManager().getPresetIds());
                                    return TabComplete.suggest(builder, options);
                                })
                                .executes(ctx -> {
                                    sendRingInfo(plugin, ctx.getSource().getSender(), StringArgumentType.getString(ctx, "ringId"));
                                    return Command.SINGLE_SUCCESS;
                                })))
                .then(Commands.literal("list")
                        .executes(ctx -> {
                            List<String> ids = plugin.getRingManager().getPresetIds();
                            Messages.send(ctx.getSource().getSender(), "<light_purple>Ring Presets (" + ids.size() + "): <white>" + (ids.isEmpty() ? "none" : String.join(", ", ids)));
                            return Command.SINGLE_SUCCESS;
                        }))
                .then(Commands.literal("give")
                        .executes(CommandFallbacks.usage("/setring give <player> <ringId>"))
                        .then(Commands.argument("target", ArgumentTypes.player())
                                .executes(CommandFallbacks.usage("/setring give <player> <ringId>"))
                                .then(Commands.argument("ringId", StringArgumentType.word())
                                        .suggests((ctx, builder) -> TabComplete.suggest(builder, plugin.getRingManager().getPresetIds()))
                                        .executes(ctx -> {
                                            Player target = ctx.getArgument("target", PlayerSelectorArgumentResolver.class)
                                                    .resolve(ctx.getSource()).getFirst();
                                            String ringId = StringArgumentType.getString(ctx, "ringId");
                                            ItemStack ring = plugin.getRingManager().createRingItem(ringId);
                                            if (ring == null) {
                                                Messages.send(ctx.getSource().getSender(), "<red>Ring preset not found: <white>" + ringId);
                                                return Command.SINGLE_SUCCESS;
                                            }
                                            giveOrDrop(target, ring);
                                            Messages.send(ctx.getSource().getSender(), "<green>Gave ring <white>" + ringId + "<green> to " + target.getName() + ".");
                                            return Command.SINGLE_SUCCESS;
                                        }))))
                .then(Commands.literal("delete")
                        .executes(CommandFallbacks.usage("/setring delete <ringId>"))
                        .then(Commands.argument("ringId", StringArgumentType.word())
                                .suggests((ctx, builder) -> TabComplete.suggest(builder, plugin.getRingManager().getPresetIds()))
                                .executes(ctx -> {
                                    String ringId = StringArgumentType.getString(ctx, "ringId");
                                    if (plugin.getRingManager().deletePreset(ringId)) {
                                        Messages.send(ctx.getSource().getSender(), "<green>Deleted ring preset <white>" + ringId + "<green>.");
                                    } else {
                                        Messages.send(ctx.getSource().getSender(), "<red>Ring preset not found: <white>" + ringId);
                                    }
                                    return Command.SINGLE_SUCCESS;
                                })))
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(CommandFallbacks.help(SetRingCommand::sendUsage))
                        .then(Commands.argument("luck", DoubleArgumentType.doubleArg())
                                .executes(CommandFallbacks.help(SetRingCommand::sendUsage))
                                .then(Commands.argument("luckMult", DoubleArgumentType.doubleArg())
                                        .executes(CommandFallbacks.help(SetRingCommand::sendUsage))
                                        .then(Commands.argument("speed", DoubleArgumentType.doubleArg())
                                                .executes(CommandFallbacks.help(SetRingCommand::sendUsage))
                                                .then(Commands.argument("expMult", DoubleArgumentType.doubleArg())
                                                        .executes(CommandFallbacks.help(SetRingCommand::sendUsage))
                                                        .then(Commands.argument("sellMult", DoubleArgumentType.doubleArg())
                                                                .executes(CommandFallbacks.help(SetRingCommand::sendUsage))
                                                                .then(Commands.argument("mutationLuck", DoubleArgumentType.doubleArg())
                                                                        .executes(ctx -> {
                                                                            Player player = CommandFallbacks.requirePlayer(ctx.getSource());
                                                                            if (player == null) {
                                                                                return Command.SINGLE_SUCCESS;
                                                                            }
                                                                            createFromArgs(plugin, player,
                                                                                    StringArgumentType.getString(ctx, "id"),
                                                                                    DoubleArgumentType.getDouble(ctx, "luck"),
                                                                                    DoubleArgumentType.getDouble(ctx, "luckMult"),
                                                                                    DoubleArgumentType.getDouble(ctx, "speed"),
                                                                                    DoubleArgumentType.getDouble(ctx, "expMult"),
                                                                                    DoubleArgumentType.getDouble(ctx, "sellMult"),
                                                                                    DoubleArgumentType.getDouble(ctx, "mutationLuck"),
                                                                                    null);
                                                                            return Command.SINGLE_SUCCESS;
                                                                        })
                                                                        .then(Commands.argument("displayName", StringArgumentType.greedyString())
                                                                                .executes(ctx -> {
                                                                                    Player player = CommandFallbacks.requirePlayer(ctx.getSource());
                                                                                    if (player == null) {
                                                                                        return Command.SINGLE_SUCCESS;
                                                                                    }
                                                                                    createFromArgs(plugin, player,
                                                                                            StringArgumentType.getString(ctx, "id"),
                                                                                            DoubleArgumentType.getDouble(ctx, "luck"),
                                                                                            DoubleArgumentType.getDouble(ctx, "luckMult"),
                                                                                            DoubleArgumentType.getDouble(ctx, "speed"),
                                                                                            DoubleArgumentType.getDouble(ctx, "expMult"),
                                                                                            DoubleArgumentType.getDouble(ctx, "sellMult"),
                                                                                            DoubleArgumentType.getDouble(ctx, "mutationLuck"),
                                                                                            StringArgumentType.getString(ctx, "displayName"));
                                                                                    return Command.SINGLE_SUCCESS;
                                                                                })))))))))
                .build();
    }

    public static LiteralArgumentBuilder<CommandSourceStack> buildCreateLiteral(MopoRngFishing plugin) {
        return Commands.literal("create")
                .executes(ctx -> {
                    Player player = CommandFallbacks.requirePlayer(ctx.getSource());
                    if (player != null) {
                        startInteractiveSetup(plugin, player);
                    }
                    return Command.SINGLE_SUCCESS;
                })
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(ctx -> {
                            Player player = CommandFallbacks.requirePlayer(ctx.getSource());
                            if (player != null) {
                                createQuickRing(plugin, player, StringArgumentType.getString(ctx, "id"), null, null);
                            }
                            return Command.SINGLE_SUCCESS;
                        })
                        .then(Commands.argument("material", StringArgumentType.word())
                                .suggests((ctx, builder) -> TabComplete.suggest(builder, List.of(
                                        "AMETHYST_SHARD", "GOLD_INGOT", "EMERALD", "DIAMOND", "NETHER_STAR", "HEART_OF_THE_SEA", "ENDER_EYE", "PRISMARINE_CRYSTALS"
                                )))
                                .executes(ctx -> {
                                    Player player = CommandFallbacks.requirePlayer(ctx.getSource());
                                    if (player != null) {
                                        createQuickRing(plugin, player,
                                                StringArgumentType.getString(ctx, "id"),
                                                StringArgumentType.getString(ctx, "material"),
                                                null);
                                    }
                                    return Command.SINGLE_SUCCESS;
                                })
                                .then(Commands.argument("displayName", StringArgumentType.greedyString())
                                        .executes(ctx -> {
                                            Player player = CommandFallbacks.requirePlayer(ctx.getSource());
                                            if (player != null) {
                                                createQuickRing(plugin, player,
                                                        StringArgumentType.getString(ctx, "id"),
                                                        StringArgumentType.getString(ctx, "material"),
                                                        StringArgumentType.getString(ctx, "displayName"));
                                            }
                                            return Command.SINGLE_SUCCESS;
                                        }))));
    }

    public static LiteralArgumentBuilder<CommandSourceStack> buildSetLiteral(MopoRngFishing plugin) {
        return Commands.literal("set")
                .executes(CommandFallbacks.usage("/setring set <id> <luck> <luckMult> <speed> <expMult> <sellMult> <mutationLuck> [displayName]"))
                .then(Commands.argument("id", StringArgumentType.word())
                        .executes(CommandFallbacks.usage("/setring set <id> <luck> <luckMult> <speed> <expMult> <sellMult> <mutationLuck> [displayName]"))
                        .then(Commands.argument("luck", DoubleArgumentType.doubleArg())
                                .executes(CommandFallbacks.usage("/setring set <id> <luck> <luckMult> <speed> <expMult> <sellMult> <mutationLuck> [displayName]"))
                                .then(Commands.argument("luckMult", DoubleArgumentType.doubleArg())
                                        .executes(CommandFallbacks.usage("/setring set <id> <luck> <luckMult> <speed> <expMult> <sellMult> <mutationLuck> [displayName]"))
                                        .then(Commands.argument("speed", DoubleArgumentType.doubleArg())
                                                .executes(CommandFallbacks.usage("/setring set <id> <luck> <luckMult> <speed> <expMult> <sellMult> <mutationLuck> [displayName]"))
                                                .then(Commands.argument("expMult", DoubleArgumentType.doubleArg())
                                                        .executes(CommandFallbacks.usage("/setring set <id> <luck> <luckMult> <speed> <expMult> <sellMult> <mutationLuck> [displayName]"))
                                                        .then(Commands.argument("sellMult", DoubleArgumentType.doubleArg())
                                                                .executes(CommandFallbacks.usage("/setring set <id> <luck> <luckMult> <speed> <expMult> <sellMult> <mutationLuck> [displayName]"))
                                                                .then(Commands.argument("mutationLuck", DoubleArgumentType.doubleArg())
                                                                        .executes(ctx -> {
                                                                            Player player = CommandFallbacks.requirePlayer(ctx.getSource());
                                                                            if (player == null) {
                                                                                return Command.SINGLE_SUCCESS;
                                                                            }
                                                                            createFromArgs(plugin, player,
                                                                                    StringArgumentType.getString(ctx, "id"),
                                                                                    DoubleArgumentType.getDouble(ctx, "luck"),
                                                                                    DoubleArgumentType.getDouble(ctx, "luckMult"),
                                                                                    DoubleArgumentType.getDouble(ctx, "speed"),
                                                                                    DoubleArgumentType.getDouble(ctx, "expMult"),
                                                                                    DoubleArgumentType.getDouble(ctx, "sellMult"),
                                                                                    DoubleArgumentType.getDouble(ctx, "mutationLuck"),
                                                                                    null);
                                                                            return Command.SINGLE_SUCCESS;
                                                                        })
                                                                        .then(Commands.argument("displayName", StringArgumentType.greedyString())
                                                                                .executes(ctx -> {
                                                                                    Player player = CommandFallbacks.requirePlayer(ctx.getSource());
                                                                                    if (player == null) {
                                                                                        return Command.SINGLE_SUCCESS;
                                                                                    }
                                                                                    createFromArgs(plugin, player,
                                                                                            StringArgumentType.getString(ctx, "id"),
                                                                                            DoubleArgumentType.getDouble(ctx, "luck"),
                                                                                            DoubleArgumentType.getDouble(ctx, "luckMult"),
                                                                                            DoubleArgumentType.getDouble(ctx, "speed"),
                                                                                            DoubleArgumentType.getDouble(ctx, "expMult"),
                                                                                            DoubleArgumentType.getDouble(ctx, "sellMult"),
                                                                                            DoubleArgumentType.getDouble(ctx, "mutationLuck"),
                                                                                            StringArgumentType.getString(ctx, "displayName"));
                                                                                    return Command.SINGLE_SUCCESS;
                                                                                })))))))));
    }

    public static void sendUsage(CommandSender sender) {
        Messages.send(sender, "<aqua><bold>=== /setring Usage ===</bold></aqua>");
        Messages.send(sender, "<yellow>/setring <dark_gray>- <gray>Interactive setup (converts held item or creates a new ring)");
        Messages.send(sender, "<yellow>/setring create [id] [material] [displayName] <dark_gray>- <gray>Create a new ring preset");
        Messages.send(sender, "<yellow>/setring set <id> <luck> <luckMult> <speed> <expMult> <sellMult> <mutationLuck> [displayName]");
        Messages.send(sender, "<yellow>/setring edit <" + String.join("|", RING_ATTRIBUTES) + "> <value>");
        Messages.send(sender, "<yellow>/setring editpreset <ringId> <attribute> <value>");
        Messages.send(sender, "<yellow>/setring info [ringId] <dark_gray>| <yellow>list <dark_gray>| <yellow>give <player> <ringId> <dark_gray>| <yellow>delete <ringId>");
    }

    public static void createQuickRing(MopoRngFishing plugin, Player player, String id, String materialStr, String displayName) {
        String cleanId = LootPoolManager.sanitizeId(id);
        if (cleanId.isEmpty()) {
            Messages.send(player, "<red>Invalid ring ID: <white>" + id);
            return;
        }
        ItemStack hand = player.getInventory().getItemInMainHand();
        ItemStack ringItem;
        boolean replacedHand = false;

        if (materialStr != null) {
            Material mat = Material.matchMaterial(materialStr);
            if (mat == null || !mat.isItem() || mat.isAir()) {
                Messages.send(player, "<red>Invalid item material: <white>" + materialStr);
                return;
            }
            String name = (displayName != null && !displayName.isBlank())
                    ? displayName
                    : "<light_purple>" + CreateItem.formatMaterialName(mat);
            RingAttributes attrs = new RingAttributes(cleanId, name, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0);
            ringItem = plugin.getRingManager().createNewRing(mat, attrs);
        } else if (!hand.getType().isAir()) {
            String name = (displayName != null && !displayName.isBlank())
                    ? displayName
                    : "<light_purple>" + CreateItem.getItemNameMM(hand);
            RingAttributes attrs = new RingAttributes(cleanId, name, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0);
            plugin.getRingManager().applyRing(hand, attrs);
            plugin.getRingManager().savePreset(cleanId, hand);
            ringItem = hand;
            replacedHand = true;
        } else {
            String name = (displayName != null && !displayName.isBlank())
                    ? displayName
                    : "<light_purple>" + cleanId;
            RingAttributes attrs = new RingAttributes(cleanId, name, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0);
            ringItem = plugin.getRingManager().createNewRing(Material.AMETHYST_SHARD, attrs);
        }

        if (!replacedHand) {
            giveOrDrop(player, ringItem);
        }
        Messages.send(player, "<green>Created Fishing Ring <white>" + cleanId + "<green>!");
        Messages.send(player, "<gray>Edit stats with <yellow>/setring edit <attr> <value> <gray>or <yellow>/fishing admin ring edit " + cleanId + " <attr> <value>");
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.4f);
    }

    public static void createFromArgs(MopoRngFishing plugin, Player player, String id,
                                      double luck, double luckMult, double speed,
                                      double expMult, double sellMult, double mutationLuck,
                                      String displayName) {
        String cleanId = LootPoolManager.sanitizeId(id);
        if (cleanId.isEmpty()) {
            Messages.send(player, "<red>Invalid ring ID: <white>" + id);
            return;
        }
        ItemStack hand = player.getInventory().getItemInMainHand();
        String finalName = (displayName != null && !displayName.isBlank())
                ? displayName
                : (hand.getType().isAir() ? "<light_purple>" + cleanId : CreateItem.getItemNameMM(hand));
        RingAttributes attrs = new RingAttributes(cleanId, finalName, luck, luckMult, speed, expMult, sellMult, mutationLuck);

        if (hand.getType().isAir()) {
            ItemStack created = plugin.getRingManager().createNewRing(Material.AMETHYST_SHARD, attrs);
            giveOrDrop(player, created);
            Messages.send(player, "<green>Created & gave new Fishing Ring <white>" + cleanId + "<green>!");
        } else {
            plugin.getRingManager().applyRing(hand, attrs);
            plugin.getRingManager().savePreset(cleanId, hand);
            Messages.send(player, "<green>Created & saved Fishing Ring <white>" + cleanId + "<green>!");
        }
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.4f);
    }

    public static void applyAttributeEdit(MopoRngFishing plugin, Player player, String attr, String value) {
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (!plugin.getRingManager().isRing(hand)) {
            Messages.send(player, "<red>Hold a Fishing Ring in your main hand to edit it, or use <yellow>/fishing admin ring edit <ringId> <attr> <value>");
            return;
        }
        ItemStack updated = applyAttributeToItem(plugin, player, hand, attr, value);
        if (updated == null) {
            return;
        }
        if (updated != hand) {
            player.getInventory().setItemInMainHand(updated);
        }
        RingAttributes attrs = plugin.getRingManager().readRing(updated);
        if (attrs != null) {
            plugin.getRingManager().savePreset(attrs.getId(), updated);
            Messages.send(player, "<green>Updated ring <white>" + attrs.getId() + "<green> (<aqua>" + attr + "<green> = <white>" + value + "<green>).");
        }
    }

    public static void applyPresetAttributeEdit(MopoRngFishing plugin, CommandSender sender, String ringId, String attr, String value) {
        ItemStack preset = plugin.getRingManager().getPresetCopy(ringId);
        if (preset == null) {
            Messages.send(sender, "<red>Ring preset not found: <white>" + ringId);
            return;
        }
        ItemStack updated = applyAttributeToItem(plugin, sender, preset, attr, value);
        if (updated == null) {
            return;
        }
        RingAttributes attrs = plugin.getRingManager().readRing(updated);
        if (attrs != null) {
            plugin.getRingManager().savePreset(attrs.getId(), updated);
            Messages.send(sender, "<green>Updated ring preset <white>" + attrs.getId() + "<green> (<aqua>" + attr + "<green> = <white>" + value + "<green>).");
        }
    }

    private static ItemStack applyAttributeToItem(MopoRngFishing plugin, CommandSender sender, ItemStack item, String attr, String value) {
        RingAttributes attrs = plugin.getRingManager().readRing(item);
        if (attrs == null) {
            return null;
        }
        String key = attr.toLowerCase();
        if (key.equals("material")) {
            Material mat = Material.matchMaterial(value);
            if (mat == null || !mat.isItem() || mat.isAir()) {
                Messages.send(sender, "<red>Invalid item material: <white>" + value);
                return null;
            }
            return plugin.getRingManager().rebuildRingWithMaterial(item, mat);
        }
        if (key.equals("glow")) {
            Items.glowItem(item, Boolean.parseBoolean(value));
            return item;
        }
        try {
            switch (key) {
                case "luck" -> attrs.setLuck(Double.parseDouble(value));
                case "luckmult" -> attrs.setLuckMultiplier(Double.parseDouble(value));
                case "speed" -> attrs.setFishingSpeed(Double.parseDouble(value));
                case "expmult" -> attrs.setExpMultiplier(Double.parseDouble(value));
                case "sellmult" -> attrs.setSellMultiplier(Double.parseDouble(value));
                case "mutationluck" -> attrs.setMutationLuck(Double.parseDouble(value));
                case "name" -> attrs.setDisplayName(value);
                default -> {
                    Messages.send(sender, "<red>Unknown ring attribute: <white>" + attr);
                    Messages.send(sender, "<red>Valid attributes: <yellow>" + String.join(", ", RING_ATTRIBUTES));
                    return null;
                }
            }
        } catch (NumberFormatException ex) {
            Messages.send(sender, "<red>Invalid numeric value: <white>" + value);
            return null;
        }
        plugin.getRingManager().applyRing(item, attrs);
        return item;
    }

    public static void sendRingInfo(MopoRngFishing plugin, CommandSender sender, String target) {
        ItemStack item;
        if (target.equalsIgnoreCase("hand")) {
            if (!(sender instanceof Player player)) {
                Messages.send(sender, "<red>Console must specify a ring preset ID.");
                return;
            }
            item = player.getInventory().getItemInMainHand();
            if (!plugin.getRingManager().isRing(item)) {
                Messages.send(sender, "<red>You are not holding a Fishing Ring.");
                return;
            }
        } else {
            item = plugin.getRingManager().getPresetCopy(target);
            if (item == null) {
                Messages.send(sender, "<red>Ring preset not found: <white>" + target);
                return;
            }
        }
        RingAttributes attrs = plugin.getRingManager().readRing(item);
        if (attrs == null) {
            return;
        }
        Messages.send(sender, "<light_purple><bold>=== Ring Info: " + attrs.getId() + " ===</bold></light_purple>");
        Messages.send(sender, "<gray>Name: <white>" + attrs.getDisplayName() + " <dark_gray>(" + item.getType().name() + ")");
        Messages.send(sender, "<gray>Luck: <green>" + Messages.numberFormat(attrs.getLuck())
                + " <dark_gray>| <gray>Luck Mult: <green>" + Messages.numberFormat(attrs.getLuckMultiplier()) + "x");
        Messages.send(sender, "<gray>Fishing Speed: <yellow>" + Messages.numberFormat(attrs.getFishingSpeed())
                + " <dark_gray>| <gray>Mutation Luck: <light_purple>" + Messages.numberFormat(attrs.getMutationLuck()));
        Messages.send(sender, "<gray>EXP Mult: <aqua>" + Messages.numberFormat(attrs.getExpMultiplier()) + "x"
                + " <dark_gray>| <gray>Sell Mult: <gold>" + Messages.numberFormat(attrs.getSellMultiplier()) + "x");
    }

    public static void startInteractiveSetup(MopoRngFishing plugin, Player player) {
        var prompt = AgentLib.INSTANCE.getChatPromptManager();
        prompt.prompt(player, "<aqua>[SetRing 1/8]</aqua> <yellow>Enter a unique Ring ID (e.g. ocean_ring):", idRaw -> {
            String id = LootPoolManager.sanitizeId(idRaw);
            prompt.prompt(player, "<aqua>[SetRing 2/8]</aqua> <yellow>Enter Display Name (MiniMessage supported):", name -> {
                prompt.promptDouble(player, "<aqua>[SetRing 3/8]</aqua> <yellow>Enter Luck bonus (e.g. 0.5):", luck -> {
                    prompt.promptDouble(player, "<aqua>[SetRing 4/8]</aqua> <yellow>Enter Luck Multiplier bonus (e.g. 0.15):", luckMult -> {
                        prompt.promptDouble(player, "<aqua>[SetRing 5/8]</aqua> <yellow>Enter Fishing Speed bonus (e.g. 1.0 = Lure I):", speed -> {
                            prompt.promptDouble(player, "<aqua>[SetRing 6/8]</aqua> <yellow>Enter EXP Multiplier bonus (e.g. 0.25):", expMult -> {
                                prompt.promptDouble(player, "<aqua>[SetRing 7/8]</aqua> <yellow>Enter Sell Multiplier bonus (e.g. 0.25):", sellMult -> {
                                    prompt.promptDouble(player, "<aqua>[SetRing 8/8]</aqua> <yellow>Enter Mutation Luck bonus (e.g. 0.20):", mutLuck -> {
                                        ItemStack hand = player.getInventory().getItemInMainHand();
                                        RingAttributes attrs = new RingAttributes(id, name, luck, luckMult, speed, expMult, sellMult, mutLuck);
                                        if (hand.getType().isAir()) {
                                            ItemStack created = plugin.getRingManager().createNewRing(Material.AMETHYST_SHARD, attrs);
                                            giveOrDrop(player, created);
                                            Messages.send(player, "<green>Fishing Ring <white>" + id + "<green> created, saved, and given to you!");
                                        } else {
                                            plugin.getRingManager().applyRing(hand, attrs);
                                            plugin.getRingManager().savePreset(id, hand);
                                            Messages.send(player, "<green>Fishing Ring <white>" + id + "<green> created and saved as a preset!");
                                        }
                                        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.4f);
                                    }, null);
                                }, null);
                            }, null);
                        }, null);
                    }, null);
                }, null);
            }, null);
        }, null);
    }

    private static void giveOrDrop(Player target, ItemStack item) {
        var leftover = target.getInventory().addItem(item);
        for (ItemStack drop : leftover.values()) {
            target.getWorld().dropItemNaturally(target.getLocation(), drop);
        }
    }
}
