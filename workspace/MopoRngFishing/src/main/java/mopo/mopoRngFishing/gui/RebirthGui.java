package mopo.mopoRngFishing.gui;

import agent.agentLib.gui.AgentGui;
import agent.agentLib.items.CreateItem;
import agent.agentLib.messages.Messages;
import mopo.mopoRngFishing.MopoRngFishing;
import mopo.mopoRngFishing.model.PlayerData;
import mopo.mopoRngFishing.model.RebirthTier;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class RebirthGui extends AgentGui {

    private final MopoRngFishing plugin;

    public RebirthGui(MopoRngFishing plugin) {
        super(45, "<gradient:#FFAA00:#FFFF55><bold>Rebirth</bold></gradient>");
        this.plugin = plugin;
    }

    @Override
    public void build(Player player) {
        fillBorder(CreateItem.blackGlass());
        PlayerData data = plugin.getPlayerDataManager().get(player);
        RebirthTier next = plugin.getRebirthManager().getNextTier(data);
        List<String> missing = plugin.getRebirthManager().getMissingRequirements(player, next);
        boolean ready = missing.isEmpty();

        List<String> reqLore = new ArrayList<>();
        reqLore.add("<gray>Current Rebirth: <gold>#" + data.getRebirths());
        reqLore.add("<gray>Next Rebirth: <yellow>#" + next.tier());
        reqLore.add("");
        reqLore.add("<aqua>Requirements:");
        reqLore.add(checkLine(data.getLevel() >= next.requiredLevel(),
                "Level " + data.getLevel() + "/" + next.requiredLevel()));
        if (next.requiredMoney() > 0) {
            reqLore.add(checkLine(plugin.getEconomyManager().has(player, next.requiredMoney()),
                    "Money " + plugin.getEconomyManager().format(plugin.getEconomyManager().getBalance(player)) + "/" + plugin.getEconomyManager().format(next.requiredMoney())));
        }
        if (next.requiredTotalCatches() > 0) {
            reqLore.add(checkLine(data.getTotalCatches() >= next.requiredTotalCatches(),
                    "Total Catches " + data.getTotalCatches() + "/" + next.requiredTotalCatches()));
        }
        for (Map.Entry<String, Integer> entry : next.requiredDrops().entrySet()) {
            int owned = data.getDropCount(entry.getKey());
            reqLore.add(checkLine(owned >= entry.getValue(),
                    "Drop '" + entry.getKey() + "' " + owned + "/" + entry.getValue()));
        }
        if (next.requiredPermission() != null && !next.requiredPermission().isBlank()) {
            reqLore.add(checkLine(player.hasPermission(next.requiredPermission()),
                    "Permission " + next.requiredPermission()));
        }

        setItem(20, CreateItem.createItem(Material.BOOK, "<yellow><bold>Requirements", reqLore));

        setItem(24, CreateItem.createItem(
                Material.BEACON,
                "<gold><bold>Permanent Rewards",
                List.of(
                        "<gray>Base Luck: <green>+" + Messages.numberFormat(next.rewardBaseLuck()),
                        "<gray>Luck Multiplier: <green>+" + Messages.numberFormat(next.rewardLuckMultiplier()) + "x",
                        "<gray>Fishing Speed: <yellow>+" + Messages.numberFormat(next.rewardFishingSpeed()),
                        "<gray>EXP Multiplier: <aqua>+" + Messages.numberFormat(next.rewardExpMultiplier()) + "x",
                        "<gray>Sell Multiplier: <gold>+" + Messages.numberFormat(next.rewardSellMultiplier()) + "x",
                        "",
                        "<dark_gray>Resets Fishing Level & EXP only.",
                        "<dark_gray>Rod skills, rings & items are kept!"
                )
        ));

        setItem(22, CreateItem.createItem(
                ready ? Material.NETHER_STAR : Material.RED_STAINED_GLASS_PANE,
                ready ? "<green><bold>REBIRTH NOW!" : "<red><bold>Requirements Not Met",
                ready ? List.of("<gray>Click to ascend to <gold>Rebirth #" + next.tier() + "<gray>!")
                        : List.of("<gray>Complete all requirements on", "<gray>the left to rebirth.")
        ), e -> {
            if (plugin.getRebirthManager().tryRebirth(player)) {
                refresh(player);
            }
        });

        setItem(40, CreateItem.createItem(Material.BARRIER, "<red>Back to Hub"), e -> new FishingHubGui(plugin).open(player));
    }

    private String checkLine(boolean ok, String text) {
        return (ok ? "<green>✔ " : "<red>✖ ") + "<gray>" + text;
    }
}
