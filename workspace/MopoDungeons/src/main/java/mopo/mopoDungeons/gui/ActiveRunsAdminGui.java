package mopo.mopoDungeons.gui;

import agent.agentLib.gui.PaginatedGui;
import agent.agentLib.items.CreateItem;
import agent.agentLib.messages.Messages;
import mopo.mopoDungeons.MopoDungeons;
import mopo.mopoDungeons.instance.DungeonRun;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

public class ActiveRunsAdminGui extends PaginatedGui<DungeonRun> {
    private final MopoDungeons plugin;

    public ActiveRunsAdminGui(MopoDungeons plugin) {
        super(54, "<green><bold>Active Dungeon Runs");
        this.plugin = plugin;
    }

    @Override
    protected List<DungeonRun> getEntries(Player player) {
        return new ArrayList<>(plugin.getRunManager().getActiveRuns());
    }

    @Override
    protected int[] getContentSlots() {
        return GuiHelper.CONTENT_SLOTS_54;
    }

    @Override
    protected void buildBackground(Player player) {
        fillBorder(GuiHelper.borderGlass());
    }

    @Override
    protected ItemStack renderEntry(Player player, DungeonRun run) {
        return CreateItem.createItem(
                Material.COMPASS,
                run.getDungeon().getDisplayName() + " <gray>(" + run.getFloor().getId() + ")",
                List.of(
                        "<gray>Players: <white>" + run.getPlayers().size(),
                        "<gray>Rooms: <aqua>" + (run.getLayout() != null ? run.getLayout().getRooms().size() : 0),
                        "<gray>Mobs: <red>" + run.getKilledMobs() + "/" + run.getTotalMobs(),
                        "<gray>Chests: <gold>" + run.getOpenedChestCount() + "/" + run.getTotalChests(),
                        "<gray>Time Left: <yellow>" + Messages.timeToStringShort(run.getRemainingSeconds()),
                        "",
                        "<yellow>Left-Click: <white>Teleport to inspect",
                        "<red>Shift+Right-Click: <white>Force-end run"
                )
        );
    }

    @Override
    protected void onEntryClick(Player player, DungeonRun run, InventoryClickEvent event) {
        if (event.isShiftClick() && event.isRightClick()) {
            plugin.getRunManager().endRun(run, true);
            Messages.send(player, "<red>Force-ended dungeon run.");
            refresh(player);
        } else if (event.isLeftClick() && run.getSpawnLocation() != null) {
            player.closeInventory();
            player.teleport(run.getSpawnLocation());
        }
    }

    @Override
    protected void buildControls(Player player) {
        setItem(45, GuiHelper.backButton(), e -> new MasterDungeonAdminGui(plugin).open(player));
    }
}
