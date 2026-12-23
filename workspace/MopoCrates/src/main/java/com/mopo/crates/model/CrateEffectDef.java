package com.mopo.crates.model;

import java.util.ArrayList;
import java.util.List;

public class CrateEffectDef {
    public String id = "new_effect";
    public String name = "New Effect";
    public String description = "Custom particle & sound effect";
    public List<EffectLayer> layers = new ArrayList<>();
    public List<EffectSound> sounds = new ArrayList<>();

    public CrateEffectDef() {
    }

    public CrateEffectDef(String id, String name, String description) {
        this.id = id;
        this.name = name;
        this.description = description;
    }

    public void normalize() {
        if (id == null || id.isBlank()) id = "effect_" + System.currentTimeMillis();
        if (name == null) name = id;
        if (description == null) description = "";
        if (layers == null) layers = new ArrayList<>();
        if (sounds == null) sounds = new ArrayList<>();
        for (EffectLayer l : layers) {
            if (l != null) l.normalize();
        }
        for (EffectSound s : sounds) {
            if (s != null) s.normalize();
        }
    }

    public static class EffectLayer {
        public String shape = "RING"; // RING, HELIX, DOUBLE_HELIX, BURST, FOUNTAIN, SPIRAL, SPHERE, BEAM, VORTEX, HALO
        public String particle = "DUST";
        public String colorHex = "#FFD166";
        public String colorEndHex = "#FF6B6B";
        public float dustSize = 0.7f;
        public double radius = 1.1;
        public double height = 2.0;
        public int count = 10;
        public double speed = 0.04;
        public double yOffset = 0.2;
        public int intervalTicks = 6;

        public EffectLayer() {
        }

        public EffectLayer(String shape, String particle, String colorHex, String colorEndHex,
                           double radius, double height, int count, double speed, double yOffset) {
            this.shape = shape;
            this.particle = particle;
            this.colorHex = colorHex;
            this.colorEndHex = colorEndHex;
            this.radius = radius;
            this.height = height;
            this.count = count;
            this.speed = speed;
            this.yOffset = yOffset;
        }

        public void normalize() {
            if (shape == null || shape.isBlank()) shape = "RING";
            if (particle == null || particle.isBlank()) particle = "DUST";
            if (colorHex == null || colorHex.isBlank()) colorHex = "#FFD166";
            if (colorEndHex == null || colorEndHex.isBlank()) colorEndHex = colorHex;
            dustSize = Math.max(0.2f, Math.min(2.5f, dustSize));
            count = Math.max(1, Math.min(48, count));
            intervalTicks = Math.max(2, Math.min(200, intervalTicks));
        }
    }

    public static class EffectSound {
        public String soundId = "ENTITY_EXPERIENCE_ORB_PICKUP"; // vanilla key or mopo:<trackName>
        public float volume = 0.9f;
        public float pitch = 1.0f;
        public int delayTicks = 0;

        public EffectSound() {
        }

        public EffectSound(String soundId, float volume, float pitch, int delayTicks) {
            this.soundId = soundId;
            this.volume = volume;
            this.pitch = pitch;
            this.delayTicks = delayTicks;
        }

        public void normalize() {
            if (soundId == null) soundId = "";
            volume = Math.max(0.0f, Math.min(4.0f, volume));
            pitch = Math.max(0.1f, Math.min(2.0f, pitch));
            delayTicks = Math.max(0, delayTicks);
        }
    }
}
