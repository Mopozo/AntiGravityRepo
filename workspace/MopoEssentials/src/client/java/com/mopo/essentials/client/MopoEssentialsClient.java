package com.mopo.essentials.client;

import com.mopo.essentials.MopoEssentials;
import com.mopo.essentials.client.commands.ClientEssentialsCommands;
import com.mopo.essentials.client.config.EditorConfig;
import com.mopo.essentials.client.feature.cratestudio.CrateStudioBridgeClient;
import com.mopo.essentials.client.feature.cratestudio.CrateStudioScreen;
import com.mopo.essentials.client.feature.cratestudio.CrateStudioStorage;
import com.mopo.essentials.client.feature.editor.EditorTab;
import com.mopo.essentials.client.feature.editor.ItemEditorScreen;
import com.mopo.essentials.client.feature.soundstudio.SoundProjectStorage;
import com.mopo.essentials.client.feature.soundstudio.SoundStudioAudioEngine;
import com.mopo.essentials.client.feature.soundstudio.SoundStudioBridgeClient;
import com.mopo.essentials.client.feature.soundstudio.SoundStudioScreen;
import com.mopo.essentials.client.feature.vault.VaultScreen;
import com.mopo.essentials.client.net.ItemSyncService;
import com.mopo.essentials.config.LegacyDataMigrator;
import com.mopo.essentials.network.ItemEditPayloads;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mopo.fabriclib.client.config.StudioThemeConfig;
import com.mopo.fabriclib.client.config.ThemePresetManager;
import com.mopo.fabriclib.client.gui.widget.StudioButton;
import com.mopo.fabriclib.client.head.HeadDatabaseService;
import com.mopo.fabriclib.client.preset.ArmorSetStorage;
import com.mopo.fabriclib.client.preset.PresetManager;
import com.mopo.fabriclib.client.preset.VaultStorage;
import com.mopo.fabriclib.client.text.GradientPresetManager;
import com.mopo.fabriclib.storage.JsonStorage;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;

import java.nio.file.Path;

public class MopoEssentialsClient implements ClientModInitializer {
	private static KeyMapping openEditorKey;
	private static KeyMapping openVaultKey;
	private static KeyMapping openSoundStudioKey;
	private static KeyMapping openCrateStudioKey;

