package agent.agentLib.gui;

import agent.agentLib.AgentLib;
import agent.agentLib.messages.Messages;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

public abstract class AgentGui implements InventoryHolder {

    protected final int size;
    protected final String title;
    protected Inventory inventory;
    private final Map<Integer, Consumer<InventoryClickEvent>> clickHandlers = new HashMap<>();
    private final Set<Integer> interactiveSlots = new HashSet<>();
    private Consumer<InventoryClickEvent> playerInventoryClickHandler;
    private Consumer<InventoryClickEvent> interactiveClickCallback;
    private Consumer<InventoryCloseEvent> closeHandler;
    private boolean cancelAllByDefault = true;

    protected AgentGui(int size, String title) {
        this.size = size;
        this.title = title;
        this.inventory = Bukkit.createInventory(this, size, Messages.simpleComponent(title));
    }

    public abstract void build(Player player);

    public void open(Player player) {
        if (player.getOpenInventory().getTopInventory().getHolder(false) instanceof AgentGui) {
            Bukkit.getScheduler().runTask(AgentLib.INSTANCE, () -> {
                if (player.isOnline()) {
                    refresh(player);
                    player.openInventory(inventory);
                }
            });
            return;
        }
        refresh(player);
        player.openInventory(inventory);
    }

    public void refresh(Player player) {
        clickHandlers.clear();
        interactiveSlots.clear();
        inventory.clear();
        build(player);
    }

    protected void setItem(int slot, ItemStack item) {
        if (slot >= 0 && slot < size) {
            clickHandlers.remove(slot);
            inventory.setItem(slot, item);
        }
    }

    protected void setItem(int slot, ItemStack item, Consumer<InventoryClickEvent> onClick) {
        setItem(slot, item);
        if (onClick != null) {
            clickHandlers.put(slot, onClick);
        }
    }

    protected void setInteractiveSlot(int slot) {
        if (slot >= 0 && slot < size) {
            interactiveSlots.add(slot);
        }
    }

    protected void setCancelAllByDefault(boolean cancelAllByDefault) {
        this.cancelAllByDefault = cancelAllByDefault;
    }

    protected void onPlayerInventoryClick(Consumer<InventoryClickEvent> handler) {
        this.playerInventoryClickHandler = handler;
    }

    protected void onInteractiveSlotClick(Consumer<InventoryClickEvent> handler) {
        this.interactiveClickCallback = handler;
    }

    protected void onClose(Consumer<InventoryCloseEvent> handler) {
        this.closeHandler = handler;
    }

    protected void fillEmpty(ItemStack item) {
        for (int i = 0; i < size; i++) {
            ItemStack current = inventory.getItem(i);
            if (current == null || current.getType().isAir()) {
                inventory.setItem(i, item.clone());
            }
        }
    }

    protected void fillBorder(ItemStack item) {
        int rows = size / 9;
        for (int col = 0; col < 9; col++) {
            inventory.setItem(col, item.clone());
            if (rows > 1) {
                inventory.setItem((rows - 1) * 9 + col, item.clone());
            }
        }
        for (int row = 1; row < rows - 1; row++) {
            inventory.setItem(row * 9, item.clone());
            inventory.setItem(row * 9 + 8, item.clone());
        }
    }

    void handleClick(InventoryClickEvent event) {
        int rawSlot = event.getRawSlot();
        if (rawSlot < 0) {
            return;
        }
        if (rawSlot >= size) {
            if (playerInventoryClickHandler != null) {
                event.setCancelled(true);
                playerInventoryClickHandler.accept(event);
                return;
            }
            if (interactiveSlots.isEmpty() && cancelAllByDefault) {
                event.setCancelled(true);
            }
            return;
        }
        if (interactiveSlots.contains(rawSlot)) {
            if (interactiveClickCallback != null) {
                interactiveClickCallback.accept(event);
            }
            return;
        }
        if (cancelAllByDefault) {
            event.setCancelled(true);
        }
        Consumer<InventoryClickEvent> handler = clickHandlers.get(rawSlot);
        if (handler != null) {
            handler.accept(event);
        }
    }

    void handleDrag(InventoryDragEvent event) {
        for (int rawSlot : event.getRawSlots()) {
            if (rawSlot < size && !interactiveSlots.contains(rawSlot)) {
                event.setCancelled(true);
                return;
            }
        }
    }

    void handleClose(InventoryCloseEvent event) {
        if (closeHandler != null) {
            closeHandler.accept(event);
        }
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inventory;
    }
}
