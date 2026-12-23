package com.mopo.crates.model;

public enum KeyMode {
    PHYSICAL,
    VIRTUAL,
    BOTH,
    FREE;

    public KeyMode next() {
        KeyMode[] vals = values();
        return vals[(ordinal() + 1) % vals.length];
    }

    public static KeyMode fromString(String s) {
        if (s == null) return BOTH;
        try {
            return valueOf(s.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return BOTH;
        }
    }
}
