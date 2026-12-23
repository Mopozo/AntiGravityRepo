package com.mopo.essentials.client.feature.itemtabs;

import com.mopo.essentials.client.feature.editor.AbstractEditorTab;

import com.mopo.essentials.client.feature.editor.EditorContext;
import com.mopo.fabriclib.client.gui.StudioThemeRenderer;
import com.mopo.fabriclib.client.gui.widget.ItemCatalogGridWidget;
import com.mopo.fabriclib.client.gui.widget.StudioButton;
import com.mopo.fabriclib.client.gui.widget.StudioSlider;
import com.mopo.fabriclib.client.gui.widget.StudioTextBox;
import com.mopo.fabriclib.client.gui.widget.StudioToggle;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Unit;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.TooltipDisplay;

import java.util.Optional;

public class OverviewTab extends AbstractEditorTab {
	private boolean pickerOpen = false;
	private ItemCatalogGridWidget.Category pickerCategory = ItemCatalogGridWidget.Category.ALL;
	private String pickerQuery = "";
	private int rarityLabelY = 0;
	private int materialLabelY = 0;

	private StudioTextBox itemIdBox;
	private StudioTextBox pickerSearchBox;
	private ItemCatalogGridWidget catalogGrid;
	private StudioTextBox maxDamageBox;

	public OverviewTab(EditorContext ctx) {
		super(ctx);
	}

