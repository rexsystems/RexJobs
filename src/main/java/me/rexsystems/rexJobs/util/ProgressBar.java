package me.rexsystems.rexJobs.util;

/**
 * Text progress bars and percentages for the menu and placeholders.
 */
public final class ProgressBar {

    private ProgressBar() {
    }

    public static int percent(long progress, long goal) {
        if (goal <= 0) {
            return 100;
        }
        long clamped = Math.max(0L, Math.min(progress, goal));
        return (int) (clamped * 100L / goal);
    }

    /**
     * @return MiniMessage text such as {@code <green>■■■<gray>■■■■■■■}
     */
    public static String render(long progress, long goal, int length, String symbol, String doneColor, String leftColor) {
        int size = Math.max(1, length);
        long clamped = goal <= 0 ? size : Math.max(0L, Math.min(progress, goal));
        int filled = goal <= 0 ? size : (int) (clamped * size / goal);
        String mark = symbol == null || symbol.isEmpty() ? "|" : symbol;
        StringBuilder out = new StringBuilder();
        if (filled > 0) {
            out.append(doneColor == null ? "" : doneColor).append(mark.repeat(filled));
        }
        if (filled < size) {
            out.append(leftColor == null ? "" : leftColor).append(mark.repeat(size - filled));
        }
        return out.toString();
    }
}
