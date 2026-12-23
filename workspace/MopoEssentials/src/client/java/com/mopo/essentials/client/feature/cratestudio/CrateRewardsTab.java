package com.mopo.essentials.client.feature.cratestudio;

import com.mopo.essentials.client.feature.cratestudio.CrateStudioModels.CrateData;
import com.mopo.essentials.client.feature.cratestudio.CrateStudioModels.RewardData;
import com.mopo.fabriclib.client.config.StudioThemeConfig;
import com.mopo.fabriclib.client.gui.StudioTab;
import com.mopo.fabriclib.client.gui.StudioThemeRenderer;
import com.mopo.fabriclib.client.gui.widget.StudioButton;
import com.mopo.fabriclib.client.gui.widget.StudioListWidget;
import com.mopo.fabriclib.client.gui.widget.StudioSlider;
import com.mopo.fabriclib.client.gui.widget.StudioTextBox;
import com.mopo.fabriclib.client.gui.widget.StudioToggle;
import com.mopo.fabriclib.util.ItemSnbtHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.BiConsumer;

/**
 * Reward table editor for the selected crate, supporting held-item SNBT capture.
 */
public class CrateRewardsTab extends StudioTab {
	private final CrateStudioState state;
	private final Runnable rebuild;
	private final Runnable onSaveToServer;
	private final BiConsumer<String, Boolean> status;

	public CrateRewardsTab(CrateStudioState state, Runnable rebuild, Runnable onSaveToServer, BiConsumer<String, Boolean> status) {
		this.state = state;
		this.rebuild = rebuild;
		this.onSaveToServer = onSaveToServer;
		this.status = status;
	}

