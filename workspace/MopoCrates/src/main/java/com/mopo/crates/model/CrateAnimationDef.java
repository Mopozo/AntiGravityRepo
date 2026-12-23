package com.mopo.crates.model;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class CrateAnimationDef {
    public String id = "new_animation";
    public String name = "New Animation";
    public String description = "Custom display-entity animation timeline";
    public String style = "CUSTOM_TIMELINE"; // CUSTOM_TIMELINE, ROULETTE_SPIN, RISING_CRYSTAL, ORBIT_REVEAL, METEOR_DROP, EXPLOSION_BURST
    public int durationTicks = 70;
    public int revealTick = 46;
    public boolean lockCrateWhileOpening = true;
    public boolean showRewardHologram = true;
    public List<AnimationKeyframe> keyframes = new ArrayList<>();

    public CrateAnimationDef() {
    }

    public CrateAnimationDef(String id, String name, String description, String style, int durationTicks, int revealTick) {
        this.id = id;
        this.name = name;
        this.description = description;
        this.style = style;
        this.durationTicks = durationTicks;
        this.revealTick = revealTick;
    }

    public void normalize() {
        if (id == null || id.isBlank()) id = "anim_" + System.currentTimeMillis();
        if (name == null) name = id;
        if (description == null) description = "";
        if (style == null || style.isBlank()) style = "CUSTOM_TIMELINE";
        durationTicks = Math.max(10, Math.min(600, durationTicks));
        revealTick = Math.max(0, Math.min(durationTicks, revealTick));
        if (keyframes == null) keyframes = new ArrayList<>();
        for (AnimationKeyframe kf : keyframes) {
            if (kf != null) kf.normalize(durationTicks);
        }
        keyframes.sort(Comparator.comparingInt(k -> k.tick));
    }

    public static class AnimationKeyframe {
        public int tick = 0;
        public String partTarget = "*"; // "*" or part id
        public double offsetX = 0.0;
        public double offsetY = 0.0;
        public double offsetZ = 0.0;
        public double rotX = 0.0;
        public double rotY = 0.0;
        public double rotZ = 0.0;
        public double scale = 1.0;
        public String easing = "EASE_IN_OUT"; // LINEAR, EASE_IN, EASE_OUT, EASE_IN_OUT, BOUNCE
        public String triggerEffectId = "";
        public String soundId = "";
        public float volume = 1.0f;
        public float pitch = 1.0f;

        public AnimationKeyframe() {
        }

        public AnimationKeyframe(int tick, String partTarget, double ox, double oy, double oz,
                                 double rx, double ry, double rz, double scale, String easing) {
            this.tick = tick;
            this.partTarget = partTarget;
            this.offsetX = ox;
            this.offsetY = oy;
            this.offsetZ = oz;
            this.rotX = rx;
            this.rotY = ry;
            this.rotZ = rz;
            this.scale = scale;
            this.easing = easing;
        }

        public AnimationKeyframe effect(String effectId) {
            this.triggerEffectId = effectId;
            return this;
        }

        public AnimationKeyframe sound(String soundId, float volume, float pitch) {
            this.soundId = soundId;
            this.volume = volume;
            this.pitch = pitch;
            return this;
        }

        public void normalize(int maxTick) {
            tick = Math.max(0, Math.min(maxTick, tick));
            if (partTarget == null || partTarget.isBlank()) partTarget = "*";
            if (easing == null || easing.isBlank()) easing = "EASE_IN_OUT";
            if (triggerEffectId == null) triggerEffectId = "";
            if (soundId == null) soundId = "";
            if (scale <= 0.0) scale = 1.0;
        }
    }
}
