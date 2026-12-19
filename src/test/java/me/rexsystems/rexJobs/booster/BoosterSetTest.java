package me.rexsystems.rexJobs.booster;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BoosterSetTest {

    private final UUID alex = UUID.randomUUID();
    private final UUID other = UUID.randomUUID();

    @Test
    void addsMatchingBoosters() {
        BoosterSet set = new BoosterSet();
        set.add(new Booster("1", "*", BoosterType.MONEY, 50, 1000, null, "c"));
        set.add(new Booster("2", "miner", BoosterType.BOTH, 25, 1000, null, "c"));
        set.add(new Booster("3", "farmer", BoosterType.BOTH, 100, 1000, null, "c"));
        set.add(new Booster("4", "*", BoosterType.XP, 10, 1000, alex, "c"));
        BoosterSet.Bonus bonus = set.bonus(alex, "miner", 500, 5, 0);
        assertEquals(80, bonus.money(), 1e-9);
        assertEquals(35, bonus.xp(), 1e-9);
        assertEquals(25, set.bonus(other, "miner", 500, 0, 0).xp(), 1e-9, "personal boosters stay personal");
    }

    @Test
    void highestStackingTakesMax() {
        BoosterSet set = new BoosterSet();
        set.setStacking(BoosterSet.Stacking.HIGHEST);
        set.add(new Booster("1", "*", BoosterType.MONEY, 50, 1000, null, "c"));
        set.add(new Booster("2", "*", BoosterType.MONEY, 30, 1000, null, "c"));
        assertEquals(50, set.bonus(alex, "miner", 0, 0, 0).money(), 1e-9);
    }

    @Test
    void expiredBoostersDropOut() {
        BoosterSet set = new BoosterSet();
        set.add(new Booster("1", "*", BoosterType.MONEY, 50, 1000, null, "c"));
        set.add(new Booster("2", "*", BoosterType.MONEY, 50, 3000, null, "c"));
        assertEquals(50, set.bonus(alex, "miner", 1000, 0, 0).money(), 1e-9);
        assertEquals(1, set.expire(2000).size());
        assertEquals(1, set.size());
        assertEquals(true, set.remove("2"));
        assertEquals(0, set.size());
    }
}
