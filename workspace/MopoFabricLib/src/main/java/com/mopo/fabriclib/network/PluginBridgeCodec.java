package com.mopo.fabriclib.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.nio.charset.StandardCharsets;
import java.util.function.Function;

/**
 * Raw UTF-8 JSON StreamCodec helper without a VarInt length prefix so Bukkit/Paper
 * PluginMessageListener plugins can read and write CustomPacketPayload channels directly.
 */
public final class PluginBridgeCodec {
	private PluginBridgeCodec() {
	}

	public static <P extends CustomPacketPayload> StreamCodec<FriendlyByteBuf, P> rawUtf8(
			Function<String, P> decoder,
			Function<P, String> encoder) {
		return StreamCodec.of(
				(buf, payload) -> buf.writeBytes(encoder.apply(payload).getBytes(StandardCharsets.UTF_8)),
				buf -> {
					byte[] bytes = new byte[buf.readableBytes()];
					buf.readBytes(bytes);
					return decoder.apply(new String(bytes, StandardCharsets.UTF_8));
				}
		);
	}
}
