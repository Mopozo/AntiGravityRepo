package com.example.scuffleclient.client.ui;

import com.example.scuffleclient.client.config.ScuffleConfig;
import com.example.scuffleclient.client.social.ScuffleSocialClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

public final class ScuffleHud {
	private static final Deque<Long> LEFT_CLICKS = new ArrayDeque<>();
	private static final Deque<Long> RIGHT_CLICKS = new ArrayDeque<>();
	private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");
	private static boolean wasLeftDown;
	private static boolean wasRightDown;

	private ScuffleHud() {}

	public static void tickClicks(Minecraft mc) {
		long now = System.currentTimeMillis();
		boolean leftDown = mc.options.keyAttack.isDown();
		boolean rightDown = mc.options.keyUse.isDown();

		if (leftDown && !wasLeftDown) LEFT_CLICKS.addLast(now);
		if (rightDown && !wasRightDown) RIGHT_CLICKS.addLast(now);
		wasLeftDown = leftDown;
		wasRightDown = rightDown;

		pruneOld(LEFT_CLICKS, now);
		pruneOld(RIGHT_CLICKS, now);
	}

	private static void pruneOld(Deque<Long> deque, long now) {
		while (!deque.isEmpty() && now - deque.peekFirst() > 1000L) {
			deque.removeFirst();
		}
	}

	public static int getLeftCps() {
		pruneOld(LEFT_CLICKS, System.currentTimeMillis());
		return LEFT_CLICKS.size();
	}

	public static int getRightCps() {
		pruneOld(RIGHT_CLICKS, System.currentTimeMillis());
		return RIGHT_CLICKS.size();
	}

	public static void renderAll(GuiGraphicsExtractor gui, Minecraft mc, boolean editorPreview) {
		ScuffleConfig cfg = ScuffleConfig.get();
		if (!cfg.inGameHudEnabled && !editorPreview) return;

		if (!editorPreview && mc.player != null) {
			renderAlerts(gui, mc, cfg);
		}

		renderStatsPanel(gui, mc, cfg, cfg.hudStatsX, cfg.hudStatsY, editorPreview);
		if (cfg.keystrokesHud || editorPreview) {
			renderKeystrokes(gui, mc, cfg, cfg.hudKeystrokesX, cfg.hudKeystrokesY, editorPreview);
		}
		if (cfg.armorHud || editorPreview) {
			renderArmorHud(gui, mc, cfg, cfg.hudArmorX, cfg.hudArmorY, editorPreview);
		}
		if (cfg.potionStatusHud || editorPreview) {
			renderPotionsHud(gui, mc, cfg, cfg.hudPotionsX, cfg.hudPotionsY, editorPreview);
		}
		if (cfg.totemCounterHud || cfg.arrowCounterHud || editorPreview) {
			renderCountersHud(gui, mc, cfg, cfg.hudCountersX, cfg.hudCountersY, editorPreview);
		}
	}

	private static void renderAlerts(GuiGraphicsExtractor gui, Minecraft mc, ScuffleConfig cfg) {
		double pulse = 0.5 + 0.5 * Math.sin(System.currentTimeMillis() / 160.0);
		int alertY = 24;

		if (cfg.lowHealthWarning && mc.player.getHealth() <= cfg.lowHealthThreshold) {
			if (cfg.lowHealthVignette) {
				int alpha = (int) Math.round(55 + 95 * pulse);
				int vigCol = (alpha << 24) | 0xDC2626;
				int w = gui.guiWidth();
				int h = gui.guiHeight();
				gui.fill(0, 0, w, 6, vigCol);
				gui.fill(0, h - 6, w, h, vigCol);
				gui.fill(0, 6, 6, h - 6, vigCol);
				gui.fill(w - 6, 6, w, h - 6, vigCol);
			}
			String msg = "! LOW HEALTH (" + (int) Math.ceil(mc.player.getHealth()) + " HP) !";
			int col = pulse > 0.5 ? 0xFFFCA5A5 : 0xFFEF4444;
			gui.centeredText(mc.font, msg, gui.guiWidth() / 2, alertY, col);
			alertY += 13;
		}

		if (cfg.armorBreakAlert) {
			EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
			for (EquipmentSlot slot : slots) {
				ItemStack stack = mc.player.getItemBySlot(slot);
				if (!stack.isEmpty() && stack.isDamageableItem()) {
					int max = stack.getMaxDamage();
					int rem = max - stack.getDamageValue();
					int pct = max > 0 ? (rem * 100) / max : 100;
					if (pct <= cfg.armorBreakPercent) {
						String warn = "! ARMOUR LOW: " + stack.getHoverName().getString() + " (" + pct + "%) !";
						gui.centeredText(mc.font, warn, gui.guiWidth() / 2, alertY, 0xFFFACC15);
						break;
					}
				}
			}
		}
	}

