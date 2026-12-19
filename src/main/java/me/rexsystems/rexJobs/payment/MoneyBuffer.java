package me.rexsystems.rexJobs.payment;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Collects small payments between payouts, so one Vault call pays many blocks and tiny fractions are not lost.
 */
public final class MoneyBuffer {

    private double pending;
    private double pendingXp;
    private final java.util.LinkedHashMap<String, double[]> perJob = new java.util.LinkedHashMap<>();

    public synchronized void add(String job, double money, double xp) {
        pending += money;
        pendingXp += xp;
        double[] sums = perJob.computeIfAbsent(job, k -> new double[2]);
        sums[0] += money;
        sums[1] += xp;
    }

    /**
     * Takes the whole cents out of the buffer and keeps the rest for next time.
     *
     * @return the summary of this window, or {@code null} when nothing happened
     */
    public synchronized Drain drain() {
        if (perJob.isEmpty()) {
            return null;
        }
        BigDecimal cents = BigDecimal.valueOf(pending).setScale(2, RoundingMode.DOWN);
        if (pending < 0) {
            cents = BigDecimal.valueOf(pending).setScale(2, RoundingMode.UP);
        }
        pending -= cents.doubleValue();
        if (Math.abs(pending) < 1e-9) {
            pending = 0;
        }
        Drain drain = new Drain(cents, pendingXp, new java.util.LinkedHashMap<>(perJob));
        pendingXp = 0;
        perJob.clear();
        return drain;
    }

    /**
     * @param money  whole cents to pay now (may be zero or negative)
     * @param xp     XP gained in this window
     * @param perJob job id to {money, xp} gained in this window
     */
    public record Drain(BigDecimal money, double xp, java.util.Map<String, double[]> perJob) {
    }
}
