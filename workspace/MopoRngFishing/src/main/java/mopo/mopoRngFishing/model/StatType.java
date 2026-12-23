package mopo.mopoRngFishing.model;

public enum StatType {
    LUCK("Luck", "luck", 0.0),
    LUCK_MULTIPLIER("Luck Multiplier", "luckmult", 1.0),
    FISHING_SPEED("Fishing Speed", "speed", 0.0),
    MUTATION_LUCK("Mutation Luck", "mutationluck", 0.0),
    EXP_MULTIPLIER("EXP Multiplier", "expmult", 1.0),
    SELL_MULTIPLIER("Sell Multiplier", "sellmult", 1.0),
    DOUBLE_CATCH("Double Catch Chance", "doublecatch", 0.0);

    private final String displayName;
    private final String key;
    private final double defaultValue;

    StatType(String displayName, String key, double defaultValue) {
        this.displayName = displayName;
        this.key = key;
        this.defaultValue = defaultValue;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getKey() {
        return key;
    }

    public double getDefaultValue() {
        return defaultValue;
    }

    public boolean isMultiplier() {
        return this == LUCK_MULTIPLIER || this == EXP_MULTIPLIER || this == SELL_MULTIPLIER;
    }

    public static StatType fromKey(String input) {
        if (input == null) return null;
        String lower = input.toLowerCase();
        for (StatType type : values()) {
            if (type.key.equals(lower) || type.name().equalsIgnoreCase(input)) {
                return type;
            }
        }
        return null;
    }
}