	@Override
	public void onInitializeClient() {
		LegacyDataMigrator.migrateClientData();
		Path dataDir = JsonStorage.modDataDir(MopoEssentials.MOD_ID);
		StudioThemeConfig.load();
		ThemePresetManager.setPresetsPath(dataDir.resolve("theme-presets.json"));
		GradientPresetManager.setPresetsPath(dataDir.resolve("gradient-presets.json"));
		VaultStorage.setVaultPath(dataDir.resolve("vault.json"));
		PresetManager.setPresetDir(dataDir.resolve("presets"));
		ArmorSetStorage.setSetsPath(dataDir.resolve("armor-sets.json"));
		SoundProjectStorage.setStoragePath(dataDir.resolve("sound-tracks.json"));
		CrateStudioStorage.setRootDir(dataDir.resolve("crate-studio"));
		HeadDatabaseService.setDataDir(dataDir);
		EditorConfig.load();

		KeyMapping.Category category = KeyMapping.Category.register(MopoEssentials.id("category"));
		openEditorKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.mopoessentials.open",
				InputConstants.KEY_K,
				category
		));
		openVaultKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.mopoessentials.open_vault",
				InputConstants.UNKNOWN.getValue(),
				category
		));
		openSoundStudioKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.mopoessentials.open_sound_studio",
				InputConstants.UNKNOWN.getValue(),
				category
		));
		openCrateStudioKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.mopoessentials.open_crate_studio",
				InputConstants.UNKNOWN.getValue(),
				category
		));

		registerClientTick();
		ClientEssentialsCommands.registerClientCommands(MopoEssentialsClient::scheduleOpen, MopoEssentialsClient::scheduleOpenVault, MopoEssentialsClient::scheduleOpenSoundStudio, MopoEssentialsClient::scheduleOpenCrateStudio);
		registerScreenHooks();
		registerClientReceivers();
	}

	private static void registerClientTick() {
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (openEditorKey.consumeClick()) {
				if (client.player != null) {
					client.gui.setScreen(new ItemEditorScreen(client.gui.screen(), EditorTab.OVERVIEW));
				}
			}
			while (openVaultKey.consumeClick()) {
				if (client.player != null) {
					client.gui.setScreen(new VaultScreen(client.gui.screen()));
				}
			}
			while (openSoundStudioKey.consumeClick()) {
				if (client.player != null) {
					client.gui.setScreen(new SoundStudioScreen(client.gui.screen()));
				}
			}
			while (openCrateStudioKey.consumeClick()) {
				if (client.player != null) {
					client.gui.setScreen(new CrateStudioScreen(client.gui.screen()));
				}
			}
			SoundStudioAudioEngine.tickGlobal();
		});
	}

	private static void scheduleOpen(EditorTab tab) {
		Minecraft mc = Minecraft.getInstance();
		mc.schedule(() -> mc.gui.setScreen(new ItemEditorScreen(null, tab)));
	}

	private static void scheduleOpenVault() {
		Minecraft mc = Minecraft.getInstance();
		mc.schedule(() -> mc.gui.setScreen(new VaultScreen(null)));
	}

	private static void scheduleOpenSoundStudio() {
		Minecraft mc = Minecraft.getInstance();
		mc.schedule(() -> mc.gui.setScreen(new SoundStudioScreen(null)));
	}

	private static void scheduleOpenCrateStudio() {
		Minecraft mc = Minecraft.getInstance();
		mc.schedule(() -> mc.gui.setScreen(new CrateStudioScreen(null)));
	}

	private static void registerScreenHooks() {
		ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
			if (!EditorConfig.get().showInventoryButton) {
				return;
			}
			if (screen instanceof InventoryScreen || screen instanceof CreativeModeInventoryScreen) {
				StudioButton btn = new StudioButton(8, 8, 92, 20, "Item Editor", StudioButton.Variant.PRIMARY, b -> {
					client.gui.setScreen(new ItemEditorScreen(screen, EditorTab.OVERVIEW));
				});
				StudioButton vaultBtn = new StudioButton(104, 8, 84, 20, "Item Vault", StudioButton.Variant.DEFAULT, b -> {
					client.gui.setScreen(new VaultScreen(screen));
				});
				StudioButton soundBtn = new StudioButton(192, 8, 84, 20, "Sound Studio", StudioButton.Variant.DEFAULT, b -> {
					client.gui.setScreen(new SoundStudioScreen(screen));
				});
				StudioButton crateBtn = new StudioButton(280, 8, 84, 20, "Crate Studio", StudioButton.Variant.DEFAULT, b -> {
					client.gui.setScreen(new CrateStudioScreen(screen));
				});
				Screens.getWidgets(screen).add(btn);
				Screens.getWidgets(screen).add(vaultBtn);
				Screens.getWidgets(screen).add(soundBtn);
				Screens.getWidgets(screen).add(crateBtn);
			}
		});
	}

	private static void registerClientReceivers() {
		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
			ItemSyncService.resetBridgePermissions();
			ItemSyncService.sendBridgePing();
			CrateStudioBridgeClient.reset();
			CrateStudioBridgeClient.sendPing();
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			ItemSyncService.resetBridgePermissions();
			CrateStudioBridgeClient.reset();
			SoundStudioAudioEngine.stop();
		});

		ClientPlayNetworking.registerGlobalReceiver(ItemEditPayloads.ApplyResultPayload.TYPE, (payload, context) -> {
			ItemSyncService.onRemoteStatus(payload.message());
			if (context.player() != null
					&& !(context.client().gui.screen() instanceof ItemEditorScreen)
					&& !(context.client().gui.screen() instanceof VaultScreen)
					&& !(context.client().gui.screen() instanceof SoundStudioScreen)) {
				context.player().sendOverlayMessage(Component.literal(payload.message()));
			}
		});

		ClientPlayNetworking.registerGlobalReceiver(ItemEditPayloads.PluginBridgePayload.TYPE, (payload, context) -> {
			try {
				JsonObject obj = JsonParser.parseString(payload.json()).getAsJsonObject();
				if (SoundStudioBridgeClient.handleBridgeMessage(obj)) {
					return;
				}
				if (obj.has("can_edit") || obj.has("can_vault_grab")) {
					boolean canEdit = obj.has("can_edit") && obj.get("can_edit").getAsBoolean();
					boolean canVault = obj.has("can_vault_grab") && obj.get("can_vault_grab").getAsBoolean();
					ItemSyncService.onBridgePingResponse(canEdit, canVault);
				}
				String msg = obj.has("message") ? obj.get("message").getAsString() : "Bridge response received.";
				ItemSyncService.onRemoteStatus(msg);
			} catch (Exception e) {
				ItemSyncService.onRemoteStatus("Received plugin bridge response.");
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(ItemEditPayloads.CrateBridgePayload.TYPE, (payload, context) -> {
			try {
				JsonObject obj = JsonParser.parseString(payload.json()).getAsJsonObject();
				CrateStudioBridgeClient.handleBridgeMessage(obj);
			} catch (Exception ignored) {
			}
		});
	}
}
