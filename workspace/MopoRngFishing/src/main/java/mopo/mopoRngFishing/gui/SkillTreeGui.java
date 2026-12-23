package mopo.mopoRngFishing.gui;

import agent.agentLib.gui.AgentGui;
import agent.agentLib.items.CreateItem;
import agent.agentLib.items.Items;
import agent.agentLib.messages.Messages;
import mopo.mopoRngFishing.MopoRngFishing;
import mopo.mopoRngFishing.model.SkillNode;
import mopo.mopoRngFishing.model.StatType;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

public class SkillTreeGui extends AgentGui {

    private final MopoRngFishing plugin;

    public SkillTreeGui(MopoRngFishing plugin) {
        super(54, "<green><bold>Fishing Rod Skill Tree</bold></green>");
        this.plugin = plugin;
    }

    @Override
    public void build(Player player) {
        fillEmpty(CreateItem.emptyName(Material.GRAY_STAINED_GLASS_PANE));
        fillBorder(CreateItem.blackGlass());

        ItemStack rod = player.getInventory().getItemInMainHand();
        if (!plugin.getRodSkillManager().isUsableFishingRod(rod)) {
            boolean requirePlugin = plugin.getRodSkillManager().isRequirePluginRod();
            List<String> msg = new java.util.ArrayList<>();
            msg.add("<gray>Skill trees are stored per Fishing Rod.");
            msg.add(requirePlugin
                    ? "<gray>Hold a MopoRngFishing Rod in your main hand"
                    : "<gray>Hold a fishing rod in your main hand");
            msg.add("<gray>and reopen <white>/skills<gray>.");
            if (requirePlugin && (player.hasPermission("moporngfishing.admin.setrod") || player.hasPermission("moporngfishing.admin"))) {
                msg.add("");
                msg.add("<yellow>Admin: Use <white>/setrod<yellow> on a held rod.");
            }
            setItem(22, CreateItem.createItem(
                    Material.BARRIER,
                    requirePlugin ? "<red><bold>Hold a Plugin Fishing Rod!" : "<red><bold>Hold a Fishing Rod!",
                    msg
            ));
            setItem(49, CreateItem.createItem(Material.ARROW, "<red>Back to Hub"), e -> new FishingHubGui(plugin).open(player));
            return;
        }

        // Subtle tree connector glass panes
        int[] connectors = {13, 21, 23, 29, 31, 33, 38, 42};
        for (int slot : connectors) {
            setItem(slot, CreateItem.emptyName(Material.LIGHT_BLUE_STAINED_GLASS_PANE));
        }

        for (SkillNode node : plugin.getRodSkillManager().getNodes()) {
            int currentTier = plugin.getRodSkillManager().getTier(rod, node.getId());
            boolean prereqsMet = plugin.getRodSkillManager().hasPrerequisites(rod, node);
            boolean maxed = currentTier >= node.getMaxTier();
            double cost = node.getCostForNextTier(currentTier);

            List<String> lore = new ArrayList<>();
            for (String line : node.getDescription()) {
                lore.add(line);
            }
            lore.add("");
            lore.add("<gray>Tier: <white>" + currentTier + "/" + node.getMaxTier());
            String perTier = node.getStatType() == StatType.DOUBLE_CATCH
                    ? Messages.numberFormat(node.getValuePerTier() * 100) + "%"
                    : (node.getStatType().isMultiplier() ? Messages.numberFormat(node.getValuePerTier()) + "x" : Messages.numberFormat(node.getValuePerTier()));
            lore.add("<gray>Bonus/Tier: <green>+" + perTier + " " + node.getStatType().getDisplayName());
            if (!node.getPrerequisites().isEmpty()) {
                lore.add("<gray>Requires: <yellow>" + String.join(", ", node.getPrerequisites()));
            }
            lore.add("");

            Material iconMat = node.getIcon();
            String prefix;
            if (maxed) {
                prefix = "<gold>[MAXED] ";
                lore.add("<gold><bold>MAX TIER REACHED");
            } else if (!prereqsMet) {
                iconMat = Material.RED_STAINED_GLASS_PANE;
                prefix = "<red>[LOCKED] ";
                lore.add("<red>Unlock prerequisite skill(s) first.");
            } else if (currentTier == 0) {
                prefix = "<yellow>[UNLOCK] ";
                lore.add("<gray>Initial Unlock Cost: <gold>" + plugin.getEconomyManager().format(cost));
                lore.add("<yellow>Click to unlock Tier 1!");
            } else {
                prefix = "<green>[UPGRADE] ";
                lore.add("<gray>Next Upgrade Cost: <gold>" + plugin.getEconomyManager().format(cost));
                lore.add("<green>Click to upgrade to Tier " + (currentTier + 1) + "!");
            }

            ItemStack item = CreateItem.createItem(iconMat, prefix + node.getName(), lore);
            if (currentTier > 0) {
                Items.glowItem(item, true);
            }

            setItem(node.getSlot(), item, e -> {
                ItemStack currentRod = player.getInventory().getItemInMainHand();
                if (plugin.getRodSkillManager().tryUnlockOrUpgrade(player, currentRod, node)) {
                    refresh(player);
                }
            });
        }

        setItem(49, CreateItem.createItem(Material.ARROW, "<red>Back to Hub"), e -> new FishingHubGui(plugin).open(player));
        setItem(53, CreateItem.createItem(
                Material.GOLD_INGOT,
                "<gold>Your Balance",
                List.of("<white>" + plugin.getEconomyManager().format(plugin.getEconomyManager().getBalance(player)))
        ));
    }
}
