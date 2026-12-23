package mopo.mopoDungeons.command;

import agent.agentLib.commands.CommandFallbacks;
import agent.agentLib.messages.Messages;
import agent.agentLib.tabComplete.TabComplete;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import mopo.mopoDungeons.MopoDungeons;
import mopo.mopoDungeons.structure.MarkerItemHelper;
import mopo.mopoDungeons.structure.ParsedStructureTemplate;
import mopo.mopoDungeons.structure.SelectionManager;
import org.bukkit.block.Block;
import org.bukkit.block.structure.StructureRotation;
import org.bukkit.entity.Player;

import java.io.IOException;
import java.util.List;
import java.util.Locale;

public final class StructureCommands {

    private StructureCommands() {}

    public static LiteralArgumentBuilder<CommandSourceStack> build(MopoDungeons plugin, String rootLiteral) {
        return Commands.literal(rootLiteral)
                .requires(src -> src.getSender().hasPermission("mopodungeons.structure")
                        || src.getSender().hasPermission("mopodungeons.admin"))
                .executes(CommandFallbacks.usage("<gold>Usage: /" + rootLiteral + " <wand|pos1|pos2|create|load|delete|list|info|jigsaw|marker>"))
                .then(Commands.literal("wand").executes(ctx -> {
                    Player p = CommandFallbacks.requirePlayer(ctx.getSource());
                    if (p == null) return 0;
                    p.getInventory().addItem(MarkerItemHelper.createSelectionWand(plugin));
                    Messages.send(p, "<green>Given the Dungeon Structure Wand.");
                    return 1;
                }))
                .then(Commands.literal("pos1").executes(ctx -> {
                    Player p = CommandFallbacks.requirePlayer(ctx.getSource());
                    if (p == null) return 0;
                    plugin.getSelectionManager().setPos1(p.getUniqueId(), p.getLocation());
                    Block b = p.getLocation().getBlock();
                    Messages.send(p, "<gold>Pos1 set: <white>" + b.getX() + ", " + b.getY() + ", " + b.getZ());
                    return 1;
                }))
                .then(Commands.literal("pos2").executes(ctx -> {
                    Player p = CommandFallbacks.requirePlayer(ctx.getSource());
                    if (p == null) return 0;
                    plugin.getSelectionManager().setPos2(p.getUniqueId(), p.getLocation());
                    Block b = p.getLocation().getBlock();
                    Messages.send(p, "<gold>Pos2 set: <white>" + b.getX() + ", " + b.getY() + ", " + b.getZ());
                    return 1;
                }))
                .then(Commands.literal("create")
                        .executes(CommandFallbacks.usage("<gold>Usage: /" + rootLiteral + " create <name>"))
                        .then(Commands.argument("name", StringArgumentType.word())
                                .executes(ctx -> {
                                    Player p = CommandFallbacks.requirePlayer(ctx.getSource());
                                    if (p == null) return 0;
                                    String name = StringArgumentType.getString(ctx, "name");
                                    SelectionManager.Selection sel = plugin.getSelectionManager().get(p.getUniqueId());
                                    if (sel == null || !sel.isComplete()) {
                                        Messages.send(p, "<red>Set both pos1 and pos2 first using <white>/" + rootLiteral + " wand<red>.");
                                        return 0;
                                    }
                                    try {
                                        ParsedStructureTemplate tpl = plugin.getStructureRepository()
                                                .createCustomStructure(name, sel.getPos1(), sel.getPos2());
                                        Messages.send(p, "<green>Saved room structure <white>" + tpl.getKey()
                                                + " <gray>(" + tpl.getSize().getBlockX() + "x" + tpl.getSize().getBlockY() + "x" + tpl.getSize().getBlockZ() + ")");
                                        Messages.send(p, "<gray>Doors: <aqua>" + tpl.getDoorJigsaws(plugin.getConfigManager().getDoorJigsawTags()).size()
                                                + " <gray>| Jigsaws: <white>" + tpl.getJigsaws().size()
                                                + " <gray>| DATA: <yellow>" + tpl.getDataBlocks().size()
                                                + " <gray>| Containers: <gold>" + tpl.getContainers().size());
                                        return 1;
                                    } catch (IllegalArgumentException | IOException ex) {
                                        Messages.send(p, "<red>Failed to create structure: " + ex.getMessage());
                                        return 0;
                                    }
                                })))
                .then(Commands.literal("load")
                        .executes(CommandFallbacks.usage("<gold>Usage: /" + rootLiteral + " load <key> [rotation]"))
                        .then(Commands.argument("key", StringArgumentType.word())
                                .suggests((ctx, b) -> TabComplete.suggest(b, plugin.getStructureRepository().getAllKeys()))
                                .executes(ctx -> paste(plugin, ctx.getSource(), StringArgumentType.getString(ctx, "key"), StructureRotation.NONE))
                                .then(Commands.argument("rotation", StringArgumentType.word())
                                        .suggests((ctx, b) -> TabComplete.suggest(b, "NONE", "CLOCKWISE_90", "CLOCKWISE_180", "COUNTERCLOCKWISE_90"))
                                        .executes(ctx -> {
                                            StructureRotation rot;
                                            try {
                                                rot = StructureRotation.valueOf(StringArgumentType.getString(ctx, "rotation").toUpperCase(Locale.ROOT));
                                            } catch (IllegalArgumentException ignored) {
                                                Messages.send(ctx.getSource().getSender(), "<red>Invalid rotation.");
                                                return 0;
                                            }
                                            return paste(plugin, ctx.getSource(), StringArgumentType.getString(ctx, "key"), rot);
                                        }))))
                .then(Commands.literal("delete")
                        .executes(CommandFallbacks.usage("<gold>Usage: /" + rootLiteral + " delete <name>"))
                        .then(Commands.argument("name", StringArgumentType.word())
                                .suggests((ctx, b) -> TabComplete.suggest(b, plugin.getStructureRepository().getCustomKeys()))
                                .executes(ctx -> {
                                    String name = StringArgumentType.getString(ctx, "name");
                                    boolean ok = plugin.getStructureRepository().deleteCustomStructure(name);
                                    Messages.send(ctx.getSource().getSender(), ok
                                            ? "<green>Deleted custom structure <white>" + name + "<green>."
                                            : "<red>Custom structure not found: " + name);
                                    return ok ? 1 : 0;
                                })))
                .then(Commands.literal("list").executes(ctx -> {
                    List<String> custom = plugin.getStructureRepository().getCustomKeys();
                    List<String> vanilla = plugin.getStructureRepository().getVanillaKeys();
                    Messages.send(ctx.getSource().getSender(), "<gold>Custom .nbt (" + custom.size() + "): <white>"
                            + (custom.isEmpty() ? "none" : String.join(", ", custom)));
                    Messages.send(ctx.getSource().getSender(), "<aqua>Vanilla Keys (" + vanilla.size() + "): <white>"
                            + String.join(", ", vanilla));
                    return 1;
                }))
                .then(Commands.literal("info")
                        .executes(CommandFallbacks.usage("<gold>Usage: /" + rootLiteral + " info <key>"))
                        .then(Commands.argument("key", StringArgumentType.word())
                                .suggests((ctx, b) -> TabComplete.suggest(b, plugin.getStructureRepository().getAllKeys()))
                                .executes(ctx -> {
                                    String key = StringArgumentType.getString(ctx, "key");
                                    ParsedStructureTemplate tpl = plugin.getStructureRepository().loadTemplate(key);
                                    if (tpl == null) {
                                        Messages.send(ctx.getSource().getSender(), "<red>Structure not found: " + key);
                                        return 0;
                                    }
                                    Messages.send(ctx.getSource().getSender(), "<aqua><bold>" + tpl.getKey()
                                            + " <gray>(" + tpl.getSize().getBlockX() + "x" + tpl.getSize().getBlockY() + "x" + tpl.getSize().getBlockZ() + ")");
                                    Messages.send(ctx.getSource().getSender(), "<gray>Doors: <aqua>" + tpl.getDoorJigsaws(plugin.getConfigManager().getDoorJigsawTags()).size()
                                            + " <gray>| Total Jigsaws: <white>" + tpl.getJigsaws().size()
                                            + " <gray>| DATA Blocks: <yellow>" + tpl.getDataBlocks().size()
                                            + " <gray>| Containers: <gold>" + tpl.getContainers().size());
                                    return 1;
                                })))
                .then(Commands.literal("jigsaw")
                        .executes(CommandFallbacks.usage("<gold>Usage: /" + rootLiteral + " jigsaw <door|vanilla_door|mob|boss|loot|spawn>"))
                        .then(Commands.argument("preset", StringArgumentType.word())
                                .suggests((ctx, b) -> TabComplete.suggest(b, "door", "vanilla_door", "mob", "boss", "loot", "spawn"))
                                .executes(ctx -> {
                                    Player p = CommandFallbacks.requirePlayer(ctx.getSource());
                                    if (p == null) return 0;
                                    String preset = StringArgumentType.getString(ctx, "preset");
                                    p.getInventory().addItem(MarkerItemHelper.createJigsawItem(preset));
                                    Messages.send(p, "<green>Given pre-configured Jigsaw block: <white>" + preset);
                                    return 1;
                                })))
                .then(Commands.literal("marker")
                        .executes(CommandFallbacks.usage("<gold>Usage: /" + rootLiteral + " marker <mob|boss|loot|barrel|spawn> [extra]"))
                        .then(Commands.argument("type", StringArgumentType.word())
                                .suggests((ctx, b) -> TabComplete.suggest(b, "mob", "boss", "loot", "barrel", "spawn"))
                                .executes(ctx -> placeMarker(ctx.getSource(), StringArgumentType.getString(ctx, "type"), null))
                                .then(Commands.argument("extra", StringArgumentType.word())
                                        .executes(ctx -> placeMarker(ctx.getSource(),
                                                StringArgumentType.getString(ctx, "type"),
                                                StringArgumentType.getString(ctx, "extra"))))));
    }

    private static int paste(MopoDungeons plugin, CommandSourceStack src, String key, StructureRotation rot) {
        Player p = CommandFallbacks.requirePlayer(src);
        if (p == null) return 0;
        boolean ok = plugin.getStructureRepository().pasteStructure(key, p.getLocation().toBlockLocation(), rot);
        Messages.send(p, ok ? "<green>Pasted <white>" + key + "<green> (" + rot.name() + ")." : "<red>Failed to load: " + key);
        return ok ? 1 : 0;
    }

    private static int placeMarker(CommandSourceStack src, String type, String extra) {
        Player p = CommandFallbacks.requirePlayer(src);
        if (p == null) return 0;
        String metadata = extra != null && !extra.isBlank() ? type + ":" + extra : type;
        Block target = p.getTargetBlockExact(6);
        if (target == null) target = p.getLocation().getBlock();
        MarkerItemHelper.placeDataStructureMarker(target, metadata);
        Messages.send(p, "<green>Placed DATA structure marker <white>" + metadata + " <gray>at "
                + target.getX() + ", " + target.getY() + ", " + target.getZ());
        return 1;
    }
}
