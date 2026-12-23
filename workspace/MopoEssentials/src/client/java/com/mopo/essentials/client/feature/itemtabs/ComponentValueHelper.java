package com.mopo.essentials.client.feature.itemtabs;

import com.mopo.essentials.client.feature.editor.AbstractEditorTab;
import com.mopo.essentials.client.feature.editor.EditorContext;
import com.mopo.essentials.client.feature.editor.EditorTab;
import com.mopo.fabriclib.client.gui.widget.StudioButton;
import com.mopo.fabriclib.client.gui.widget.StudioSlider;
import com.mopo.fabriclib.client.gui.widget.StudioTextBox;
import com.mopo.fabriclib.client.gui.widget.StudioToggle;
import com.mopo.fabriclib.client.text.GradientEngine;
import net.minecraft.client.gui.Font;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.StringRepresentable;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.axolotl.Axolotl;
import net.minecraft.world.entity.animal.cow.MushroomCow;
import net.minecraft.world.entity.animal.equine.Llama;
import net.minecraft.world.entity.animal.equine.Variant;
import net.minecraft.world.entity.animal.fish.Salmon;
import net.minecraft.world.entity.animal.fish.TropicalFish;
import net.minecraft.world.entity.animal.fox.Fox;
import net.minecraft.world.entity.animal.parrot.Parrot;
import net.minecraft.world.entity.animal.rabbit.Rabbit;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.AttackRange;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.MapPostProcessing;
import net.minecraft.world.item.component.OminousBottleAmplifier;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.component.UseCooldown;
import net.minecraft.world.item.component.UseEffects;
import net.minecraft.world.item.component.Weapon;
import net.minecraft.world.item.enchantment.Enchantable;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.level.saveddata.maps.MapId;

import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Random;
import java.util.SequencedSet;
import java.util.function.Function;
import java.util.function.Supplier;

final class ComponentValueHelper {
	private static final DecimalFormat FMT = new DecimalFormat("0.##");
	private static final Random RNG = new Random();

	private static final int[] QUICK_DYE_COLORS = {
			0xE53935, 0xFB8C00, 0xFDD835, 0x43A047,
			0x00ACC1, 0x1E88E5, 0x8E24AA, 0xF5F5F5
	};
	private static final String[] QUICK_DYE_NAMES = {
			"Red", "Orange", "Gold", "Green", "Cyan", "Blue", "Purple", "White"
	};

	private ComponentValueHelper() {
	}

	static String shortComponentId(DataComponentType<?> type) {
		if (type == null) return "none";
		Identifier id = BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(type);
		if (id == null) return "unknown";
		return "minecraft".equals(id.getNamespace()) ? id.getPath() : id.toString();
	}

	static String typeTag(DataComponentType<?> type) {
		if (type == null) return "";
		if (type.codec() == null) return "[Transient]";
		if (isUnitFlag(type)) return "[Flag]";
		if (type == DataComponents.ENCHANTMENT_GLINT_OVERRIDE) return "[Bool]";
		if (isIntEditor(type)) return "[Int]";
		if (isFloatEditor(type)) return "[Float]";
		if (type == DataComponents.RARITY || type == DataComponents.MAP_POST_PROCESSING || isMobVariantEnum(type)) {
			return "[Choice]";
		}
		if (isDyeColor(type) || type == DataComponents.DYED_COLOR) return "[Color]";
		if (type == DataComponents.CUSTOM_NAME || type == DataComponents.ITEM_NAME) return "[Text]";
		if (isIdEditor(type)) return "[ID]";
		if (isStructuredEditor(type) || tabShortcut(type) != null) return "[Editor]";
		return "[SNBT]";
	}

	static String placeholderHint(DataComponentType<?> type) {
		if (type == null) return "";
		if (type.codec() == null) return "(transient / no codec)";
		if (isUnitFlag(type)) return "(click to toggle flag on/off)";
		if (type == DataComponents.ENCHANTMENT_GLINT_OVERRIDE) return "(click to force glint true/false)";
		if (isIntEditor(type) || isFloatEditor(type)) return "(click to set with slider & presets)";
		if (isDyeColor(type) || type == DataComponents.DYED_COLOR) return "(click to pick color)";
		if (type == DataComponents.RARITY || type == DataComponents.MAP_POST_PROCESSING || isMobVariantEnum(type)) {
			return "(click to choose value)";
		}
		if (tabShortcut(type) != null) return "(has dedicated editor tab)";
		if (isStructuredEditor(type)) return "(click to edit with guided controls)";
		return "(not present - click to add or use Template)";
	}

	static int guidedHeight(DataComponentType<?> type) {
		if (type == null) return 0;
		if (isIntEditor(type) || isFloatEditor(type) || isDyeColor(type)
				|| type == DataComponents.DYED_COLOR
				|| type == DataComponents.FOOD
				|| type == DataComponents.CONSUMABLE
				|| type == DataComponents.WEAPON
				|| type == DataComponents.ATTACK_RANGE
				|| type == DataComponents.USE_COOLDOWN
				|| type == DataComponents.EQUIPPABLE
				|| type == DataComponents.CUSTOM_MODEL_DATA
				|| type == DataComponents.TOOLTIP_DISPLAY) {
			return 42;
		}
		return 22;
	}

	static String starterSnbt(DataComponentType<?> type) {
		if (type == null) return "{}";
		if (isUnitFlag(type)) return "{}";
		if (type == DataComponents.ENCHANTMENT_GLINT_OVERRIDE) return "true";
		if (type == DataComponents.MAX_STACK_SIZE) return "64";
		if (type == DataComponents.MAX_DAMAGE) return "1561";
		if (type == DataComponents.DAMAGE) return "0";
		if (type == DataComponents.REPAIR_COST) return "0";
		if (type == DataComponents.ADDITIONAL_TRADE_COST) return "1";
		if (type == DataComponents.MINIMUM_ATTACK_CHARGE) return "0.0f";
		if (type == DataComponents.POTION_DURATION_SCALE) return "1.0f";
		if (type == DataComponents.RARITY) return "\"epic\"";
		if (type == DataComponents.DYED_COLOR) return "16733525";
		if (type == DataComponents.ENCHANTABLE) return "{value:15}";
		if (type == DataComponents.OMINOUS_BOTTLE_AMPLIFIER) return "0";
		if (type == DataComponents.MAP_ID) return "0";
		if (type == DataComponents.FOOD) return "{nutrition:8,saturation:12.8f,can_always_eat:1b}";
		if (type == DataComponents.CONSUMABLE) return "{consume_seconds:1.6f,animation:\"eat\",has_consume_particles:1b}";
		if (type == DataComponents.WEAPON) return "{item_damage_per_attack:1,disable_blocking_for_seconds:0.0f}";
		if (type == DataComponents.ATTACK_RANGE) {
			return "{min_reach:0.0f,max_reach:5.0f,min_creative_reach:0.0f,max_creative_reach:6.0f,hitbox_margin:0.3f,mob_factor:1.0f}";
		}
		if (type == DataComponents.USE_COOLDOWN) return "{seconds:3.0f}";
		if (type == DataComponents.USE_EFFECTS) return "{can_sprint:1b,interact_vibrations:1b,speed_multiplier:0.5f}";
		if (type == DataComponents.EQUIPPABLE) return "{slot:\"head\",swappable:1b,dispensable:1b,damage_on_hurt:1b}";
		if (type == DataComponents.CUSTOM_MODEL_DATA) return "{floats:[1.0f]}";
		if (type == DataComponents.TOOLTIP_DISPLAY) return "{hide_tooltip:0b,hidden_components:[]}";
		if (type == DataComponents.CUSTOM_DATA) return "{custom_tag:1b}";
		if (type == DataComponents.ITEM_MODEL) return "\"minecraft:diamond_sword\"";
		if (type == DataComponents.TOOLTIP_STYLE) return "\"minecraft:default\"";
		if (type == DataComponents.NOTE_BLOCK_SOUND) return "\"minecraft:entity.experience_orb.pickup\"";
		if (type == DataComponents.CUSTOM_NAME || type == DataComponents.ITEM_NAME) return "\"Custom Item\"";
		if (type == DataComponents.DEATH_PROTECTION) return "{death_effects:[]}";
		if (type == DataComponents.DAMAGE_RESISTANT) return "{types:\"#minecraft:is_fire\"}";
		if (type == DataComponents.BLOCKS_ATTACKS) return "{block_delay_seconds:0.0f}";
		if (type == DataComponents.POTION_CONTENTS) return "{potion:\"minecraft:swiftness\"}";
		if (type == DataComponents.FIREWORKS) return "{flight_duration:1b,explosions:[]}";
		if (type == DataComponents.LOCK) return "{items:\"minecraft:tripwire_hook\"}";
		if (type == DataComponents.PROFILE) return "{name:\"Notch\"}";
		if (type == DataComponents.JUKEBOX_PLAYABLE) return "\"minecraft:pigstep\"";
		if (type == DataComponents.BREAK_SOUND) return "\"minecraft:entity.item.break\"";
		if (isDyeColor(type)) return "\"red\"";
		if (type == DataComponents.MAP_POST_PROCESSING) return "\"lock\"";
		if (type == DataComponents.FOX_VARIANT) return "\"red\"";
		if (type == DataComponents.SALMON_SIZE) return "\"medium\"";
		if (type == DataComponents.PARROT_VARIANT) return "\"red_blue\"";
		if (type == DataComponents.MOOSHROOM_VARIANT) return "\"red\"";
		if (type == DataComponents.RABBIT_VARIANT) return "\"brown\"";
		if (type == DataComponents.HORSE_VARIANT) return "\"white\"";
		if (type == DataComponents.LLAMA_VARIANT) return "\"creamy\"";
		if (type == DataComponents.AXOLOTL_VARIANT) return "\"lucy\"";
		if (type == DataComponents.TROPICAL_FISH_PATTERN) return "\"kob\"";
		return "{}";
	}

