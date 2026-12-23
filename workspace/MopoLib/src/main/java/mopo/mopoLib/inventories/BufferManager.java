package mopo.mopoLib.inventories;

import mopo.mopoLib.MopoLib;
import mopo.mopoLib.yml.MopoYaml;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

public class BufferManager {
    private final HashMap<String, Buffer> bufferMap = new HashMap<>();
    private final String pluginName;
    private final File pluginBufferDir;
    private final File legacyBufferFile;

    public BufferManager(Plugin plugin) {
        this.pluginName = plugin.getName();
        this.pluginBufferDir = new File(MopoLib.INSTANCE.getBufferFolder(), this.pluginName);
        if (!this.pluginBufferDir.exists()) {
            this.pluginBufferDir.mkdirs();
        }
        this.legacyBufferFile = new File(MopoLib.INSTANCE.getBufferFolder(), "buffers.yml");
    }

    private File getBufferFile(String bufferName) {
        String safeName = bufferName.replaceAll("[^a-zA-Z0-9._-]", "_");
        return new File(pluginBufferDir, safeName + ".yml");
    }

    public Buffer createBuffer(String bufferName, int size) {
        Buffer buffer = new Buffer(bufferName, size);
        bufferMap.put(bufferName, buffer);
        return buffer;
    }

    public Buffer createOrGetBuffer(String bufferName, int size) {
        Buffer existing = bufferMap.get(bufferName);
        if (existing != null) {
            return existing;
        }
        return loadOrCreateBuffer(bufferName, size);
    }

    public Buffer loadOrCreateBuffer(String bufferName, int size) {
        Buffer buffer = createBuffer(bufferName, size);
        File file = getBufferFile(bufferName);
        if (file.exists()) {
            loadBufferFromFile(file, buffer);
        }
        return buffer;
    }

    public Buffer getBuffer(String bufferName) {
        return bufferMap.get(bufferName);
    }

    public void unloadBuffer(String bufferName) {
        bufferMap.remove(bufferName);
    }

    public void saveInventoryToBuffer(Inventory inventory, Buffer buffer) {
        saveInventoryToBuffer(inventory, buffer, false);
    }

    public void saveInventoryToBufferAsync(Inventory inventory, Buffer buffer) {
        saveInventoryToBuffer(inventory, buffer, true);
    }

    public void saveInventoryToBuffer(String bufferName, Inventory inventory) {
        Buffer buffer = getBuffer(bufferName);
        if (buffer != null) {
            saveInventoryToBuffer(inventory, buffer, false);
        }
    }

    public void saveInventoryToBufferAsync(String bufferName, Inventory inventory) {
        Buffer buffer = getBuffer(bufferName);
        if (buffer != null) {
            saveInventoryToBuffer(inventory, buffer, true);
        }
    }

    private void saveInventoryToBuffer(Inventory inventory, Buffer buffer, boolean async) {
        if (buffer != null && inventory != null) {
            int limit = Math.min(inventory.getSize(), buffer.size());
            buffer.clear();
            for (int i = 0; i < limit; i++) {
                ItemStack item = inventory.getItem(i);
                if (item != null && !item.getType().isAir()) {
                    buffer.setItem(item.clone(), i);
                }
            }
            if (async) {
                saveBufferAsync(buffer);
            } else {
                saveBuffer(buffer);
            }
        }
    }

    public void loadInventoryFromBuffer(String bufferName, Inventory inventory) {
        Buffer buffer = getBuffer(bufferName);
        if (buffer != null && inventory != null) {
            int limit = Math.min(inventory.getSize(), buffer.size());
            for (int i = 0; i < limit; i++) {
                ItemStack item = buffer.getItem(i);
                inventory.setItem(i, item == null ? null : item.clone());
            }
        }
    }

    public void addItemToBuffer(Buffer buffer, ItemStack itemStack, int slot) {
        if (buffer != null) {
            buffer.setItem(itemStack, slot);
            saveBufferAsync(buffer);
        }
    }

    public boolean addItemToBuffer(Buffer buffer, ItemStack itemStack) {
        if (buffer != null) {
            int slot = buffer.nextOpenSlot();
            if (slot != -1) {
                buffer.setItem(itemStack, slot);
                saveBufferAsync(buffer);
                return true;
            }
        }
        return false;
    }