	private static List<String> buildStatsLines(Minecraft mc, ScuffleConfig cfg) {
		List<String> lines = new ArrayList<>();
		if (cfg.showFpsHud) lines.add("FPS: " + mc.getFps());
		if (cfg.showCoordsHud) {
			lines.add(mc.player != null
				? String.format("XYZ: %d, %d, %d", mc.player.getBlockX(), mc.player.getBlockY(), mc.player.getBlockZ())
				: "XYZ: 0, 64, 0");
		}
		if (cfg.showPingHud) {
			int ping = 0;
			if (mc.player != null && mc.getConnection() != null) {
				PlayerInfo info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
				if (info != null) ping = info.getLatency();
			}
			lines.add("Ping: " + ping + " ms");
		}
		if (cfg.cpsCounterHud) lines.add("CPS: " + getLeftCps() + " | " + getRightCps());
		if (cfg.memoryHud) {
			Runtime rt = Runtime.getRuntime();
			long usedMb = (rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L);
			long maxMb = rt.maxMemory() / (1024L * 1024L);
			lines.add("RAM: " + usedMb + "/" + maxMb + " MB");
		}
		if (cfg.biomeHud && mc.level != null && mc.player != null) {
			String biome = mc.level.getBiome(mc.player.blockPosition()).unwrapKey()
				.map(k -> k.identifier().getPath()).orElse("plains");
			lines.add("Biome: " + biome);
		}
		if (cfg.dimensionHud && mc.level != null) {
			lines.add("Dim: " + mc.level.dimension().identifier().getPath());
		}
		if (cfg.serverAddressHud) {
			String ip = mc.getCurrentServer() != null ? mc.getCurrentServer().ip : "Singleplayer";
			lines.add("Server: " + ip);
		}
		if (cfg.playerCountHud && mc.getConnection() != null) {
			lines.add("Players: " + mc.getConnection().getOnlinePlayers().size());
		}
		if (cfg.realTimeHud) lines.add("Time: " + LocalTime.now().format(TIME_FMT));
		if (cfg.dayCounterHud && mc.level != null) {
			lines.add("Day: " + (mc.level.getOverworldClockTime() / 24000L));
		}
		if (cfg.toggleSprint) {
			boolean sprinting = mc.player != null && mc.player.isSprinting();
			lines.add(sprinting ? "[Sprint: ON]" : "[Sprint: Ready]");
		}
		if (cfg.showFriendsHud) {
			ScuffleSocialClient social = ScuffleSocialClient.get();
			lines.add(social.isConnected()
				? "Friends Online: " + social.getOnlineFriendsCount()
				: "Friends: Offline");
		}
		return lines;
	}

	public static int statsWidth() { return 162; }

	public static int statsHeight(ScuffleConfig cfg) {
		int count = Math.max(1, buildStatsLines(Minecraft.getInstance(), cfg).size());
		return 18 + count * 12;
	}

	public static int keystrokesWidth() { return 88; }
	public static int keystrokesHeight() { return 88; }
	public static int armorWidth() { return 86; }
	public static int armorHeight() { return 24; }
	public static int potionsWidth() { return 140; }
	public static int potionsHeight() { return 54; }
	public static int countersWidth() { return 104; }
	public static int countersHeight() { return 38; }

	private static void renderStatsPanel(
		GuiGraphicsExtractor gui,
		Minecraft mc,
		ScuffleConfig cfg,
		int x,
		int y,
		boolean preview
	) {
		List<String> lines = buildStatsLines(mc, cfg);
		int w = statsWidth();
		int h = 18 + Math.max(1, lines.size()) * 12;
		int accent = cfg.accentArgb();
		int purple = cfg.secondaryArgb();

		gui.fill(x, y, x + w, y + h, 0xB80A0714);
		gui.outline(x, y, w, h, preview ? accent : purple);
		gui.fill(x, y, x + 3, y + h, accent);
		gui.text(mc.font, cfg.customTitle, x + 8, y + 4, 0xFFFFFFFF);

		int rowY = y + 16;
		for (String line : lines) {
			int col = line.startsWith("CPS:") ? 0xFF86EFAC : line.startsWith("[") ? 0xFFD8B4FE : 0xFFE2E8F0;
			gui.text(mc.font, line, x + 8, rowY, col);
			rowY += 12;
		}
	}

	private static void renderPotionsHud(
		GuiGraphicsExtractor gui,
		Minecraft mc,
		ScuffleConfig cfg,
		int x,
		int y,
		boolean preview
	) {
		if (mc.player == null || mc.player.getActiveEffects().isEmpty()) {
			if (!preview) return;
			gui.fill(x, y, x + potionsWidth(), y + potionsHeight(), 0xA80A0714);
			gui.outline(x, y, potionsWidth(), potionsHeight(), cfg.accentArgb());
			gui.centeredText(mc.font, "Potion Status HUD", x + potionsWidth() / 2, y + 22, 0xFFD8B4FE);
			return;
		}

		List<String> rows = new ArrayList<>();
		for (MobEffectInstance eff : mc.player.getActiveEffects()) {
			String name = eff.getEffect().value().getDisplayName().getString();
			int secs = eff.getDuration() / 20;
			String time = String.format("%d:%02d", secs / 60, secs % 60);
			rows.add(name + " " + (eff.getAmplifier() + 1) + " (" + time + ")");
		}
		int h = 10 + rows.size() * 11;
		gui.fill(x, y, x + potionsWidth(), y + h, 0xA80A0714);
		gui.outline(x, y, potionsWidth(), h, preview ? cfg.accentArgb() : cfg.secondaryArgb());
		int ry = y + 5;
		for (String r : rows) {
			gui.text(mc.font, r, x + 6, ry, 0xFFE2E8F0);
			ry += 11;
		}
	}

