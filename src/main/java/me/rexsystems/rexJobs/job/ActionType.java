package me.rexsystems.rexJobs.job;

import java.util.Locale;

/**
 * The actions RexJobs listens for itself. Job files may also use any other name (for example SHOP_SELL); those are
 * paid when another plugin reports them through the API.
 */
public enum ActionType {
    BREAK,
    PLACE,
    KILL,
    FISH,
    CRAFT,
    SMELT,
    ENCHANT,
    BREW,
    BREED,
    TAME,
    SHEAR,
    HARVEST,
    MILK,
    EAT,
    SHOP_SELL,
    SHOP_BUY,
    AUCTION_SELL;

    /**
     * Normalises an action name from a config file or the API: upper case, dashes and spaces become underscores.
     */
    public static String normalize(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.trim().toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
    }

    public static boolean isBuiltIn(String name) {
        for (ActionType type : values()) {
            if (type.name().equals(name)) {
                return true;
            }
        }
        return false;
    }
}
