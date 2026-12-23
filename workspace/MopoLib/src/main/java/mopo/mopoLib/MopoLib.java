package mopo.mopoLib;
import mopo.mopoLib.RNG.RNGManager;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;

public final class MopoLib extends JavaPlugin {


    public static MopoLib INSTANCE;
    private File bufferFolder;
    private File rngFolder;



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

        // Plugin startup logic
    }

    @Override
    public void onDisable() {
        // Plugin shutdown logic
        getLogger().info(String.format("[%s] Disabled Version %s", getDescription().getName(), getDescription().getVersion()));
    }


    public File getBufferFolder() {
        return bufferFolder;
    }

    public File getRngFolder() {
        return rngFolder;
    }
}
