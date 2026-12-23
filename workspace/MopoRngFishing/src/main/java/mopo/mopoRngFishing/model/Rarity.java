package mopo.mopoRngFishing.model;

import org.bukkit.Color;

import java.util.List;

public class Rarity {
    private final String id;
    private final String displayName;
    private final int order;
    private final List<Color> colors;
    private final List<String> hexColors;

    public Rarity(String id, String displayName, int order, List<Color> colors, List<String> hexColors) {
        this.id = id.toLowerCase();
        this.displayName = displayName;
        this.order = order;
        this.colors = List.copyOf(colors);
        this.hexColors = List.copyOf(hexColors);
    }

    public String getId() {
        return id;
    }

    public String getDisplayName() {
        return displayName;
    }

    public int getOrder() {
        return order;
    }

    public List<Color> getColors() {
        return colors;
    }

    public List<String> getHexColors() {
        return hexColors;
    }

    public String primaryHex() {
        return hexColors.isEmpty() ? "#FFFFFF" : hexColors.getFirst();
    }
}
