package com.mopo.displaystudio.model;

import com.mojang.math.Transformation;
import com.mojang.serialization.DataResult;
import com.mopo.fabriclib.client.text.GradientEngine;
import com.mopo.fabriclib.util.ItemSnbtHelper;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Display;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public class DisplayPart {
	public String id = UUID.randomUUID().toString();
	public String name = "Part";
	public String group = "";
	public boolean visible = true;
	public boolean locked = false;
	public DisplayKind kind = DisplayKind.BLOCK;

	// Relative offset from model root & entity yaw/pitch
	public float offsetX = 0f;
	public float offsetY = 0f;
	public float offsetZ = 0f;
	public float yaw = 0f;
	public float pitch = 0f;

	// Transformation (Axiom Display Entity Editor)
	public float translationX = 0f;
	public float translationY = 0f;
	public float translationZ = 0f;
	public float scaleX = 1f;
	public float scaleY = 1f;
	public float scaleZ = 1f;
	public float leftRotX = 0f;
	public float leftRotY = 0f;
	public float leftRotZ = 0f;
	public float rightRotX = 0f;
	public float rightRotY = 0f;
	public float rightRotZ = 0f;

	// Interpolation
	public int interpolationDuration = 0;
	public int startInterpolation = 0;
	public int teleportDuration = 0;

	// Display & Rendering attributes
	public String billboard = "FIXED";
	public boolean brightnessOverride = false;
	public int blockLight = 15;
	public int skyLight = 15;
	public boolean glowing = false;
	public boolean glowColorOverride = false;
	public int glowColor = 0xFFFFFF;
	public float shadowRadius = 0f;
	public float shadowStrength = 1f;
	public float viewRange = 1f;
	public float cullWidth = 0f;
	public float cullHeight = 0f;

	// Block Display
	public String blockId = "minecraft:quartz_block";
	public LinkedHashMap<String, String> blockProperties = new LinkedHashMap<>();

	// Item Display
	public String itemId = "minecraft:diamond_sword";
	public String itemSnbt = "";
	public String itemDisplayContext = "FIXED";

	// Text Display
	public String text = "<gradient:#4FC3F7:#A78BFA>Display Studio</gradient>";
	public int lineWidth = 200;
	public int backgroundColor = 0x40000000;
	public boolean defaultBackground = false;
	public int textOpacity = 255;
	public boolean textShadow = false;
	public boolean seeThrough = false;
	public String alignment = "CENTER";

	// Cached text component (transient for Gson)
	private transient String cachedTextSource = null;
	private transient Component cachedTextComponent = null;

	public static DisplayPart createBlock(String name, String blockId) {
		DisplayPart p = new DisplayPart();
		p.name = name;
		p.kind = DisplayKind.BLOCK;
		p.blockId = blockId != null && !blockId.isBlank() ? blockId : "minecraft:quartz_block";
		p.translationX = -0.5f;
		p.translationY = -0.5f;
		p.translationZ = -0.5f;
		return p;
	}

	public static DisplayPart createItem(String name, String itemId) {
		DisplayPart p = new DisplayPart();
		p.name = name;
		p.kind = DisplayKind.ITEM;
		p.itemId = itemId != null && !itemId.isBlank() ? itemId : "minecraft:diamond_sword";
		p.itemDisplayContext = "FIXED";
		return p;
	}

	public static DisplayPart createText(String name, String text) {
		DisplayPart p = new DisplayPart();
		p.name = name;
		p.kind = DisplayKind.TEXT;
		p.text = text != null ? text : "<gradient:#4FC3F7:#A78BFA>Display Studio</gradient>";
		p.billboard = "CENTER";
		p.shadowRadius = 0f;
		return p;
	}

	public DisplayPart copy() {
		DisplayPart c = new DisplayPart();
		c.id = this.id;
		c.name = this.name;
		c.group = this.group;
		c.visible = this.visible;
		c.locked = this.locked;
		c.kind = this.kind;

		c.offsetX = this.offsetX;
		c.offsetY = this.offsetY;
		c.offsetZ = this.offsetZ;
		c.yaw = this.yaw;
		c.pitch = this.pitch;

		c.translationX = this.translationX;
		c.translationY = this.translationY;
		c.translationZ = this.translationZ;
		c.scaleX = this.scaleX;
		c.scaleY = this.scaleY;
		c.scaleZ = this.scaleZ;
		c.leftRotX = this.leftRotX;
		c.leftRotY = this.leftRotY;
		c.leftRotZ = this.leftRotZ;
		c.rightRotX = this.rightRotX;
		c.rightRotY = this.rightRotY;
		c.rightRotZ = this.rightRotZ;

		c.interpolationDuration = this.interpolationDuration;
		c.startInterpolation = this.startInterpolation;
		c.teleportDuration = this.teleportDuration;

		c.billboard = this.billboard;
		c.brightnessOverride = this.brightnessOverride;
		c.blockLight = this.blockLight;
		c.skyLight = this.skyLight;
		c.glowing = this.glowing;
		c.glowColorOverride = this.glowColorOverride;
		c.glowColor = this.glowColor;
		c.shadowRadius = this.shadowRadius;
		c.shadowStrength = this.shadowStrength;
		c.viewRange = this.viewRange;
		c.cullWidth = this.cullWidth;
		c.cullHeight = this.cullHeight;

		c.blockId = this.blockId;
		c.blockProperties = new LinkedHashMap<>(this.blockProperties != null ? this.blockProperties : Map.of());

		c.itemId = this.itemId;
		c.itemSnbt = this.itemSnbt;
		c.itemDisplayContext = this.itemDisplayContext;

		c.text = this.text;
		c.lineWidth = this.lineWidth;
		c.backgroundColor = this.backgroundColor;
		c.defaultBackground = this.defaultBackground;
		c.textOpacity = this.textOpacity;
		c.textShadow = this.textShadow;
		c.seeThrough = this.seeThrough;
		c.alignment = this.alignment;
		return c;
	}

	public DisplayPart duplicateWithNewId() {
		DisplayPart c = copy();
		c.id = UUID.randomUUID().toString();
		c.name = this.name + " Copy";
		return c;
	}

	public Quaternionf leftQuaternion() {
		return new Quaternionf().rotationXYZ(
				(float) Math.toRadians(leftRotX),
				(float) Math.toRadians(leftRotY),
				(float) Math.toRadians(leftRotZ)
		);
	}

	public Quaternionf rightQuaternion() {
		return new Quaternionf().rotationXYZ(
				(float) Math.toRadians(rightRotX),
				(float) Math.toRadians(rightRotY),
				(float) Math.toRadians(rightRotZ)
		);
	}

	public Transformation toLocalTransformation() {
		return new Transformation(
				new Vector3f(translationX, translationY, translationZ),
				leftQuaternion(),
				new Vector3f(scaleX, scaleY, scaleZ),
				rightQuaternion()
		);
	}

	public Display.BillboardConstraints resolveBillboard() {
		if (billboard == null) return Display.BillboardConstraints.FIXED;
		return switch (billboard.toUpperCase()) {
			case "VERTICAL" -> Display.BillboardConstraints.VERTICAL;
			case "HORIZONTAL" -> Display.BillboardConstraints.HORIZONTAL;
			case "CENTER" -> Display.BillboardConstraints.CENTER;
			default -> Display.BillboardConstraints.FIXED;
		};
	}

	public ItemDisplayContext resolveItemContext() {
		if (itemDisplayContext == null) return ItemDisplayContext.FIXED;
		try {
			return ItemDisplayContext.valueOf(itemDisplayContext.toUpperCase());
		} catch (IllegalArgumentException ignored) {
			return ItemDisplayContext.FIXED;
		}
	}

	public Display.TextDisplay.Align resolveTextAlign() {
		if (alignment == null) return Display.TextDisplay.Align.CENTER;
		return switch (alignment.toUpperCase()) {
			case "LEFT" -> Display.TextDisplay.Align.LEFT;
			case "RIGHT" -> Display.TextDisplay.Align.RIGHT;
			default -> Display.TextDisplay.Align.CENTER;
		};
	}

	public byte buildTextFlagsByte() {
		byte flags = 0;
		if (textShadow) flags |= Display.TextDisplay.FLAG_SHADOW;
		if (seeThrough) flags |= Display.TextDisplay.FLAG_SEE_THROUGH;
		if (defaultBackground) flags |= Display.TextDisplay.FLAG_USE_DEFAULT_BACKGROUND;
		Display.TextDisplay.Align align = resolveTextAlign();
		if (align == Display.TextDisplay.Align.LEFT) flags |= Display.TextDisplay.FLAG_ALIGN_LEFT;
		else if (align == Display.TextDisplay.Align.RIGHT) flags |= Display.TextDisplay.FLAG_ALIGN_RIGHT;
		return flags;
	}

	public byte resolveTextOpacityByte() {
		int clamped = Math.clamp(textOpacity, 0, 255);
		return (byte) clamped;
	}

	public BlockState resolveBlockState() {
		Identifier id = blockId != null ? Identifier.tryParse(blockId.trim()) : null;
		Block block = id != null ? BuiltInRegistries.BLOCK.getValue(id) : Blocks.QUARTZ_BLOCK;
		if (block == null || (block == Blocks.AIR && (blockId == null || !blockId.endsWith("air")))) {
			block = Blocks.QUARTZ_BLOCK;
		}
		BlockState state = block.defaultBlockState();
		if (blockProperties != null && !blockProperties.isEmpty()) {
			for (Property<?> prop : state.getProperties()) {
				String raw = blockProperties.get(prop.getName());
				if (raw != null) {
					state = applyProperty(state, prop, raw);
				}
			}
		}
		return state;
	}

	private static <T extends Comparable<T>> BlockState applyProperty(BlockState state, Property<T> prop, String valueStr) {
		Optional<T> parsed = prop.getValue(valueStr);
		return parsed.map(v -> state.setValue(prop, v)).orElse(state);
	}

	public static <T extends Comparable<T>> BlockState cycleProperty(BlockState state, Property<T> prop) {
		return state.cycle(prop);
	}

	public static <T extends Comparable<T>> String propertyValueName(BlockState state, Property<T> prop) {
		return prop.getName(state.getValue(prop));
	}

	public void syncBlockPropertiesFromState(BlockState state) {
		if (blockProperties == null) blockProperties = new LinkedHashMap<>();
		blockProperties.clear();
		for (Property<?> prop : state.getProperties()) {
			blockProperties.put(prop.getName(), propertyValueName(state, prop));
		}
	}

	public ItemStack resolveItemStack(HolderLookup.Provider registries) {
		if (itemSnbt != null && !itemSnbt.isBlank() && registries != null) {
			DataResult<ItemStack> res = ItemSnbtHelper.decodeItemStack(itemSnbt, registries);
			Optional<ItemStack> opt = res.result();
			if (opt.isPresent() && !opt.get().isEmpty()) {
				return opt.get();
			}
		}
		Identifier id = itemId != null ? Identifier.tryParse(itemId.trim()) : null;
		Item item = id != null ? BuiltInRegistries.ITEM.getValue(id) : Items.DIAMOND_SWORD;
		if (item == null || item == Items.AIR) {
			item = Items.DIAMOND_SWORD;
		}
		return new ItemStack(item);
	}

	public Component resolveTextComponent() {
		String src = text != null ? text : "";
		if (cachedTextComponent != null && src.equals(cachedTextSource)) {
			return cachedTextComponent;
		}
		String normalized = src.replace("\\n", "\n");
		String[] lines = normalized.split("\n", -1);
		MutableComponent out = Component.empty();
		for (int i = 0; i < lines.length; i++) {
			if (i > 0) out.append(Component.literal("\n"));
			out.append(GradientEngine.parseFormattedText(lines[i], false));
		}
		cachedTextSource = src;
		cachedTextComponent = out;
		return out;
	}

	public void invalidateTextCache() {
		cachedTextSource = null;
		cachedTextComponent = null;
	}

	public boolean isValidBlock() {
		Identifier id = blockId != null ? Identifier.tryParse(blockId.trim()) : null;
		return id != null && BuiltInRegistries.BLOCK.containsKey(id);
	}

	public boolean isValidItem() {
		Identifier id = itemId != null ? Identifier.tryParse(itemId.trim()) : null;
		return id != null && BuiltInRegistries.ITEM.containsKey(id);
	}
}
