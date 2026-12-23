package agent.agentLib.gui;

import agent.agentLib.items.CreateItem;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.util.List;

public abstract class PaginatedGui<T> extends AgentGui {

    protected int page = 0;

    protected PaginatedGui(int size, String title) {
        super(size, title);
    }

    protected abstract List<T> getEntries(Player player);

    protected abstract int[] getContentSlots();

    protected abstract ItemStack renderEntry(Player player, T entry);

    protected abstract void onEntryClick(Player player, T entry, InventoryClickEvent event);

    protected void buildBackground(Player player) {
        // Subclasses can override to fill borders/backgrounds before entries and pagination controls.
    }

    protected void buildControls(Player player) {
        // Subclasses can override to add custom buttons.
    }

    protected int getPrevButtonSlot() {
        return size - 9 + 3;
    }

    protected int getPageInfoSlot() {
        return size - 9 + 4;
    }

    protected int getNextButtonSlot() {
        return size - 9 + 5;
    }

    @Override
    public void build(Player player) {
        buildBackground(player);

        List<T> entries = getEntries(player);
        int[] slots = getContentSlots();
        int perPage = slots.length;
        int totalPages = Math.max(1, (int) Math.ceil((double) entries.size() / perPage));
        if (page >= totalPages) {
            page = totalPages - 1;
        }
        if (page < 0) {
            page = 0;
        }

        int start = page * perPage;
        for (int i = 0; i < perPage; i++) {
            int index = start + i;
            if (index >= entries.size()) {
                break;
            }
            T entry = entries.get(index);
            setItem(slots[i], renderEntry(player, entry), e -> onEntryClick(player, entry, e));
        }

        if (page > 0) {
            setItem(getPrevButtonSlot(), CreateItem.createItem(Material.ARROW, "<yellow>Previous Page", "<gray>Go to page " + page), e -> {
                page--;
                refresh(player);
            });
        }
        setItem(getPageInfoSlot(), CreateItem.createItem(Material.PAPER, "<aqua>Page " + (page + 1) + "/" + totalPages, "<gray>Total entries: <white>" + entries.size()));
        if (page < totalPages - 1) {
            setItem(getNextButtonSlot(), CreateItem.createItem(Material.ARROW, "<yellow>Next Page", "<gray>Go to page " + (page + 2)), e -> {
                page++;
                refresh(player);
            });
        }

        buildControls(player);
    }
}
