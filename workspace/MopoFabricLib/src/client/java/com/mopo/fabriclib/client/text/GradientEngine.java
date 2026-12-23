package com.mopo.fabriclib.client.text;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class GradientEngine {
	public enum InterpolationMode {
		OKLAB("Perceptual (Oklab)"),
		LINEAR_RGB("Linear RGB"),
		HSV("HSV Rainbow");

		private final String label;

		InterpolationMode(String label) {
			this.label = label;
		}

		public String label() {
			return label;
		}

		public InterpolationMode next() {
			InterpolationMode[] vals = values();
			return vals[(ordinal() + 1) % vals.length];
		}
	}

	public enum LoopMode {
		CLAMP("Clamp"),
		PING_PONG("Ping-Pong"),
		REPEAT("Repeat");

		private final String label;

		LoopMode(String label) {
			this.label = label;
		}

		public String label() {
			return label;
		}

		public LoopMode next() {
			LoopMode[] vals = values();
			return vals[(ordinal() + 1) % vals.length];
		}
	}

	public record GradientPreset(String name, List<Integer> colors) {
	}

	public static final List<GradientPreset> PRESETS = List.of(
			new GradientPreset("Birdflop", List.of(0x084CFB, 0xADF3FD)),
			new GradientPreset("Rainbow", List.of(0xFF0000, 0xFF8800, 0xFFFF00, 0x00FF00, 0x0088FF, 0x9900FF)),
			new GradientPreset("Sunset", List.of(0xFF512F, 0xF09819, 0xFF5E62)),
			new GradientPreset("Ocean", List.of(0x00C6FF, 0x0072FF, 0x6A11CB)),
			new GradientPreset("Cyber", List.of(0x00F5D4, 0x00BBF9, 0x9B5DE5, 0xF15BB5)),
			new GradientPreset("Pastel", List.of(0xFFADAD, 0xFFD6A5, 0xFDFFB6, 0xCAFFBF, 0x9BF6FF, 0xBDB2FF)),
			new GradientPreset("Inferno", List.of(0xFFE53B, 0xFF2525, 0x8E0E00)),
			new GradientPreset("Frost", List.of(0xE0FFFF, 0x7FDBFF, 0x0074D9)),
			new GradientPreset("Gold", List.of(0xFFF3B0, 0xFFD166, 0xE09F3E)),
			new GradientPreset("Amethyst", List.of(0x3C096C, 0x9D4EDD, 0xE0AAFF)),
			new GradientPreset("Matrix", List.of(0x004B23, 0x38B000, 0x9EF01A)),
			new GradientPreset("Candy", List.of(0xFF758F, 0xFFACC7, 0xA0C4FF))
	);

	public static class GradientOptions {
		public List<Integer> colors = new ArrayList<>(List.of(0x084CFB, 0xADF3FD));
		public InterpolationMode interpolation = InterpolationMode.OKLAB;
		public LoopMode loopMode = LoopMode.CLAMP;
		public double phase = 0.0;
		public int stepSize = 1;
		public boolean reverse = false;
		public boolean bold = false;
		public boolean italic = false;
		public boolean underlined = false;
		public boolean strikethrough = false;
		public boolean obfuscated = false;
		public boolean resetItalic = true;

		public GradientOptions copy() {
			GradientOptions c = new GradientOptions();
			c.colors = new ArrayList<>(colors);
			c.interpolation = interpolation;
			c.loopMode = loopMode;
			c.phase = phase;
			c.stepSize = stepSize;
			c.reverse = reverse;
			c.bold = bold;
			c.italic = italic;
			c.underlined = underlined;
			c.strikethrough = strikethrough;
			c.obfuscated = obfuscated;
			c.resetItalic = resetItalic;
			return c;
		}
	}

	private static final Map<String, ChatFormatting> MINI_COLORS = Map.ofEntries(
			Map.entry("black", ChatFormatting.BLACK),
			Map.entry("dark_blue", ChatFormatting.DARK_BLUE),
			Map.entry("dark_green", ChatFormatting.DARK_GREEN),
			Map.entry("dark_aqua", ChatFormatting.DARK_AQUA),
			Map.entry("dark_red", ChatFormatting.DARK_RED),
			Map.entry("dark_purple", ChatFormatting.DARK_PURPLE),
			Map.entry("gold", ChatFormatting.GOLD),
			Map.entry("gray", ChatFormatting.GRAY),
			Map.entry("grey", ChatFormatting.GRAY),
			Map.entry("dark_gray", ChatFormatting.DARK_GRAY),
			Map.entry("dark_grey", ChatFormatting.DARK_GRAY),
			Map.entry("blue", ChatFormatting.BLUE),
			Map.entry("green", ChatFormatting.GREEN),
			Map.entry("aqua", ChatFormatting.AQUA),
			Map.entry("red", ChatFormatting.RED),
			Map.entry("light_purple", ChatFormatting.LIGHT_PURPLE),
			Map.entry("yellow", ChatFormatting.YELLOW),
			Map.entry("white", ChatFormatting.WHITE)
	);

	private static final Pattern MINI_GRADIENT_PATTERN = Pattern.compile("<gradient:([^>]+)>(.*?)</gradient>", Pattern.DOTALL | Pattern.CASE_INSENSITIVE);

	private static final double[] SRGB_TO_LINEAR_LUT = new double[256];

	static {
		for (int i = 0; i < 256; i++) {
			double c = i / 255.0;
			SRGB_TO_LINEAR_LUT[i] = c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
		}
	}

	private GradientEngine() {
	}

	public static int sampleGradient(List<Integer> colors, double t, GradientOptions opts) {
		if (colors == null || colors.isEmpty()) {
			return 0xFFFFFF;
		}
		int size = colors.size();
		if (size == 1) {
			return colors.get(0) & 0xFFFFFF;
		}

		double shifted = t + opts.phase;
		double u = switch (opts.loopMode) {
			case CLAMP -> {
				double wrapped = shifted % 1.0;
				if (wrapped < 0) wrapped += 1.0;
				yield (opts.phase == 0.0) ? Math.clamp(t, 0.0, 1.0) : wrapped;
			}
			case REPEAT -> {
				double w = shifted % 1.0;
				yield w < 0 ? w + 1.0 : w;
			}
			case PING_PONG -> {
				double w = shifted % 2.0;
				if (w < 0) w += 2.0;
				yield w <= 1.0 ? w : 2.0 - w;
			}
		};

		int segments = size - 1;
		double scaled = u * segments;
		int idx = Math.min(segments - 1, Math.max(0, (int) Math.floor(scaled)));
		double localT = scaled - idx;
		int c1 = (opts.reverse ? colors.get(size - 1 - idx) : colors.get(idx)) & 0xFFFFFF;
		int c2 = (opts.reverse ? colors.get(size - 2 - idx) : colors.get(idx + 1)) & 0xFFFFFF;

		return switch (opts.interpolation) {
			case LINEAR_RGB -> lerpRgb(c1, c2, localT);
			case OKLAB -> lerpOklab(c1, c2, localT);
			case HSV -> lerpHsv(c1, c2, localT);
		};
	}

	public static List<Integer> computeCharacterColors(String text, GradientOptions opts) {
		if (text == null || text.isEmpty()) {
			return List.of();
		}
		int len = text.length();
		int step = Math.max(1, opts.stepSize);

		// Count non-whitespace Unicode code points so surrogate pairs (emojis / custom SMP glyphs) stay intact
		int nonSpaceCount = 0;
		for (int i = 0; i < len; ) {
			int cp = text.codePointAt(i);
			int charCount = Character.charCount(cp);
			if (!Character.isWhitespace(cp)) {
				nonSpaceCount++;
			}
			i += charCount;
		}
		int totalSteps = Math.max(1, (int) Math.ceil(nonSpaceCount / (double) step));
		List<Integer> out = new ArrayList<>(Collections.nCopies(len, 0xFFFFFF));

		int visibleCursor = 0;
		for (int i = 0; i < len; ) {
			int cp = text.codePointAt(i);
			int charCount = Character.charCount(cp);
			if (Character.isWhitespace(cp)) {
				for (int k = 0; k < charCount; k++) out.set(i + k, 0xFFFFFF);
				i += charCount;
				continue;
			}
			int bucket = visibleCursor / step;
			double t = totalSteps <= 1 ? 0.0 : bucket / (double) (totalSteps - 1);
			int col = sampleGradient(opts.colors, t, opts);
			for (int k = 0; k < charCount; k++) out.set(i + k, col);
			visibleCursor++;
			i += charCount;
		}
		return out;
	}

	public static MutableComponent toComponent(String text, GradientOptions opts) {
		Style baseStyle = buildFormattingStyle(opts);
		MutableComponent root = Component.empty().withStyle(baseStyle);
		if (text == null || text.isEmpty()) {
			return root;
		}
		List<Integer> charColors = computeCharacterColors(text, opts);
		int i = 0;
		while (i < text.length()) {
			int cp = text.codePointAt(i);
			int cc = Character.charCount(cp);
			if (Character.isWhitespace(cp)) {
				int start = i;
				while (i < text.length()) {
					int ncp = text.codePointAt(i);
					if (!Character.isWhitespace(ncp)) break;
					i += Character.charCount(ncp);
				}
				root.append(Component.literal(text.substring(start, i)).withStyle(baseStyle));
				continue;
			}
			int color = charColors.get(i);
			int start = i;
			i += cc;
			while (i < text.length()) {
				int ncp = text.codePointAt(i);
				if (Character.isWhitespace(ncp) || charColors.get(i) != color) break;
				i += Character.charCount(ncp);
			}
			Style spanStyle = baseStyle.withColor(TextColor.fromRgb(color));
			root.append(Component.literal(text.substring(start, i)).withStyle(spanStyle));
		}
		return root;
	}

	public static String toMiniMessage(String text, GradientOptions opts) {
		if (text == null) text = "";
		List<Integer> stops = opts.reverse ? reversed(opts.colors) : opts.colors;
		if (stops.isEmpty()) stops = List.of(0xFFFFFF);

		StringBuilder sb = new StringBuilder();
		if (opts.colors.size() >= 2) {
			sb.append("<gradient");
			for (int c : stops) {
				sb.append(':').append(formatHex(c));
			}
			if (Math.abs(opts.phase) > 0.001) {
				sb.append(':').append(String.format(Locale.ROOT, "%.2f", opts.phase));
			}
			sb.append('>');
		} else {
			sb.append('<').append(formatHex(stops.get(0))).append('>');
		}

		if (opts.bold) sb.append("<bold>");
		if (opts.italic) sb.append("<italic>");
		else if (opts.resetItalic) sb.append("<!italic>");
		if (opts.underlined) sb.append("<underlined>");
		if (opts.strikethrough) sb.append("<strikethrough>");
		if (opts.obfuscated) sb.append("<obfuscated>");

		sb.append(text);

		if (opts.obfuscated) sb.append("</obfuscated>");
		if (opts.strikethrough) sb.append("</strikethrough>");
		if (opts.underlined) sb.append("</underlined>");
		if (opts.italic) sb.append("</italic>");
		if (opts.bold) sb.append("</bold>");
		if (opts.colors.size() >= 2) sb.append("</gradient>");
		return sb.toString();
	}

	public static String toLegacyAmpersandHex(String text, GradientOptions opts) {
		return toLegacyEncoded(text, opts, true, false);
	}

	public static String toSpigotHex(String text, GradientOptions opts) {
		return toLegacyEncoded(text, opts, false, false);
	}

	public static String toSectionHex(String text, GradientOptions opts) {
		return toLegacyEncoded(text, opts, false, true);
	}

	private static String toLegacyEncoded(String text, GradientOptions opts, boolean compactHex, boolean sectionChar) {
		if (text == null || text.isEmpty()) return "";
		char prefix = sectionChar ? '\u00A7' : '&';
		List<Integer> colors = computeCharacterColors(text, opts);
		StringBuilder fmt = new StringBuilder();
		if (opts.bold) fmt.append(prefix).append('l');
		if (opts.italic) fmt.append(prefix).append('o');
		if (opts.underlined) fmt.append(prefix).append('n');
		if (opts.strikethrough) fmt.append(prefix).append('m');
		if (opts.obfuscated) fmt.append(prefix).append('k');

		StringBuilder sb = new StringBuilder();
		int prevColor = -1;
		for (int i = 0; i < text.length(); ) {
			int cp = text.codePointAt(i);
			int cc = Character.charCount(cp);
			if (Character.isWhitespace(cp)) {
				sb.append(text, i, i + cc);
				i += cc;
				continue;
			}
			int c = colors.get(i);
			if (c != prevColor) {
				if (compactHex) {
					sb.append(prefix).append(formatHex(c));
				} else {
					String hex = String.format(Locale.ROOT, "%06X", c & 0xFFFFFF);
					sb.append(prefix).append('x');
					for (int h = 0; h < 6; h++) {
						sb.append(prefix).append(hex.charAt(h));
					}
				}
				sb.append(fmt);
				prevColor = c;
			}
			sb.append(text, i, i + cc);
			i += cc;
		}
		return sb.toString();
	}

	public static String toComponentJson(String text, GradientOptions opts, HolderLookup.Provider registries) {
		Component comp = toComponent(text, opts);
		var ops = registries != null ? net.minecraft.resources.RegistryOps.create(JsonOps.INSTANCE, registries) : JsonOps.INSTANCE;
		JsonElement json = ComponentSerialization.CODEC.encodeStart(ops, comp).result().orElse(null);
		return json != null ? json.toString() : "{\"text\":\"\"}";
	}

	public static MutableComponent parseFormattedText(String input, boolean resetItalic) {
		if (input == null || input.isEmpty()) {
			return Component.empty();
		}
		// Expand MiniMessage <gradient:...>...</gradient> tags into <#RRGGBB> segments first
		String expanded = expandMiniGradients(input);

		Style base = resetItalic ? Style.EMPTY.withItalic(false) : Style.EMPTY;
		Style current = base;
		MutableComponent root = Component.empty().withStyle(base);
		StringBuilder buffer = new StringBuilder();

		int i = 0;
		while (i < expanded.length()) {
			char c = expanded.charAt(i);
			// Handle & or § formatting
			if ((c == '&' || c == '\u00A7') && i + 1 < expanded.length()) {
				char next = expanded.charAt(i + 1);
				// &#RRGGBB
				if (next == '#' && i + 7 < expanded.length()) {
					Integer rgb = tryParseHex(expanded.substring(i + 2, i + 8));
					if (rgb != null) {
						flushSpan(root, buffer, current);
						current = current.withColor(TextColor.fromRgb(rgb));
						i += 8;
						continue;
					}
				}
				// &x&R&R&G&G&B&B
				if ((next == 'x' || next == 'X') && i + 13 < expanded.length()) {
					StringBuilder hex = new StringBuilder(6);
					boolean ok = true;
					for (int k = 0; k < 6; k++) {
						char p = expanded.charAt(i + 2 + k * 2);
						char d = expanded.charAt(i + 3 + k * 2);
						if (p != '&' && p != '\u00A7') {
							ok = false;
							break;
						}
						hex.append(d);
					}
					if (ok) {
						Integer rgb = tryParseHex(hex.toString());
						if (rgb != null) {
							flushSpan(root, buffer, current);
							current = current.withColor(TextColor.fromRgb(rgb));
							i += 14;
							continue;
						}
					}
				}
				ChatFormatting cf = ChatFormatting.getByCode(Character.toLowerCase(next));
				if (cf != null) {
					flushSpan(root, buffer, current);
					if (cf == ChatFormatting.RESET) {
						current = base;
					} else {
						TextColor tc = TextColor.fromLegacyFormat(cf);
						if (tc != null) {
							current = current.withColor(tc);
						} else {
							current = applyChatFormat(current, cf);
						}
					}
					i += 2;
					continue;
				}
			}

			// Handle MiniMessage tags like <#FF00AA>, <bold>, <!italic>, <red>, </bold>, <reset>
			if (c == '<') {
				int close = expanded.indexOf('>', i + 1);
				if (close > i + 1 && close - i <= 32) {
					String tag = expanded.substring(i + 1, close).trim().toLowerCase(Locale.ROOT);
					Style updated = tryApplyMiniTag(tag, current, base);
					if (updated != null) {
						flushSpan(root, buffer, current);
						current = updated;
						i = close + 1;
						continue;
					}
				}
			}

			buffer.append(c);
			i++;
		}

		flushSpan(root, buffer, current);
		return root;
	}

	/**
	 * Preserves custom {@link FontDescription}s (such as resource-pack icon/rank fonts on Private Use Area
	 * unicode glyphs or whole custom-font item names) from {@code original} when replacing it with a newly
	 * parsed or gradient-colored {@code edited} component.
	 */
	public static MutableComponent preserveCustomFonts(Component original, MutableComponent edited) {
		if (original == null || edited == null) {
			return edited;
		}
		Map<Integer, FontDescription> codePointFonts = new HashMap<>();
		FontDescription[] uniformFont = {null};
		boolean[] mixedFonts = {false};
		boolean[] sawAnyText = {false};

		original.visit((style, text) -> {
			if (text == null || text.isEmpty()) return Optional.empty();
			FontDescription font = style.getFont();
			boolean custom = font != null && !font.equals(FontDescription.DEFAULT);
			if (!sawAnyText[0]) {
				sawAnyText[0] = true;
				uniformFont[0] = custom ? font : null;
			} else if (!mixedFonts[0]) {
				FontDescription expected = uniformFont[0];
				if (custom ? !font.equals(expected) : expected != null) {
					mixedFonts[0] = true;
					uniformFont[0] = null;
				}
			}
			if (custom) {
				for (int i = 0; i < text.length(); ) {
					int cp = text.codePointAt(i);
					codePointFonts.putIfAbsent(cp, font);
					i += Character.charCount(cp);
				}
			}
			return Optional.empty();
		}, Style.EMPTY);

		if (codePointFonts.isEmpty() && uniformFont[0] == null) {
			return edited;
		}

		Style rootStyle = edited.getStyle();
		if (uniformFont[0] != null && (rootStyle.getFont() == null || rootStyle.getFont().equals(FontDescription.DEFAULT))) {
			rootStyle = rootStyle.withFont(uniformFont[0]);
		}
		MutableComponent rebuilt = Component.empty().withStyle(rootStyle);
		FontDescription fallbackFont = uniformFont[0];

		edited.visit((style, text) -> {
			if (text == null || text.isEmpty()) return Optional.empty();
			FontDescription existingFont = style.getFont();
			boolean alreadyCustom = existingFont != null && !existingFont.equals(FontDescription.DEFAULT);
			if (alreadyCustom) {
				rebuilt.append(Component.literal(text).withStyle(style));
				return Optional.empty();
			}
			int start = 0;
			FontDescription runFont = null;
			for (int i = 0; i < text.length(); ) {
				int cp = text.codePointAt(i);
				int cc = Character.charCount(cp);
				FontDescription desired = codePointFonts.getOrDefault(cp, fallbackFont);
				if (i == 0) {
					runFont = desired;
				} else if (desired != runFont && (desired == null || !desired.equals(runFont))) {
					Style segStyle = runFont != null ? style.withFont(runFont) : style;
					rebuilt.append(Component.literal(text.substring(start, i)).withStyle(segStyle));
					start = i;
					runFont = desired;
				}
				i += cc;
			}
			if (start < text.length()) {
				Style segStyle = runFont != null ? style.withFont(runFont) : style;
				rebuilt.append(Component.literal(text.substring(start)).withStyle(segStyle));
			}
			return Optional.empty();
		}, Style.EMPTY);

		return rebuilt;
	}

	private static String expandMiniGradients(String input) {
		Matcher m = MINI_GRADIENT_PATTERN.matcher(input);
		StringBuilder sb = new StringBuilder();
		while (m.find()) {
			String spec = m.group(1);
			String inner = m.group(2);
			String[] parts = spec.split(":");
			GradientOptions opts = new GradientOptions();
			opts.colors.clear();
			for (String part : parts) {
				String clean = part.trim();
				if (clean.startsWith("#") && clean.length() == 7) {
					Integer rgb = tryParseHex(clean.substring(1));
					if (rgb != null) opts.colors.add(rgb);
				} else if (MINI_COLORS.containsKey(clean.toLowerCase(Locale.ROOT))) {
					TextColor tc = TextColor.fromLegacyFormat(MINI_COLORS.get(clean.toLowerCase(Locale.ROOT)));
					if (tc != null) opts.colors.add(tc.getValue());
				} else {
					try {
						opts.phase = Double.parseDouble(clean);
					} catch (NumberFormatException ignored) {
					}
				}
			}
			if (opts.colors.isEmpty()) {
				opts.colors.add(0xFFFFFF);
			}
			// Preserve inner tags by only coloring raw non-tag characters
			StringBuilder colored = new StringBuilder();
			String plain = inner.replaceAll("<[^>]+>", "");
			List<Integer> charColors = computeCharacterColors(plain, opts);
			int plainIdx = 0;
			int idx = 0;
			while (idx < inner.length()) {
				if (inner.charAt(idx) == '<') {
					int end = inner.indexOf('>', idx);
					if (end > idx) {
						colored.append(inner, idx, end + 1);
						idx = end + 1;
						continue;
					}
				}
				char ch = inner.charAt(idx);
				if (!Character.isWhitespace(ch) && plainIdx < charColors.size()) {
					colored.append('<').append(formatHex(charColors.get(plainIdx))).append('>');
				}
				colored.append(ch);
				if (plainIdx < charColors.size()) plainIdx++;
				idx++;
			}
			m.appendReplacement(sb, Matcher.quoteReplacement(colored.toString()));
		}
		m.appendTail(sb);
		return sb.toString();
	}

	private static Style tryApplyMiniTag(String tag, Style current, Style base) {
		if (tag.startsWith("#") && tag.length() == 7) {
			Integer rgb = tryParseHex(tag.substring(1));
			return rgb != null ? current.withColor(TextColor.fromRgb(rgb)) : null;
		}
		if (MINI_COLORS.containsKey(tag)) {
			return current.withColor(MINI_COLORS.get(tag));
		}
		return switch (tag) {
			case "bold", "b" -> current.withBold(true);
			case "/bold", "/b", "!bold", "!b" -> current.withBold(false);
			case "italic", "i", "em" -> current.withItalic(true);
			case "/italic", "/i", "/em", "!italic", "!i", "!em" -> current.withItalic(false);
			case "underlined", "u" -> current.withUnderlined(true);
			case "/underlined", "/u", "!underlined", "!u" -> current.withUnderlined(false);
			case "strikethrough", "st" -> current.withStrikethrough(true);
			case "/strikethrough", "/st", "!strikethrough", "!st" -> current.withStrikethrough(false);
			case "obfuscated", "obf" -> current.withObfuscated(true);
			case "/obfuscated", "/obf", "!obfuscated", "!obf" -> current.withObfuscated(false);
			case "reset", "r" -> base;
			default -> null;
		};
	}

	private static Style applyChatFormat(Style current, ChatFormatting cf) {
		return switch (cf) {
			case BOLD -> current.withBold(true);
			case ITALIC -> current.withItalic(true);
			case UNDERLINE -> current.withUnderlined(true);
			case STRIKETHROUGH -> current.withStrikethrough(true);
			case OBFUSCATED -> current.withObfuscated(true);
			default -> current;
		};
	}

	private static void flushSpan(MutableComponent root, StringBuilder buffer, Style style) {
		if (!buffer.isEmpty()) {
			root.append(Component.literal(buffer.toString()).withStyle(style));
			buffer.setLength(0);
		}
	}

	public static List<Integer> extractColorsFromComponent(Component comp) {
		List<Integer> found = new ArrayList<>();
		if (comp == null) return found;
		for (Component flat : comp.toFlatList()) {
			TextColor tc = flat.getStyle().getColor();
			if (tc != null) {
				int rgb = tc.getValue() & 0xFFFFFF;
				if (found.isEmpty() || found.get(found.size() - 1) != rgb) {
					found.add(rgb);
				}
			}
		}
		return found;
	}

	private static Style buildFormattingStyle(GradientOptions opts) {
		Style s = Style.EMPTY;
		if (opts.bold) s = s.withBold(true);
		if (opts.italic) s = s.withItalic(true);
		else if (opts.resetItalic) s = s.withItalic(false);
		if (opts.underlined) s = s.withUnderlined(true);
		if (opts.strikethrough) s = s.withStrikethrough(true);
		if (opts.obfuscated) s = s.withObfuscated(true);
		return s;
	}

	public static String formatHex(int rgb) {
		return String.format(Locale.ROOT, "#%06X", rgb & 0xFFFFFF);
	}

	public static Integer tryParseHex(String hex) {
		if (hex == null) return null;
		String clean = hex.trim();
		if (clean.startsWith("#")) clean = clean.substring(1);
		if (clean.length() != 6) return null;
		try {
			return Integer.parseInt(clean, 16) & 0xFFFFFF;
		} catch (NumberFormatException e) {
			return null;
		}
	}

	private static List<Integer> reversed(List<Integer> list) {
		List<Integer> copy = new ArrayList<>(list);
		Collections.reverse(copy);
		return copy;
	}

	private static int lerpRgb(int c1, int c2, double t) {
		int r1 = (c1 >> 16) & 0xFF, g1 = (c1 >> 8) & 0xFF, b1 = c1 & 0xFF;
		int r2 = (c2 >> 16) & 0xFF, g2 = (c2 >> 8) & 0xFF, b2 = c2 & 0xFF;
		int r = clampByte(Math.round(r1 + (r2 - r1) * t));
		int g = clampByte(Math.round(g1 + (g2 - g1) * t));
		int b = clampByte(Math.round(b1 + (b2 - b1) * t));
		return (r << 16) | (g << 8) | b;
	}

	private static int lerpHsv(int c1, int c2, double t) {
		float[] hsb1 = rgbToHsb(c1);
		float[] hsb2 = rgbToHsb(c2);
		float h1 = hsb1[0], h2 = hsb2[0];
		float dh = h2 - h1;
		if (dh > 0.5f) dh -= 1.0f;
		if (dh < -0.5f) dh += 1.0f;
		float h = (float) ((h1 + dh * t + 1.0) % 1.0);
		float s = (float) (hsb1[1] + (hsb2[1] - hsb1[1]) * t);
		float b = (float) (hsb1[2] + (hsb2[2] - hsb1[2]) * t);
		return hsbToRgb(h, s, b);
	}

	// Perceptual Oklab color interpolation (matches Birdflop's smooth gradient blending, zero temporary allocations)
	private static int lerpOklab(int c1, int c2, double t) {
		double r1 = SRGB_TO_LINEAR_LUT[(c1 >> 16) & 0xFF];
		double g1 = SRGB_TO_LINEAR_LUT[(c1 >> 8) & 0xFF];
		double b1 = SRGB_TO_LINEAR_LUT[c1 & 0xFF];
		double l1 = Math.cbrt(0.4122214708 * r1 + 0.5363325363 * g1 + 0.0514459929 * b1);
		double m1 = Math.cbrt(0.2119034982 * r1 + 0.6806995451 * g1 + 0.1073969566 * b1);
		double s1 = Math.cbrt(0.0883024619 * r1 + 0.2817188376 * g1 + 0.6299787005 * b1);
		double L1 = 0.2104542553 * l1 + 0.7936177850 * m1 - 0.0040720468 * s1;
		double A1 = 1.9779984951 * l1 - 2.4285922050 * m1 + 0.4505937099 * s1;
		double B1 = 0.0259040371 * l1 + 0.7827717662 * m1 - 0.8086757660 * s1;

		double r2 = SRGB_TO_LINEAR_LUT[(c2 >> 16) & 0xFF];
		double g2 = SRGB_TO_LINEAR_LUT[(c2 >> 8) & 0xFF];
		double b2 = SRGB_TO_LINEAR_LUT[c2 & 0xFF];
		double l2 = Math.cbrt(0.4122214708 * r2 + 0.5363325363 * g2 + 0.0514459929 * b2);
		double m2 = Math.cbrt(0.2119034982 * r2 + 0.6806995451 * g2 + 0.1073969566 * b2);
		double s2 = Math.cbrt(0.0883024619 * r2 + 0.2817188376 * g2 + 0.6299787005 * b2);
		double L2 = 0.2104542553 * l2 + 0.7936177850 * m2 - 0.0040720468 * s2;
		double A2 = 1.9779984951 * l2 - 2.4285922050 * m2 + 0.4505937099 * s2;
		double B2 = 0.0259040371 * l2 + 0.7827717662 * m2 - 0.8086757660 * s2;

		double L = L1 + (L2 - L1) * t;
		double a = A1 + (A2 - A1) * t;
		double b = B1 + (B2 - B1) * t;
		return oklabToSrgb(L, a, b);
	}

	private static int oklabToSrgb(double L, double a, double b) {
		double l_ = L + 0.3963377774 * a + 0.2158037573 * b;
		double m_ = L - 0.1055613458 * a - 0.0638541728 * b;
		double s_ = L - 0.0894841775 * a - 1.2914855480 * b;

		double l = l_ * l_ * l_;
		double m = m_ * m_ * m_;
		double s = s_ * s_ * s_;

		double r = linearToSrgb(+4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s);
		double g = linearToSrgb(-1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s);
		double bl = linearToSrgb(-0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s);

		int ri = clampByte(Math.round(r * 255.0));
		int gi = clampByte(Math.round(g * 255.0));
		int bi = clampByte(Math.round(bl * 255.0));
		return (ri << 16) | (gi << 8) | bi;
	}

	private static double srgbToLinear(double c) {
		return c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
	}

	private static double linearToSrgb(double c) {
		double clamped = Math.clamp(c, 0.0, 1.0);
		return clamped <= 0.0031308 ? 12.92 * clamped : 1.055 * Math.pow(clamped, 1.0 / 2.4) - 0.055;
	}

	public static float[] rgbToHsb(int rgb) {
		float r = ((rgb >> 16) & 0xFF) / 255.0f;
		float g = ((rgb >> 8) & 0xFF) / 255.0f;
		float b = (rgb & 0xFF) / 255.0f;
		float max = Math.max(r, Math.max(g, b));
		float min = Math.min(r, Math.min(g, b));
		float delta = max - min;
		float h = 0.0f;
		if (delta > 1e-6f) {
			if (max == r) {
				h = ((g - b) / delta) % 6.0f;
			} else if (max == g) {
				h = (b - r) / delta + 2.0f;
			} else {
				h = (r - g) / delta + 4.0f;
			}
			h /= 6.0f;
			if (h < 0.0f) h += 1.0f;
		}
		float s = max <= 1e-6f ? 0.0f : delta / max;
		return new float[]{h, s, max};
	}

	public static int hsbToRgb(float h, float s, float v) {
		h = (h % 1.0f + 1.0f) % 1.0f;
		s = Math.clamp(s, 0.0f, 1.0f);
		v = Math.clamp(v, 0.0f, 1.0f);
		float c = v * s;
		float x = c * (1.0f - Math.abs((h * 6.0f) % 2.0f - 1.0f));
		float m = v - c;
		float r, g, b;
		int sector = (int) (h * 6.0f);
		switch (sector) {
			case 0 -> { r = c; g = x; b = 0; }
			case 1 -> { r = x; g = c; b = 0; }
			case 2 -> { r = 0; g = c; b = x; }
			case 3 -> { r = 0; g = x; b = c; }
			case 4 -> { r = x; g = 0; b = c; }
			default -> { r = c; g = 0; b = x; }
		}
		int ri = clampByte(Math.round((r + m) * 255.0f));
		int gi = clampByte(Math.round((g + m) * 255.0f));
		int bi = clampByte(Math.round((b + m) * 255.0f));
		return (ri << 16) | (gi << 8) | bi;
	}

	/**
	 * Applies relative Hue (-180..180 deg), Saturation (-100..100%), and Brightness (-100..100%)
	 * shifts to an RGB color.
	 */
	public static int shiftHsb(int rgb, float hueDeltaDeg, float satDeltaPct, float brightDeltaPct) {
		float[] hsb = rgbToHsb(rgb & 0xFFFFFF);
		float h = (hsb[0] + (hueDeltaDeg / 360.0f)) % 1.0f;
		if (h < 0.0f) h += 1.0f;
		float s = Math.clamp(hsb[1] + (satDeltaPct / 100.0f), 0.0f, 1.0f);
		float v = Math.clamp(hsb[2] + (brightDeltaPct / 100.0f), 0.0f, 1.0f);
		return hsbToRgb(h, s, v);
	}

	/**
	 * Recursively shifts every explicit {@link TextColor} in a Minecraft {@link Component} tree
	 * by the given relative HSB deltas, preserving formatting and siblings.
	 */
	public static Component shiftComponentHsb(Component comp, float hueDeltaDeg, float satDeltaPct, float brightDeltaPct) {
		if (comp == null) return null;
		MutableComponent copy = comp.plainCopy();
		Style style = comp.getStyle();
		if (style.getColor() != null) {
			int shifted = shiftHsb(style.getColor().getValue(), hueDeltaDeg, satDeltaPct, brightDeltaPct);
			style = style.withColor(TextColor.fromRgb(shifted));
		}
		copy.setStyle(style);
		for (Component sib : comp.getSiblings()) {
			copy.append(shiftComponentHsb(sib, hueDeltaDeg, satDeltaPct, brightDeltaPct));
		}
		return copy;
	}

	private static int clampByte(long v) {
		return (int) Math.clamp(v, 0L, 255L);
	}
}
