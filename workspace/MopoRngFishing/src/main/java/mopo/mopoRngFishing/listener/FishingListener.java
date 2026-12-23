package mopo.mopoRngFishing.listener;

import mopo.mopoRngFishing.MopoRngFishing;
import mopo.mopoRngFishing.manager.FishingManager;
import mopo.mopoRngFishing.model.EffectiveStats;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.FishHook;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

public class FishingListener implements Listener {

    private final MopoRngFishing plugin;
    private int defaultMinWaitTicks = 100;
    private int defaultMaxWaitTicks = 600;
    private int minClampedWaitTicks = 8;
    private double speedTicksPerLevel = 100.0;

    public FishingListener(MopoRngFishing plugin) {
        this.plugin = plugin;
        reloadConfigValues();
    }

    public void reloadConfigValues() {
        this.defaultMinWaitTicks = plugin.getConfig().getInt("settings.defaultMinWaitTicks", 100);
        this.defaultMaxWaitTicks = plugin.getConfig().getInt("settings.defaultMaxWaitTicks", 600);
        this.minClampedWaitTicks = Math.max(1, plugin.getConfig().getInt("settings.minClampedWaitTicks", 8));
        this.speedTicksPerLevel = Math.max(1.0, plugin.getConfig().getDouble("settings.speedTicksPerLevel", 100.0));
    }

    @EventHandler
    public void onFish(PlayerFishEvent event) {
        Player player = event.getPlayer();
        EquipmentSlot hand = event.getHand() != null ? event.getHand() : EquipmentSlot.HAND;
        ItemStack rod = player.getInventory().getItem(hand);
        if (!plugin.getRodSkillManager().isUsableFishingRod(rod)) {
            rod = player.getInventory().getItem(EquipmentSlot.HAND);
            if (!plugin.getRodSkillManager().isUsableFishingRod(rod)) {
                rod = player.getInventory().getItem(EquipmentSlot.OFF_HAND);
                if (!plugin.getRodSkillManager().isUsableFishingRod(rod)) {
                    return;
                }
            }
        }

        if (event.getState() == PlayerFishEvent.State.FISHING) {
            applyFishingSpeed(player, rod, event.getHook());
            return;
        }

        if (event.getState() == PlayerFishEvent.State.CAUGHT_FISH) {
            FishHook hook = event.getHook();
            FishingManager.CatchResult result = plugin.getFishingManager().rollCatch(player, rod, hook.getLocation());
            if (result == null) {
                return;
            }
            if (event.getCaught() instanceof Item caughtItem) {
                caughtItem.setItemStack(result.item());
            } else {
                giveOrDrop(player, result.item());
            }
            if (result.doubleCatch()) {
                giveOrDrop(player, result.item().clone());
            }
        }
    }

    private void applyFishingSpeed(Player player, ItemStack rod, FishHook hook) {
        EffectiveStats stats = plugin.getStatsCalculator().calculate(player, rod);
        int vanillaLure = rod.getEnchantmentLevel(Enchantment.LURE);
        double effectiveLure = Math.max(0.0, stats.fishingSpeed()) + vanillaLure;
        if (effectiveLure <= 0.0) {
            return;
        }

        // Disable vanilla double-application so wait time never drops <= 0 (infinite-wait bug).
        hook.setApplyLure(false);

        double linearReduction = effectiveLure * speedTicksPerLevel;
        int newMin;
        int newMax;
        if (linearReduction < defaultMaxWaitTicks - 100.0) {
            newMin = Math.max(minClampedWaitTicks, (int) Math.round(defaultMinWaitTicks - linearReduction));
            newMax = Math.max(newMin + 10, (int) Math.round(defaultMaxWaitTicks - linearReduction));
        } else {
            double excessLevels = effectiveLure - ((defaultMaxWaitTicks - 100.0) / speedTicksPerLevel);
            double tailSpan = Math.max(0.0, 100.0 - minClampedWaitTicks);
            newMax = Math.max(minClampedWaitTicks, minClampedWaitTicks + (int) Math.round(tailSpan / (1.0 + excessLevels * 0.6)));
            newMin = Math.max(minClampedWaitTicks, Math.min(newMax, (int) Math.round(minClampedWaitTicks + (newMax - minClampedWaitTicks) * 0.25)));
        }

        hook.setWaitTime(newMin, newMax);

        double lureFactor = 1.0 / (1.0 + effectiveLure * 0.25);
        int minLure = Math.max(4, (int) Math.round(20.0 * lureFactor));
        int maxLure = Math.max(minLure, (int) Math.round(80.0 * lureFactor));
        hook.setLureTime(minLure, maxLure);
    }

    private void giveOrDrop(Player player, ItemStack item) {
        var leftover = player.getInventory().addItem(item);
        for (ItemStack drop : leftover.values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), drop);
        }
    }
}
