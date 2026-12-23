package mopo.mopoRngFishing.manager;

import agent.agentLib.economy.EconomyBridge;
import agent.agentLib.items.Items;
import agent.agentLib.messages.Messages;
import mopo.mopoRngFishing.MopoRngFishing;
import mopo.mopoRngFishing.model.PlayerData;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

public class EconomyManager {

    public static final String KEY_SELL_VALUE = "sell_value";

    private final MopoRngFishing plugin;
    private final PlayerDataManager playerDataManager;
    private final EconomyBridge bridge;

    public EconomyManager(MopoRngFishing plugin, PlayerDataManager playerDataManager) {
        this.plugin = plugin;
        this.playerDataManager = playerDataManager;
        this.bridge = new EconomyBridge(new EconomyBridge.FallbackEconomy() {
            @Override
            public double getBalance(OfflinePlayer player) {
                return playerDataManager.loadOfflineSnapshot(player.getUniqueId(), player.getName()).getFallbackBalance();
            }

            @Override
            public void deposit(OfflinePlayer player, double amount) {
                if (playerDataManager.isOnlineCached(player.getUniqueId())) {
                    PlayerData data = playerDataManager.getOrLoad(player.getUniqueId(), player.getName());
                    data.setFallbackBalance(data.getFallbackBalance() + amount);
                    return;
                }
                PlayerData data = playerDataManager.loadOfflineSnapshot(player.getUniqueId(), player.getName());
                data.setFallbackBalance(data.getFallbackBalance() + amount);
                playerDataManager.saveAsync(data);
            }

            @Override
            public boolean withdraw(OfflinePlayer player, double amount) {
                if (playerDataManager.isOnlineCached(player.getUniqueId())) {
                    PlayerData data = playerDataManager.getOrLoad(player.getUniqueId(), player.getName());
                    if (data.getFallbackBalance() < amount) {
                        return false;
                    }
                    data.setFallbackBalance(data.getFallbackBalance() - amount);
                    return true;
                }
                PlayerData data = playerDataManager.loadOfflineSnapshot(player.getUniqueId(), player.getName());
                if (data.getFallbackBalance() < amount) {
                    return false;
                }
                data.setFallbackBalance(data.getFallbackBalance() - amount);
                playerDataManager.saveAsync(data);
                return true;
            }
        });
    }

    public boolean hasVault() {
        return bridge.hasVault();
    }

    public double getBalance(OfflinePlayer player) {
        return bridge.getBalance(player);
    }

    public boolean has(OfflinePlayer player, double amount) {
        return bridge.has(player, amount);
    }

    public boolean withdraw(OfflinePlayer player, double amount) {
        return bridge.withdraw(player, amount);
    }

    public void deposit(OfflinePlayer player, double amount) {
        bridge.deposit(player, amount);
    }

    public String format(double amount) {
        return bridge.format(amount);
    }

    public double getSellValue(ItemStack item) {
        if (item == null || item.getType().isAir()) {
            return 0.0;
        }
        return Items.getDouble(item, plugin, KEY_SELL_VALUE, 0.0);
    }

    public void sellHand(Player player) {
        ItemStack hand = player.getInventory().getItemInMainHand();
        double unitValue = getSellValue(hand);
        if (unitValue <= 0) {
            Messages.send(player, "<red>The item in your hand cannot be sold as a fishing drop.");
            return;
        }
        int amount = hand.getAmount();
        double total = unitValue * amount;
        player.getInventory().setItemInMainHand(null);
        deposit(player, total);
        Messages.send(player, "<green>Sold <white>" + amount + "x</white> catch for <gold>" + format(total) + "<green>!");
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.7f, 1.3f);
    }

    public void sellAll(Player player) {
        PlayerInventory inv = player.getInventory();
        double totalValue = 0.0;
        int totalItems = 0;

        for (int slot = 0; slot < inv.getSize(); slot++) {
            ItemStack item = inv.getItem(slot);
            double unitValue = getSellValue(item);
            if (unitValue > 0) {
                int amount = item.getAmount();
                totalValue += unitValue * amount;
                totalItems += amount;
                inv.setItem(slot, null);
            }
        }

        if (totalItems == 0) {
            Messages.send(player, "<red>You don't have any sellable fishing drops in your inventory.");
            return;
        }

        deposit(player, totalValue);
        Messages.send(player, "<green>Sold <white>" + totalItems + "</white> fishing drop(s) for <gold>" + format(totalValue) + "<green>!");
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.4f);
    }
}
