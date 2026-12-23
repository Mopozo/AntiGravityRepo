package mopo.dungeons.command;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import mopo.dungeons.DungeonsPlugin;

/**
 * Contract for modular Brigadier subcommands attached under {@code /dungeons}.
 */
public interface DungeonSubcommand {
    String name();

    /**
     * Permission node required for help display (empty/null means any {@code dungeons.use} holder).
     */
    String permission();

    /**
     * Human-readable usage line shown in {@code /dungeons help}.
     */
    String usage();

    LiteralArgumentBuilder<CommandSourceStack> build(DungeonsPlugin plugin);
}
