package com.mopo.replace.gui;

import com.mopo.fabriclib.client.gui.widget.StudioButton;
import com.mopo.replace.config.ReplaceConfig;
import com.mopo.replace.mixin.AbstractContainerScreenAccessor;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;

import java.util.List;

public final class InventoryToggleHandler {
	private static final int BTN_WIDTH = 72;
	private static final int TOGGLE_HEIGHT = 20;
	private static final int SETTINGS_HEIGHT = 16;
	private static final int GAP_Y = 3;

	private InventoryToggleHandler() {
	}

	public static void register() {
		ScreenEvents.AFTER_INIT.register((mc, screen, scaledWidth, scaledHeight) -> {
			if (!(screen instanceof InventoryScreen) && !(screen instanceof CreativeModeInventoryScreen)) {
				return;
			}
			ReplaceConfig cfg = ReplaceConfig.get();
			if (!cfg.showInventoryButton) {
				return;
			}

			ReplaceToggleWidget toggleWidget = new ReplaceToggleWidget(0, 0, BTN_WIDTH, TOGGLE_HEIGHT);
			StudioButton settingsButton = cfg.showSettingsGearInInventory
					? new StudioButton(0, 0, BTN_WIDTH, SETTINGS_HEIGHT, "Settings", StudioButton.Variant.DEFAULT, btn -> {
						Minecraft client = Minecraft.getInstance();
						if (client != null) {
							client.gui.setScreen(new ReplaceSettingsScreen(screen));
						}
					}).setTooltipText("Open /replacesettings menu")
					: null;

			positionWidgets(mc, screen, toggleWidget, settingsButton);

			List<AbstractWidget> widgets = Screens.getWidgets(screen);
			widgets.add(toggleWidget);
			if (settingsButton != null) {
				widgets.add(settingsButton);
			}

			ScreenEvents.beforeExtract(screen).register((s, g, mouseX, mouseY, partialTick) ->
					positionWidgets(mc, s, toggleWidget, settingsButton));
			ScreenEvents.afterTick(screen).register(s ->
					positionWidgets(mc, s, toggleWidget, settingsButton));
		});
	}

	private static void positionWidgets(
			Minecraft mc,
			Screen screen,
			ReplaceToggleWidget toggle,
			StudioButton settings
	) {
		if (!(screen instanceof AbstractContainerScreenAccessor acc)) {
			return;
		}
		ReplaceConfig cfg = ReplaceConfig.get();
		int totalH = settings != null ? (TOGGLE_HEIGHT + GAP_Y + SETTINGS_HEIGHT) : TOGGLE_HEIGHT;

		int leftPos = acc.moporeplace$getLeftPos();
		int topPos = acc.moporeplace$getTopPos();
		int imageWidth = acc.moporeplace$getImageWidth();
		int imageHeight = acc.moporeplace$getImageHeight();

		int x = leftPos + imageWidth + cfg.inventoryOffsetX;
		int y = topPos + cfg.inventoryOffsetY;

		// Avoid overlapping active potion effects on Survival inventory
		if (screen instanceof InventoryScreen inv
				&& inv.showsActiveEffects()
				&& mc.player != null
				&& !mc.player.getActiveEffects().isEmpty()) {
			y = topPos + Math.max(cfg.inventoryOffsetY, imageHeight - totalH);
		}

		int maxX = Math.max(2, screen.width - BTN_WIDTH - 2);
		int maxY = Math.max(2, screen.height - totalH - 2);
		x = Math.max(2, Math.min(maxX, x));
		y = Math.max(2, Math.min(maxY, y));

		toggle.setX(x);
		toggle.setY(y);
		if (settings != null) {
			settings.setX(x);
			settings.setY(y + TOGGLE_HEIGHT + GAP_Y);
		}
	}
}
