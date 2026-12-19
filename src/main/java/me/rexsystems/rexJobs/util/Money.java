package me.rexsystems.rexJobs.util;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/**
 * Parses amounts typed by players ("2500", "1.5k", "3m") and formats them back for messages.
 */
public final class Money {

    private static final String[] SUFFIXES = {"", "K", "M", "B", "T", "Q"};
    private static final BigDecimal THOUSAND = new BigDecimal("1000");

    private Money() {
    }

    /**
     * @return the amount rounded to two decimals, or {@code null} when the input is not a positive number.
     */
    public static BigDecimal parse(String input) {
        if (input == null) {
            return null;
        }
        String value = input.trim().replace(",", "").replace("_", "").replace("$", "");
        if (value.isEmpty()) {
            return null;
        }
        BigDecimal multiplier = BigDecimal.ONE;
        char last = Character.toLowerCase(value.charAt(value.length() - 1));
        int power = switch (last) {
            case 'k' -> 1;
            case 'm' -> 2;
            case 'b' -> 3;
            case 't' -> 4;
            case 'q' -> 5;
            default -> 0;
        };
        if (power > 0) {
            value = value.substring(0, value.length() - 1);
            multiplier = THOUSAND.pow(power);
        }
        BigDecimal parsed;
        try {
            parsed = new BigDecimal(value);
        } catch (NumberFormatException ex) {
            return null;
        }
        parsed = parsed.multiply(multiplier).setScale(2, RoundingMode.DOWN);
        if (parsed.signum() <= 0) {
            return null;
        }
        return parsed;
    }

    public static String format(BigDecimal amount, boolean compact) {
        BigDecimal value = amount == null ? BigDecimal.ZERO : amount;
        return compact ? compact(value) : full(value);
    }

    public static String full(BigDecimal amount) {
        DecimalFormat format = new DecimalFormat("#,##0.##", DecimalFormatSymbols.getInstance(Locale.ROOT));
        format.setRoundingMode(RoundingMode.DOWN);
        return format.format(amount == null ? BigDecimal.ZERO : amount);
    }

    public static String compact(BigDecimal amount) {
        BigDecimal value = amount == null ? BigDecimal.ZERO : amount;
        boolean negative = value.signum() < 0;
        value = value.abs();
        int index = 0;
        while (value.compareTo(THOUSAND) >= 0 && index < SUFFIXES.length - 1) {
            value = value.divide(THOUSAND, 10, RoundingMode.DOWN);
            index++;
        }
        DecimalFormat format = new DecimalFormat("0.##", DecimalFormatSymbols.getInstance(Locale.ROOT));
        format.setRoundingMode(RoundingMode.DOWN);
        String text = format.format(value) + SUFFIXES[index];
        return negative ? "-" + text : text;
    }

    /**
     * Applies a percent tax and returns what is left, rounded down to cents.
     */
    public static BigDecimal afterTax(BigDecimal amount, BigDecimal taxPercent) {
        return amount.subtract(tax(amount, taxPercent)).setScale(2, RoundingMode.DOWN);
    }

    public static BigDecimal tax(BigDecimal amount, BigDecimal taxPercent) {
        if (amount == null || taxPercent == null || taxPercent.signum() <= 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.DOWN);
        }
        BigDecimal percent = taxPercent.min(new BigDecimal("100"));
        return amount.multiply(percent).divide(new BigDecimal("100"), 2, RoundingMode.UP).min(amount);
    }
}
