package mopo.mopoLib.yml;

import mopo.mopoLib.MopoLib;
import mopo.mopoLib.items.CreateItem;
import org.bukkit.Bukkit;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntitySnapshot;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class MopoYaml extends YamlConfiguration {

    public void saveAsync(File file) {
        if (!Bukkit.isPrimaryThread()) {
            Bukkit.getScheduler().runTask(MopoLib.INSTANCE, () -> saveAsync(file));
            return;
        }

        String data = this.saveToString();

        Bukkit.getScheduler().runTaskAsynchronously(MopoLib.INSTANCE, () -> {
            try {
                File parent = file.getParentFile();
                if (parent != null)
                    Files.createDirectories(parent.toPath());

                Files.writeString(file.toPath(), data, StandardCharsets.UTF_8);
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        });
    }

    public void saveSync(File file) {
        try {
            this.save(file);
        } catch (IOException e) {
            throw new IllegalStateException("Unable to save YAML file: " + file, e);
        }
    }

    public void addStringList(String node, String string) {
        List<String> list = new ArrayList<>();
        if (this.isSet(node))
            list = new ArrayList<>(this.getStringList(node));

        list.add(string);

        this.set(node, list);
    }

    public void removeStringList(String node, String string) {
        List<String> list = new ArrayList<>();
        if (this.isSet(node))
            list = new ArrayList<>(this.getStringList(node));

        list.remove(string);

        this.set(node, list);
    }

    public void setUUID(String node, UUID uuid){
        this.set(node, uuid.toString());
    }
    public UUID getUUID(String node){
        return UUID.fromString(this.getString(node));
    }

    public void setItemStack(String node, ItemStack item) {
        this.set(node, item == null ? null : CreateItem.serializeItem(item));
    }

    public ItemStack getSerializedItemStack(String node) {
        Object value = this.get(node);
        if (value == null) {
            return null;
        }
        if (value instanceof ItemStack itemStack) {
            return itemStack;
        }
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> itemData = new HashMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (!(entry.getKey() instanceof String key)) {
                    throw new IllegalStateException("Invalid item data key at YAML node: " + node);
                }
                itemData.put(key, entry.getValue());
            }
            return ItemStack.deserialize(itemData);
        }
        if (value instanceof String serialized) {
            return CreateItem.deserializeItem(serialized);
        }
        throw new IllegalStateException("Unsupported item format at YAML node: " + node);
    }

    public void setEntity(String node, Entity entity) {
        this.set(node, entity.createSnapshot().getAsString());
    }

    public void setEntity(String node, EntitySnapshot snapshot) {
        this.set(node, snapshot.getAsString());
    }

    public EntitySnapshot getEntity(String node) {
        return Bukkit.getEntityFactory().createEntitySnapshot(this.getString(node));
    }







    public static MopoYaml loadFromFile(File file, boolean createFile) {
        if(createFile) {
            try {
                File parent = file.getParentFile();
                if (parent != null && !parent.exists()) {
                    parent.mkdirs();
                }
                if (!file.exists()) {
                    file.createNewFile();
                }
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        }
        MopoYaml config = new MopoYaml();
        config.options().width(Integer.MAX_VALUE);
        try {
            config.load(file);
        } catch (IOException e) {
            throw new RuntimeException(e);
        } catch (InvalidConfigurationException e) {
            throw new RuntimeException(e);
        }
        return config;
    }
    public static MopoYaml loadFromFile(File file) {
        return loadFromFile(file, false);
    }




}