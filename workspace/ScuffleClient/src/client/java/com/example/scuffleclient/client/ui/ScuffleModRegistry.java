package com.example.scuffleclient.client.ui;

import com.example.scuffleclient.client.config.ScuffleConfig;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;

public final class ScuffleModRegistry {
	public enum Category {
		ALL("All"),
		HUD("HUD"),
		GAMEPLAY("Gameplay"),
		VISUAL("Visual"),
		SERVER("Server");

		public final String label;
		Category(String label) { this.label = label; }
	}

	public record ModDef(
		String id,
		String name,
		String icon,
		Category category,
		String description,
		Function<ScuffleConfig, Boolean> getter,
		BiConsumer<ScuffleConfig, Boolean> setter
	) {
		public boolean isEnabled(ScuffleConfig cfg) {
			return Boolean.TRUE.equals(getter.apply(cfg));
		}

		public void setEnabled(ScuffleConfig cfg, boolean value) {
			setter.accept(cfg, value);
			ScuffleConfig.save();
		}
	}

	public static final List<ModDef> MODS = List.of(
		new ModDef("toggle_sprint", "Toggle Sprint", ">>", Category.GAMEPLAY,
			"Automatically sprints while moving forward.",
			c -> c.toggleSprint, (c, v) -> c.toggleSprint = v),
		new ModDef("toggle_sneak", "Toggle Sneak", "vv", Category.GAMEPLAY,
			"Keeps sneak toggled cleanly without holding Shift.",
			c -> c.toggleSneak, (c, v) -> c.toggleSneak = v),
		new ModDef("zoom", "Zoom", "(+)", Category.VISUAL,
			"Hold C to zoom in smoothly.",
			c -> c.zoomEnabled, (c, v) -> c.zoomEnabled = v),
		new ModDef("low_health", "Low Health Warning", "<!>", Category.GAMEPLAY,
			"Pulses screen edges and warns you when HP drops low.",
			c -> c.lowHealthWarning, (c, v) -> c.lowHealthWarning = v),
		new ModDef("armor_break", "Armour Break Alert", "[!]", Category.GAMEPLAY,
			"Alerts you when equipped armor durability drops low.",
			c -> c.armorBreakAlert, (c, v) -> c.armorBreakAlert = v),
		new ModDef("auto_gg", "Auto GG", "GG", Category.SERVER,
			"Automatically sends GG at the end of matches.",
			c -> c.autoGg, (c, v) -> c.autoGg = v),

		new ModDef("fps", "FPS", "FPS", Category.HUD,
			"Displays live frames per second.",
			c -> c.showFpsHud, (c, v) -> c.showFpsHud = v),
		new ModDef("coordinates", "Coordinates", "XYZ", Category.HUD,
			"Displays your current X, Y, Z coordinates.",
			c -> c.showCoordsHud, (c, v) -> c.showCoordsHud = v),
		new ModDef("keystrokes", "Keystrokes", "[W]", Category.HUD,
			"Live WASD, Space, and LMB/RMB keystrokes overlay.",
			c -> c.keystrokesHud, (c, v) -> c.keystrokesHud = v),
		new ModDef("cps", "CPS", "CPS", Category.HUD,
			"Shows real-time left and right clicks per second.",
			c -> c.cpsCounterHud, (c, v) -> c.cpsCounterHud = v),
		new ModDef("armor_status", "Armor Status", "[A]", Category.HUD,
			"Displays equipped armor pieces and durability.",
			c -> c.armorHud, (c, v) -> c.armorHud = v),
		new ModDef("potion_status", "Potion Status", "[P]", Category.HUD,
			"Lists active potion effects and timers.",
			c -> c.potionStatusHud, (c, v) -> c.potionStatusHud = v),
		new ModDef("totem_counter", "Totem Counter", "[T]", Category.HUD,
			"Counts Totems of Undying in your inventory.",
			c -> c.totemCounterHud, (c, v) -> c.totemCounterHud = v),
		new ModDef("arrow_counter", "Arrow Counter", "->", Category.HUD,
			"Counts arrows in your inventory.",
			c -> c.arrowCounterHud, (c, v) -> c.arrowCounterHud = v),
		new ModDef("ping", "Ping", "ms", Category.SERVER,
			"Displays current server latency in ms.",
			c -> c.showPingHud, (c, v) -> c.showPingHud = v),
		new ModDef("friends_hud", "Friends HUD", "<3", Category.SERVER,
			"Shows online ScuffleClient friends count.",
			c -> c.showFriendsHud, (c, v) -> c.showFriendsHud = v),
		new ModDef("memory", "Memory", "RAM", Category.HUD,
			"Shows JVM heap memory usage.",
			c -> c.memoryHud, (c, v) -> c.memoryHud = v),
		new ModDef("biome", "Biome", "BIO", Category.HUD,
			"Displays the current biome name.",
			c -> c.biomeHud, (c, v) -> c.biomeHud = v),
		new ModDef("dimension", "Dimension", "DIM", Category.HUD,
			"Displays Overworld, Nether, or End.",
			c -> c.dimensionHud, (c, v) -> c.dimensionHud = v),
		new ModDef("server_address", "Server Address", "IP", Category.SERVER,
			"Shows connected server IP (e.g. Scufflemc.net).",
			c -> c.serverAddressHud, (c, v) -> c.serverAddressHud = v),
		new ModDef("player_count", "Player Count", "P#", Category.SERVER,
			"Shows online players in your current tab list.",
			c -> c.playerCountHud, (c, v) -> c.playerCountHud = v),
		new ModDef("real_time", "Real Time", "CLK", Category.HUD,
			"Displays your local clock time.",
			c -> c.realTimeHud, (c, v) -> c.realTimeHud = v),
		new ModDef("day_counter", "Day Counter", "DAY", Category.HUD,
			"Displays current world day number.",
			c -> c.dayCounterHud, (c, v) -> c.dayCounterHud = v),

		new ModDef("custom_crosshair", "Custom Crosshair", "+", Category.VISUAL,
			"Replaces vanilla crosshair with customizable shapes.",
			c -> c.customCrosshairEnabled, (c, v) -> c.customCrosshairEnabled = v),
		new ModDef("no_hurt_tilt", "No Hurt Tilt", "[-]", Category.VISUAL,
			"Removes camera tilt shake when taking damage.",
			c -> c.noHurtTilt, (c, v) -> c.noHurtTilt = v),
		new ModDef("no_view_bobbing", "No View Bobbing", "==", Category.VISUAL,
			"Disables camera bobbing for cleaner PvP aim.",
			c -> c.noViewBobbing, (c, v) -> c.noViewBobbing = v),
		new ModDef("fullbright", "Fullbright", "(*)", Category.VISUAL,
			"Boosts brightness in dark caves and void islands.",
			c -> c.fullbright, (c, v) -> c.fullbright = v),
		new ModDef("low_fire", "Low Fire", "^", Category.VISUAL,
			"Lowers fire overlay for cleaner PvP visibility.",
			c -> c.lowFire, (c, v) -> c.lowFire = v),
		new ModDef("fps_boost", "FPS Boost", "ZAP", Category.VISUAL,
			"Optimizes client HUD & rendering overhead.",
			c -> c.fpsBoost, (c, v) -> c.fpsBoost = v)
	);

	private ScuffleModRegistry() {}

	public static ModDef byId(String id) {
		for (ModDef m : MODS) {
			if (m.id().equals(id)) return m;
		}
		return MODS.getFirst();
	}

	public static int countEnabled(ScuffleConfig cfg) {
		int count = 0;
		for (ModDef m : MODS) {
			if (m.isEnabled(cfg)) count++;
		}
		return count;
	}
}
