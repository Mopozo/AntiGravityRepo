package agent.agentLib;

import agent.agentLib.gui.GuiListener;
import agent.agentLib.input.ChatPromptManager;
import agent.agentLib.particles.ParticleAnimations;
import agent.agentLib.permissions.PermissionUtil;
import agent.agentLib.yml.AgentYaml;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;

public final class AgentLib extends JavaPlugin {

    public static AgentLib INSTANCE;
    private File bufferFolder;
    private File rngFolder;
    private ChatPromptManager chatPromptManager;

    @Override
    public void onEnable() {
        INSTANCE = this;
        saveDefaultConfig();

        bufferFolder = new File(INSTANCE.getDataFolder(), "Buffers");
        rngFolder = new File(INSTANCE.getDataFolder(), "RngPools");
        if (!bufferFolder.exists()) {
            bufferFolder.mkdirs();
        }
        if (!rngFolder.exists()) {
            rngFolder.mkdirs();
        }

        chatPromptManager = new ChatPromptManager(this);
        getServer().getPluginManager().registerEvents(new GuiListener(), this);
        getServer().getPluginManager().registerEvents(chatPromptManager, this);
        getServer().getPluginManager().registerEvents(new Listener() {
            @EventHandler
            public void onQuit(PlayerQuitEvent event) {
                PermissionUtil.invalidate(event.getPlayer().getUniqueId());
            }
        }, this);

        getLogger().info(String.format("[%s] Enabled Version %s", getPluginMeta().getName(), getPluginMeta().getVersion()));
    }

    @Override
    public void onDisable() {
        ParticleAnimations.shutdown();
        PermissionUtil.clearCache();
        AgentYaml.shutdownIoExecutor();
        getLogger().info(String.format("[%s] Disabled Version %s", getPluginMeta().getName(), getPluginMeta().getVersion()));
    }

    public File getBufferFolder() {
        return bufferFolder;
    }

    public File getRngFolder() {
        return rngFolder;
    }

    public ChatPromptManager getChatPromptManager() {
        return chatPromptManager;
    }
}
