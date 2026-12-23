package com.example.scuffleclient.client;

import com.example.scuffleclient.client.config.ScuffleConfig;
import com.example.scuffleclient.client.social.ScuffleSocialClient;
import com.example.scuffleclient.client.ui.ScuffleCustomizeScreen;
import com.example.scuffleclient.client.ui.ScuffleFriendsScreen;
import com.example.scuffleclient.client.ui.ScuffleHud;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

public class ScuffleClientClient implements ClientModInitializer {
	private static final KeyMapping.Category SCUFFLE_CATEGORY =
		KeyMapping.Category.register(Identifier.fromNamespaceAndPath("scuffleclient", "general"));

	private static KeyMapping friendsKey;
	private static KeyMapping customizeKey;
	private static KeyMapping zoomKey;
	private static Integer savedFov;
	private static long lastAutoGgMs = 0L;

	@Override
	public void onInitializeClient() {
		ScuffleConfig.load();
		ScuffleSocialClient.get().connect();

		friendsKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.scuffleclient.friends",
			InputConstants.Type.KEYBOARD,
			InputConstants.KEY_O,
			SCUFFLE_CATEGORY
		));

		customizeKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.scuffleclient.customize",
			InputConstants.Type.KEYBOARD,
			InputConstants.KEY_RSHIFT,
			SCUFFLE_CATEGORY
		));

		zoomKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.scuffleclient.zoom",
			InputConstants.Type.KEYBOARD,
			InputConstants.KEY_C,
			SCUFFLE_CATEGORY
		));

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			ScuffleConfig cfg = ScuffleConfig.get();

			while (friendsKey.consumeClick()) {
				client.setScreenAndShow(new ScuffleFriendsScreen(null));
			}
			while (customizeKey.consumeClick()) {
				client.setScreenAndShow(new ScuffleCustomizeScreen(null));
			}

			// Track CPS clicks
			ScuffleHud.tickClicks(client);

			// Toggle Sprint & Toggle Sneak
			if (cfg.toggleSprint
				&& client.player != null
				&& client.options.keyUp.isDown()
				&& !client.player.isShiftKeyDown()) {
				client.player.setSprinting(true);
			}
			if (cfg.toggleSneak && client.player != null) {
				client.options.keyShift.setDown(true);
			}

			// Visual Comfort Options
			if (cfg.noHurtTilt && client.options.damageTiltStrength().get() > 0.0) {
				client.options.damageTiltStrength().set(0.0);
			}
			if (cfg.noViewBobbing && client.options.bobView().get()) {
				client.options.bobView().set(false);
			}

			// Fullbright (safe max vanilla brightness 1.0)
			if (cfg.fullbright && client.options.gamma().get() < 1.0) {
				client.options.gamma().set(1.0);
			}

			// Zoom key (hold C)
			if (cfg.zoomEnabled && zoomKey.isDown()) {
				if (savedFov == null) {
					savedFov = client.options.fov().get();
				}
				int target = Math.max(30, Math.min(110, cfg.zoomFov));
				if (client.options.fov().get() != target) {
					client.options.fov().set(target);
				}
			} else if (savedFov != null) {
				client.options.fov().set(savedFov);
				savedFov = null;
			}
		});

		ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
			if (overlay) return;
			ScuffleConfig cfg = ScuffleConfig.get();
			if (!cfg.autoGg) return;
			String text = message.getString().toLowerCase();
			if (text.contains("winner") || text.contains("victory") || text.contains("1st place") || text.contains("game over")) {
				long now = System.currentTimeMillis();
				if (now - lastAutoGgMs > 5000L) {
					lastAutoGgMs = now;
					var mc = net.minecraft.client.Minecraft.getInstance();
					if (mc.player != null && mc.player.connection != null) {
						mc.player.connection.sendChat(cfg.autoGgMessage == null || cfg.autoGgMessage.isBlank() ? "gg" : cfg.autoGgMessage);
					}
				}
			}
		});

		HudElementRegistry.addLast(
			Identifier.fromNamespaceAndPath("scuffleclient", "hud"),
			(gui, deltaTracker) -> ScuffleHud.renderAll(gui, net.minecraft.client.Minecraft.getInstance(), false)
		);

		HudElementRegistry.replaceElement(
			VanillaHudElements.CROSSHAIR,
			original -> (gui, deltaTracker) -> {
				ScuffleConfig cfg = ScuffleConfig.get();
				if (!cfg.customCrosshairEnabled) {
					original.extractRenderState(gui, deltaTracker);
					return;
				}
				int cx = gui.guiWidth() / 2;
				int cy = gui.guiHeight() / 2;
				int color = cfg.crosshairArgb();
				int size = Math.max(2, cfg.crosshairSize);
				int gap = Math.max(0, cfg.crosshairGap);
				int thick = Math.max(1, cfg.crosshairThickness);
				int half = thick / 2;

				switch (cfg.crosshairStyle == null ? "cross" : cfg.crosshairStyle) {
					case "dot" -> gui.fill(cx - half - 1, cy - half - 1, cx - half + thick + 1, cy - half + thick + 1, color);
					case "box" -> gui.outline(cx - size, cy - size, size * 2, size * 2, color);
					case "t_shape" -> {
						gui.fill(cx - half, cy + gap, cx - half + thick, cy + gap + size, color);
						gui.fill(cx - gap - size, cy - half, cx - gap, cy - half + thick, color);
						gui.fill(cx + gap, cy - half, cx + gap + size, cy - half + thick, color);
					}
					default -> {
						gui.fill(cx - half, cy - gap - size, cx - half + thick, cy - gap, color);
						gui.fill(cx - half, cy + gap, cx - half + thick, cy + gap + size, color);
						gui.fill(cx - gap - size, cy - half, cx - gap, cy - half + thick, color);
						gui.fill(cx + gap, cy - half, cx + gap + size, cy - half + thick, color);
					}
				}
			}
		);
	}
}