	@Override
	protected void build(Font font, WidgetAdder adder) {
		CrateData c = state.selectedCrate;
		if (c == null) return;
		if (c.rewards == null) c.rewards = new ArrayList<>();

		int leftW = Math.clamp(width / 2 - 8, 150, 260);
		int lx = x + 6;
		int rx = lx + leftW + 10;
		int rw = width - leftW - 22;

		adder.add(new StudioButton(lx, y + 4, 72, 18, "+ Reward", StudioButton.Variant.PRIMARY, b -> {
			RewardData r = new RewardData();
			r.id = "reward_" + (c.rewards.size() + 1);
			r.displayName = "<yellow>Reward " + (c.rewards.size() + 1);
			c.rewards.add(r);
			state.selectedRewardIndex = c.rewards.size() - 1;
			state.markCrateDirty(c);
			rebuild.run();
		}));
		adder.add(new StudioButton(lx + 76, y + 4, 80, 18, "Delete", StudioButton.Variant.DANGER, b -> {
			if (state.selectedRewardIndex >= 0 && state.selectedRewardIndex < c.rewards.size()) {
				c.rewards.remove(state.selectedRewardIndex);
				state.selectedRewardIndex = Math.max(0, state.selectedRewardIndex - 1);
				state.markCrateDirty(c);
				rebuild.run();
			}
		}));

		StudioListWidget<Integer> list = new StudioListWidget<>(lx, y + 26, leftW, height - 32, 24, e -> {
			if (e.data() != null) {
				state.selectedRewardIndex = e.data();
				rebuild.run();
			}
		});
		List<StudioListWidget.Entry<Integer>> entries = new ArrayList<>();
		double total = c.totalWeight();
		int accent = StudioThemeConfig.get().getAccentRgb(0.5f);
		for (int i = 0; i < c.rewards.size(); i++) {
			RewardData r = c.rewards.get(i);
			double pct = total > 0 ? (r.weight / total) * 100.0 : 0.0;
			entries.add(new StudioListWidget.Entry<>(i,
					Component.literal(r.id + " (x" + r.amount + ")"),
					String.format(Locale.US, "w=%.1f  (%.1f%%)  %s", r.weight, pct, r.material),
					accent, i == state.selectedRewardIndex));
		}
		list.setEntries(entries);
		adder.add(list);

		if (state.selectedRewardIndex >= 0 && state.selectedRewardIndex < c.rewards.size()) {
			RewardData r = c.rewards.get(state.selectedRewardIndex);
			int ry = y + 18;
			StudioTextBox idBox = new StudioTextBox(font, rx, ry, rw, 18, "Reward ID");
			idBox.setValue(r.id);
			idBox.setResponder(v -> {
				String next = v.trim();
				if (!next.equals(r.id)) {
					r.id = next;
					state.markCrateDirty(c);
				}
			});
			adder.add(idBox);
			ry += 22;

			StudioTextBox nameBox = new StudioTextBox(font, rx, ry, rw, 18, "Display Name");
			nameBox.setValue(r.displayName);
			nameBox.setResponder(v -> {
				if (!v.equals(r.displayName)) {
					r.displayName = v;
					state.markCrateDirty(c);
				}
			});
			adder.add(nameBox);
			ry += 22;

			int matW = Math.max(80, rw - 92);
			StudioTextBox matBox = new StudioTextBox(font, rx, ry, matW, 18, "Material");
			matBox.setValue(r.material);
			matBox.setResponder(v -> {
				String next = v.trim().toUpperCase(Locale.ROOT);
				if (!next.equals(r.material)) {
					r.material = next;
					state.markCrateDirty(c);
				}
			});
			adder.add(matBox);

			adder.add(new StudioButton(rx + matW + 4, ry, 88, 18, "Use Held Item", StudioButton.Variant.CHIP, b -> captureHeldItem(c, r)));
			ry += 22;

			adder.add(new StudioSlider(rx, ry, rw, 18, "Amount: ", 1, 64, r.amount, 1, true, v -> {
				int next = (int) Math.round(v);
				if (r.amount != next) {
					r.amount = next;
					state.markCrateDirty(c);
				}
			}));
			ry += 22;
			adder.add(new StudioSlider(rx, ry, rw, 18, "Weight: ", 0.1, 200.0, r.weight, 0.5, false, v -> {
				if (Double.compare(r.weight, v) != 0) {
					r.weight = v;
					state.markCrateDirty(c);
				}
			}));
			ry += 22;

			StudioTextBox colorBox = new StudioTextBox(font, rx, ry, rw, 18, "Rarity Hex (#FFD166)");
			colorBox.setValue(r.rarityColor == null ? "#FFD166" : r.rarityColor);
			colorBox.setResponder(v -> {
				String next = v.trim();
				String prev = r.rarityColor == null ? "" : r.rarityColor;
				if (!next.equals(prev)) {
					r.rarityColor = next;
					state.markCrateDirty(c);
				}
			});
			adder.add(colorBox);
			ry += 22;

			int half = (rw - 6) / 2;
			adder.add(new StudioToggle(rx, ry, half, 18, "Give Item", r.giveItem, v -> {
				if (r.giveItem != v) {
					r.giveItem = v;
					state.markCrateDirty(c);
				}
			}));
			adder.add(new StudioToggle(rx + half + 6, ry, half, 18, "Broadcast", r.broadcast, v -> {
				if (r.broadcast != v) {
					r.broadcast = v;
					state.markCrateDirty(c);
				}
			}));
			ry += 22;

			StudioTextBox cmdBox = new StudioTextBox(font, rx, ry, rw, 18, "Commands (; separated)");
			cmdBox.setValue(r.commands == null ? "" : String.join(";", r.commands));
			cmdBox.setResponder(v -> {
				List<String> next = new ArrayList<>();
				for (String s : v.split(";")) {
					if (!s.trim().isEmpty()) next.add(s.trim());
				}
				if (!next.equals(r.commands)) {
					r.commands = next;
					state.markCrateDirty(c);
				}
			});
			adder.add(cmdBox);
			ry += 26;

			adder.add(new StudioButton(rx, ry, rw, 20, "Save Rewards to Server", StudioButton.Variant.PRIMARY, b -> onSaveToServer.run()));
		}
	}

	private void captureHeldItem(CrateData c, RewardData r) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		ItemStack hand = mc.player.getMainHandItem();
		if (hand.isEmpty()) {
			status.accept("Hold an item in your main hand first!", true);
			return;
		}
		r.amount = hand.getCount();
		r.material = hand.getItem().toString().toUpperCase(Locale.ROOT).replace("MINECRAFT:", "");
		Optional<String> snbt = ItemSnbtHelper.encodeItemStack(hand, mc.player.registryAccess());
		snbt.ifPresent(s -> r.itemSnbt = s);
		state.markCrateDirty(c);
		status.accept("Captured held item: " + r.material + " x" + r.amount, false);
		rebuild.run();
	}

	@Override
	public void renderOverlay(GuiGraphicsExtractor g, Font font, int mouseX, int mouseY) {
		int leftW = Math.clamp(width / 2 - 8, 150, 260);
		g.text(font, "Reward Inspector", x + leftW + 16, y + 6, StudioThemeRenderer.textPrimary(), false);
	}
}
