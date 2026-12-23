package com.mopo.crates.model;

import java.util.ArrayList;
import java.util.List;

public class CrateReward {
    public String id = "reward_1";
    public String displayName = "<yellow>Mystery Reward";
    public String material = "DIAMOND";
    public int amount = 1;
    public String itemBase64 = null;
    public String itemSnbt = null;
    public double weight = 10.0;
    public String rarityColor = "#FFD166";
    public boolean giveItem = true;
    public List<String> commands = new ArrayList<>();
    public boolean broadcast = false;
    public String broadcastMessage = "<gold>{player} <yellow>won {reward} <yellow>from {crate}!";

    public CrateReward() {
    }

    public CrateReward(String id, String displayName, String material, int amount, double weight, String rarityColor) {
        this.id = id;
        this.displayName = displayName;
        this.material = material;
        this.amount = amount;
        this.weight = weight;
        this.rarityColor = rarityColor;
    }

    public CrateReward copy() {
        CrateReward r = new CrateReward();
        r.id = id;
        r.displayName = displayName;
        r.material = material;
        r.amount = amount;
        r.itemBase64 = itemBase64;
        r.itemSnbt = itemSnbt;
        r.weight = weight;
        r.rarityColor = rarityColor;
        r.giveItem = giveItem;
        r.commands = commands == null ? new ArrayList<>() : new ArrayList<>(commands);
        r.broadcast = broadcast;
        r.broadcastMessage = broadcastMessage;
        return r;
    }
}
