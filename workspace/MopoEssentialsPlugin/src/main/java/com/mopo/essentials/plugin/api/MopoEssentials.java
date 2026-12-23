package com.mopo.essentials.plugin.api;

/**
 * Static entry point for third-party plugins using MopoEssentials.
 */
public final class MopoEssentials {
	private static MopoEssentialsAPI api;

	private MopoEssentials() {
	}

	/** Returns the active {@link MopoEssentialsAPI}, or {@code null} if the plugin is not loaded. */
	public static MopoEssentialsAPI getAPI() {
		return api;
	}

	/** Internal registration hook called by {@code MopoEssentialsPlugin}. */
	public static void setAPI(MopoEssentialsAPI instance) {
		api = instance;
	}
}
