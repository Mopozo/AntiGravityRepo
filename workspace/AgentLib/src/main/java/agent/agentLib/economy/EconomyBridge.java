package agent.agentLib.economy;

import agent.agentLib.messages.Messages;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.RegisteredServiceProvider;

public class EconomyBridge {

    public interface FallbackEconomy {
        double getBalance(OfflinePlayer player);
        void deposit(OfflinePlayer player, double amount);
        boolean withdraw(OfflinePlayer player, double amount);
    }

    private Economy vaultEconomy;
    private final FallbackEconomy fallback;

    public EconomyBridge(FallbackEconomy fallback) {
        this.fallback = fallback;
        hookVault();
    }

    public boolean hookVault() {
        if (Bukkit.getPluginManager().getPlugin("Vault") == null) {
            vaultEconomy = null;
            return false;
        }
        RegisteredServiceProvider<Economy> rsp = Bukkit.getServicesManager().getRegistration(Economy.class);
        if (rsp == null) {
            vaultEconomy = null;
            return false;
        }
        vaultEconomy = rsp.getProvider();
        return vaultEconomy != null;
    }

    public boolean hasVault() {
        return vaultEconomy != null;
    }

    public double getBalance(OfflinePlayer player) {
        if (vaultEconomy != null) {
            return vaultEconomy.getBalance(player);
        }
        return fallback != null ? fallback.getBalance(player) : 0.0;
    }

    public boolean has(OfflinePlayer player, double amount) {
        if (amount <= 0) {
            return true;
        }
        return getBalance(player) >= amount;
    }

    public boolean withdraw(OfflinePlayer player, double amount) {
        if (amount <= 0) {
            return true;
        }
        if (vaultEconomy != null) {
            return vaultEconomy.withdrawPlayer(player, amount).transactionSuccess();
        }
        return fallback != null && fallback.withdraw(player, amount);
    }

    public void deposit(OfflinePlayer player, double amount) {
        if (amount <= 0) {
            return;
        }
        if (vaultEconomy != null) {
            vaultEconomy.depositPlayer(player, amount);
            return;
        }
        if (fallback != null) {
            fallback.deposit(player, amount);
        }
    }

    public String format(double amount) {
        if (vaultEconomy != null) {
            return vaultEconomy.format(amount);
        }
        return "$" + Messages.numberFormat(amount);
    }
}
