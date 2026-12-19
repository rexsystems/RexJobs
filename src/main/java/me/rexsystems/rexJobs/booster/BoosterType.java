package me.rexsystems.rexJobs.booster;

import java.util.Locale;

public enum BoosterType {
    MONEY,
    XP,
    BOTH;

    public boolean money() {
        return this == MONEY || this == BOTH;
    }

    public boolean xp() {
        return this == XP || this == BOTH;
    }

    public static BoosterType parse(String raw) {
        if (raw == null) {
            return null;
        }
        try {
            return valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
