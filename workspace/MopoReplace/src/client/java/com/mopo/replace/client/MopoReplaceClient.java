package com.mopo.replace.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mopo.fabriclib.client.config.StudioThemeConfig;
import com.mopo.replace.MopoReplace;
import com.mopo.replace.ReplaceController;
import com.mopo.replace.config.ReplaceConfig;
import com.mopo.replace.gui.InventoryToggleHandler;
import com.mopo.replace.gui.ReplaceSettingsScreen;
import com.mopo.replace.render.ReplacePreviewRenderer;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLevelEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

public class MopoReplaceClient implements ClientModInitializer {
	public static KeyMapping TOGGLE_KEY;

	@Override
	public void onInitializeClient() {
		StudioThemeConfig.load();
		ReplaceConfig.get().load();

		KeyMapping.Category category = KeyMapping.Category.register(
				Identifier.fromNamespaceAndPath(MopoReplace.MOD_ID, "category")
		);

		TOGGLE_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.moporeplace.toggle",
				InputConstants.Type.KEYBOARD,
				InputConstants.KEY_V,
				category
		));

		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (mc.gui.screen() == null) {
				while (TOGGLE_KEY.consumeClick()) {
					ReplaceController.get().toggleEnabled(mc);
				}
			}
			ReplaceController.get().onClientTick(mc);
		});

		UseBlockCallback.EVENT.register(ReplaceController.get()::onUseBlock);
		LevelRenderEvents.COLLECT_SUBMITS.register(ReplacePreviewRenderer::onCollectSubmits);
		InventoryToggleHandler.register();

		ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) ->
				ReplaceController.get().reset());
		ClientLevelEvents.AFTER_CLIENT_LEVEL_CHANGE.register((mc, level) ->
				ReplaceController.get().reset());

		registerCommands();
	}

	private static void registerCommands() {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) ->
				dispatcher.register(ClientCommands.literal("replacesettings")
						.executes(ctx -> {
							Minecraft mc = ctx.getSource().getClient();
							mc.execute(() -> mc.gui.setScreen(new ReplaceSettingsScreen(null)));
							return 1;
						})
						.then(ClientCommands.literal("toggle").executes(ctx -> {
							Minecraft mc = ctx.getSource().getClient();
							mc.execute(() -> ReplaceController.get().toggleEnabled(mc));
							return 1;
						}))
						.then(ClientCommands.literal("on").executes(ctx -> {
							Minecraft mc = ctx.getSource().getClient();
							mc.execute(() -> ReplaceController.get().setEnabled(mc, true));
							return 1;
						}))
						.then(ClientCommands.literal("off").executes(ctx -> {
							Minecraft mc = ctx.getSource().getClient();
							mc.execute(() -> ReplaceController.get().setEnabled(mc, false));
							return 1;
						}))
						.then(ClientCommands.literal("reset").executes(ctx -> {
							ReplaceConfig.get().resetDefaults();
							ctx.getSource().sendFeedback(Component.literal("§aReset MopoReplace settings to defaults."));
							return 1;
						}))
				)
		);
	}
}
