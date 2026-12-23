package mopo.mopoRngFishing.model;

import java.util.Objects;

public class Mutation {
    private final String id;
    private String displayName;
    private String prefixTag;
    private double sellMultiplier;
    private double expMultiplier;
    private double weight;
    private boolean glow;

    public Mutation(String id, String displayName, String prefixTag, double sellMultiplier, double expMultiplier, double weight, boolean glow) {
        this.id = id.toLowerCase();
        this.displayName = displayName;
        this.prefixTag = prefixTag == null ? "" : prefixTag;
        this.sellMultiplier = sellMultiplier;
        this.expMultiplier = expMultiplier;
        this.weight = weight;
        this.glow = glow;
    }

    public String getId() {
        return id;
    }

    public String getDisplayName() {
        return displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }

    public String getPrefixTag() {
        return prefixTag;
    }

    public void setPrefixTag(String prefixTag) {
        this.prefixTag = prefixTag == null ? "" : prefixTag;
    }

    public double getSellMultiplier() {
        return sellMultiplier;
    }

    public void setSellMultiplier(double sellMultiplier) {
        this.sellMultiplier = sellMultiplier;
    }

    public double getExpMultiplier() {
        return expMultiplier;
    }

    public void setExpMultiplier(double expMultiplier) {
        this.expMultiplier = expMultiplier;
    }

    public double getWeight() {
        return weight;
    }

    public void setWeight(double weight) {
        this.weight = weight;
    }

    public boolean isGlow() {
        return glow;
    }

    public void setGlow(boolean glow) {
        this.glow = glow;
    }

    public boolean isNone() {
        return id.equals("none");
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Mutation mutation)) return false;
        return Objects.equals(id, mutation.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}
