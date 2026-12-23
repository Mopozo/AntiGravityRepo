package com.mopo.crates.model;

import java.util.ArrayList;
import java.util.List;

public class CrateModelDef {
    public String id = "new_model";
    public String name = "New Model";
    public String description = "Display entity crate model";
    public boolean baseBlockEnabled = false;
    public String baseBlockMaterial = "CHEST";
    public boolean animateBaseBlock = true;
    public List<ModelPart> parts = new ArrayList<>();

    public CrateModelDef() {
    }

    public CrateModelDef(String id, String name, String description) {
        this.id = id;
        this.name = name;
        this.description = description;
    }

    public void normalize() {
        if (id == null || id.isBlank()) id = "model_" + System.currentTimeMillis();
        if (name == null) name = id;
        if (description == null) description = "";
        if (baseBlockMaterial == null || baseBlockMaterial.isBlank()) baseBlockMaterial = "CHEST";
        if (parts == null) parts = new ArrayList<>();
        for (ModelPart p : parts) {
            if (p != null) p.normalize();
        }
    }

    public static class ModelPart {
        public String id = "part_1";
        public String name = "Part";
        public String type = "BLOCK_DISPLAY"; // BLOCK_DISPLAY, ITEM_DISPLAY, TEXT_DISPLAY
        public String material = "CHEST";
        public String text = "";
        public double x = 0.0;
        public double y = 0.0;
        public double z = 0.0;
        public double scaleX = 1.0;
        public double scaleY = 1.0;
        public double scaleZ = 1.0;
        public double rotX = 0.0;
        public double rotY = 0.0;
        public double rotZ = 0.0;
        public String billboard = "FIXED"; // FIXED, VERTICAL, HORIZONTAL, CENTER
        public String itemDisplayTransform = "FIXED"; // FIXED, GROUND, HEAD, GUI, NONE
        public boolean glowing = false;
        public String glowColorHex = "#FFD166";
        public int brightnessBlock = 15;
        public int brightnessSky = 15;
        public int interpolationDuration = 2;

        public ModelPart() {
        }

        public static ModelPart block(String id, String name, String material,
                                      double x, double y, double z,
                                      double sx, double sy, double sz) {
            ModelPart p = new ModelPart();
            p.id = id;
            p.name = name;
            p.type = "BLOCK_DISPLAY";
            p.material = material;
            p.x = x;
            p.y = y;
            p.z = z;
            p.scaleX = sx;
            p.scaleY = sy;
            p.scaleZ = sz;
            return p;
        }

        public static ModelPart item(String id, String name, String material,
                                     double x, double y, double z,
                                     double sx, double sy, double sz) {
            ModelPart p = block(id, name, material, x, y, z, sx, sy, sz);
            p.type = "ITEM_DISPLAY";
            return p;
        }

        public ModelPart rot(double rx, double ry, double rz) {
            this.rotX = rx;
            this.rotY = ry;
            this.rotZ = rz;
            return this;
        }

        public ModelPart glow(String hex) {
            this.glowing = true;
            this.glowColorHex = hex;
            return this;
        }

        public ModelPart billboard(String b) {
            this.billboard = b;
            return this;
        }

        public void normalize() {
            if (id == null || id.isBlank()) id = "part_" + System.currentTimeMillis();
            if (name == null) name = id;
            if (type == null || type.isBlank()) type = "BLOCK_DISPLAY";
            if (material == null || material.isBlank()) material = "STONE";
            if (text == null) text = "";
            if (billboard == null || billboard.isBlank()) billboard = "FIXED";
            if (itemDisplayTransform == null || itemDisplayTransform.isBlank()) itemDisplayTransform = "FIXED";
            if (glowColorHex == null || glowColorHex.isBlank()) glowColorHex = "#FFD166";
            if (scaleX == 0.0) scaleX = 1.0;
            if (scaleY == 0.0) scaleY = 1.0;
            if (scaleZ == 0.0) scaleZ = 1.0;
            brightnessBlock = Math.max(0, Math.min(15, brightnessBlock));
            brightnessSky = Math.max(0, Math.min(15, brightnessSky));
            interpolationDuration = Math.max(0, Math.min(40, interpolationDuration));
        }
    }
}
