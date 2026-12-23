package com.mopo.fabriclib.util;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.DataResult;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.ItemStack;

import java.util.Optional;

public final class ItemSnbtHelper {
	private static final TagParser<Tag> TAG_PARSER = TagParser.create(NbtOps.INSTANCE);

	private ItemSnbtHelper() {
	}

	public static Optional<String> encodeItemStack(ItemStack stack, HolderLookup.Provider registries) {
		if (stack == null || stack.isEmpty()) {
			return Optional.empty();
		}
		RegistryOps<Tag> ops = RegistryOps.create(NbtOps.INSTANCE, registries);
		DataResult<Tag> result = ItemStack.CODEC.encodeStart(ops, stack);
		return result.result().map(Tag::toString);
	}

	public static DataResult<ItemStack> decodeItemStack(String snbt, HolderLookup.Provider registries) {
		try {
			CompoundTag tag = TagParser.parseCompoundFully(snbt.trim());
			RegistryOps<Tag> ops = RegistryOps.create(NbtOps.INSTANCE, registries);
			return ItemStack.CODEC.parse(ops, tag);
		} catch (CommandSyntaxException e) {
			return DataResult.error(() -> "Invalid SNBT: " + e.getMessage());
		}
	}

	@SuppressWarnings("unchecked")
	public static <T> Optional<String> encodeComponentValue(DataComponentType<T> type, Object value, HolderLookup.Provider registries) {
		if (type.codec() == null) {
			return Optional.empty();
		}
		RegistryOps<Tag> ops = RegistryOps.create(NbtOps.INSTANCE, registries);
		DataResult<Tag> result = type.codec().encodeStart(ops, (T) value);
		return result.result().map(Tag::toString);
	}

	public static <T> DataResult<T> decodeComponentValue(DataComponentType<T> type, String snbt, HolderLookup.Provider registries) {
		if (type.codec() == null) {
			return DataResult.error(() -> "Component has no codec (transient)");
		}
		try {
			Tag parsed = TAG_PARSER.parseFully(snbt.trim());
			RegistryOps<Tag> ops = RegistryOps.create(NbtOps.INSTANCE, registries);
			return type.codec().parse(ops, parsed);
		} catch (CommandSyntaxException e) {
			return DataResult.error(() -> "SNBT syntax error: " + e.getMessage());
		}
	}

	public static String buildGiveCommand(ItemStack stack, HolderLookup.Provider registries) {
		if (stack == null || stack.isEmpty()) {
			return "/give @s minecraft:air 1";
		}
		Identifier itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
		StringBuilder sb = new StringBuilder();
		sb.append("/give @s ").append(itemId);

		var split = stack.getComponentsPatch().split();
		if (!split.added().isEmpty() || !split.removed().isEmpty()) {
			RegistryOps<Tag> ops = RegistryOps.create(NbtOps.INSTANCE, registries);
			sb.append('[');
			boolean first = true;
			for (var typed : split.added()) {
				Identifier compId = BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(typed.type());
				if (compId == null || typed.type().codec() == null) {
					continue;
				}
				var encoded = encodeTypedUnchecked(typed.type(), typed.value(), ops);
				if (encoded.isPresent()) {
					if (!first) sb.append(',');
					first = false;
					sb.append(compId).append('=').append(encoded.get());
				}
			}
			for (DataComponentType<?> removed : split.removed()) {
				Identifier compId = BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(removed);
				if (compId == null) continue;
				if (!first) sb.append(',');
				first = false;
				sb.append('!').append(compId);
			}
			sb.append(']');
		}
		if (stack.getCount() != 1) {
			sb.append(' ').append(stack.getCount());
		}
		return sb.toString();
	}

	@SuppressWarnings("unchecked")
	private static <T> Optional<String> encodeTypedUnchecked(DataComponentType<T> type, Object value, RegistryOps<Tag> ops) {
		if (type.codec() == null) return Optional.empty();
		return type.codec().encodeStart(ops, (T) value).result().map(Tag::toString);
	}
}
