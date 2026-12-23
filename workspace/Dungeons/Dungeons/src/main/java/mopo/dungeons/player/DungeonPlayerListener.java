package mopo.dungeons.player;

import agent.agentLib.permissions.PermissionUtil;
import mopo.dungeons.DungeonsPlugin;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

/**
 * Handles async pre-login loading, join promotion, and quit eviction/saving.
 */
public final class DungeonPlayerListener implements Listener {
    private final DungeonsPlugin plugin;
    private final PlayerDataManager playerDataManager;

    public DungeonPlayerListener(DungeonsPlugin plugin, PlayerDataManager playerDataManager) {
        this.plugin = plugin;
        this.playerDataManager = playerDataManager;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPreLogin(AsyncPlayerPreLoginEvent event) {
        if (event.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED) {
            return;
        }
        playerDataManager.preloadAsync(event.getUniqueId());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent event) {
        playerDataManager.promoteOnJoin(event.getPlayer().getUniqueId(), event.getPlayer().getName());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        playerDataManager.unloadAndSaveAsync(event.getPlayer().getUniqueId());
        PermissionUtil.invalidate(event.getPlayer().getUniqueId());
    }
}
