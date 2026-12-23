package mopo.mopoRngFishing.manager;

import agent.agentLib.items.Items;
import agent.agentLib.messages.Messages;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import io.papermc.paper.persistence.PersistentDataContainerView;
import mopo.mopoRngFishing.MopoRngFishing;
import mopo.mopoRngFishing.model.SkillNode;
import mopo.mopoRngFishing.model.StatType;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class RodSkillManager {

    public static final String KEY_PLUGIN_ROD = "plugin_rod";
    private static final String KEY_PREFIX = "rod_skill_";

    private final MopoRngFishing plugin;
    private final EconomyManager economyManager;
    private final NamespacedKey keyPluginRod;
    private final Map<String, SkillNode> nodes = new LinkedHashMap<>();
    private SkillNode[] nodeArray = new SkillNode[0];
    private NamespacedKey[] nodeKeyArray = new NamespacedKey[0];
    private boolean requirePluginRod = true;
    private String defaultRodName = "<gradient:#00E5FF:#0077FF><bold>RNG Fishing Rod</bold></gradient>";

    public RodSkillManager(MopoRngFishing plugin, EconomyManager economyManager) {
        this.plugin = plugin;
        this.economyManager = economyManager;
        this.keyPluginRod = Items.cachedKey(plugin, KEY_PLUGIN_ROD);
        load();
    }

    public void load() {
        nodes.clear();
        this.requirePluginRod = plugin.getConfig().getBoolean("settings.requirePluginRod", true);
        this.defaultRodName = plugin.getConfig().getString(
                "settings.defaultRodName",
                "<gradient:#00E5FF:#0077FF><bold>RNG Fishing Rod</bold></gradient>"
        );
        ConfigurationSection section = plugin.getConfig().getConfigurationSection("skillTree");
        if (section != null) {
            for (String key : section.getKeys(false)) {
                ConfigurationSection sub = section.getConfigurationSection(key);
                if (sub == null) continue;
                Material icon = Material.matchMaterial(sub.getString("icon", "FISHING_ROD"));
                if (icon == null) icon = Material.FISHING_ROD;
                StatType statType = StatType.fromKey(sub.getString("statType", "LUCK"));
                if (statType == null) statType = StatType.LUCK;
                SkillNode node = new SkillNode(
                        key,
                        sub.getString("name", key),
                        icon,
                        sub.getInt("slot", 0),
                        statType,
                        sub.getInt("maxTier", 5),
                        sub.getDouble("unlockCost", 250.0),
                        sub.getDouble("baseUpgradeCost", 500.0),
                        sub.getDouble("costMultiplier", 1.7),
                        sub.getDouble("valuePerTier", 0.1),
                        sub.getStringList("prerequisites"),
                        sub.getStringList("description")
                );
                nodes.put(node.getId(), node);
            }
        }
        int count = nodes.size();
        this.nodeArray = new SkillNode[count];
        this.nodeKeyArray = new NamespacedKey[count];
        int i = 0;
        for (SkillNode node : nodes.values()) {
            this.nodeArray[i] = node;
            this.nodeKeyArray[i] = Items.cachedKey(plugin, KEY_PREFIX + node.getId());
            i++;
        }
    }

    public boolean isFishingRod(ItemStack item) {
        return item != null && item.getType() == Material.FISHING_ROD;
    }

    public boolean isPluginRod(ItemStack item) {
        if (!isFishingRod(item)) {
            return false;
        }
        Boolean val = item.getPersistentDataContainer().get(keyPluginRod, PersistentDataType.BOOLEAN);
        return Boolean.TRUE.equals(val);
    }

    public boolean isRequirePluginRod() {
        return requirePluginRod;
    }

    public boolean isUsableFishingRod(ItemStack item) {
        return requirePluginRod ? isPluginRod(item) : isFishingRod(item);
    }

    public boolean makePluginRod(ItemStack item, String customName) {
        if (!isFishingRod(item)) {
            return false;
        }
        Items.setBoolean(item, plugin, KEY_PLUGIN_ROD, true);
        if (customName != null && !customName.isBlank()) {
            item.setData(DataComponentTypes.CUSTOM_NAME, Messages.simpleComponent("<i:false>" + customName));
        } else if (!item.hasData(DataComponentTypes.CUSTOM_NAME)) {
            item.setData(DataComponentTypes.CUSTOM_NAME, Messages.simpleComponent("<i:false>" + defaultRodName));
        }
        refreshRodLore(item);
        return true;
    }

    public ItemStack createPluginRod(String customName) {
        ItemStack rod = ItemStack.of(Material.FISHING_ROD);
        makePluginRod(rod, customName);
        return rod;
    }

    public Collection<SkillNode> getNodes() {
        return nodes.values();
    }

    public List<String> getNodeIds() {
        return new ArrayList<>(nodes.keySet());
    }

    public SkillNode getNode(String id) {
        return id == null ? null : nodes.get(id.toLowerCase());
    }

    public int getTier(ItemStack rod, String nodeId) {
        if (!isUsableFishingRod(rod)) return 0;
        return Math.max(0, Items.getInt(rod, plugin, KEY_PREFIX + nodeId.toLowerCase(), 0));
    }

    public void setTier(ItemStack rod, String nodeId, int tier) {
        if (!isFishingRod(rod)) return;
        if (!isPluginRod(rod)) {
            Items.setBoolean(rod, plugin, KEY_PLUGIN_ROD, true);
        }
        SkillNode node = getNode(nodeId);
        int clamped = node != null ? Math.max(0, Math.min(node.getMaxTier(), tier)) : Math.max(0, tier);
        Items.setInt(rod, plugin, KEY_PREFIX + nodeId.toLowerCase(), clamped);
        refreshRodLore(rod);
    }

    public void resetSkills(ItemStack rod) {
        if (!isUsableFishingRod(rod)) return;
        for (SkillNode node : nodeArray) {
            Items.removeKey(rod, plugin, KEY_PREFIX + node.getId());
        }
        refreshRodLore(rod);
    }

    public boolean hasPrerequisites(ItemStack rod, SkillNode node) {
        for (String prereq : node.getPrerequisites()) {
            if (getTier(rod, prereq) <= 0) {
                return false;
            }
        }
        return true;
    }

    public EnumMap<StatType, Double> getRodBonuses(ItemStack rod) {
        EnumMap<StatType, Double> bonuses = new EnumMap<>(StatType.class);
        if (!isUsableFishingRod(rod)) {
            return bonuses;
        }
        PersistentDataContainerView pdc = rod.getPersistentDataContainer();
        for (int i = 0; i < nodeArray.length; i++) {
            Integer rawTier = pdc.get(nodeKeyArray[i], PersistentDataType.INTEGER);
            if (rawTier != null && rawTier > 0) {
                SkillNode node = nodeArray[i];
                bonuses.merge(node.getStatType(), node.getValuePerTier() * rawTier, Double::sum);
            }
        }
        return bonuses;
    }

    public boolean tryUnlockOrUpgrade(Player player, ItemStack rod, SkillNode node) {
        if (!isUsableFishingRod(rod)) {
            Messages.send(player, requirePluginRod
                    ? "<red>You must hold a MopoRngFishing Rod to upgrade its skill tree."
                    : "<red>You must hold a fishing rod to upgrade its skill tree.");
            return false;
        }
        int current = getTier(rod, node.getId());
        if (current >= node.getMaxTier()) {
            Messages.send(player, "<yellow>" + node.getName() + " <gray>is already maxed out!");
            return false;
        }
        if (!hasPrerequisites(rod, node)) {
            Messages.send(player, "<red>You must unlock the prerequisite skill(s) first!");
            return false;
        }
        double cost = node.getCostForNextTier(current);
        if (!economyManager.has(player, cost)) {
            Messages.send(player, "<red>You need <gold>" + economyManager.format(cost) + "<red> to " + (current == 0 ? "unlock" : "upgrade") + " this skill.");
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.7f, 1.0f);
            return false;
        }
        if (!economyManager.withdraw(player, cost)) {
            Messages.send(player, "<red>Transaction failed.");
            return false;
        }

        int nextTier = current + 1;
        setTier(rod, node.getId(), nextTier);
        if (current == 0) {
            Messages.send(player, "<green>Unlocked " + node.getName() + " <white>(Tier 1/" + node.getMaxTier() + ") <gray>for <gold>" + economyManager.format(cost) + "<gray>!");
        } else {
            Messages.send(player, "<green>Upgraded " + node.getName() + " <white>(Tier " + nextTier + "/" + node.getMaxTier() + ") <gray>for <gold>" + economyManager.format(cost) + "<gray>!");
        }
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.5f);
        return true;
    }

    public void refreshRodLore(ItemStack rod) {
        if (!isFishingRod(rod)) return;
        List<Component> lore = new ArrayList<>();
        lore.add(Messages.simpleComponent("<i:false><dark_gray>MopoRngFishing Rod"));
        PersistentDataContainerView pdc = rod.getPersistentDataContainer();
        boolean any = false;
        for (int i = 0; i < nodeArray.length; i++) {
            Integer rawTier = pdc.get(nodeKeyArray[i], PersistentDataType.INTEGER);
            if (rawTier != null && rawTier > 0) {
                SkillNode node = nodeArray[i];
                if (!any) {
                    lore.add(Messages.simpleComponent("<i:false>"));
                    lore.add(Messages.simpleComponent("<i:false><aqua>Skill Tree Bonuses:"));
                    any = true;
                }
                double bonus = node.getValuePerTier() * rawTier;
                String suffix = node.getStatType() == StatType.DOUBLE_CATCH
                        ? Messages.numberFormat(bonus * 100) + "%"
                        : (node.getStatType().isMultiplier() ? Messages.numberFormat(bonus) + "x" : Messages.numberFormat(bonus));
                lore.add(Messages.simpleComponent("<i:false><gray>• " + node.getName() + " <dark_gray>[" + rawTier + "/" + node.getMaxTier() + "] <green>+" + suffix));
            }
        }
        lore.add(Messages.simpleComponent("<i:false>"));
        lore.add(Messages.simpleComponent("<i:false><yellow>Use <white>/skills<yellow> to upgrade this rod!"));
        rod.setData(DataComponentTypes.LORE, ItemLore.lore(lore));
    }
}
