package com.mopo.displaystudio.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mopo.displaystudio.MopoDisplayStudio;
import com.mopo.displaystudio.gui.DisplayEditorHud;
import com.mopo.displaystudio.gui.DisplayEditorOverlayScreen;
import com.mopo.displaystudio.gui.studio.DisplayStudioScreen;
import com.mopo.displaystudio.model.DisplayKind;
import com.mopo.displaystudio.model.DisplayModel;
import com.mopo.displaystudio.model.DisplaySnbtExporter;
import com.mopo.displaystudio.world.ClientDisplayWorldManager;
import com.mopo.displaystudio.gizmo.GizmoWorldRenderer;
import com.mopo.fabriclib.client.config.StudioThemeConfig;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLevelEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

public class MopoDisplayStudioClient implements ClientModInitializer {
	public static KeyMapping OPEN_EDITOR_KEY;
	public static KeyMapping OPEN_HUB_KEY;
	public static KeyMapping TOGGLE_GIZMOS_KEY;

	@Override
	public void onInitializeClient() {
		StudioThemeConfig.load();
		ClientDisplayWorldManager.get().ensureLoaded();

		KeyMapping.Category category = KeyMapping.Category.register(
				Identifier.fromNamespaceAndPath(MopoDisplayStudio.MOD_ID, "category")
		);

		OPEN_EDITOR_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.mopodisplaystudio.open_editor",
				InputConstants.Type.KEYBOARD,
				InputConstants.KEY_K,
				category
		));
		OPEN_HUB_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.mopodisplaystudio.open_hub",
				InputConstants.Type.KEYBOARD,
				InputConstants.KEY_O,
				category
		));
		TOGGLE_GIZMOS_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.mopodisplaystudio.toggle_gizmos",
				InputConstants.Type.KEYBOARD,
				InputConstants.KEY_J,
				category
		));

		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			ClientDisplayWorldManager mgr = ClientDisplayWorldManager.get();
			mgr.onClientTick(mc);

			if (mc.gui.screen() == null) {
				while (OPEN_EDITOR_KEY.consumeClick()) {
					mc.gui.setScreen(new DisplayEditorOverlayScreen());
				}
				while (OPEN_HUB_KEY.consumeClick()) {
					mc.gui.setScreen(new DisplayStudioScreen(null, "models"));
				}
				while (TOGGLE_GIZMOS_KEY.consumeClick()) {
					mgr.setGizmosVisibleInWorld(!mgr.isGizmosVisibleInWorld());
					if (mc.player != null) {
						mc.player.sendOverlayMessage(Component.literal(
								"Display Studio Gizmos: " + (mgr.isGizmosVisibleInWorld() ? "ON" : "OFF")
						));
					}
				}
			}
		});

		ClientLevelEvents.AFTER_CLIENT_LEVEL_CHANGE.register((mc, level) ->
				ClientDisplayWorldManager.get().onLevelChange(mc, level));

		ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) ->
				ClientDisplayWorldManager.get().onDisconnect());

		LevelRenderEvents.COLLECT_SUBMITS.register(GizmoWorldRenderer::onCollectSubmits);

		HudElementRegistry.addLast(
				Identifier.fromNamespaceAndPath(MopoDisplayStudio.MOD_ID, "editor_hud"),
				new DisplayEditorHud()
		);

		registerCommands();
	}

	private static void registerCommands() {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) -> {
			for (String root : new String[]{"displaystudio", "ds"}) {
				dispatcher.register(ClientCommands.literal(root)
						.executes(ctx -> {
							Minecraft mc = ctx.getSource().getClient();
							mc.execute(() -> mc.gui.setScreen(new DisplayEditorOverlayScreen()));
							return 1;
						})
						.then(ClientCommands.literal("hub").executes(ctx -> {
							Minecraft mc = ctx.getSource().getClient();
							mc.execute(() -> mc.gui.setScreen(new DisplayStudioScreen(null, "models")));
							return 1;
						}))
						.then(ClientCommands.literal("new")
								.executes(ctx -> {
									Minecraft mc = ctx.getSource().getClient();
									DisplayModel m = ClientDisplayWorldManager.get().createModelAtLook(mc, null);
									ctx.getSource().sendFeedback(Component.literal("Created display model: " + m.name));
									return 1;
								})
								.then(ClientCommands.argument("name", StringArgumentType.greedyString()).executes(ctx -> {
									Minecraft mc = ctx.getSource().getClient();
									String name = StringArgumentType.getString(ctx, "name");
									DisplayModel m = ClientDisplayWorldManager.get().createModelAtLook(mc, name);
									ctx.getSource().sendFeedback(Component.literal("Created display model: " + m.name));
									return 1;
								})))
						.then(ClientCommands.literal("add")
								.then(ClientCommands.literal("block").executes(ctx -> addPartCmd(ctx.getSource().getClient(), DisplayKind.BLOCK, ctx)))
								.then(ClientCommands.literal("item").executes(ctx -> addPartCmd(ctx.getSource().getClient(), DisplayKind.ITEM, ctx)))
								.then(ClientCommands.literal("text").executes(ctx -> addPartCmd(ctx.getSource().getClient(), DisplayKind.TEXT, ctx))))
						.then(ClientCommands.literal("export").executes(ctx -> {
							Minecraft mc = ctx.getSource().getClient();
							DisplayModel m = ClientDisplayWorldManager.get().getSelectedModel();
							if (m == null) {
								ctx.getSource().sendError(Component.literal("No display model selected."));
								return 0;
							}
							String cmd = DisplaySnbtExporter.buildModelPassengerSummon(m, true, mc.level != null ? mc.level.registryAccess() : null);
							mc.keyboardHandler.setClipboard(cmd);
							ctx.getSource().sendFeedback(Component.literal("Copied /summon command (" + cmd.length() + " chars)."));
							return 1;
						}))
						.then(ClientCommands.literal("toggle").executes(ctx -> {
							ClientDisplayWorldManager mgr = ClientDisplayWorldManager.get();
							mgr.setAllModelsVisible(!mgr.isAllModelsVisible());
							ctx.getSource().sendFeedback(Component.literal("Display Studio models: " + (mgr.isAllModelsVisible() ? "VISIBLE" : "HIDDEN")));
							return 1;
						}))
				);
			}
		});
	}

	private static int addPartCmd(Minecraft mc, DisplayKind kind, com.mojang.brigadier.context.CommandContext<net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource> ctx) {
		ClientDisplayWorldManager mgr = ClientDisplayWorldManager.get();
		DisplayModel m = mgr.getSelectedModel();
		if (m == null) {
			m = mgr.createModelAtLook(mc, null);
		}
		mgr.addPart(m, kind);
		ctx.getSource().sendFeedback(Component.literal("Added " + kind.label + " Display to " + m.name));
		return 1;
	}
}
