package com.mopo.fabriclib.client;

import com.mopo.fabriclib.client.config.StudioThemeConfig;
import net.fabricmc.api.ClientModInitializer;

public class MopoFabricLibClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		StudioThemeConfig.load();
	}
}