	@Override
	protected void build(Font font, WidgetAdder adder) {
		ItemStack stack = ctx.getWorkingStack();
		if (pickerOpen) {
			buildCatalogPicker(font, adder, stack);
			return;
		}
		int curY = y;

		// Row 1: Item Type ID (auto-swaps live when a valid registered item ID is entered) + Browse Catalog + Edit Head
		boolean isPlayerHead = stack.is(Items.PLAYER_HEAD);
		int browseW = isPlayerHead ? 60 : 72;
		int editHeadW = isPlayerHead ? 68 : 0;
		int rightReserved = browseW + editHeadW + (isPlayerHead ? 8 : 4);
		itemIdBox = adder.add(new StudioTextBox(font, x, curY + 12, width - rightReserved, 20, "minecraft:diamond_sword"));
		String initialItemId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
		itemIdBox.setValue(initialItemId);
		itemIdBox.setResponder(s -> {
			Identifier id = Identifier.tryParse(s.trim());
			if (id == null) return;
			Optional<Item> opt = BuiltInRegistries.ITEM.getOptional(id);
			if (opt.isPresent() && opt.get() != Items.AIR && opt.get() != ctx.getWorkingStack().getItem()) {
				swapBaseItem(opt.get());
				ctx.showStatus("Swapped base item to " + id, false);
			}
		});

		int browseX = x + width - rightReserved + 4;
		adder.add(new StudioButton(browseX, curY + 12, browseW, 20, "Browse...",
				isPlayerHead ? StudioButton.Variant.DEFAULT : StudioButton.Variant.PRIMARY, b -> {
			pickerOpen = true;
			ctx.rebuildActiveTab();
		}).setTooltipText("Open Searchable Block & Item Picker Menu"));

		if (isPlayerHead) {
			adder.add(new StudioButton(browseX + browseW + 4, curY + 12, editHeadW, 20, "Edit Head", StudioButton.Variant.PRIMARY, b -> {
				ctx.openHeadEditorFor(null, ctx.getWorkingStack(), null);
			}).setTooltipText("Open Live Preview Player Head in Head Editor"));
		}
		curY += 37;

		// Row 2: Static Material Tier Selector (Wood -> Netherite)
		materialLabelY = curY;
		curY += 11;
		String[] tierNames = {"Wood", "Stone", "Copper", "Iron", "Gold", "Diamond", "Netherite"};
		String[] tierPrefixes = {"wooden_", "stone_", "copper_", "iron_", "golden_", "diamond_", "netherite_"};
		String[] blockFallbacks = {"oak_planks", "stone", "copper_block", "iron_block", "gold_block", "diamond_block", "netherite_block"};
		String currentPath = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
		int tGap = 3;
		int tW = (width - tGap * (tierNames.length - 1)) / tierNames.length;
		for (int i = 0; i < tierNames.length; i++) {
			String label = tierNames[i];
			String prefix = tierPrefixes[i];
			String blkFallback = blockFallbacks[i];
			boolean activeTier = currentPath.startsWith(prefix) || currentPath.equals(blkFallback);
			StudioButton tb = new StudioButton(x + i * (tW + tGap), curY, tW, 17, label, StudioButton.Variant.CHIP, b -> {
				applyStaticMaterial(prefix, blkFallback);
			});
			tb.setSelected(activeTier);
			tb.setTooltipText("Switch Material to " + label);
			adder.add(tb);
		}
		curY += 21;

		// Quick static blocks & items
		String[] quickItems = {"stone", "oak_planks", "diamond_sword", "netherite_chestplate", "bow", "elytra", "player_head", "stick"};
		String[] quickLabels = {"Stone", "Oak Planks", "Diam. Sword", "Neth. Chest", "Bow", "Elytra", "Player Head", "Stick"};
		int chipGap = 4;
		int cols = 4;
		int chipW = (width - chipGap * (cols - 1)) / cols;
		for (int i = 0; i < quickItems.length; i++) {
			String itemName = quickItems[i];
			int cx = x + (i % cols) * (chipW + chipGap);
			int cy = curY + (i / cols) * 19;
			boolean isCurrent = currentPath.equals(itemName);
			StudioButton chip = new StudioButton(cx, cy, chipW, 17, quickLabels[i], StudioButton.Variant.CHIP, b -> {
				Identifier id = Identifier.withDefaultNamespace(itemName);
				Optional<Item> opt = BuiltInRegistries.ITEM.getOptional(id);
				if (opt.isPresent()) {
					swapBaseItem(opt.get());
					ctx.rebuildActiveTab();
				}
			});
			chip.setTooltipText("minecraft:" + itemName);
			chip.setSelected(isCurrent);
			adder.add(chip);
		}
		curY += 42;

		// Row 2: Stack Count & Max Stack Size
		int halfW = (width - 6) / 2;
		int maxStack = stack.getOrDefault(DataComponents.MAX_STACK_SIZE, stack.getMaxStackSize());
		adder.add(new StudioSlider(x, curY, halfW, 20, "Count", 1, 99, stack.getCount(), 1, true, val -> {
			int c = (int) Math.round(val);
			ctx.mutateStack(s -> {
				if (c > s.getMaxStackSize()) {
					s.set(DataComponents.MAX_STACK_SIZE, Math.clamp(c, 1, 99));
				}
				s.setCount(c);
			}, false);
		}));

		adder.add(new StudioSlider(x + halfW + 6, curY, halfW, 20, "Max Stack", 1, 99, maxStack, 1, true, val -> {
			int m = (int) Math.round(val);
			ctx.mutateStack(s -> {
				s.set(DataComponents.MAX_STACK_SIZE, m);
				if (s.getCount() > m) s.setCount(m);
			}, false);
		}));
		curY += 26;

		// Row 3: Durability / Damage & Max Damage
		int maxDmg = Math.max(1, stack.getOrDefault(DataComponents.MAX_DAMAGE, stack.getMaxDamage() > 0 ? stack.getMaxDamage() : 100));
		int curDmg = stack.getOrDefault(DataComponents.DAMAGE, 0);
		adder.add(new StudioSlider(x, curY, halfW, 20, "Damage", 0, maxDmg, curDmg, 1, true, val -> {
			int d = (int) Math.round(val);
			ctx.mutateStack(s -> {
				if (s.get(DataComponents.MAX_DAMAGE) == null && s.getMaxDamage() <= 0) {
					s.set(DataComponents.MAX_DAMAGE, maxDmg);
				}
				s.set(DataComponents.DAMAGE, d);
			}, false);
		}));

		maxDamageBox = adder.add(new StudioTextBox(font, x + halfW + 6, curY, halfW - 48, 20, "Max Dmg"));
		maxDamageBox.setValue(Integer.toString(maxDmg));
		maxDamageBox.setResponder(s -> {
			try {
				int md = Integer.parseInt(s.trim());
				if (md >= 1) {
					ctx.mutateStack(st -> st.set(DataComponents.MAX_DAMAGE, md), false);
				}
			} catch (NumberFormatException ignored) {
			}
		});
		adder.add(new StudioButton(x + width - 40, curY, 40, 20, "Fix", StudioButton.Variant.DEFAULT, b -> {
			ctx.mutateStack(s -> s.set(DataComponents.DAMAGE, 0), true);
			ctx.rebuildActiveTab();
		}));
		curY += 28;

		// Row 4: Rarity Chips
		rarityLabelY = curY;
		Rarity currentRarity = stack.getOrDefault(DataComponents.RARITY, stack.getRarity());
		Rarity[] rarities = Rarity.values();
		int rW = (width - 4 * (rarities.length - 1)) / rarities.length;
		for (int i = 0; i < rarities.length; i++) {
			Rarity r = rarities[i];
			StudioButton rb = new StudioButton(x + i * (rW + 4), curY + 11, rW, 18, r.name(), StudioButton.Variant.CHIP, b -> {
				ctx.mutateStack(s -> s.set(DataComponents.RARITY, r), true);
				ctx.rebuildActiveTab();
			});
			rb.setSelected(r == currentRarity);
			TextColor tc = TextColor.fromLegacyFormat(r.color());
			if (tc != null) rb.setBadgeColor(tc.getValue());
			adder.add(rb);
		}
		curY += 36;

		// Row 5: Toggles
		boolean unbreakable = stack.has(DataComponents.UNBREAKABLE);
		adder.add(new StudioToggle(x, curY, halfW, 20, "Unbreakable", unbreakable, val -> {
			ctx.mutateStack(s -> {
				if (val) s.set(DataComponents.UNBREAKABLE, Unit.INSTANCE);
				else s.remove(DataComponents.UNBREAKABLE);
			}, true);
		}));

		Boolean glint = stack.get(DataComponents.ENCHANTMENT_GLINT_OVERRIDE);
		String glintLabel = "Glint: " + (glint == null ? "Default" : (glint ? "Force ON" : "Force OFF"));
		adder.add(new StudioButton(x + halfW + 6, curY, halfW, 20, glintLabel, StudioButton.Variant.DEFAULT, b -> {
			ctx.mutateStack(s -> {
				Boolean cur = s.get(DataComponents.ENCHANTMENT_GLINT_OVERRIDE);
				if (cur == null) s.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, Boolean.TRUE);
				else if (cur) s.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, Boolean.FALSE);
				else s.remove(DataComponents.ENCHANTMENT_GLINT_OVERRIDE);
			}, true);
			ctx.rebuildActiveTab();
		}));
		curY += 25;

		TooltipDisplay display = stack.getOrDefault(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT);
		adder.add(new StudioToggle(x, curY, halfW, 20, "Hide Entire Tooltip", display.hideTooltip(), val -> {
			ctx.mutateStack(s -> {
				TooltipDisplay cur = s.getOrDefault(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT);
				s.set(DataComponents.TOOLTIP_DISPLAY, new TooltipDisplay(val, cur.hiddenComponents()));
			}, true);
		}));

		adder.add(new StudioToggle(x + halfW + 6, curY, halfW, 20, "Glider (Elytra)", stack.has(DataComponents.GLIDER), val -> {
			ctx.mutateStack(s -> {
				if (val) s.set(DataComponents.GLIDER, Unit.INSTANCE);
				else s.remove(DataComponents.GLIDER);
			}, true);
		}));
		curY += 25;

		adder.add(new StudioToggle(x, curY, halfW, 20, "Creative Slot Lock", stack.has(DataComponents.CREATIVE_SLOT_LOCK), val -> {
			ctx.mutateStack(s -> {
				if (val) s.set(DataComponents.CREATIVE_SLOT_LOCK, Unit.INSTANCE);
				else s.remove(DataComponents.CREATIVE_SLOT_LOCK);
			}, true);
		}));

		adder.add(new StudioButton(x + halfW + 6, curY, halfW, 20, "Strip All Components", StudioButton.Variant.DANGER, b -> {
			ItemStack clean = new ItemStack(ctx.getWorkingStack().getItem(), ctx.getWorkingStack().getCount());
			ctx.replaceStack(clean, true);
			ctx.showStatus("Cleared all custom components.", false);
			ctx.rebuildActiveTab();
		}));
	}

	private void buildCatalogPicker(Font font, WidgetAdder adder, ItemStack currentStack) {
		int backW = 60;
		pickerSearchBox = adder.add(new StudioTextBox(font, x, y, width - backW - 4, 20, "Search any block or item (e.g. stone, oak_stairs, beacon)..."));
		pickerSearchBox.setValue(pickerQuery);
		pickerSearchBox.setFocused(true);
		ctx.focusWidget(pickerSearchBox);
		pickerSearchBox.setResponder(s -> {
			pickerQuery = s;
			if (catalogGrid != null) {
				catalogGrid.setFilter(pickerCategory, pickerQuery);
			}
		});
		adder.add(new StudioButton(x + width - backW, y, backW, 20, "Back", StudioButton.Variant.DEFAULT, b -> {
			pickerOpen = false;
			ctx.rebuildActiveTab();
		}));

		// Category filter chips
		ItemCatalogGridWidget.Category[] cats = ItemCatalogGridWidget.Category.values();
		int gap = 3;
		int catW = (width - gap * (cats.length - 1)) / cats.length;
		int catY = y + 23;
		for (int i = 0; i < cats.length; i++) {
			ItemCatalogGridWidget.Category c = cats[i];
			StudioButton cb = new StudioButton(x + i * (catW + gap), catY, catW, 18, c.label, StudioButton.Variant.CHIP, b -> {
				pickerCategory = c;
				ctx.rebuildActiveTab();
			});
			cb.setSelected(pickerCategory == c);
			adder.add(cb);
		}

		int gridY = catY + 21;
		int gridH = Math.max(60, (y + height - 18) - gridY);
		catalogGrid = adder.add(new ItemCatalogGridWidget(x, gridY, width, gridH, chosen -> {
			swapBaseItem(chosen);
			pickerOpen = false;
			ctx.showStatus("Selected material: " + BuiltInRegistries.ITEM.getKey(chosen), false);
			ctx.rebuildActiveTab();
		}));
		catalogGrid.setSelectedItem(currentStack.getItem());
		catalogGrid.setFilter(pickerCategory, pickerQuery);
	}

	private void swapBaseItem(Item target) {
		ItemStack old = ctx.getWorkingStack();
		ItemStack next = new ItemStack(target, Math.max(1, old.getCount()));
		next.applyComponents(old.getComponentsPatch());
		ctx.replaceStack(next, true);
	}

	private void applyStaticMaterial(String tierPrefix, String blockFallback) {
		Item current = ctx.getWorkingStack().getItem();
		String path = BuiltInRegistries.ITEM.getKey(current).getPath();
		String[] knownPrefixes = {"wooden_", "stone_", "copper_", "iron_", "golden_", "diamond_", "netherite_"};
		String suffix = null;
		for (String p : knownPrefixes) {
			if (path.startsWith(p)) {
				suffix = path.substring(p.length());
				break;
			}
		}

		Item resolved = null;
		if (suffix != null) {
			resolved = BuiltInRegistries.ITEM.getOptional(Identifier.withDefaultNamespace(tierPrefix + suffix)).orElse(null);
		}
		if (resolved == null && current instanceof BlockItem) {
			resolved = BuiltInRegistries.ITEM.getOptional(Identifier.withDefaultNamespace(blockFallback)).orElse(null);
		}
		if (resolved == null) {
			resolved = BuiltInRegistries.ITEM.getOptional(Identifier.withDefaultNamespace(tierPrefix + "sword")).orElse(null);
		}
		if (resolved == null) {
			resolved = BuiltInRegistries.ITEM.getOptional(Identifier.withDefaultNamespace(blockFallback)).orElse(null);
		}
		if (resolved != null && resolved != Items.AIR) {
			swapBaseItem(resolved);
			ctx.showStatus("Switched material to " + BuiltInRegistries.ITEM.getKey(resolved), false);
			ctx.rebuildActiveTab();
		} else {
			ctx.showStatus("No matching " + tierPrefix.replace("_", "") + " variant exists for " + path + ".", true);
		}
	}

	@Override
	public void renderOverlay(GuiGraphicsExtractor g, Font font, int mouseX, int mouseY) {
		if (pickerOpen) {
			int count = catalogGrid != null ? catalogGrid.getResultCount() : 0;
			g.text(font, "Showing " + count + " blocks/items — click any icon to set item material", x, y + height - 13, StudioThemeRenderer.textMuted(), false);
			return;
		}
		g.text(font, "Base Item Identifier", x, y + 1, StudioThemeRenderer.textSecondary(), false);
		g.text(font, "Material & Quick Presets", x, materialLabelY, StudioThemeRenderer.textSecondary(), false);
		g.text(font, "Item Rarity", x, rarityLabelY, StudioThemeRenderer.textSecondary(), false);
	}
}
