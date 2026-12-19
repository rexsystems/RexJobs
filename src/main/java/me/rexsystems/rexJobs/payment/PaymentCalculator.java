package me.rexsystems.rexJobs.payment;

import me.rexsystems.rexJobs.booster.BoosterSet;
import me.rexsystems.rexJobs.job.ActionReward;
import me.rexsystems.rexJobs.job.JobDefinition;

/**
 * Turns a base reward into what the player actually gets. Pure math, so it is unit tested.
 *
 * <p>Order: job income/XP formula (level scaling), then bonus percent (boosters, permission boosts, prestige),
 * then the action multiplier (for example 0.25 for spawner mobs), then the amount (items crafted, etc.).</p>
 */
public final class PaymentCalculator {

    private PaymentCalculator() {
    }

    public static Payment calculate(JobDefinition job, ActionReward base, int level, int prestige,
                                    BoosterSet.Bonus bonus, double multiplier, int amount) {
        if (base == null || base.isEmpty() || multiplier <= 0 || amount <= 0) {
            return Payment.ZERO;
        }
        double money = base.money() == 0 ? 0 : job.scaleMoney(base.money(), level, prestige);
        double xp = base.xp() <= 0 ? 0 : job.scaleXp(base.xp(), level, prestige);
        if (bonus != null) {
            // Bonuses only ever raise pay; a negative money reward (a penalty) is not boosted.
            if (money > 0) {
                money *= 1 + Math.max(-100, bonus.money()) / 100.0D;
            }
            xp *= 1 + Math.max(-100, bonus.xp()) / 100.0D;
        }
        money *= multiplier * amount;
        xp *= multiplier * amount;
        return new Payment(money, Math.max(0, xp));
    }
}