	@SuppressWarnings("unchecked")
	static void buildGuidedControls(
			DataComponentType<?> type,
			int x, int y, int width,
			Font font,
			AbstractEditorTab.WidgetAdder adder,
			EditorContext ctx,
			Runnable onChangedNoRebuild,
			Runnable onChangedRebuild
	) {
		if (type == null) return;
		ItemStack stack = ctx.getWorkingStack();

		// 1. Unit Flags
		if (isUnitFlag(type)) {
			DataComponentType<Unit> unitType = (DataComponentType<Unit>) type;
			boolean present = stack.has(unitType);
			adder.add(new StudioToggle(x, y, Math.min(180, width), 19, "Enabled on Item", present, v -> {
				ctx.mutateStack(s -> {
					if (v) s.set(unitType, Unit.INSTANCE);
					else s.remove(unitType);
				}, true);
				onChangedRebuild.run();
			}));
			return;
		}

		// 2. Boolean (ENCHANTMENT_GLINT_OVERRIDE)
		if (type == DataComponents.ENCHANTMENT_GLINT_OVERRIDE) {
			Boolean cur = stack.get(DataComponents.ENCHANTMENT_GLINT_OVERRIDE);
			int bw = (width - 6) / 3;
			adder.add(new StudioButton(x, y, bw, 19, "True (Force On)", StudioButton.Variant.CHIP, b -> {
				ctx.mutateStack(s -> s.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true), true);
				onChangedRebuild.run();
			}).setSelected(Boolean.TRUE.equals(cur)));
			adder.add(new StudioButton(x + bw + 3, y, bw, 19, "False (Force Off)", StudioButton.Variant.CHIP, b -> {
				ctx.mutateStack(s -> s.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, false), true);
				onChangedRebuild.run();
			}).setSelected(Boolean.FALSE.equals(cur)));
			adder.add(new StudioButton(x + (bw + 3) * 2, y, x + width - (x + (bw + 3) * 2), 19, "Unset", StudioButton.Variant.CHIP, b -> {
				ctx.mutateStack(s -> s.remove(DataComponents.ENCHANTMENT_GLINT_OVERRIDE), true);
				onChangedRebuild.run();
			}).setSelected(cur == null));
			return;
		}

		// 3. Int / Int-wrapper editors
		if (type == DataComponents.MAX_STACK_SIZE) {
			buildIntEditor(x, y, width, font, adder, ctx, "Stack", 1, 99,
					stack.getOrDefault(DataComponents.MAX_STACK_SIZE, 64),
					new int[]{1, 16, 64, 99},
					v -> ctx.mutateStack(s -> s.set(DataComponents.MAX_STACK_SIZE, v), true),
					v -> ctx.mutateStack(s -> s.set(DataComponents.MAX_STACK_SIZE, v), false),
					onChangedNoRebuild);
			return;
		}
		if (type == DataComponents.MAX_DAMAGE) {
			buildIntEditor(x, y, width, font, adder, ctx, "MaxDmg", 1, 10000,
					stack.getOrDefault(DataComponents.MAX_DAMAGE, 1561),
					new int[]{100, 500, 1561, 2031, 9999},
					v -> ctx.mutateStack(s -> s.set(DataComponents.MAX_DAMAGE, v), true),
					v -> ctx.mutateStack(s -> s.set(DataComponents.MAX_DAMAGE, v), false),
					onChangedNoRebuild);
			return;
		}
		if (type == DataComponents.DAMAGE) {
			int maxDmg = Math.max(100, stack.getMaxDamage());
			buildIntEditor(x, y, width, font, adder, ctx, "Damage", 0, maxDmg,
					stack.getOrDefault(DataComponents.DAMAGE, 0),
					new int[]{0, Math.min(10, maxDmg), Math.min(50, maxDmg), Math.min(100, maxDmg), Math.max(0, maxDmg - 1)},
					v -> ctx.mutateStack(s -> s.set(DataComponents.DAMAGE, v), true),
					v -> ctx.mutateStack(s -> s.set(DataComponents.DAMAGE, v), false),
					onChangedNoRebuild);
			return;
		}
		if (type == DataComponents.REPAIR_COST) {
			buildIntEditor(x, y, width, font, adder, ctx, "Cost", 0, 100,
					stack.getOrDefault(DataComponents.REPAIR_COST, 0),
					new int[]{0, 1, 5, 15, 40},
					v -> ctx.mutateStack(s -> s.set(DataComponents.REPAIR_COST, v), true),
					v -> ctx.mutateStack(s -> s.set(DataComponents.REPAIR_COST, v), false),
					onChangedNoRebuild);
			return;
		}
		if (type == DataComponents.ADDITIONAL_TRADE_COST) {
			buildIntEditor(x, y, width, font, adder, ctx, "Trade", 0, 64,
					stack.getOrDefault(DataComponents.ADDITIONAL_TRADE_COST, 0),
					new int[]{0, 1, 5, 16, 64},
					v -> ctx.mutateStack(s -> s.set(DataComponents.ADDITIONAL_TRADE_COST, v), true),
					v -> ctx.mutateStack(s -> s.set(DataComponents.ADDITIONAL_TRADE_COST, v), false),
					onChangedNoRebuild);
			return;
		}
		if (type == DataComponents.ENCHANTABLE) {
			Enchantable cur = stack.get(DataComponents.ENCHANTABLE);
			buildIntEditor(x, y, width, font, adder, ctx, "Ench", 1, 100,
					cur != null ? cur.value() : 15,
					new int[]{1, 10, 15, 22, 50},
					v -> ctx.mutateStack(s -> s.set(DataComponents.ENCHANTABLE, new Enchantable(v)), true),
					v -> ctx.mutateStack(s -> s.set(DataComponents.ENCHANTABLE, new Enchantable(v)), false),
					onChangedNoRebuild);
			return;
		}
		if (type == DataComponents.OMINOUS_BOTTLE_AMPLIFIER) {
			OminousBottleAmplifier cur = stack.get(DataComponents.OMINOUS_BOTTLE_AMPLIFIER);
			buildIntEditor(x, y, width, font, adder, ctx, "Amp", 0, 4,
					cur != null ? cur.value() : 0,
					new int[]{0, 1, 2, 3, 4},
					v -> ctx.mutateStack(s -> s.set(DataComponents.OMINOUS_BOTTLE_AMPLIFIER, new OminousBottleAmplifier(v)), true),
					v -> ctx.mutateStack(s -> s.set(DataComponents.OMINOUS_BOTTLE_AMPLIFIER, new OminousBottleAmplifier(v)), false),
					onChangedNoRebuild);
			return;
		}
		if (type == DataComponents.MAP_ID) {
			MapId cur = stack.get(DataComponents.MAP_ID);
			buildIntEditor(x, y, width, font, adder, ctx, "MapID", 0, 1000,
					cur != null ? cur.id() : 0,
					new int[]{0, 1, 5, 10, 100},
					v -> ctx.mutateStack(s -> s.set(DataComponents.MAP_ID, new MapId(v)), true),
					v -> ctx.mutateStack(s -> s.set(DataComponents.MAP_ID, new MapId(v)), false),
					onChangedNoRebuild);
			return;
		}

		// 4. Float editors
		if (type == DataComponents.MINIMUM_ATTACK_CHARGE) {
			buildFloatEditor(x, y, width, font, adder, "Charge", 0.0, 1.0, 0.05,
					stack.getOrDefault(DataComponents.MINIMUM_ATTACK_CHARGE, 0.0f),
					new double[]{0.0, 0.25, 0.5, 0.75, 1.0},
					v -> ctx.mutateStack(s -> s.set(DataComponents.MINIMUM_ATTACK_CHARGE, (float) v), true),
					v -> ctx.mutateStack(s -> s.set(DataComponents.MINIMUM_ATTACK_CHARGE, (float) v), false),
					onChangedNoRebuild);
			return;
		}
		if (type == DataComponents.POTION_DURATION_SCALE) {
			buildFloatEditor(x, y, width, font, adder, "Scale", 0.0, 5.0, 0.1,
					stack.getOrDefault(DataComponents.POTION_DURATION_SCALE, 1.0f),
					new double[]{0.25, 0.5, 1.0, 2.0, 4.0},
					v -> ctx.mutateStack(s -> s.set(DataComponents.POTION_DURATION_SCALE, (float) v), true),
					v -> ctx.mutateStack(s -> s.set(DataComponents.POTION_DURATION_SCALE, (float) v), false),
					onChangedNoRebuild);
			return;
		}

		// 5. Rarity & MapPostProcessing
		if (type == DataComponents.RARITY) {
			buildEnumChips(DataComponents.RARITY, Rarity.values(), r -> capitalize(r.getSerializedName()),
					x, y, width, adder, ctx, onChangedRebuild);
			return;
		}
		if (type == DataComponents.MAP_POST_PROCESSING) {
			buildEnumChips(DataComponents.MAP_POST_PROCESSING, MapPostProcessing.values(), m -> capitalize(m.name()),
					x, y, width, adder, ctx, onChangedRebuild);
			return;
		}

		// 6. DyeColor (16 swatches across 2 rows)
		if (isDyeColor(type)) {
			DataComponentType<DyeColor> dyeType = (DataComponentType<DyeColor>) type;
			DyeColor cur = stack.get(dyeType);
			DyeColor[] colors = DyeColor.values();
			int perRow = 8;
			int bw = (width - (perRow - 1) * 2) / perRow;
			for (int i = 0; i < colors.length; i++) {
				DyeColor c = colors[i];
				int row = i / perRow;
				int col = i % perRow;
				int bx = x + col * (bw + 2);
				int by = y + row * 20;
				int w = (col == perRow - 1) ? (x + width - bx) : bw;
				adder.add(new StudioButton(bx, by, w, 18, shortDyeLabel(c), StudioButton.Variant.CHIP, b -> {
					ctx.mutateStack(s -> s.set(dyeType, c), true);
					onChangedRebuild.run();
				}).setBadgeColor(c.getTextureDiffuseColor())
						.setSelected(c == cur)
						.setTooltipText(capitalize(c.getSerializedName())));
			}
			return;
		}

		// 7. Mob variant enums
		if (type == DataComponents.FOX_VARIANT) {
			buildEnumChips(DataComponents.FOX_VARIANT, Fox.Variant.values(), v -> capitalize(v.getSerializedName()),
					x, y, width, adder, ctx, onChangedRebuild);
			return;
		}
		if (type == DataComponents.SALMON_SIZE) {
			buildEnumChips(DataComponents.SALMON_SIZE, Salmon.Variant.values(), v -> capitalize(v.getSerializedName()),
					x, y, width, adder, ctx, onChangedRebuild);
			return;
		}
		if (type == DataComponents.PARROT_VARIANT) {
			buildEnumChips(DataComponents.PARROT_VARIANT, Parrot.Variant.values(), v -> shortVariant(v.getSerializedName()),
					x, y, width, adder, ctx, onChangedRebuild);
			return;
		}
		if (type == DataComponents.MOOSHROOM_VARIANT) {
			buildEnumChips(DataComponents.MOOSHROOM_VARIANT, MushroomCow.Variant.values(), v -> capitalize(v.getSerializedName()),
					x, y, width, adder, ctx, onChangedRebuild);
			return;
		}
		if (type == DataComponents.LLAMA_VARIANT) {
			buildEnumChips(DataComponents.LLAMA_VARIANT, Llama.Variant.values(), v -> capitalize(v.getSerializedName()),
					x, y, width, adder, ctx, onChangedRebuild);
			return;
		}
		if (type == DataComponents.AXOLOTL_VARIANT) {
			buildEnumChips(DataComponents.AXOLOTL_VARIANT, Axolotl.Variant.values(), v -> capitalize(v.getSerializedName()),
					x, y, width, adder, ctx, onChangedRebuild);
			return;
		}
		if (type == DataComponents.RABBIT_VARIANT) {
			buildEnumCycler(DataComponents.RABBIT_VARIANT, Rabbit.Variant.values(), StringRepresentable::getSerializedName,
					x, y, width, adder, ctx, onChangedRebuild);
			return;
		}
		if (type == DataComponents.HORSE_VARIANT) {
			buildEnumCycler(DataComponents.HORSE_VARIANT, Variant.values(), StringRepresentable::getSerializedName,
					x, y, width, adder, ctx, onChangedRebuild);
			return;
		}
		if (type == DataComponents.TROPICAL_FISH_PATTERN) {
			buildEnumCycler(DataComponents.TROPICAL_FISH_PATTERN, TropicalFish.Pattern.values(), StringRepresentable::getSerializedName,
					x, y, width, adder, ctx, onChangedRebuild);
			return;
		}

		// 8. DyedItemColor
		if (type == DataComponents.DYED_COLOR) {
			DyedItemColor cur = stack.get(DataComponents.DYED_COLOR);
			int curRgb = cur != null ? (cur.rgb() & 0xFFFFFF) : 0xE53935;
			int btnW = 62;
			int randW = 54;
			int boxW = Math.max(60, width - btnW - randW - 6);
			StudioTextBox hexBox = adder.add(new StudioTextBox(font, x, y, boxW, 19, "#RRGGBB"));
			hexBox.setValue(String.format("#%06X", curRgb));
			adder.add(new StudioButton(x + boxW + 3, y, btnW, 19, "Apply Hex", StudioButton.Variant.PRIMARY, b -> {
				Integer parsed = GradientEngine.tryParseHex(hexBox.getValue().trim());
				if (parsed == null) {
					ctx.showStatus("Invalid hex color (use #RRGGBB).", true);
					return;
				}
				ctx.mutateStack(s -> s.set(DataComponents.DYED_COLOR, new DyedItemColor(parsed & 0xFFFFFF)), true);
				onChangedRebuild.run();
			}));
			adder.add(new StudioButton(x + boxW + btnW + 6, y, x + width - (x + boxW + btnW + 6), 19, "Random", StudioButton.Variant.DEFAULT, b -> {
				int rgb = RNG.nextInt(0x1000000);
				ctx.mutateStack(s -> s.set(DataComponents.DYED_COLOR, new DyedItemColor(rgb)), true);
				onChangedRebuild.run();
			}));

			int sw = (width - 7 * 2) / 8;
			for (int i = 0; i < QUICK_DYE_COLORS.length; i++) {
				int rgb = QUICK_DYE_COLORS[i];
				int bx = x + i * (sw + 2);
				int w = (i == QUICK_DYE_COLORS.length - 1) ? (x + width - bx) : sw;
				adder.add(new StudioButton(bx, y + 21, w, 18, QUICK_DYE_NAMES[i], StudioButton.Variant.CHIP, b -> {
					ctx.mutateStack(s -> s.set(DataComponents.DYED_COLOR, new DyedItemColor(rgb)), true);
					onChangedRebuild.run();
				}).setBadgeColor(rgb).setSelected(cur != null && (cur.rgb() & 0xFFFFFF) == rgb));
			}
			return;
		}

		// 9. Text (CUSTOM_NAME / ITEM_NAME)
		if (type == DataComponents.CUSTOM_NAME || type == DataComponents.ITEM_NAME) {
			DataComponentType<Component> textType = (DataComponentType<Component>) type;
			Component cur = stack.get(textType);
			int tabW = 66;
			int applyW = 46;
			int boxW = Math.max(60, width - tabW - applyW - 6);
			StudioTextBox textBox = adder.add(new StudioTextBox(font, x, y, boxW, 19, "Enter text (supports & codes / #hex)..."));
			textBox.setValue(cur != null ? cur.getString() : "");
			adder.add(new StudioButton(x + boxW + 3, y, applyW, 19, "Apply", StudioButton.Variant.PRIMARY, b -> {
				String val = textBox.getValue();
				if (val.isEmpty()) {
					ctx.mutateStack(s -> s.remove(textType), true);
				} else {
					Component comp = GradientEngine.parseFormattedText(val, true);
					ctx.mutateStack(s -> s.set(textType, comp), true);
				}
				onChangedNoRebuild.run();
			}));
			adder.add(new StudioButton(x + boxW + applyW + 6, y, x + width - (x + boxW + applyW + 6), 19, "Name Tab", StudioButton.Variant.CHIP, b ->
					ctx.switchTab(EditorTab.NAME_LORE)));
			return;
		}

		// 10. Identifier editors
		if (type == DataComponents.ITEM_MODEL) {
			buildIdEditor(DataComponents.ITEM_MODEL, x, y, width, font, adder, ctx,
					new String[]{"minecraft:diamond_sword", "minecraft:nether_star", "minecraft:totem_of_undying"},
					new String[]{"Sword", "Star", "Totem"}, onChangedNoRebuild);
			return;
		}
		if (type == DataComponents.TOOLTIP_STYLE) {
			buildIdEditor(DataComponents.TOOLTIP_STYLE, x, y, width, font, adder, ctx,
					new String[]{"minecraft:default"},
					new String[]{"Default"}, onChangedNoRebuild);
			return;
		}
		if (type == DataComponents.NOTE_BLOCK_SOUND) {
			buildIdEditor(DataComponents.NOTE_BLOCK_SOUND, x, y, width, font, adder, ctx,
					new String[]{"minecraft:entity.experience_orb.pickup", "minecraft:block.note_block.pling"},
					new String[]{"Orb", "Pling"}, onChangedNoRebuild);
			return;
		}

		// 11. Food
		if (type == DataComponents.FOOD) {
			FoodProperties cur = stack.getOrDefault(DataComponents.FOOD, new FoodProperties(4, 2.4f, false));
			int[] nutr = {cur.nutrition()};
			float[] sat = {cur.saturation()};
			boolean[] always = {cur.canAlwaysEat()};
			Runnable saveLive = () -> {
				FoodProperties next = new FoodProperties(nutr[0], sat[0], always[0]);
				ctx.mutateStack(s -> s.set(DataComponents.FOOD, next), false);
				onChangedNoRebuild.run();
			};
			int half = (width - 4) / 2;
			adder.add(new StudioSlider(x, y, half, 19, "Nutr", 0, 20, nutr[0], 1, true, v -> {
				nutr[0] = (int) Math.round(v);
				saveLive.run();
			}));
			adder.add(new StudioSlider(x + half + 4, y, width - half - 4, 19, "Sat", 0, 20, sat[0], 0.5, false, v -> {
				sat[0] = v.floatValue();
				saveLive.run();
			}));

			int togW = Math.min(92, Math.max(66, width / 3));
			adder.add(new StudioToggle(x, y + 21, togW, 18, "Always Eat", always[0], v -> {
				always[0] = v;
				ctx.mutateStack(s -> s.set(DataComponents.FOOD, new FoodProperties(nutr[0], sat[0], always[0])), true);
				onChangedRebuild.run();
			}));
			int pStart = x + togW + 3;
			int pW = (x + width - pStart - 4) / 3;
			addFoodPreset(adder, pStart, y + 21, pW, "Apple 4/2.4", 4, 2.4f, false, ctx, onChangedRebuild);
			addFoodPreset(adder, pStart + pW + 2, y + 21, pW, "Steak 8/12.8", 8, 12.8f, false, ctx, onChangedRebuild);
			addFoodPreset(adder, pStart + (pW + 2) * 2, y + 21, x + width - (pStart + (pW + 2) * 2), "GApple 4/9.6", 4, 9.6f, true, ctx, onChangedRebuild);
			return;
		}

		// 12. Consumable
		if (type == DataComponents.CONSUMABLE) {
			Consumable cur = stack.getOrDefault(DataComponents.CONSUMABLE, Consumable.builder().build());
			float[] secs = {cur.consumeSeconds()};
			boolean[] particles = {cur.hasConsumeParticles()};
			ItemUseAnimation[] anim = {cur.animation()};
			Supplier<Consumable> make = () -> {
				Consumable.Builder b = Consumable.builder()
						.consumeSeconds(secs[0])
						.animation(anim[0])
						.sound(cur.sound())
						.hasConsumeParticles(particles[0]);
				for (var eff : cur.onConsumeEffects()) {
					b.onConsume(eff);
				}
				return b.build();
			};
			int togW = Math.min(90, Math.max(66, width / 3));
			int slW = Math.max(60, width - togW - 4);
			adder.add(new StudioSlider(x, y, slW, 19, "Time (s)", 0.1, 5.0, secs[0], 0.1, false, v -> {
				secs[0] = v.floatValue();
				ctx.mutateStack(s -> s.set(DataComponents.CONSUMABLE, make.get()), false);
				onChangedNoRebuild.run();
			}));
			adder.add(new StudioToggle(x + slW + 4, y, width - slW - 4, 19, "Particles", particles[0], v -> {
				particles[0] = v;
				ctx.mutateStack(s -> s.set(DataComponents.CONSUMABLE, make.get()), true);
				onChangedRebuild.run();
			}));

			ItemUseAnimation[] anims = {
					ItemUseAnimation.EAT, ItemUseAnimation.DRINK, ItemUseAnimation.BLOCK,
					ItemUseAnimation.BOW, ItemUseAnimation.TOOT_HORN, ItemUseAnimation.SPEAR
			};
			String[] labels = {"Eat", "Drink", "Block", "Bow", "Toot", "Spear"};
			int aw = (width - 2 * (anims.length - 1)) / anims.length;
			for (int i = 0; i < anims.length; i++) {
				ItemUseAnimation a = anims[i];
				int ax = x + i * (aw + 2);
				int w = (i == anims.length - 1) ? (x + width - ax) : aw;
				adder.add(new StudioButton(ax, y + 21, w, 18, labels[i], StudioButton.Variant.CHIP, b -> {
					anim[0] = a;
					ctx.mutateStack(s -> s.set(DataComponents.CONSUMABLE, make.get()), true);
					onChangedRebuild.run();
				}).setSelected(cur.animation() == a));
			}
			return;
		}

		// 13. Weapon
		if (type == DataComponents.WEAPON) {
			Weapon cur = stack.getOrDefault(DataComponents.WEAPON, new Weapon(1, 0.0f));
			int[] dmg = {cur.itemDamagePerAttack()};
			float[] dis = {cur.disableBlockingForSeconds()};
			int half = (width - 4) / 2;
			adder.add(new StudioSlider(x, y, half, 19, "Dmg/Hit", 0, 10, dmg[0], 1, true, v -> {
				dmg[0] = (int) Math.round(v);
				ctx.mutateStack(s -> s.set(DataComponents.WEAPON, new Weapon(dmg[0], dis[0])), false);
				onChangedNoRebuild.run();
			}));
			adder.add(new StudioSlider(x + half + 4, y, width - half - 4, 19, "Disable Shield", 0, 10, dis[0], 0.5, false, v -> {
				dis[0] = v.floatValue();
				ctx.mutateStack(s -> s.set(DataComponents.WEAPON, new Weapon(dmg[0], dis[0])), false);
				onChangedNoRebuild.run();
			}));
			int pw = (width - 6) / 4;
			addWeaponPreset(adder, x, y + 21, pw, "Sword 1/0s", 1, 0f, ctx, onChangedRebuild);
			addWeaponPreset(adder, x + pw + 2, y + 21, pw, "Axe 2/5s", 2, 5f, ctx, onChangedRebuild);
			addWeaponPreset(adder, x + (pw + 2) * 2, y + 21, pw, "No Wear 0/0s", 0, 0f, ctx, onChangedRebuild);
			addWeaponPreset(adder, x + (pw + 2) * 3, y + 21, x + width - (x + (pw + 2) * 3), "Breaker 1/10s", 1, 10f, ctx, onChangedRebuild);
			return;
		}

		// 14. AttackRange
		if (type == DataComponents.ATTACK_RANGE) {
			AttackRange cur = stack.getOrDefault(DataComponents.ATTACK_RANGE, new AttackRange(0f, 3f, 0f, 5f, 0.3f, 1.0f));
			float[] minR = {cur.minReach()};
			float[] maxR = {cur.maxReach()};
			float[] margin = {cur.hitboxMargin()};
			Runnable saveLive = () -> {
				float maxC = Math.max(maxR[0], cur.maxCreativeReach());
				AttackRange next = new AttackRange(minR[0], Math.max(minR[0], maxR[0]), minR[0], maxC, margin[0], cur.mobFactor());
				ctx.mutateStack(s -> s.set(DataComponents.ATTACK_RANGE, next), false);
				onChangedNoRebuild.run();
			};
			int half = (width - 4) / 2;
			adder.add(new StudioSlider(x, y, half, 19, "Min", 0, 10, minR[0], 0.25, false, v -> {
				minR[0] = v.floatValue();
				saveLive.run();
			}));
			adder.add(new StudioSlider(x + half + 4, y, width - half - 4, 19, "Max", 1, 20, maxR[0], 0.5, false, v -> {
				maxR[0] = v.floatValue();
				saveLive.run();
			}));

			int mW = Math.min(110, Math.max(72, width / 3));
			adder.add(new StudioSlider(x, y + 21, mW, 18, "Margin", 0, 2, margin[0], 0.1, false, v -> {
				margin[0] = v.floatValue();
				saveLive.run();
			}));
			int pStart = x + mW + 3;
			int pW = (x + width - pStart - 4) / 3;
			addRangePreset(adder, pStart, y + 21, pW, "Default 0-3", 0f, 3f, 0.3f, ctx, onChangedRebuild);
			addRangePreset(adder, pStart + pW + 2, y + 21, pW, "Long 0-6", 0f, 6f, 0.3f, ctx, onChangedRebuild);
			addRangePreset(adder, pStart + (pW + 2) * 2, y + 21, x + width - (pStart + (pW + 2) * 2), "Sniper 0-12", 0f, 12f, 0.5f, ctx, onChangedRebuild);
			return;
		}

		// 15. UseCooldown
		if (type == DataComponents.USE_COOLDOWN) {
			UseCooldown cur = stack.getOrDefault(DataComponents.USE_COOLDOWN, new UseCooldown(3.0f));
			float[] secs = {cur.seconds()};
			StudioTextBox groupBox;
			int gW = Math.min(130, Math.max(76, width / 3));
			int slW = Math.max(60, width - gW - 4);
			groupBox = new StudioTextBox(font, x + slW + 4, y, width - slW - 4, 19, "Group ID (opt)");
			groupBox.setValue(cur.cooldownGroup().map(Identifier::toString).orElse(""));
			adder.add(new StudioSlider(x, y, slW, 19, "Cooldown (s)", 0.1, 60.0, secs[0], 0.5, false, v -> {
				secs[0] = v.floatValue();
				Optional<Identifier> grp = parseOptionalId(groupBox.getValue());
				ctx.mutateStack(s -> s.set(DataComponents.USE_COOLDOWN, new UseCooldown(secs[0], grp)), false);
				onChangedNoRebuild.run();
			}));
			groupBox.setResponder(s -> {
				Optional<Identifier> grp = parseOptionalId(s);
				ctx.mutateStack(st -> st.set(DataComponents.USE_COOLDOWN, new UseCooldown(secs[0], grp)), false);
				onChangedNoRebuild.run();
			});
			adder.add(groupBox);

			float[] presets = {0.5f, 1f, 3f, 5f, 15f, 30f};
			int pw = (width - 2 * (presets.length - 1)) / presets.length;
			for (int i = 0; i < presets.length; i++) {
				float p = presets[i];
				int px = x + i * (pw + 2);
				int w = (i == presets.length - 1) ? (x + width - px) : pw;
				String lbl = (p == (int) p ? Integer.toString((int) p) : Float.toString(p)) + "s";
				adder.add(new StudioButton(px, y + 21, w, 18, lbl, StudioButton.Variant.CHIP, b -> {
					Optional<Identifier> grp = parseOptionalId(groupBox.getValue());
					ctx.mutateStack(s -> s.set(DataComponents.USE_COOLDOWN, new UseCooldown(p, grp)), true);
					onChangedRebuild.run();
				}).setSelected(Math.abs(cur.seconds() - p) < 0.01f));
			}
			return;
		}

		// 16. UseEffects
		if (type == DataComponents.USE_EFFECTS) {
			UseEffects cur = stack.getOrDefault(DataComponents.USE_EFFECTS, UseEffects.DEFAULT);
			boolean[] sprint = {cur.canSprint()};
			boolean[] vibe = {cur.interactVibrations()};
			float[] spd = {cur.speedMultiplier()};
			int togW = Math.min(72, Math.max(54, width / 4));
			int slW = Math.max(60, width - togW * 2 - 6);
			adder.add(new StudioSlider(x, y, slW, 19, "Speed", 0.0, 2.0, spd[0], 0.05, false, v -> {
				spd[0] = v.floatValue();
				ctx.mutateStack(s -> s.set(DataComponents.USE_EFFECTS, new UseEffects(sprint[0], vibe[0], spd[0])), false);
				onChangedNoRebuild.run();
			}));
			adder.add(new StudioToggle(x + slW + 3, y, togW, 19, "Sprint", sprint[0], v -> {
				sprint[0] = v;
				ctx.mutateStack(s -> s.set(DataComponents.USE_EFFECTS, new UseEffects(sprint[0], vibe[0], spd[0])), true);
				onChangedRebuild.run();
			}));
			adder.add(new StudioToggle(x + slW + togW + 6, y, x + width - (x + slW + togW + 6), 19, "Vibe", vibe[0], v -> {
				vibe[0] = v;
				ctx.mutateStack(s -> s.set(DataComponents.USE_EFFECTS, new UseEffects(sprint[0], vibe[0], spd[0])), true);
				onChangedRebuild.run();
			}));
			return;
		}

		// 17. Equippable
		if (type == DataComponents.EQUIPPABLE) {
			Equippable cur = stack.get(DataComponents.EQUIPPABLE);
			EquipmentSlot curSlot = cur != null ? cur.slot() : EquipmentSlot.HEAD;
			boolean curSwap = cur == null || cur.swappable();
			boolean curDisp = cur == null || cur.dispensable();
			boolean curDmg = cur == null || cur.damageOnHurt();

			Function<Equippable, Equippable> keepExtras = next -> next;
			EquipmentSlot[] slots = {
					EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
					EquipmentSlot.FEET, EquipmentSlot.BODY, EquipmentSlot.SADDLE
			};
			String[] labels = {"Head", "Chest", "Legs", "Feet", "Body", "Saddle"};
			int sw = (width - 2 * (slots.length - 1)) / slots.length;
			for (int i = 0; i < slots.length; i++) {
				EquipmentSlot sl = slots[i];
				int bx = x + i * (sw + 2);
				int w = (i == slots.length - 1) ? (x + width - bx) : sw;
				adder.add(new StudioButton(bx, y, w, 19, labels[i], StudioButton.Variant.CHIP, b -> {
					Equippable next = keepExtras.apply(buildEquippable(cur, sl, curSwap, curDisp, curDmg));
					ctx.mutateStack(s -> s.set(DataComponents.EQUIPPABLE, next), true);
					onChangedRebuild.run();
				}).setSelected(cur != null && cur.slot() == sl));
			}

			int tw = (width - 6) / 3;
			adder.add(new StudioToggle(x, y + 21, tw, 18, "Swappable", curSwap, v -> {
				ctx.mutateStack(s -> s.set(DataComponents.EQUIPPABLE, buildEquippable(cur, curSlot, v, curDisp, curDmg)), true);
				onChangedRebuild.run();
			}));
			adder.add(new StudioToggle(x + tw + 3, y + 21, tw, 18, "Dispensable", curDisp, v -> {
				ctx.mutateStack(s -> s.set(DataComponents.EQUIPPABLE, buildEquippable(cur, curSlot, curSwap, v, curDmg)), true);
				onChangedRebuild.run();
			}));
			adder.add(new StudioToggle(x + (tw + 3) * 2, y + 21, x + width - (x + (tw + 3) * 2), 18, "Dmg Hurt", curDmg, v -> {
				ctx.mutateStack(s -> s.set(DataComponents.EQUIPPABLE, buildEquippable(cur, curSlot, curSwap, curDisp, v)), true);
				onChangedRebuild.run();
			}));
			return;
		}

		// 18. CustomModelData
		if (type == DataComponents.CUSTOM_MODEL_DATA) {
			CustomModelData cur = stack.getOrDefault(DataComponents.CUSTOM_MODEL_DATA, CustomModelData.EMPTY);
			int applyW = 48;
			int boxW = Math.max(50, (width - applyW - 6) / 2);
			StudioTextBox floatsBox = adder.add(new StudioTextBox(font, x, y, boxW, 19, "Floats (e.g. 1, 2.5)"));
			floatsBox.setValue(joinFloats(cur.floats()));
			StudioTextBox stringsBox = adder.add(new StudioTextBox(font, x + boxW + 3, y, boxW, 19, "Strings (comma-sep)"));
			stringsBox.setValue(String.join(", ", cur.strings()));
			adder.add(new StudioButton(x + boxW * 2 + 6, y, x + width - (x + boxW * 2 + 6), 19, "Apply", StudioButton.Variant.PRIMARY, b -> {
				List<Float> floats = parseFloats(floatsBox.getValue());
				List<String> strings = parseStrings(stringsBox.getValue());
				ctx.mutateStack(s -> s.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(floats, cur.flags(), strings, cur.colors())), true);
				onChangedNoRebuild.run();
			}));

			float[] quick = {1f, 2f, 10f, 100f, 1000f};
			int pw = (width - 2 * (quick.length - 1)) / quick.length;
			for (int i = 0; i < quick.length; i++) {
				float f = quick[i];
				int px = x + i * (pw + 2);
				int w = (i == quick.length - 1) ? (x + width - px) : pw;
				String lbl = "ID " + (int) f;
				adder.add(new StudioButton(px, y + 21, w, 18, lbl, StudioButton.Variant.CHIP, b -> {
					ctx.mutateStack(s -> s.set(DataComponents.CUSTOM_MODEL_DATA,
							new CustomModelData(List.of(f), cur.flags(), cur.strings(), cur.colors())), true);
					onChangedRebuild.run();
				}).setSelected(cur.floats().size() == 1 && Math.abs(cur.floats().get(0) - f) < 1e-4f));
			}
			return;
		}

		// 19. TooltipDisplay
		if (type == DataComponents.TOOLTIP_DISPLAY) {
			TooltipDisplay cur = stack.getOrDefault(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT);
			int bw = (width - 6) / 4;
			adder.add(new StudioToggle(x, y, bw, 19, "Hide All", cur.hideTooltip(), v -> {
				TooltipDisplay next = new TooltipDisplay(v, new LinkedHashSet<>(cur.hiddenComponents()));
				ctx.mutateStack(s -> s.set(DataComponents.TOOLTIP_DISPLAY, next), true);
				onChangedRebuild.run();
			}));
			addHiddenCompToggle(adder, x + bw + 2, y, bw, 19, "Hide Ench", DataComponents.ENCHANTMENTS, cur, ctx, onChangedRebuild);
			addHiddenCompToggle(adder, x + (bw + 2) * 2, y, bw, 19, "Hide Attrs", DataComponents.ATTRIBUTE_MODIFIERS, cur, ctx, onChangedRebuild);
			addHiddenCompToggle(adder, x + (bw + 2) * 3, y, x + width - (x + (bw + 2) * 3), 19, "Hide Unbrk", DataComponents.UNBREAKABLE, cur, ctx, onChangedRebuild);

			addHiddenCompToggle(adder, x, y + 21, bw, 18, "Hide Trim", DataComponents.TRIM, cur, ctx, onChangedRebuild);
			addHiddenCompToggle(adder, x + bw + 2, y + 21, bw, 18, "Hide Dye", DataComponents.DYED_COLOR, cur, ctx, onChangedRebuild);
			addHiddenCompToggle(adder, x + (bw + 2) * 2, y + 21, bw, 18, "Hide Stored", DataComponents.STORED_ENCHANTMENTS, cur, ctx, onChangedRebuild);
			adder.add(new StudioButton(x + (bw + 2) * 3, y + 21, x + width - (x + (bw + 2) * 3), 18, "Show All", StudioButton.Variant.DEFAULT, b -> {
				ctx.mutateStack(s -> s.remove(DataComponents.TOOLTIP_DISPLAY), true);
				onChangedRebuild.run();
			}));
			return;
		}

		// 20. Dedicated Tab Shortcuts
		EditorTab target = tabShortcut(type);
		if (target != null) {
			adder.add(new StudioButton(x, y, Math.min(200, width), 19, "Open " + target.title() + " Editor ->", StudioButton.Variant.PRIMARY, b ->
					ctx.switchTab(target)));
			return;
		}

		// 21. Fallback for any other vanilla/modded component
		int btnW = Math.min(130, Math.max(96, width / 2));
		boolean hasCodec = type.codec() != null;
		StudioButton starterBtn = adder.add(new StudioButton(x, y, btnW, 19, hasCodec ? "Set Starter Value" : "No Codec (Transient)", StudioButton.Variant.CHIP, b -> {
			String tmpl = starterSnbt(type);
			applyRawFallback(type, tmpl, ctx, onChangedRebuild);
		}));
		starterBtn.active = hasCodec;
		if (stack.has(type)) {
			adder.add(new StudioButton(x + btnW + 4, y, Math.min(90, x + width - (x + btnW + 4)), 19, "Remove", StudioButton.Variant.DANGER, b -> {
				ctx.mutateStack(s -> s.remove(type), true);
				onChangedRebuild.run();
			}));
		}
	}

	private static <T> void applyRawFallback(DataComponentType<T> type, String snbt, EditorContext ctx, Runnable onChangedRebuild) {
		var res = com.mopo.fabriclib.util.ItemSnbtHelper.decodeComponentValue(type, snbt, ctx.registries());
		if (res.result().isPresent()) {
			T val = res.result().get();
			ctx.mutateStack(s -> s.set(type, val), true);
			onChangedRebuild.run();
		} else {
			ctx.showStatus("Loaded template into SNBT box below.", false);
		}
	}

	private static void addHiddenCompToggle(
			AbstractEditorTab.WidgetAdder adder, int x, int y, int w, int h,
			String label, DataComponentType<?> target, TooltipDisplay cur,
			EditorContext ctx, Runnable onChangedRebuild
	) {
		boolean hidden = !cur.shows(target);
		adder.add(new StudioToggle(x, y, w, h, label, hidden, v -> {
			SequencedSet<DataComponentType<?>> nextSet = new LinkedHashSet<>(cur.hiddenComponents());
			if (v) nextSet.add(target);
			else nextSet.remove(target);
			TooltipDisplay next = new TooltipDisplay(cur.hideTooltip(), nextSet);
			ctx.mutateStack(s -> s.set(DataComponents.TOOLTIP_DISPLAY, next), true);
			onChangedRebuild.run();
		}));
	}

	private static Equippable buildEquippable(Equippable cur, EquipmentSlot slot, boolean swappable, boolean dispensable, boolean dmgOnHurt) {
		Equippable.Builder b = Equippable.builder(slot)
				.setSwappable(swappable)
				.setDispensable(dispensable)
				.setDamageOnHurt(dmgOnHurt);
		if (cur != null) {
			b.setEquipSound(cur.equipSound());
			cur.assetId().ifPresent(b::setAsset);
			cur.cameraOverlay().ifPresent(b::setCameraOverlay);
			cur.allowedEntities().ifPresent(b::setAllowedEntities);
			b.setEquipOnInteract(cur.equipOnInteract());
			b.setCanBeSheared(cur.canBeSheared());
			b.setShearingSound(cur.shearingSound());
		} else {
			b.setEquipSound(SoundEvents.ARMOR_EQUIP_GENERIC);
		}
		return b.build();
	}

	private static void addFoodPreset(
			AbstractEditorTab.WidgetAdder adder, int x, int y, int w, String label,
			int nutrition, float saturation, boolean alwaysEat,
			EditorContext ctx, Runnable onChangedRebuild
	) {
		adder.add(new StudioButton(x, y, w, 18, label, StudioButton.Variant.CHIP, b -> {
			ctx.mutateStack(s -> s.set(DataComponents.FOOD, new FoodProperties(nutrition, saturation, alwaysEat)), true);
			onChangedRebuild.run();
		}));
	}

	private static void addWeaponPreset(
			AbstractEditorTab.WidgetAdder adder, int x, int y, int w, String label,
			int dmgPerHit, float disableSec,
			EditorContext ctx, Runnable onChangedRebuild
	) {
		adder.add(new StudioButton(x, y, w, 18, label, StudioButton.Variant.CHIP, b -> {
			ctx.mutateStack(s -> s.set(DataComponents.WEAPON, new Weapon(dmgPerHit, disableSec)), true);
			onChangedRebuild.run();
		}));
	}

	private static void addRangePreset(
			AbstractEditorTab.WidgetAdder adder, int x, int y, int w, String label,
			float min, float max, float margin,
			EditorContext ctx, Runnable onChangedRebuild
	) {
		adder.add(new StudioButton(x, y, w, 18, label, StudioButton.Variant.CHIP, b -> {
			ctx.mutateStack(s -> s.set(DataComponents.ATTACK_RANGE, new AttackRange(min, max, min, Math.max(max, 5f), margin, 1.0f)), true);
			onChangedRebuild.run();
		}));
	}

	private static void buildIdEditor(
			DataComponentType<Identifier> idType,
			int x, int y, int width, Font font,
			AbstractEditorTab.WidgetAdder adder, EditorContext ctx,
			String[] presets, String[] labels,
			Runnable onChangedNoRebuild
	) {
		Identifier cur = ctx.getWorkingStack().get(idType);
		int applyW = 44;
		int presetArea = presets.length * 42;
		int boxW = Math.max(60, width - applyW - presetArea - 6);
		StudioTextBox box = adder.add(new StudioTextBox(font, x, y, boxW, 19, "namespace:path"));
		box.setValue(cur != null ? cur.toString() : "");
		adder.add(new StudioButton(x + boxW + 3, y, applyW, 19, "Apply", StudioButton.Variant.PRIMARY, b -> {
			String raw = box.getValue().trim();
			if (raw.isEmpty()) {
				ctx.mutateStack(s -> s.remove(idType), true);
				onChangedNoRebuild.run();
				return;
			}
			Identifier parsed = Identifier.tryParse(raw);
			if (parsed == null) {
				ctx.showStatus("Invalid Identifier.", true);
				return;
			}
			ctx.mutateStack(s -> s.set(idType, parsed), true);
			onChangedNoRebuild.run();
		}));
		int px = x + boxW + applyW + 6;
		int pw = (x + width - px - Math.max(0, presets.length - 1) * 2) / Math.max(1, presets.length);
		for (int i = 0; i < presets.length; i++) {
			String idStr = presets[i];
			int bx = px + i * (pw + 2);
			int w = (i == presets.length - 1) ? (x + width - bx) : pw;
			adder.add(new StudioButton(bx, y, w, 19, labels[i], StudioButton.Variant.CHIP, b -> {
				Identifier id = Identifier.tryParse(idStr);
				if (id != null) {
					box.setValue(idStr);
					ctx.mutateStack(s -> s.set(idType, id), true);
					onChangedNoRebuild.run();
				}
			}));
		}
	}

	private static void buildIntEditor(
			int x, int y, int width, Font font,
			AbstractEditorTab.WidgetAdder adder, EditorContext ctx,
			String prefix, int min, int max, int initial,
			int[] presets,
			java.util.function.IntConsumer commitUndo,
			java.util.function.IntConsumer commitLive,
			Runnable onChangedNoRebuild
	) {
		int[] val = {Math.clamp(initial, min, max)};
		boolean[] syncing = {false};
		int rightW = 90;
		int slW = Math.max(60, width - rightW - 4);
		StudioTextBox box = new StudioTextBox(font, x + slW + 24, y, 48, 19, "Val");
		box.setValue(Integer.toString(val[0]));

		StudioSlider wiredSlider = adder.add(new StudioSlider(x, y, slW, 19, prefix, min, max, val[0], 1, true, v -> {
			val[0] = (int) Math.round(v);
			if (!box.isFocused()) {
				syncing[0] = true;
				box.setValue(Integer.toString(val[0]));
				syncing[0] = false;
			}
			commitLive.accept(val[0]);
			onChangedNoRebuild.run();
		}));
		adder.add(new StudioButton(x + slW + 4, y, 18, 19, "-", StudioButton.Variant.DEFAULT, b -> {
			val[0] = Math.clamp(val[0] - 1, min, max);
			wiredSlider.setValue(val[0]);
			syncing[0] = true;
			box.setValue(Integer.toString(val[0]));
			syncing[0] = false;
			commitUndo.accept(val[0]);
			onChangedNoRebuild.run();
		}));
		box.setResponder(s -> {
			if (syncing[0]) return;
			try {
				int parsed = Math.clamp(Integer.parseInt(s.trim()), min, max);
				val[0] = parsed;
				wiredSlider.setValue(parsed);
				commitLive.accept(parsed);
				onChangedNoRebuild.run();
			} catch (NumberFormatException ignored) {
			}
		});
		adder.add(box);
		adder.add(new StudioButton(x + slW + 74, y, 18, 19, "+", StudioButton.Variant.DEFAULT, b -> {
			val[0] = Math.clamp(val[0] + 1, min, max);
			wiredSlider.setValue(val[0]);
			syncing[0] = true;
			box.setValue(Integer.toString(val[0]));
			syncing[0] = false;
			commitUndo.accept(val[0]);
			onChangedNoRebuild.run();
		}));

		int pw = (width - 2 * (presets.length - 1)) / presets.length;
		for (int i = 0; i < presets.length; i++) {
			int p = presets[i];
			int px = x + i * (pw + 2);
			int w = (i == presets.length - 1) ? (x + width - px) : pw;
			adder.add(new StudioButton(px, y + 21, w, 18, Integer.toString(p), StudioButton.Variant.CHIP, b -> {
				val[0] = Math.clamp(p, min, max);
				wiredSlider.setValue(val[0]);
				syncing[0] = true;
				box.setValue(Integer.toString(val[0]));
				syncing[0] = false;
				commitUndo.accept(val[0]);
				onChangedNoRebuild.run();
			}));
		}
	}

	private static void buildFloatEditor(
			int x, int y, int width, Font font,
			AbstractEditorTab.WidgetAdder adder,
			String prefix, double min, double max, double step, double initial,
			double[] presets,
			java.util.function.DoubleConsumer commitUndo,
			java.util.function.DoubleConsumer commitLive,
			Runnable onChangedNoRebuild
	) {
		double[] val = {Math.clamp(initial, min, max)};
		boolean[] syncing = {false};
		int rightW = 90;
		int slW = Math.max(60, width - rightW - 4);
		StudioTextBox box = new StudioTextBox(font, x + slW + 24, y, 48, 19, "Val");
		box.setValue(FMT.format(val[0]));

		StudioSlider wiredSlider = adder.add(new StudioSlider(x, y, slW, 19, prefix, min, max, val[0], step, false, v -> {
			val[0] = v;
			if (!box.isFocused()) {
				syncing[0] = true;
				box.setValue(FMT.format(val[0]));
				syncing[0] = false;
			}
			commitLive.accept(val[0]);
			onChangedNoRebuild.run();
		}));
		adder.add(new StudioButton(x + slW + 4, y, 18, 19, "-", StudioButton.Variant.DEFAULT, b -> {
			val[0] = Math.clamp(val[0] - step, min, max);
			wiredSlider.setValue(val[0]);
			syncing[0] = true;
			box.setValue(FMT.format(val[0]));
			syncing[0] = false;
			commitUndo.accept(val[0]);
			onChangedNoRebuild.run();
		}));
		box.setResponder(s -> {
			if (syncing[0]) return;
			try {
				double parsed = Math.clamp(Double.parseDouble(s.trim()), min, max);
				val[0] = parsed;
				wiredSlider.setValue(parsed);
				commitLive.accept(parsed);
				onChangedNoRebuild.run();
			} catch (NumberFormatException ignored) {
			}
		});
		adder.add(box);
		adder.add(new StudioButton(x + slW + 74, y, 18, 19, "+", StudioButton.Variant.DEFAULT, b -> {
			val[0] = Math.clamp(val[0] + step, min, max);
			wiredSlider.setValue(val[0]);
			syncing[0] = true;
			box.setValue(FMT.format(val[0]));
			syncing[0] = false;
			commitUndo.accept(val[0]);
			onChangedNoRebuild.run();
		}));

		int pw = (width - 2 * (presets.length - 1)) / presets.length;
		for (int i = 0; i < presets.length; i++) {
			double p = presets[i];
			int px = x + i * (pw + 2);
			int w = (i == presets.length - 1) ? (x + width - px) : pw;
			adder.add(new StudioButton(px, y + 21, w, 18, FMT.format(p), StudioButton.Variant.CHIP, b -> {
				val[0] = Math.clamp(p, min, max);
				wiredSlider.setValue(val[0]);
				syncing[0] = true;
				box.setValue(FMT.format(val[0]));
				syncing[0] = false;
				commitUndo.accept(val[0]);
				onChangedNoRebuild.run();
			}));
		}
	}

	private static <E extends Enum<E>> void buildEnumChips(
			DataComponentType<E> type, E[] values, Function<E, String> labelFn,
			int x, int y, int width,
			AbstractEditorTab.WidgetAdder adder, EditorContext ctx,
			Runnable onChangedRebuild
	) {
		E cur = ctx.getWorkingStack().get(type);
		int bw = (width - 2 * (values.length - 1)) / values.length;
		for (int i = 0; i < values.length; i++) {
			E v = values[i];
			int bx = x + i * (bw + 2);
			int w = (i == values.length - 1) ? (x + width - bx) : bw;
			adder.add(new StudioButton(bx, y, w, 19, labelFn.apply(v), StudioButton.Variant.CHIP, b -> {
				ctx.mutateStack(s -> s.set(type, v), true);
				onChangedRebuild.run();
			}).setSelected(v == cur));
		}
	}

	private static <E extends Enum<E>> void buildEnumCycler(
			DataComponentType<E> type, E[] values, Function<E, String> nameFn,
			int x, int y, int width,
			AbstractEditorTab.WidgetAdder adder, EditorContext ctx,
			Runnable onChangedRebuild
	) {
		E cur = ctx.getWorkingStack().get(type);
		int curIdx = cur != null ? cur.ordinal() : 0;
		int navW = 48;
		int midW = Math.max(60, width - navW * 2 - 4);
		adder.add(new StudioButton(x, y, navW, 19, "< Prev", StudioButton.Variant.DEFAULT, b -> {
			E next = values[(curIdx - 1 + values.length) % values.length];
			ctx.mutateStack(s -> s.set(type, next), true);
			onChangedRebuild.run();
		}));
		String lbl = cur != null ? capitalize(nameFn.apply(cur)) : "(unset) " + capitalize(nameFn.apply(values[0]));
		adder.add(new StudioButton(x + navW + 2, y, midW, 19, lbl, StudioButton.Variant.CHIP, b -> {
			E next = values[(curIdx + 1) % values.length];
			ctx.mutateStack(s -> s.set(type, next), true);
			onChangedRebuild.run();
		}).setSelected(cur != null));
		adder.add(new StudioButton(x + navW + midW + 4, y, x + width - (x + navW + midW + 4), 19, "Next >", StudioButton.Variant.DEFAULT, b -> {
			E next = values[(curIdx + 1) % values.length];
			ctx.mutateStack(s -> s.set(type, next), true);
			onChangedRebuild.run();
		}));
	}

	private static boolean isUnitFlag(DataComponentType<?> type) {
		return type == DataComponents.UNBREAKABLE
				|| type == DataComponents.GLIDER
				|| type == DataComponents.CREATIVE_SLOT_LOCK
				|| type == DataComponents.INTANGIBLE_PROJECTILE
				|| type == DataComponents.WAXED;
	}

	private static boolean isIntEditor(DataComponentType<?> type) {
		return type == DataComponents.MAX_STACK_SIZE
				|| type == DataComponents.MAX_DAMAGE
				|| type == DataComponents.DAMAGE
				|| type == DataComponents.REPAIR_COST
				|| type == DataComponents.ADDITIONAL_TRADE_COST
				|| type == DataComponents.ENCHANTABLE
				|| type == DataComponents.OMINOUS_BOTTLE_AMPLIFIER
				|| type == DataComponents.MAP_ID;
	}

	private static boolean isFloatEditor(DataComponentType<?> type) {
		return type == DataComponents.MINIMUM_ATTACK_CHARGE
				|| type == DataComponents.POTION_DURATION_SCALE;
	}

	private static boolean isDyeColor(DataComponentType<?> type) {
		return type == DataComponents.DYE
				|| type == DataComponents.BASE_COLOR
				|| type == DataComponents.WOLF_COLLAR
				|| type == DataComponents.TROPICAL_FISH_BASE_COLOR
				|| type == DataComponents.TROPICAL_FISH_PATTERN_COLOR
				|| type == DataComponents.CAT_COLLAR
				|| type == DataComponents.SHEEP_COLOR
				|| type == DataComponents.SHULKER_COLOR
				|| type == DataComponents.CUSHION_COLOR;
	}

	private static boolean isMobVariantEnum(DataComponentType<?> type) {
		return type == DataComponents.FOX_VARIANT
				|| type == DataComponents.SALMON_SIZE
				|| type == DataComponents.PARROT_VARIANT
				|| type == DataComponents.MOOSHROOM_VARIANT
				|| type == DataComponents.RABBIT_VARIANT
				|| type == DataComponents.HORSE_VARIANT
				|| type == DataComponents.LLAMA_VARIANT
				|| type == DataComponents.AXOLOTL_VARIANT
				|| type == DataComponents.TROPICAL_FISH_PATTERN;
	}

	private static boolean isIdEditor(DataComponentType<?> type) {
		return type == DataComponents.ITEM_MODEL
				|| type == DataComponents.TOOLTIP_STYLE
				|| type == DataComponents.NOTE_BLOCK_SOUND;
	}

	private static boolean isStructuredEditor(DataComponentType<?> type) {
		return type == DataComponents.FOOD
				|| type == DataComponents.CONSUMABLE
				|| type == DataComponents.WEAPON
				|| type == DataComponents.ATTACK_RANGE
				|| type == DataComponents.USE_COOLDOWN
				|| type == DataComponents.USE_EFFECTS
				|| type == DataComponents.EQUIPPABLE
				|| type == DataComponents.CUSTOM_MODEL_DATA
				|| type == DataComponents.TOOLTIP_DISPLAY;
	}

	private static EditorTab tabShortcut(DataComponentType<?> type) {
		if (type == DataComponents.ENCHANTMENTS || type == DataComponents.STORED_ENCHANTMENTS) return EditorTab.ENCHANTMENTS;
		if (type == DataComponents.ATTRIBUTE_MODIFIERS) return EditorTab.ATTRIBUTES;
		if (type == DataComponents.LORE) return EditorTab.NAME_LORE;
		return null;
	}

	private static Optional<Identifier> parseOptionalId(String raw) {
		if (raw == null) return Optional.empty();
		String t = raw.trim();
		if (t.isEmpty()) return Optional.empty();
		return Optional.ofNullable(Identifier.tryParse(t));
	}

	private static String joinFloats(List<Float> list) {
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < list.size(); i++) {
			if (i > 0) sb.append(", ");
			sb.append(FMT.format(list.get(i)));
		}
		return sb.toString();
	}

	private static List<Float> parseFloats(String raw) {
		List<Float> out = new ArrayList<>();
		if (raw == null || raw.isBlank()) return out;
		for (String part : raw.split(",")) {
			String t = part.trim();
			if (t.isEmpty()) continue;
			try {
				out.add(Float.parseFloat(t));
			} catch (NumberFormatException ignored) {
			}
		}
		return out;
	}

	private static List<String> parseStrings(String raw) {
		List<String> out = new ArrayList<>();
		if (raw == null || raw.isBlank()) return out;
		for (String part : raw.split(",")) {
			String t = part.trim();
			if (!t.isEmpty()) out.add(t);
		}
		return out;
	}

	private static String shortDyeLabel(DyeColor c) {
		return switch (c) {
			case WHITE -> "Wht";
			case ORANGE -> "Org";
			case MAGENTA -> "Mag";
			case LIGHT_BLUE -> "LBlu";
			case YELLOW -> "Yel";
			case LIME -> "Lime";
			case PINK -> "Pink";
			case GRAY -> "Gray";
			case LIGHT_GRAY -> "LGry";
			case CYAN -> "Cyan";
			case PURPLE -> "Purp";
			case BLUE -> "Blue";
			case BROWN -> "Brn";
			case GREEN -> "Grn";
			case RED -> "Red";
			case BLACK -> "Blk";
		};
	}

	private static String shortVariant(String name) {
		return switch (name) {
			case "red_blue" -> "Red";
			case "yellow_blue" -> "Yellow";
			default -> capitalize(name);
		};
	}

	private static String capitalize(String raw) {
		if (raw == null || raw.isEmpty()) return "";
		String lower = raw.toLowerCase(Locale.ROOT).replace('_', ' ');
		return Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
	}
}
