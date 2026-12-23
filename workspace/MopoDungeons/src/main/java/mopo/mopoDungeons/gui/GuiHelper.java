package mopo.mopoDungeons.gui;

import agent.agentLib.items.CreateItem;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

import java.text.DecimalFormat;

public final class GuiHelper {
    public static final int[] CONTENT_SLOTS_54 = {
            10, 11, 12, 13, 14, 15, 16,
            19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34,
            37, 38, 39, 40, 41, 42, 43
    };

    public static final DecimalFormat FMT_1 = new DecimalFormat("0.0");
    public static final DecimalFormat FMT_2 = new DecimalFormat("0.00");

    private GuiHelper() {}

    public static ItemStack borderGlass() {
        return CreateItem.emptyName(Material.GRAY_STAINED_GLASS_PANE);
    }

    public static ItemStack backButton() {
        return CreateItem.createItem(Material.ARROW, "<yellow>« Back", "<gray>Return to the previous menu.");
    }

    public static ItemStack prevButton() {
        return CreateItem.createItem(Material.SPECTRAL_ARROW, "<yellow>« Previous Page");
    }

    public static ItemStack nextButton() {
        return CreateItem.createItem(Material.SPECTRAL_ARROW, "<yellow>Next Page »");
    }

    public static ItemStack pageInfo(int page, int totalPages) {
        return CreateItem.createItem(Material.BOOK, "<aqua>Page " + (page + 1) + " / " + Math.max(1, totalPages));
    }
}
