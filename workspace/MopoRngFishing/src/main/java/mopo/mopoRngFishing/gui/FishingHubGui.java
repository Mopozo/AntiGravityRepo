package mopo.mopoRngFishing.gui;

import agent.agentLib.gui.AgentGui;
import agent.agentLib.items.CreateItem;
import agent.agentLib.messages.Messages;
import mopo.mopoRngFishing.MopoRngFishing;
import mopo.mopoRngFishing.model.EffectiveStats;
import mopo.mopoRngFishing.model.PlayerData;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.List;

public class FishingHubGui extends AgentGui {

    private final MopoRngFishing plugin;

    public FishingHubGui(MopoRngFishing plugin) {
        super(45, "<gradient:#00E5FF:#0077FF><bold>RNG Fishing Hub</bold></gradient>");
        this.plugin = plugin;
    }

    @Override
    public void build(Player player) {
        fillBorder(CreateItem.blackGlass());
        PlayerData data = plugin.getPlayerDataManager().get(player);
        EffectiveStats stats = plugin.getStatsCalculator().calculate(player);
        double reqExp = plugin.getPlayerDataManager().getRequiredExp(data.getLevel());

        setItem(13, CreateItem.createItem(
                Material.PLAYER_HEAD,
                "<aqua><bold>" + player.getName() + "'s Fishing Profile",
                List.of(
                        "<gray>Level: <yellow>" + data.getLevel() + " <dark_gray>(" + Messages.numberFormat(data.getExp()) + "/" + Messages.numberFormat(reqExp) + " EXP)",
                        "<gray>Rebirths: <gold>" + data.getRebirths(),
                        "<gray>Total Catches: <white>" + data.getTotalCatches(),
                        "<gray>Balance: <gold>" + plugin.getEconomyManager().format(plugin.getEconomyManager().getBalance(player)),
                        "",
                        "<gray>Final Luck: <aqua><bold>" + Messages.numberFormat(stats.finalLuck()),
                        "<gray>Base Luck: <green>" + Messages.numberFormat(stats.totalBaseLuck()) + " <dark_gray>(Mult " + Messages.numberFormat(stats.luckMultiplier()) + "x)",
                        "<gray>Fishing Speed: <yellow>" + Messages.numberFormat(stats.fishingSpeed()),
                        "<gray>Mutation Luck: <light_purple>" + Messages.numberFormat(stats.mutationLuck()),
                        "<gray>EXP Multiplier: <aqua>" + Messages.numberFormat(stats.expMultiplier()) + "x",
                        "<gray>Sell Multiplier: <gold>" + Messages.numberFormat(stats.sellMultiplier()) + "x",
                        "<gray>Double Catch: <white>" + Messages.numberFormat(stats.doubleCatchChance() * 100) + "%"
                )
        ));

        setItem(20, CreateItem.createItem(
                Material.FISHING_ROD,
                "<green><bold>Rod Skill Tree",
                List.of("<gray>Unlock and upgrade skills on your", "<gray>currently held fishing rod!", "", "<yellow>Click to open")
        ), e -> new SkillTreeGui(plugin).open(player));

        setItem(22, CreateItem.createItem(
                Material.AMETHYST_CLUSTER,
                "<light_purple><bold>Rings",
                List.of("<gray>Equip custom fishing rings for", "<gray>passive luck & speed bonuses!", "", "<gray>Unlocked Slots: <white>" + plugin.getRingManager().getUnlockedSlots(player) + "/" + plugin.getRingManager().getMaxSlots(), "", "<yellow>Click to open")
        ), e -> new RingsGui(plugin, player.getUniqueId(), player.getName()).open(player));

        setItem(24, CreateItem.createItem(
                Material.NETHER_STAR,
                "<gold><bold>Rebirth",
                List.of("<gray>Reset your level & EXP for", "<gray>permanent fishing stat boosts!", "", "<yellow>Click to open")
        ), e -> new RebirthGui(plugin).open(player));

        setItem(29, CreateItem.createItem(
                Material.CHEST,
                "<aqua><bold>Loot Pool",
                List.of("<gray>View all fishing rewards and", "<gray>your live luck-adjusted odds!", "", "<yellow>Click to view")
        ), e -> new LootPoolViewGui(plugin).open(player));

        setItem(31, CreateItem.createItem(
                Material.GOLD_INGOT,
                "<gold><bold>Sell All Fish",
                List.of("<gray>Sell every caught fishing drop", "<gray>in your inventory.", "", "<yellow>Click to sell all")
        ), e -> {
            plugin.getEconomyManager().sellAll(player);
            refresh(player);
        });

        if (player.hasPermission("moporngfishing.admin")) {
            setItem(33, CreateItem.createItem(
                    Material.COMMAND_BLOCK,
                    "<red><bold>Admin: Edit Loot Pool",
                    List.of("<gray>Add, remove, and edit every", "<gray>fishing drop attribute in-game!", "", "<yellow>Click to open editor")
            ), e -> new LootPoolEditorGui(plugin).open(player));
        }
    }
}