    public void removeItemFromBuffer(Buffer buffer, ItemStack item) {
        if (buffer != null && item != null) {
            Iterator<Map.Entry<Integer, ItemStack>> iterator = buffer.getInventoryMap().entrySet().iterator();
            while (iterator.hasNext()) {
                Map.Entry<Integer, ItemStack> entry = iterator.next();
                if (item.equals(entry.getValue())) {
                    iterator.remove();
                }
            }
            saveBufferAsync(buffer);
        }
    }

    public void removeItemFromBuffer(Buffer buffer, int slot) {
        if (buffer != null) {
            buffer.remove(slot);
            saveBufferAsync(buffer);
        }
    }

    public void saveBuffer(Buffer buffer) {
        if (buffer != null) {
            File file = getBufferFile(buffer.name());
            MopoYaml yml = buildBufferYaml(buffer, file);
            yml.saveSync(file);
        }
    }

    public void saveBufferAsync(Buffer buffer) {
        if (buffer != null) {
            File file = getBufferFile(buffer.name());
            MopoYaml yml = buildBufferYaml(buffer, file);
            yml.saveAsync(file);
        }
    }

    private MopoYaml buildBufferYaml(Buffer buffer, File file) {
        MopoYaml yml = new MopoYaml();
        yml.options().width(Integer.MAX_VALUE);
        yml.set("name", buffer.name());
        yml.set("size", buffer.size());
        for (Map.Entry<Integer, ItemStack> entry : buffer.getInventoryMap().entrySet()) {
            if (entry.getValue() != null && !entry.getValue().getType().isAir()) {
                yml.setItemStack("bufferMap." + entry.getKey(), entry.getValue());
            }
        }
        return yml;
    }

    public Inventory formInventory(Buffer buffer, String inventoryName) {
        if (buffer != null) {
            BufferHolder holder = new BufferHolder(buffer);
            Inventory inventory = Bukkit.createInventory(holder, buffer.size(), MiniMessage.miniMessage().deserialize(inventoryName));
            holder.setInventory(inventory);
            for (Map.Entry<Integer, ItemStack> entry : buffer.getInventoryMap().entrySet()) {
                int slot = entry.getKey();
                if (slot >= 0 && slot < inventory.getSize() && entry.getValue() != null) {
                    inventory.setItem(slot, entry.getValue().clone());
                }
            }
            return inventory;
        }
        return null;
    }

    public void loadBuffers() {
        File[] files = pluginBufferDir.listFiles();
        if (files != null) {
            for (File file : files) {
                if (!file.isFile() || !file.getName().endsWith(".yml")) {
                    continue;
                }
                MopoYaml yml = MopoYaml.loadFromFile(file);
                String name = yml.getString("name");
                int size = yml.getInt("size", 27);
                if (name == null) {
                    continue;
                }
                Buffer buffer = bufferMap.get(name);
                if (buffer == null) {
                    buffer = createBuffer(name, size);
                }
                loadBufferFromYaml(yml, buffer, "bufferMap");
            }
        }
        if (legacyBufferFile.exists()) {
            MopoYaml yml = MopoYaml.loadFromFile(legacyBufferFile);
            for (String key : yml.getKeys(false)) {
                Buffer buffer = getBuffer(key);
                if (buffer != null) {
                    loadBufferFromYaml(yml, buffer, buffer.name() + ".bufferMap");
                }
            }
        }
    }

    private void loadBufferFromFile(File file, Buffer buffer) {
        MopoYaml yml = MopoYaml.loadFromFile(file);
        loadBufferFromYaml(yml, buffer, "bufferMap");
    }

    private void loadBufferFromYaml(MopoYaml yml, Buffer buffer, String sectionPath) {
        ConfigurationSection configurationSection = yml.getConfigurationSection(sectionPath);
        if (configurationSection != null) {
            buffer.clear();
            for (String slotString : configurationSection.getKeys(false)) {
                int slot = Integer.parseInt(slotString);
                ItemStack item = yml.getSerializedItemStack(sectionPath + "." + slotString);
                if (item != null && !item.getType().isAir()) {
                    buffer.setItem(item, slot);
                }
            }
        }
    }

    public List<ItemStack> getItemsAsList(Buffer buffer) {
        if (buffer != null) {
            return buffer.getInventoryMap().values().stream().toList();
        }
        return null;
    }
}
