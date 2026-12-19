package me.rexsystems.rexJobs.payment;

import me.rexsystems.rexJobs.booster.BoosterSet;
import me.rexsystems.rexJobs.job.ActionReward;
import me.rexsystems.rexJobs.job.Formula;
import me.rexsystems.rexJobs.job.JobDefinition;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PaymentCalculatorTest {

    private static final JobDefinition JOB = JobDefinition.builder("miner")
            .income(Formula.compile("base * (1 + (level - 1) * 0.02)", "base", "level", "prestige"))
            .xpGain(Formula.compile("base", "base", "level", "prestige"))
            .build();

    @Test
    void levelScalingThenBonusThenMultiplier() {
        Payment p = PaymentCalculator.calculate(JOB, new ActionReward(1, 10), 51, 0,
                new BoosterSet.Bonus(50, 100), 0.5, 2);
        // money: 1 * 2.0 (level 51) * 1.5 * 0.5 * 2 = 3
        assertEquals(3.0, p.money(), 1e-9);
        // xp: 10 * 2 (bonus) * 0.5 * 2 = 20
        assertEquals(20.0, p.xp(), 1e-9);
    }

    @Test
    void penaltiesAreNotBoosted() {
        Payment p = PaymentCalculator.calculate(JOB, new ActionReward(-5, 0), 1, 0,
                new BoosterSet.Bonus(100, 0), 1, 1);
        assertEquals(-5, p.money(), 1e-9);
    }

    @Test
    void zeroMultiplierPaysNothing() {
        assertTrue(PaymentCalculator.calculate(JOB, new ActionReward(5, 5), 1, 0, null, 0, 1).isZero());
        assertTrue(PaymentCalculator.calculate(JOB, null, 1, 0, null, 1, 1).isZero());
    }

    @Test
    void bufferPaysWholeCentsAndKeepsFractions() {
        MoneyBuffer buffer = new MoneyBuffer();
        buffer.add("miner", 0.004, 1);
        buffer.add("miner", 0.004, 1);
        MoneyBuffer.Drain first = buffer.drain();
        assertEquals(new BigDecimal("0.00"), first.money());
        assertEquals(2, first.xp(), 1e-9);
        buffer.add("farmer", 0.004, 0);
        MoneyBuffer.Drain second = buffer.drain();
        assertEquals(new BigDecimal("0.01"), second.money(), "fractions carry over to the next payout");
        assertEquals(1, second.perJob().size());
        assertNull(buffer.drain());
    }
}
