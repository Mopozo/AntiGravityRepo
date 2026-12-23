package com.mopo.essentials;

import com.mopo.essentials.config.ServerEditorConfig;
import com.mopo.essentials.network.ItemEditPayloads;
import com.mopo.essentials.server.ServerItemEditCommands;
import com.mopo.essentials.server.ServerItemSyncHandler;
import net.fabricmc.api.ModInitializer;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class MopoEssentials implements ModInitializer {
	public static final String MOD_ID = "mopoessentials";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		ServerEditorConfig.load();
		ItemEditPayloads.registerTypes();
		ServerItemSyncHandler.registerReceivers();
		ServerItemEditCommands.registerCommands();
		LOGGER.info("MopoEssentials initialized (hybrid client/server + plugin bridge)");
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
