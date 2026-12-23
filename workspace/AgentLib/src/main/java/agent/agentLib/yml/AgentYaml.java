package agent.agentLib.yml;

import agent.agentLib.AgentLib;
import agent.agentLib.items.CreateItem;
import org.bukkit.Bukkit;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntitySnapshot;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public class AgentYaml extends YamlConfiguration {

    private static final AtomicInteger IO_THREAD_COUNTER = new AtomicInteger(1);
    private static final ConcurrentHashMap<Path, Object> FILE_LOCKS = new ConcurrentHashMap<>();
    private static volatile ExecutorService ioExecutor = createIoExecutor();

    private static ExecutorService createIoExecutor() {
        return Executors.newFixedThreadPool(2, runnable -> {
            Thread thread = new Thread(runnable, "AgentLib-IO-" + IO_THREAD_COUNTER.getAndIncrement());
            thread.setDaemon(true);
            return thread;
        });
    }

    public static void executeIoAsync(Runnable task) {
        ExecutorService executor = ioExecutor;
        if (executor == null || executor.isShutdown() || executor.isTerminated()) {
            task.run();
            return;
        }
        try {
            executor.execute(task);
        } catch (RuntimeException ex) {
            task.run();
        }
    }

    public static void shutdownIoExecutor() {
        ExecutorService executor = ioExecutor;
        if (executor == null) {
            return;
        }
        executor.shutdown();
        try {
            if (!executor.awaitTermination(10, TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException e) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
        FILE_LOCKS.clear();
    }

    public static void writeAtomic(Path path, String data) {
        Path normalized = path.toAbsolutePath().normalize();
        Object lock = FILE_LOCKS.computeIfAbsent(normalized, k -> new Object());
        synchronized (lock) {
            Path tmp = null;
            try {
                Path parent = normalized.getParent();
                if (parent != null) {
                    Files.createDirectories(parent);
                }
                tmp = normalized.resolveSibling(normalized.getFileName().toString() + ".tmp");
                Files.writeString(tmp, data, StandardCharsets.UTF_8);
                try {
                    Files.move(tmp, normalized, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException | java.nio.file.AccessDeniedException ex) {
                    Files.move(tmp, normalized, StandardCopyOption.REPLACE_EXISTING);
                }
            } catch (IOException e) {
                if (tmp != null) {
                    try {
                        Files.deleteIfExists(tmp);
                    } catch (IOException ignored) {}
                }
                throw new RuntimeException("Unable to atomically save YAML file: " + normalized, e);
            }
        }
    }

    public void saveAsync(File file) {
        String data = this.saveToString();
        Path path = file.toPath();
        if (AgentLib.INSTANCE == null || !AgentLib.INSTANCE.isEnabled()) {
            writeAtomic(path, data);
            return;
        }
        executeIoAsync(() -> {
            try {
                writeAtomic(path, data);
            } catch (RuntimeException e) {
                AgentLib.INSTANCE.getLogger().warning(e.getMessage());
            }
        });
    }

    public void saveSync(File file) {
        try {
            writeAtomic(file.toPath(), this.saveToString());
        } catch (RuntimeException e) {
            throw new IllegalStateException("Unable to save YAML file: " + file, e);
        }
    }

    public void addStringList(String node, String string) {
        List<String> list = new ArrayList<>();
        if (this.isSet(node)) {
            list = new ArrayList<>(this.getStringList(node));
        }
        list.add(string);
        this.set(node, list);
    }

    public void removeStringList(String node, String string) {
        List<String> list = new ArrayList<>();
        if (this.isSet(node)) {
            list = new ArrayList<>(this.getStringList(node));
        }
        list.remove(string);
        this.set(node, list);
    }

    public void setUUID(String node, UUID uuid) {
        this.set(node, uuid == null ? null : uuid.toString());
    }

    public UUID getUUID(String node) {
        String raw = this.getString(node);
        return raw == null ? null : UUID.fromString(raw);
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

    public static AgentYaml loadFromFile(File file, boolean createFile) {
        if (createFile) {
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
        AgentYaml config = new AgentYaml();
        config.options().width(Integer.MAX_VALUE);
        if (!file.exists()) {
            return config;
        }
        try {
            config.load(file);
        } catch (IOException | InvalidConfigurationException e) {
            throw new RuntimeException("Unable to load YAML file: " + file, e);
        }
        return config;
    }

    public static AgentYaml loadFromFile(File file) {
        return loadFromFile(file, false);
    }
}
