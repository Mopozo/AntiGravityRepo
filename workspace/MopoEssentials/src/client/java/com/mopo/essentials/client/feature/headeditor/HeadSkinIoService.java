package com.mopo.essentials.client.feature.headeditor;

import com.mopo.essentials.client.config.EditorConfig;
import com.mopo.essentials.client.feature.editor.EditorContext;
import com.mopo.fabriclib.client.head.HeadDatabaseService;
import com.mopo.fabriclib.client.head.HeadSkinUploadService;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;

import java.nio.file.Path;

/**
 * Handles async head skin texture loading, PNG export, and MineSkin minting for {@link HeadEditorTab}.
 */
final class HeadSkinIoService {
	private final EditorContext ctx;
	private final HeadEditorState st;
	private final HeadColorGroupController colorController;

	HeadSkinIoService(EditorContext ctx, HeadEditorState st, HeadColorGroupController colorController) {
		this.ctx = ctx;
		this.st = st;
		this.colorController = colorController;
	}

	void loadEntryIntoEditor(HeadDatabaseService.HeadEntry entry, ItemStack headStack) {
		ctx.showStatus("Downloading \"" + (entry != null && entry.name != null ? entry.name : "Head") + "\" texture...", false);
		HeadSkinUploadService.fetchPngFromStackOrEntry(headStack, entry).thenAccept(res ->
				Minecraft.getInstance().execute(() -> {
					if (res.success() && st.headSkinModel.loadFromPngBytes(res.pngBytes())) {
						colorController.resetAllPendingPreviews();
						colorController.clearLooseGroupSelection();
						st.canvasDirty = false;
						if (entry != null && entry.name != null && !entry.name.isBlank()) {
							st.customNameDraft = entry.name + " Edit";
						}
						ctx.showStatus("Loaded \"" + (entry != null ? entry.name : "Head") + "\" into Pixel Editor!", false);
						ctx.rebuildActiveTab();
					} else {
						ctx.showStatus(res.message(), true);
					}
				})
		);
	}

	void loadLocalPlayerSkinIntoEditor() {
		Minecraft mc = Minecraft.getInstance();
		String name = mc.getUser().getName();
		ctx.showStatus("Loading skin for " + name + "...", false);
		HeadSkinUploadService.fetchPngForUsername(name).thenAccept(res ->
				Minecraft.getInstance().execute(() -> {
					if (res.success() && st.headSkinModel.loadFromPngBytes(res.pngBytes())) {
						colorController.resetAllPendingPreviews();
						colorController.clearLooseGroupSelection();
						st.canvasDirty = false;
						st.customNameDraft = name + "'s Edited Head";
						ctx.showStatus("Loaded " + name + "'s skin into Pixel Editor!", false);
						ctx.rebuildActiveTab();
					} else {
						ctx.showStatus(res.message(), true);
					}
				})
		);
	}

	void exportEditedHeadPng() {
		try {
			colorController.commitAllPendingPreviews();
			String cleanName = (st.customNameDraft == null || st.customNameDraft.isBlank())
					? "custom-head"
					: st.customNameDraft.trim().replaceAll("[^A-Za-z0-9_-]", "_");
			Path out = FabricLoader.getInstance()
					.getConfigDir()
					.resolve("MopoEssentials")
					.resolve("exported-heads")
					.resolve(cleanName + ".png");
			st.headSkinModel.exportToFile(out);
			ctx.showStatus("Exported 64x64 PNG: config/MopoEssentials/exported-heads/" + cleanName + ".png", false);
		} catch (Exception e) {
			ctx.showStatus("Export failed: " + e.getMessage(), true);
		}
	}

	void mintEditedHeadViaMineSkin() {
		if (st.mintBusy) return;
		colorController.commitAllPendingPreviews();
		String key = EditorConfig.get().mineSkinApiKey;
		if (key == null || key.isBlank()) {
			ctx.showStatus("Paste a free MineSkin key (account.mineskin.org/keys) or click Export PNG.", true);
			return;
		}
		try {
			byte[] pngBytes = st.headSkinModel.exportToPngBytes();
			st.mintBusy = true;
			ctx.showStatus("Uploading head texture to MineSkin...", false);
			ctx.rebuildActiveTab();
			HeadSkinUploadService.uploadToMineSkin(pngBytes, st.customNameDraft, key).thenAccept(res ->
					Minecraft.getInstance().execute(() -> {
						st.mintBusy = false;
						if (res.success() && res.entry() != null) {
							var saved = HeadDatabaseService.saveHead(res.entry());
							st.selectedEntry = saved;
							ItemStack mintedStack = HeadDatabaseService.createHeadStack(saved);
							ctx.mutateStack(s -> {
								if (mintedStack.has(DataComponents.PROFILE)) {
									s.set(DataComponents.PROFILE, mintedStack.get(DataComponents.PROFILE));
								}
								if (!s.has(DataComponents.CUSTOM_NAME) && mintedStack.has(DataComponents.CUSTOM_NAME)) {
									s.set(DataComponents.CUSTOM_NAME, mintedStack.get(DataComponents.CUSTOM_NAME));
								}
							}, true);
							st.lastSeenProfile = ctx.getWorkingStack().get(DataComponents.PROFILE);
							st.canvasDirty = false;
							ctx.showStatus(res.message() + " Applied to Player Head & saved!", false);
						} else {
							ctx.showStatus(res.message(), true);
						}
						ctx.rebuildActiveTab();
					})
			);
		} catch (Exception e) {
			st.mintBusy = false;
			ctx.showStatus("Failed to encode head PNG: " + e.getMessage(), true);
			ctx.rebuildActiveTab();
		}
	}
}
