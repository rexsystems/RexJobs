package me.rexsystems.rexJobs.data;

import me.rexsystems.rexJobs.job.Formula;
import me.rexsystems.rexJobs.job.JobDefinition;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JobProgressTest {

    private static JobDefinition flat(int maxLevel) {
        return JobDefinition.builder("miner").maxLevel(maxLevel)
                .xpCurve(Formula.compile("100", "level", "prestige")).build();
    }

    @Test
    void levelsUpSeveralTimesAndKeepsRemainder() {
        JobProgress progress = new JobProgress("miner");
        assertEquals(3, progress.addXp(350, flat(10)));
        assertEquals(4, progress.level());
        assertEquals(50, progress.xp(), 1e-9);
        assertEquals(350, progress.totalXp(), 1e-9);
    }

    @Test
    void stopsAtMaxLevel() {
        JobProgress progress = new JobProgress("miner");
        assertEquals(2, progress.addXp(10_000, flat(3)));
        assertEquals(3, progress.level());
        assertEquals(0, progress.xp(), 1e-9);
        assertEquals(0, progress.addXp(500, flat(3)));
    }

    @Test
    void prestigeResetsLevel() {
        JobProgress progress = new JobProgress("miner");
        progress.addXp(250, flat(10));
        progress.prestige();
        assertEquals(1, progress.level());
        assertEquals(1, progress.prestigeLevel());
        assertEquals(0, progress.xp(), 1e-9);
    }

    @Test
    void playerDataJoinLeaveKeepsProgress() {
        PlayerData data = new PlayerData(UUID.randomUUID(), "Alex", DisplayMode.ACTIONBAR);
        JobDefinition job = flat(10);
        data.join("miner", true, 1000);
        assertEquals(2, data.addXp(job, 200));
        data.leave("miner", 50, 2000);
        assertFalse(data.isActive("miner"));
        assertEquals(0, data.addXp(job, 500), "inactive jobs gain nothing");
        data.join("miner", true, 3000);
        assertEquals(3, data.level("miner"));
        assertEquals(2000, data.leftAt("miner"));
        data.leave("miner", 0, 4000);
        data.join("miner", false, 5000);
        assertEquals(1, data.level("miner"), "keep-progress false starts over");
        assertTrue(data.dirty());
    }

    @Test
    void hourlyCapClipsAndWarnsOnce() {
        PlayerData data = new PlayerData(UUID.randomUUID(), "Alex", DisplayMode.ACTIONBAR);
        long now = 10_000_000L;
        assertArrayEquals(new double[]{60, 5, 0}, data.applyHourlyCap(60, 5, 100, 0, now), 1e-9);
        assertArrayEquals(new double[]{40, 5, 1}, data.applyHourlyCap(60, 5, 100, 0, now + 1), 1e-9);
        assertArrayEquals(new double[]{0, 5, 0}, data.applyHourlyCap(60, 5, 100, 0, now + 2), 1e-9);
        // A new hour opens the cap again.
        assertArrayEquals(new double[]{60, 5, 0}, data.applyHourlyCap(60, 5, 100, 0, now + 3_600_000L), 1e-9);
    }
}
