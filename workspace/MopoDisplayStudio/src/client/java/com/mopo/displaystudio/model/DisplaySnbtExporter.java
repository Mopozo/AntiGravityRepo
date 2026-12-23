package com.mopo.displaystudio.model;

import com.google.gson.JsonElement;
import com.mojang.math.Transformation;
import com.mojang.serialization.JsonOps;
import com.mopo.fabriclib.storage.JsonStorage;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionfc;
import org.joml.Vector3fc;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class DisplaySnbtExporter {
	private DisplaySnbtExporter() {
	}

	public static String buildSinglePartSummon(DisplayModel model, DisplayPart part, boolean relativeCoords, HolderLookup.Provider registries) {
		Vec3 pos = model.computePartWorldPos(part);
		String coords = relativeCoords ? "~ ~ ~" : fmtCoord(pos.x) + " " + fmtCoord(pos.y) + " " + fmtCoord(pos.z);
		String entityId = entityIdFor(part.kind);
		String snbt = buildPartSnbt(model, part, false, registries);
		return "/summon " + entityId + " " + coords + " " + snbt;
	}

	public static String buildModelPassengerSummon(DisplayModel model, boolean relativeCoords, HolderLookup.Provider registries) {
		String coords = relativeCoords ? "~ ~ ~" : fmtCoord(model.x) + " " + fmtCoord(model.y) + " " + fmtCoord(model.z);
		List<String> passengers = new ArrayList<>();
		for (DisplayPart p : model.parts) {
			if (!p.visible) continue;
			StringBuilder sb = new StringBuilder();
			sb.append("{id:\"").append(entityIdFor(p.kind)).append("\"");
			String inner = buildPartSnbt(model, p, true, registries);
			if (inner.length() > 2) {
				sb.append(',').append(inner, 1, inner.length() - 1);
			}
			sb.append('}');
			passengers.add(sb.toString());
		}
		if (passengers.isEmpty()) {
			return "/summon minecraft:block_display " + coords + " {}";
		}
		return "/summon minecraft:block_display " + coords + " {Passengers:[" + String.join(",", passengers) + "]}";
	}

	public static String buildPartSnbt(DisplayModel model, DisplayPart part, boolean foldModelTransform, HolderLookup.Provider registries) {
		List<String> tags = new ArrayList<>();

		Transformation tr = foldModelTransform
				? model.computeFoldedPassengerTransformation(part)
				: model.computeEffectiveTransformation(part);
		tags.add("transformation:" + formatTransformation(tr));

		if (!foldModelTransform && (Math.abs(part.yaw) > 1e-4f || Math.abs(part.pitch) > 1e-4f)) {
			tags.add("Rotation:[" + fmt(part.yaw) + "f," + fmt(part.pitch) + "f]");
		}

		if (part.billboard != null && !"FIXED".equalsIgnoreCase(part.billboard)) {
			tags.add("billboard:\"" + part.billboard.toLowerCase(Locale.ROOT) + "\"");
		}
		if (part.brightnessOverride) {
			tags.add("brightness:{block:" + Math.clamp(part.blockLight, 0, 15) + ",sky:" + Math.clamp(part.skyLight, 0, 15) + "}");
		}
		if (part.glowing) {
			tags.add("Glowing:1b");
		}
		if (part.glowColorOverride) {
			tags.add("glow_color_override:" + (part.glowColor & 0xFFFFFF));
		}
		if (part.shadowRadius > 0f) {
			tags.add("shadow_radius:" + fmt(part.shadowRadius) + "f");
		}
		if (Math.abs(part.shadowStrength - 1f) > 1e-4f) {
			tags.add("shadow_strength:" + fmt(part.shadowStrength) + "f");
		}
		if (Math.abs(part.viewRange - 1f) > 1e-4f) {
			tags.add("view_range:" + fmt(part.viewRange) + "f");
		}
		if (part.cullWidth > 0f) {
			tags.add("width:" + fmt(part.cullWidth) + "f");
		}
		if (part.cullHeight > 0f) {
			tags.add("height:" + fmt(part.cullHeight) + "f");
		}
		if (part.interpolationDuration > 0) {
			tags.add("interpolation_duration:" + part.interpolationDuration);
		}
		if (part.startInterpolation != 0) {
			tags.add("start_interpolation:" + part.startInterpolation);
		}
		if (part.teleportDuration > 0) {
			tags.add("teleport_duration:" + part.teleportDuration);
		}

		switch (part.kind) {
			case BLOCK -> tags.add("block_state:" + formatBlockState(part));
			case ITEM -> {
				tags.add("item:" + formatItem(part));
				if (part.itemDisplayContext != null && !"NONE".equalsIgnoreCase(part.itemDisplayContext)) {
					tags.add("item_display:\"" + part.itemDisplayContext.toLowerCase(Locale.ROOT) + "\"");
				}
			}
			case TEXT -> {
				Component comp = part.resolveTextComponent();
				String textJson = encodeComponentJson(comp, registries);
				tags.add("text:" + quoteSnbtString(textJson));
				if (part.lineWidth != 200) {
					tags.add("line_width:" + part.lineWidth);
				}
				if (part.defaultBackground) {
					tags.add("default_background:1b");
				} else if (part.backgroundColor != 0x40000000) {
					tags.add("background:" + part.backgroundColor);
				}
				if (part.textOpacity != 255) {
					tags.add("text_opacity:" + part.resolveTextOpacityByte() + "b");
				}
				if (part.textShadow) {
					tags.add("shadow:1b");
				}
				if (part.seeThrough) {
					tags.add("see_through:1b");
				}
				if (part.alignment != null && !"CENTER".equalsIgnoreCase(part.alignment)) {
					tags.add("alignment:\"" + part.alignment.toLowerCase(Locale.ROOT) + "\"");
				}
			}
		}

		return "{" + String.join(",", tags) + "}";
	}

	public static String exportBlueprintJson(DisplayModel model) {
		return JsonStorage.GSON.toJson(model.copy());
	}

	public static DisplayModel importBlueprintJson(String json) {
		if (json == null || json.isBlank()) return null;
		DisplayModel model = JsonStorage.GSON.fromJson(json, DisplayModel.class);
		if (model != null && model.parts == null) {
			model.parts = new ArrayList<>();
		}
		return model;
	}

	private static String entityIdFor(DisplayKind kind) {
		return switch (kind) {
			case BLOCK -> "minecraft:block_display";
			case ITEM -> "minecraft:item_display";
			case TEXT -> "minecraft:text_display";
		};
	}

	private static String formatTransformation(Transformation tr) {
		Quaternionfc lr = tr.leftRotation();
		Quaternionfc rr = tr.rightRotation();
		Vector3fc t = tr.translation();
		Vector3fc s = tr.scale();
		return "{left_rotation:[" + fmt(lr.x()) + "f," + fmt(lr.y()) + "f," + fmt(lr.z()) + "f," + fmt(lr.w()) + "f]"
				+ ",right_rotation:[" + fmt(rr.x()) + "f," + fmt(rr.y()) + "f," + fmt(rr.z()) + "f," + fmt(rr.w()) + "f]"
				+ ",translation:[" + fmt(t.x()) + "f," + fmt(t.y()) + "f," + fmt(t.z()) + "f]"
				+ ",scale:[" + fmt(s.x()) + "f," + fmt(s.y()) + "f," + fmt(s.z()) + "f]}";
	}

	private static String formatBlockState(DisplayPart part) {
		String id = part.blockId != null && !part.blockId.isBlank() ? part.blockId : "minecraft:quartz_block";
		if (part.blockProperties == null || part.blockProperties.isEmpty()) {
			return "{Name:\"" + escapeSnbt(id) + "\"}";
		}
		List<String> props = new ArrayList<>();
		for (Map.Entry<String, String> e : part.blockProperties.entrySet()) {
			props.add(e.getKey() + ":\"" + escapeSnbt(e.getValue()) + "\"");
		}
		return "{Name:\"" + escapeSnbt(id) + "\",Properties:{" + String.join(",", props) + "}}";
	}

	private static String formatItem(DisplayPart part) {
		if (part.itemSnbt != null && !part.itemSnbt.isBlank()) {
			return part.itemSnbt.trim();
		}
		String id = part.itemId != null && !part.itemId.isBlank() ? part.itemId : "minecraft:diamond_sword";
		return "{id:\"" + escapeSnbt(id) + "\",count:1}";
	}

	private static String encodeComponentJson(Component comp, HolderLookup.Provider registries) {
		try {
			var ops = registries != null ? registries.createSerializationContext(JsonOps.INSTANCE) : JsonOps.INSTANCE;
			var result = ComponentSerialization.CODEC.encodeStart(ops, comp);
			JsonElement el = result.result().orElse(null);
			if (el != null) {
				return el.toString();
			}
		} catch (Exception ignored) {
		}
		return "\"" + escapeSnbt(comp.getString()) + "\"";
	}

	private static String quoteSnbtString(String s) {
		return "'" + s.replace("\\", "\\\\").replace("'", "\\'") + "'";
	}

	private static String escapeSnbt(String s) {
		return s.replace("\\", "\\\\").replace("\"", "\\\"");
	}

	private static String fmt(float v) {
		if (Math.abs(v) < 1e-6f) return "0";
		String s = String.format(Locale.ROOT, "%.4f", v);
		while (s.contains(".") && (s.endsWith("0") || s.endsWith("."))) {
			if (s.endsWith(".")) {
				s = s.substring(0, s.length() - 1);
				break;
			}
			s = s.substring(0, s.length() - 1);
		}
		return s;
	}

	private static String fmtCoord(double v) {
		return String.format(Locale.ROOT, "%.3f", v);
	}
}
