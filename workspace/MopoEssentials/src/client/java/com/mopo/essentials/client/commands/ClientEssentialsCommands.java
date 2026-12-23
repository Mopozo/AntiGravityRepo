package com.mopo.essentials.client.commands;

import com.mopo.essentials.client.feature.editor.EditorTab;
import com.mopo.fabriclib.client.preset.VaultStorage;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/**
 * Registers client-side commands ({@code /itemeditor}, {@code /ie}, {@code /vault}).
 */
public final class ClientEssentialsCommands {
	private ClientEssentialsCommands() {
	}

	/**
	 * Registers all client commands and wires them to the editor and vault open callbacks.
	 */
	public static void registerClientCommands(Consumer<EditorTab> openEditorCallback, Runnable openVaultCallback, Runnable openSoundStudioCallback, Runnable openCrateStudioCallback) {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) -> {
			for (String cmd : new String[]{"mopoessentials", "itemeditor", "ie"}) {
				dispatcher.register(ClientCommands.literal(cmd)
						.then(ClientCommands.literal("rgb").executes(ctx -> {
							openEditorCallback.accept(EditorTab.RGB_STUDIO);
							return 1;
						}))
						.then(ClientCommands.literal("sound").executes(ctx -> {
							openSoundStudioCallback.run();
							return 1;
						}))
						.then(ClientCommands.literal("crates").executes(ctx -> {
							openCrateStudioCallback.run();
							return 1;
						}))
						.then(ClientCommands.literal("components").executes(ctx -> {
							openEditorCallback.accept(EditorTab.RAW_COMPONENTS);
							return 1;
						}))
						.then(ClientCommands.literal("armor").executes(ctx -> {
							openEditorCallback.accept(EditorTab.ARMOR_SET);
							return 1;
						}))
						.then(ClientCommands.literal("presets").executes(ctx -> {
							openEditorCallback.accept(EditorTab.PRESETS);
							return 1;
						}))
						.then(ClientCommands.literal("theme").executes(ctx -> {
							openEditorCallback.accept(EditorTab.THEME_BRIDGE);
							return 1;
						}))
						.executes(ctx -> {
							openEditorCallback.accept(EditorTab.OVERVIEW);
							return 1;
						}));
			}

			dispatcher.register(ClientCommands.literal("soundstudio").executes(ctx -> {
				openSoundStudioCallback.run();
				return 1;
			}));

			dispatcher.register(ClientCommands.literal("cratestudio").executes(ctx -> {
				openCrateStudioCallback.run();
				return 1;
			}));

			dispatcher.register(ClientCommands.literal("vault")
					.then(ClientCommands.literal("add")
							.then(ClientCommands.argument("page", StringArgumentType.greedyString())
									.suggests(ClientEssentialsCommands::suggestVaultPages)
									.executes(ctx -> executeVaultAdd(ctx, StringArgumentType.getString(ctx, "page")))))
					.executes(ctx -> {
						openVaultCallback.run();
						return 1;
					}));
		});
	}

	/**
	 * Provides tab-completion suggestions for Vault page names, disambiguating duplicates with folder names.
	 */
	public static CompletableFuture<Suggestions> suggestVaultPages(
			CommandContext<FabricClientCommandSource> ctx,
			SuggestionsBuilder builder
	) {
		VaultStorage.VaultData data = VaultStorage.get();
		Map<String, Integer> nameCounts = new HashMap<>();
		for (VaultStorage.VaultFolder folder : data.folders) {
			for (VaultStorage.VaultPage page : folder.pages) {
				String key = page.name.toLowerCase(Locale.ROOT);
				nameCounts.merge(key, 1, Integer::sum);
			}
		}

		String remaining = builder.getRemainingLowerCase();
		for (VaultStorage.VaultFolder folder : data.folders) {
			for (VaultStorage.VaultPage page : folder.pages) {
				boolean duplicate = nameCounts.getOrDefault(page.name.toLowerCase(Locale.ROOT), 0) > 1;
				String suggestion = duplicate ? folder.name + " / " + page.name : page.name;
				String lower = suggestion.toLowerCase(Locale.ROOT);
				if (remaining.isEmpty() || lower.startsWith(remaining) || lower.contains(remaining)) {
					builder.suggest(suggestion);
				}
			}
		}
		return builder.buildFuture();
	}

	/**
	 * Executes {@code /vault add <page>}, saving the player's main-hand item into the first free slot.
	 */
	public static int executeVaultAdd(CommandContext<FabricClientCommandSource> ctx, String rawPageArg) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) {
			ctx.getSource().sendError(Component.literal("You must be in a world to add items to your Vault."));
			return 0;
		}
		ItemStack held = mc.player.getMainHandItem();
		if (held.isEmpty()) {
			ctx.getSource().sendError(Component.literal("Your main hand is empty."));
			return 0;
		}

		String query = rawPageArg == null ? "" : rawPageArg.trim();
		if (query.isEmpty()) {
			ctx.getSource().sendError(Component.literal("Please specify a vault page name."));
			return 0;
		}

		VaultStorage.VaultData data = VaultStorage.get();
		VaultStorage.VaultPage targetPage = null;

		// 1. Exact case-insensitive match against "Folder / Page"
		for (VaultStorage.VaultFolder folder : data.folders) {
			for (VaultStorage.VaultPage page : folder.pages) {
				String qualified = folder.name + " / " + page.name;
				if (qualified.equalsIgnoreCase(query)) {
					targetPage = page;
					break;
				}
			}
			if (targetPage != null) break;
		}

		// 2. Exact case-insensitive match against page name only
		if (targetPage == null) {
			for (VaultStorage.VaultFolder folder : data.folders) {
				for (VaultStorage.VaultPage page : folder.pages) {
					if (page.name.equalsIgnoreCase(query)) {
						targetPage = page;
						break;
					}
				}
				if (targetPage != null) break;
			}
		}

		if (targetPage == null) {
			boolean matchesFolder = false;
			for (VaultStorage.VaultFolder folder : data.folders) {
				if (folder.name.equalsIgnoreCase(query)) {
					matchesFolder = true;
					break;
				}
			}
			if (matchesFolder) {
				ctx.getSource().sendError(Component.literal(
						"\"" + query + "\" is a folder, not a vault page. Please specify a valid vault page name."
				));
			} else {
				ctx.getSource().sendError(Component.literal("Vault page \"" + query + "\" not found."));
			}
			return 0;
		}

		int freeSlot = VaultStorage.findFirstEmptySlot(targetPage);
		if (freeSlot < 0) {
			ctx.getSource().sendError(Component.literal("Vault page \"" + targetPage.name + "\" is full."));
			return 0;
		}

		if (!VaultStorage.setSlotItem(targetPage, freeSlot, held, mc.player.registryAccess())) {
			ctx.getSource().sendError(Component.literal("Failed to save item to Vault page \"" + targetPage.name + "\"."));
			return 0;
		}

		String itemName = held.getHoverName().getString();
		String countSuffix = held.getCount() > 1 ? " (x" + held.getCount() + ")" : "";
		ctx.getSource().sendFeedback(Component.literal(
				"Added " + itemName + countSuffix + " to Vault page \"" + targetPage.name + "\" (slot #" + (freeSlot + 1) + ")."
		));
		return 1;
	}
}
