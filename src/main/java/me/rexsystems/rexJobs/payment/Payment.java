package me.rexsystems.rexJobs.payment;

/**
 * Money and XP for one action in one job, after every multiplier.
 */
public record Payment(double money, double xp) {

    public static final Payment ZERO = new Payment(0, 0);

    public boolean isZero() {
        return money == 0 && xp <= 0;
    }
}
