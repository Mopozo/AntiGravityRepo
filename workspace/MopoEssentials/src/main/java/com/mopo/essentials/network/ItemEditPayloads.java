package com.mopo.essentials.network;

import com.mopo.essentials.MopoEssentials;
import com.mopo.fabriclib.network.PluginBridgeCodec;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

public final class ItemEditPayloads {
	private ItemEditPayloads() {
	}

	public record ApplyItemPayload(int slot, ItemStack stack) implements CustomPacketPayload {
		public static final Type<ApplyItemPayload> TYPE = new Type<>(MopoEssentials.id("apply_item"));
		public static final StreamCodec<RegistryFriendlyByteBuf, ApplyItemPayload> CODEC = StreamCodec.composite(
				ByteBufCodecs.VAR_INT, ApplyItemPayload::slot,
				ItemStack.OPTIONAL_STREAM_CODEC, ApplyItemPayload::stack,
				ApplyItemPayload::new
		);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	public record ApplyResultPayload(boolean success, String message) implements CustomPacketPayload {
		public static final Type<ApplyResultPayload> TYPE = new Type<>(MopoEssentials.id("apply_result"));
		public static final StreamCodec<FriendlyByteBuf, ApplyResultPayload> CODEC = StreamCodec.composite(
				ByteBufCodecs.BOOL, ApplyResultPayload::success,
				ByteBufCodecs.STRING_UTF8, ApplyResultPayload::message,
				ApplyResultPayload::new
		);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/**
	 * Raw UTF-8 JSON payload for seamless Bukkit / Paper / Spigot / Velocity plugin integration.
	 * Uses raw UTF-8 bytes without a VarInt length prefix so PluginMessageListener receives plain JSON bytes.
	 */
	public record PluginBridgePayload(String json) implements CustomPacketPayload {
		public static final Type<PluginBridgePayload> TYPE = new Type<>(MopoEssentials.id("plugin_bridge"));
		public static final StreamCodec<FriendlyByteBuf, PluginBridgePayload> CODEC =
				PluginBridgeCodec.rawUtf8(PluginBridgePayload::new, PluginBridgePayload::json);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	public record CrateBridgePayload(String json) implements CustomPacketPayload {
		public static final Type<CrateBridgePayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("mopocrates", "plugin_bridge"));
		public static final StreamCodec<FriendlyByteBuf, CrateBridgePayload> CODEC =
				PluginBridgeCodec.rawUtf8(CrateBridgePayload::new, CrateBridgePayload::json);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	public static void registerTypes() {
		PayloadTypeRegistry.serverboundPlay().register(ApplyItemPayload.TYPE, ApplyItemPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(ApplyResultPayload.TYPE, ApplyResultPayload.CODEC);

		PayloadTypeRegistry.serverboundPlay().register(PluginBridgePayload.TYPE, PluginBridgePayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(PluginBridgePayload.TYPE, PluginBridgePayload.CODEC);

		PayloadTypeRegistry.serverboundPlay().register(CrateBridgePayload.TYPE, CrateBridgePayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(CrateBridgePayload.TYPE, CrateBridgePayload.CODEC);
	}
}
