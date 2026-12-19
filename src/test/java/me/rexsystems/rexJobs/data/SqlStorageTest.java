package me.rexsystems.rexJobs.data;

import me.rexsystems.rexJobs.booster.Booster;
import me.rexsystems.rexJobs.booster.BoosterType;
import me.rexsystems.rexJobs.job.Formula;
import me.rexsystems.rexJobs.job.JobDefinition;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SqlStorageTest {

    @TempDir
    Path dir;

    private static final JobDefinition JOB = JobDefinition.builder("miner").maxLevel(100)
            .xpCurve(Formula.compile("100", "level", "prestige")).build();

    private SqlStorage open(String name) throws Exception {
        SqlStorage storage = SqlStorage.sqlite(new File(dir.toFile(), name), "rexjobs_");
        storage.init();
        return storage;
    }

    @Test
    void saveAndLoadRoundTrip() throws Exception {
        try (SqlStorage storage = open("a.db")) {
            UUID id = UUID.randomUUID();
            PlayerData data = new PlayerData(id, "Alex", DisplayMode.ACTIONBAR);
            data.join("miner", true, 1);
            data.addXp(JOB, 450);
            data.addEarned("miner", 12.5);
            data.setDisplayMode(DisplayMode.BOSSBAR);
            storage.save(data);
            // Saving twice must update, not duplicate.
            data.addXp(JOB, 100);
            storage.save(data);

            PlayerData loaded = storage.load(id, "Alex", DisplayMode.ACTIONBAR);
            assertEquals(6, loaded.level("miner"));
            assertTrue(loaded.isActive("miner"));
            assertEquals(DisplayMode.BOSSBAR, loaded.displayMode());
            assertEquals(12.5, loaded.progress("miner").totalMoney(), 1e-9);
            assertEquals(550, loaded.progress("miner").totalXp(), 1e-9);
            assertTrue(!loaded.dirty());
        }
    }

    @Test
    void newPlayerLoadsEmpty() throws Exception {
        try (SqlStorage storage = open("b.db")) {
            PlayerData loaded = storage.load(UUID.randomUUID(), "New", DisplayMode.CHAT);
            assertEquals(0, loaded.activeCount());
            assertEquals(DisplayMode.CHAT, loaded.displayMode());
        }
    }

    @Test
    void leaderboardsOrderByPrestigeThenLevel() throws Exception {
        try (SqlStorage storage = open("c.db")) {
            save(storage, "Low", 5, 0);
            save(storage, "High", 40, 0);
            save(storage, "Prestiged", 2, 1);
            List<TopEntry> top = storage.top("miner", 10);
            assertEquals(List.of("Prestiged", "High", "Low"), top.stream().map(TopEntry::name).toList());
            List<TopEntry> total = storage.topTotal(2, 100);
            assertEquals(2, total.size());
            assertEquals("Prestiged", total.get(0).name());
            assertEquals(102, total.get(0).level());
        }
    }

    @Test
    void boostersPersistAndExpire() throws Exception {
        try (SqlStorage storage = open("d.db")) {
            UUID owner = UUID.randomUUID();
            storage.saveBooster(new Booster("a1", "*", BoosterType.MONEY, 50, 1000, null, "console"));
            storage.saveBooster(new Booster("b2", "miner", BoosterType.XP, 25, 5000, owner, "Alex"));
            List<Booster> loaded = storage.loadBoosters();
            assertEquals(2, loaded.size());
            assertEquals(1, storage.deleteExpiredBoosters(2000));
            Booster left = storage.loadBoosters().get(0);
            assertEquals(owner, left.target());
            assertEquals(BoosterType.XP, left.type());
        }
    }

    @Test
    void migrationCopiesEverything() throws Exception {
        try (SqlStorage from = open("from.db"); SqlStorage to = open("to.db")) {
            save(from, "One", 3, 0);
            save(from, "Two", 7, 2);
            from.saveBooster(new Booster("c3", "*", BoosterType.BOTH, 10, Long.MAX_VALUE, null, "console"));
            assertEquals(2, from.copyTo(to, DisplayMode.ACTIONBAR));
            assertEquals(2, to.top("miner", 10).size());
            assertEquals(1, to.loadBoosters().size());
        }
    }

    private static void save(SqlStorage storage, String name, int level, int prestige) throws Exception {
        PlayerData data = new PlayerData(UUID.randomUUID(), name, DisplayMode.ACTIONBAR);
        data.join("miner", true, 1);
        data.edit("miner", p -> {
            p.setLevel(level, JOB);
            p.setPrestige(prestige);
            return null;
        });
        storage.save(data);
    }
}