	private static void renderCountersHud(
		GuiGraphicsExtractor gui,
		Minecraft mc,
		ScuffleConfig cfg,
		int x,
		int y,
		boolean preview
	) {
		int totems = mc.player != null ? countItem(mc, Items.TOTEM_OF_UNDYING) : 0;
		int arrows = mc.player != null ? countItem(mc, Items.ARROW) : 0;

		gui.fill(x, y, x + countersWidth(), y + countersHeight(), 0xA80A0714);
		gui.outline(x, y, countersWidth(), countersHeight(), preview ? cfg.accentArgb() : cfg.secondaryArgb());

		int cy = y + 6;
		if (cfg.totemCounterHud || preview) {
			gui.text(mc.font, "Totems: " + totems, x + 8, cy, 0xFFFACC15);
			cy += 13;
		}
		if (cfg.arrowCounterHud || preview) {
			gui.text(mc.font, "Arrows: " + arrows, x + 8, cy, 0xFF86EFAC);
		}
	}

	private static int countItem(Minecraft mc, Item target) {
		int total = 0;
		var inv = mc.player.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) {
			ItemStack st = inv.getItem(i);
			if (st.is(target)) total += st.getCount();
		}
		return total;
	}

	private static void renderKeystrokes(
		GuiGraphicsExtractor gui,
		Minecraft mc,
		ScuffleConfig cfg,
		int x,
		int y,
		boolean preview
	) {
		int accent = cfg.accentArgb();
		int purple = cfg.secondaryArgb();

		boolean w = mc.options.keyUp.isDown();
		boolean a = mc.options.keyLeft.isDown();
		boolean s = mc.options.keyDown.isDown();
		boolean d = mc.options.keyRight.isDown();
		boolean jump = mc.options.keyJump.isDown();
		boolean lmb = mc.options.keyAttack.isDown();
		boolean rmb = mc.options.keyUse.isDown();

		drawKeyBox(gui, mc, x + 30, y, 26, 22, "W", w, accent, purple);
		drawKeyBox(gui, mc, x + 2, y + 24, 26, 22, "A", a, accent, purple);
		drawKeyBox(gui, mc, x + 30, y + 24, 26, 22, "S", s, accent, purple);
		drawKeyBox(gui, mc, x + 58, y + 24, 26, 22, "D", d, accent, purple);

		drawKeyBox(gui, mc, x + 2, y + 48, 40, 18, "LMB " + getLeftCps(), lmb, accent, purple);
		drawKeyBox(gui, mc, x + 44, y + 48, 40, 18, "RMB " + getRightCps(), rmb, accent, purple);
		drawKeyBox(gui, mc, x + 2, y + 68, 82, 16, "SPACE", jump, accent, purple);

		if (preview) {
			gui.outline(x, y - 1, keystrokesWidth(), keystrokesHeight(), accent);
		}
	}

	private static void drawKeyBox(
		GuiGraphicsExtractor gui,
		Minecraft mc,
		int x,
		int y,
		int w,
		int h,
		String label,
		boolean pressed,
		int accent,
		int purple
	) {
		int bg = pressed ? (accent & 0x00FFFFFF) | 0xCC000000 : 0xA80D0919;
		int border = pressed ? accent : purple;
		int textCol = pressed ? 0xFF041409 : 0xFFFFFFFF;
		gui.fill(x, y, x + w, y + h, bg);
		gui.outline(x, y, w, h, border);
		gui.centeredText(mc.font, label, x + w / 2, y + (h - 8) / 2, textCol);
	}

	private static void renderArmorHud(
		GuiGraphicsExtractor gui,
		Minecraft mc,
		ScuffleConfig cfg,
		int x,
		int y,
		boolean preview
	) {
		int w = armorWidth();
		int h = armorHeight();
		gui.fill(x, y, x + w, y + h, 0xA80A0714);
		gui.outline(x, y, w, h, preview ? cfg.accentArgb() : cfg.secondaryArgb());

		if (mc.player == null) {
			if (preview) {
				gui.centeredText(mc.font, "Armor HUD", x + w / 2, y + 8, 0xFFD8B4FE);
			}
			return;
		}

		EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
		int ix = x + 6;
		for (EquipmentSlot slot : slots) {
			ItemStack stack = mc.player.getItemBySlot(slot);
			if (!stack.isEmpty()) {
				gui.item(stack, ix, y + 4);
				gui.itemDecorations(mc.font, stack, ix, y + 4);
			}
			ix += 20;
		}
	}
}
