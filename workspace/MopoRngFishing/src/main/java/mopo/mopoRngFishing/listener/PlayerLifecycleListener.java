package mopo.mopoRngFishing.listener;

import mopo.mopoRngFishing.MopoRngFishing;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.UUID;

public class PlayerLifecycleListener implements Listener {

    private final MopoRngFishing plugin;

    public PlayerLifecycleListener(MopoRngFishing plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPreLogin(AsyncPlayerPreLoginEvent event) {
        if (event.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED) {
            return;
        }
        UUID uuid = event.getUniqueId();
        plugin.getPlayerDataManager().preloadAsync(uuid, event.getName());
        plugin.getRingManager().preloadRingBufferAsync(uuid);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        plugin.getPlayerDataManager().onPlayerJoin(event.getPlayer());
        plugin.getRingManager().onPlayerJoin(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        plugin.getRingManager().unloadRingBuffer(uuid);
        plugin.getPlayerDataManager().unload(uuid);
    }
}
