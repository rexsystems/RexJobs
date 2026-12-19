package me.rexsystems.rexJobs.job;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JobDefinitionTest {

    static JobDefinition miner() {
        return JobDefinition.builder("miner")
                .action("break", "stone", new ActionReward(0.2, 1))
                .action("BREAK", "Diamond_Ore", new ActionReward(10, 40))
                .action("kill", "*", new ActionReward(1, 2))
                .levelReward(10, new LevelReward(100, List.of("say {player}"), ""))
                .repeatingReward(5, new LevelReward(5, List.of(), "five"))
                .disabledWorlds(List.of("Spawn"))
                .maxLevel(50)
                .build();
    }

    @Test
    void exactThenWildcard() {
        JobDefinition job = miner();
        assertEquals(10, job.reward("BREAK", "diamond_ore").money());
        assertEquals(0.2, job.reward("BREAK", "STONE").money());
        assertNull(job.reward("BREAK", "dirt"));
        assertEquals(2, job.reward("KILL", "zombie").xp());
        assertNull(job.reward("FISH", "cod"));
        assertTrue(job.paysFor("KILL"));
    }

    @Test
    void rewardsIncludeRepeating() {
        JobDefinition job = miner();
        assertEquals(2, job.rewardsFor(10).size());
        assertEquals(1, job.rewardsFor(15).size());
        assertEquals(0, job.rewardsFor(7).size());
    }

    @Test
    void worldsAreCaseInsensitive() {
        assertFalse(miner().enabledIn("spawn"));
        assertTrue(miner().enabledIn("world"));
    }

    @Test
    void idsAreValidated() {
        assertThrows(IllegalArgumentException.class, () -> JobDefinition.builder("Miner_1").build());
        assertTrue(JobDefinition.validId("wood-cutter"));
        assertFalse(JobDefinition.validId("a b"));
    }

    @Test
    void perkChanceIsClamped() {
        Perk perk = new Perk("lucky", Perk.Type.DOUBLE_DROPS, 10, null, 0,
                Formula.compile("level * 2", "level", "prestige"), "Lucky");
        assertEquals(40, perk.chancePercent(20, 0), 1e-9);
        assertEquals(100, perk.chancePercent(80, 0), 1e-9);
        assertFalse(perk.unlocked(9));
        assertTrue(perk.unlocked(10));
    }
}
