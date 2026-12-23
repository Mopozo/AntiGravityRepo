package mopo.mopoLib.messages;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class Messages {


    public static String essentialsToMinimessage(String string) {
        String x = string.replaceAll("&#([a-fA-F0-9]{6})", "<#$1><bold:false><underlined:false><strikethrough:false><italic:false><obfuscated:false>");
        x = x.replace("§", "&");
        x = x.replace("&l", "<bold><underlined:false><strikethrough:false><italic:false><obfuscated:false>");
        x = x.replace("&n", "<underlined><bold:false><strikethrough:false><italic:false><obfuscated:false>");
        x = x.replace("&m", "<strikethrough><bold:false><underlined:false><italic:false><obfuscated:false>");
        x = x.replace("&o", "<italic><bold:false><underlined:false><strikethrough:false><obfuscated:false>");
        x = x.replace("&k", "<obfuscated><bold:false><underlined:false><strikethrough:false><italic:false>");
        x = x.replace("&r", "<reset>");
        x = x.replace("&0", "<black><bold:false><underlined:false><strikethrough:false><italic:false><obfuscated:false>");
        x = x.replace("&1", "<dark_blue><bold:false><underlined:false><strikethrough:false><italic:false><obfuscated:false>");
        x = x.replace("&2", "<dark_green><bold:false><underlined:false><strikethrough:false><italic:false><obfuscated:false>");
        x = x.replace("&3", "<dark_aqua><bold:false><underlined:false><strikethrough:false><italic:false><obfuscated:false>");
        x = x.replace("&4", "<dark_red><bold:false><underlined:false><strikethrough:false><italic:false><obfuscated:false>");
        x = x.replace("&5", "<dark_purple><bold:false><underlined:false><strikethrough:false><italic:false><obfuscated:false>");
        x = x.replace("&6", "<gold><bold:false><underlined:false><strikethrough:false><italic:false><obfuscated:false>");
        x = x.replace("&7", "<gray><bold:false><underlined:false><strikethrough:false><italic:false><obfuscated:false>");
        x = x.replace("&8", "<dark_gray><bold:false><underlined:false><strikethrough:false><italic:false><obfuscated:false>");
        x = x.replace("&9", "<blue><bold:false><underlined:false><strikethrough:false><italic:false><obfuscated:false>");
        x = x.replace("&a", "<green><bold:false><underlined:false><strikethrough:false><italic:false><obfuscated:false>");
        x = x.replace("&b", "<aqua><bold:false><underlined:false><strikethrough:false><italic:false><obfuscated:false>");
        x = x.replace("&c", "<red><bold:false><underlined:false><strikethrough:false><italic:false><obfuscated:false>");
        x = x.replace("&d", "<light_purple><bold:false><underlined:false><strikethrough:false><italic:false><obfuscated:false>");
        x = x.replace("&e", "<yellow><bold:false><underlined:false><strikethrough:false><italic:false><obfuscated:false>");
        x = x.replace("&f", "<white><bold:false><underlined:false><strikethrough:false><italic:false><obfuscated:false>");

        return x;
    }



    public static String bukkitToEssentials(String string){
        return string.replaceAll("§x§(.)§(.)§(.)§(.)§(.)§(.)", "&#$1$2$3$4$5$6");
    }


    public static String timeToString(long sec) {
        long days = sec / 86400;
        long hours = (sec % 86400) / 3600;
        long minutes = (sec % 3600) / 60;
        long seconds = sec % 60;

        List<String> parts = new ArrayList<>();

        if (days > 0)
            parts.add(days + " " + (days == 1 ? "Day" : "Days"));

        if (hours > 0)
            parts.add(hours + " " + (hours == 1 ? "Hour" : "Hours"));

        if (minutes > 0)
            parts.add(minutes + " " + (minutes == 1 ? "Minute" : "Minutes"));

        if (seconds > 0 || parts.isEmpty())
            parts.add(seconds + " " + (seconds == 1 ? "Second" : "Seconds"));

        return String.join(", ", parts);
    }

    public static String timeToStringShort(long sec) {
        long days = sec / 86400;
        long hours = (sec % 86400) / 3600;
        long minutes = (sec % 3600) / 60;
        long seconds = sec % 60;

        List<String> parts = new ArrayList<>();

        if (days > 0)
            parts.add(days + "d");

        if (hours > 0)
            parts.add(hours + "h");

        if (minutes > 0)
            parts.add(minutes + "m");

        if (seconds > 0 || parts.isEmpty())
            parts.add(seconds + "s");

        return String.join(", ", parts);
    }


    public static String numberFormat(double number){
        DecimalFormat df = new DecimalFormat("###,###,###,###,###,###,###,###.##");
        String formattedBalance = df.format(number);
        return formattedBalance;
    }

    public static String numberToLetterFormat(double number){
        if (number < 1000) {
            return formatDecimal(number); // Less than 1 thousand
        } else if (number < 1000000) {
            return formatDecimal(number / 1000) + "K"; // Thousands
        } else if (number < 1000000000) {
            return formatDecimal(number / 1000000) + "M"; // Millions
        } else if (number < 1000000000000L) {
            return formatDecimal(number / 1000000000) + "B"; // Billions
        } else {
            return formatDecimal(number / 1000000000000L) + "T"; // Trillions
        }
    }

    private static final DecimalFormat NORMAL_FORMAT = new DecimalFormat("#,##0");
    private static final DecimalFormat SHORT_FORMAT = new DecimalFormat("0.##");

    public static String numberFormat4(double number) {
        double abs = Math.abs(number);

        if (abs < 1000) {
            return NORMAL_FORMAT.format(number);
        }

        String[] suffixes = {"k", "m", "b", "t", "q"};
        double value = number / 1000.0;
        int suffixIndex = 0;

        while (Math.abs(value) >= 1000 && suffixIndex < suffixes.length - 1) {
            value /= 1000.0;
            suffixIndex++;
        }

        int wholeDigits = (int) Math.floor(Math.log10(Math.abs(value))) + 1;
        int decimals = Math.min(2, Math.max(0, 4 - wholeDigits));

        double rounded = round(value, decimals);

        if (Math.abs(rounded) >= 1000 && suffixIndex < suffixes.length - 1) {
            rounded /= 1000.0;
            suffixIndex++;

            wholeDigits = (int) Math.floor(Math.log10(Math.abs(rounded))) + 1;
            decimals = Math.min(2, Math.max(0, 4 - wholeDigits));
            rounded = round(rounded, decimals);
        }

        SHORT_FORMAT.setMaximumFractionDigits(decimals);

        return SHORT_FORMAT.format(rounded) + suffixes[suffixIndex];
    }

    private static double round(double value, int decimals) {
        double multiplier = Math.pow(10, decimals);
        return Math.round(value * multiplier) / multiplier;
    }

    private static String formatDecimal(double number) {
        if (number % 1 == 0) {
            // If the number is a whole number, cast to long to remove the decimal part
            return String.format("%d", (long) number);
        } else {
            // If the number has a fractional part, format it with one decimal place
            return String.format("%.1f", number).replaceAll("\\.0+$", "");
        }
    }

    private static final char[] SMALL_CAPS_ALPHABET = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘqʀꜱᴛᴜᴠᴡxyᴢ".toCharArray();

    public static String toSmallCaps(String text) {
        if (null == text) {
            return null;
        }
        text = text.toLowerCase();
        int length = text.length();
        StringBuilder smallCaps = new StringBuilder(length);
        for (int i = 0; i < length; ++i) {
            char c = text.charAt(i);

            if (c >= 'a' && c <= 'z') {
                smallCaps.append(SMALL_CAPS_ALPHABET[c - 'a']);
            } else {
                smallCaps.append(c);
            }
        }
        return smallCaps.toString();
    }


    public static long convertToSeconds(String duration) {
        if (duration == null || duration.isEmpty()) {
            throw new IllegalArgumentException("Duration string cannot be null or empty.");
        }

        // Regular expression to match the pattern (e.g., 2s, 3m, 4h, etc.)
        Pattern pattern = Pattern.compile("(\\d+)([smhdw])");
        Matcher matcher = pattern.matcher(duration);

        long totalSeconds = 0;

        // Conversion factors
        final int SECONDS_IN_MINUTE = 60;
        final int SECONDS_IN_HOUR = 60 * SECONDS_IN_MINUTE;
        final int SECONDS_IN_DAY = 24 * SECONDS_IN_HOUR;
        final int SECONDS_IN_WEEK = 7 * SECONDS_IN_DAY;

        while (matcher.find()) {
            int value = Integer.parseInt(matcher.group(1));
            char unit = matcher.group(2).charAt(0);

            switch (unit) {
                case 's':
                    totalSeconds += value;
                    break;
                case 'm':
                    totalSeconds += value * SECONDS_IN_MINUTE;
                    break;
                case 'h':
                    totalSeconds += value * SECONDS_IN_HOUR;
                    break;
                case 'd':
                    totalSeconds += value * SECONDS_IN_DAY;
                    break;
                case 'w':
                    totalSeconds += value * SECONDS_IN_WEEK;
                    break;
                default:
                    throw new IllegalArgumentException("Unexpected unit: " + unit);
            }
        }

        return totalSeconds;
    }

    public static Component simpleComponent(String string){
        return MiniMessage.miniMessage().deserialize(Messages.essentialsToMinimessage(string));
    }


    public static String componentToSimple(Component component){
        return LegacyComponentSerializer.legacySection().serialize(component).replaceAll("§", "&");
    }




}