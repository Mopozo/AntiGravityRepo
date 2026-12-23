package com.example.scuffleclient.client.ui;

import com.example.scuffleclient.client.social.ScuffleSocialClient;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

public class ScuffleFriendsScreen extends Screen {
	private final Screen parent;
	private EditBox addFriendBox;
	private EditBox chatInputBox;
	private String selectedPeer;
	private long openTimeMs;

	public ScuffleFriendsScreen(Screen parent) {
		super(Component.literal("ScuffleClient Friends & Chat"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		this.openTimeMs = System.currentTimeMillis();
		ScuffleSocialClient social = ScuffleSocialClient.get();

		this.addFriendBox = new EditBox(this.font, 16, 36, 130, 18, Component.literal("Username"));
		this.addFriendBox.setMaxLength(32);
		this.addRenderableWidget(this.addFriendBox);

		this.addRenderableWidget(new ScuffleButton(
			150, 35, 44, 20, "Add", ScuffleButton.Variant.PRIMARY,
			btn -> {
				String target = this.addFriendBox.getValue().trim();
				if (!target.isEmpty()) {
					social.sendFriendRequest(target);
					this.addFriendBox.setValue("");
				}
			}
		));

		this.addRenderableWidget(new ScuffleButton(
			this.width - 156, 10, 76, 19,
			social.isConnected() ? "Reconnect" : "Connect",
			ScuffleButton.Variant.DEFAULT,
			btn -> social.connect()
		));

		this.addRenderableWidget(new ScuffleButton(
			this.width - 74, 10, 58, 19,
			"Back",
			ScuffleButton.Variant.CHIP,
			btn -> onClose()
		));

		int fy = 64;
		for (ScuffleSocialClient.RequestEntry req : social.getIncomingRequests()) {
			if (fy > this.height - 90) break;
			this.addRenderableWidget(new ScuffleButton(
				16, fy, 178, 18,
				"Accept " + req.from(),
				ScuffleButton.Variant.PRIMARY,
				btn -> {
					social.acceptFriendRequest(req.from());
					this.rebuildWidgets();
				}
			));
			fy += 22;
		}

		for (ScuffleSocialClient.FriendEntry friend : social.getFriends()) {
			if (fy > this.height - 40) break;
			String label = friend.username() + " [" + friend.status() + "]";
			this.addRenderableWidget(new ScuffleButton(
				16, fy, 178, 20,
				label,
				ScuffleButton.Variant.DEFAULT,
				btn -> {
					this.selectedPeer = friend.username();
					social.fetchHistory(friend.username());
					this.rebuildWidgets();
				}
			).setSelected(friend.username().equals(this.selectedPeer)));
			fy += 23;
		}

		int chatX = 210;
		int chatW = Math.max(120, this.width - chatX - 76);
		this.chatInputBox = new EditBox(this.font, chatX, this.height - 32, chatW, 20, Component.literal("Message"));
		this.chatInputBox.setMaxLength(256);
		this.addRenderableWidget(this.chatInputBox);

		this.addRenderableWidget(new ScuffleButton(
			chatX + chatW + 6, this.height - 32, 54, 20,
			"Send",
			ScuffleButton.Variant.PRIMARY,
			btn -> sendChat()
		));
	}

	private void sendChat() {
		if (this.selectedPeer == null || this.selectedPeer.isBlank()) return;
		String text = this.chatInputBox.getValue().trim();
		if (text.isEmpty()) return;
		ScuffleSocialClient.get().sendDirectMessage(this.selectedPeer, text);
		this.chatInputBox.setValue("");
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor gui, int mouseX, int mouseY, float partialTick) {
		ScuffleSocialClient social = ScuffleSocialClient.get();
		ScuffleThemeRenderer.drawBackdrop(gui, this.width, this.height, true);

		float prog = ScuffleThemeRenderer.animEnabled()
			? ScuffleThemeRenderer.easeOutCubic((System.currentTimeMillis() - this.openTimeMs) / 180.0f)
			: 1.0f;
		gui.pose().pushMatrix();
		gui.pose().translate(0.0f, (1.0f - prog) * 10.0f);

		gui.text(
			this.font,
			"Friends & Messaging (" + social.getStatusNotice() + ")",
			16,
			14,
			ScuffleThemeRenderer.textPrimary()
		);

		int chatX = 208;
		int chatY = 34;
		int chatW = this.width - chatX - 16;
		int chatH = this.height - 74;
		ScuffleThemeRenderer.drawWindowFrame(gui, chatX, chatY, chatW, chatH);

		if (this.selectedPeer == null) {
			gui.text(this.font, "Select a friend on the left to chat.", chatX + 12, chatY + 14, ScuffleThemeRenderer.textSecondary());
		} else {
			gui.text(this.font, "Chatting with " + this.selectedPeer, chatX + 10, chatY + 9, ScuffleThemeRenderer.borderBright());
			List<ScuffleSocialClient.DirectMessage> msgs = social.getMessages(this.selectedPeer);
			int maxVisible = Math.max(1, (chatH - 30) / 12);
			int startIdx = Math.max(0, msgs.size() - maxVisible);
			int my = chatY + 25;
			for (int i = startIdx; i < msgs.size(); i++) {
				ScuffleSocialClient.DirectMessage m = msgs.get(i);
				String line = m.from() + ": " + m.text();
				int color = m.from().equalsIgnoreCase(social.getActiveUsername())
					? ScuffleThemeRenderer.greenAccent()
					: ScuffleThemeRenderer.textPrimary();
				gui.text(this.font, line, chatX + 10, my, color);
				my += 12;
			}
		}

		super.extractRenderState(gui, mouseX, mouseY, partialTick);
		gui.pose().popMatrix();
	}

	@Override
	public void onClose() {
		this.minecraft.setScreenAndShow(this.parent);
	}
}
