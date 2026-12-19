package me.rexsystems.rexJobs.data;

import java.util.Locale;

/**
 * How a player sees what they earn.
 */
public enum DisplayMode {
    ACTIONBAR,
    BOSSBAR,
    CHAT,
    NONE;

    public static DisplayMode parse(String raw, DisplayMode fallback) {
        if (raw == null) {
            return fallback;
        }
        try {
            return valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return fallback;
        }
    }
}
