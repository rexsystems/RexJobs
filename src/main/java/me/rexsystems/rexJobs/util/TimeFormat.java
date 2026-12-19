package me.rexsystems.rexJobs.util;

import java.time.Duration;

/**
 * Short durations for messages, like {@code 2d 5h} or {@code 14m 3s}.
 */
public final class TimeFormat {

    private TimeFormat() {
    }

    /**
     * Shows the two largest units that are not zero.
     */
    public static String format(Duration duration) {
        long seconds = duration == null ? 0L : Math.max(0L, duration.getSeconds());
        long days = seconds / 86_400;
        long hours = seconds % 86_400 / 3_600;
        long minutes = seconds % 3_600 / 60;
        long secs = seconds % 60;
        long[] values = {days, hours, minutes, secs};
        String[] units = {"d", "h", "m", "s"};
        StringBuilder out = new StringBuilder();
        int shown = 0;
        for (int i = 0; i < values.length && shown < 2; i++) {
            if (values[i] == 0 && shown == 0) {
                continue;
            }
            if (values[i] == 0) {
                break;
            }
            if (!out.isEmpty()) {
                out.append(' ');
            }
            out.append(values[i]).append(units[i]);
            shown++;
        }
        return out.isEmpty() ? "0s" : out.toString();
    }

    /**
     * Reads durations like {@code 30m}, {@code 1h30m}, {@code 2d} or a bare number of minutes.
     *
     * @return the duration, or {@code null} when the text is not a positive duration
     */
    public static Duration parse(String input) {
        if (input == null || input.isBlank()) {
            return null;
        }
        String value = input.trim().toLowerCase(java.util.Locale.ROOT);
        if (value.chars().allMatch(Character::isDigit)) {
            long minutes = Long.parseLong(value);
            return minutes > 0 ? Duration.ofMinutes(minutes) : null;
        }
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("(\\d+)([dhms])").matcher(value);
        long seconds = 0;
        int end = 0;
        while (matcher.find()) {
            if (matcher.start() != end) {
                return null;
            }
            long amount = Long.parseLong(matcher.group(1));
            seconds += switch (matcher.group(2)) {
                case "d" -> amount * 86_400L;
                case "h" -> amount * 3_600L;
                case "m" -> amount * 60L;
                default -> amount;
            };
            end = matcher.end();
        }
        if (end != value.length() || seconds <= 0) {
            return null;
        }
        return Duration.ofSeconds(seconds);
    }
}
