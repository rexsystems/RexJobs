package me.rexsystems.rexJobs.config;

import me.rexsystems.rexJobs.job.Formula;
import me.rexsystems.rexJobs.job.JobDefinition;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

import java.io.InputStream;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * Checks the shipped config.yml and job files, so a typo never reaches a server.
 */
class DefaultFilesTest {

    private static final List<String> JOBS = List.of("miner", "woodcutter", "digger", "farmer", "hunter",
            "fisherman", "builder", "crafter", "enchanter", "brewer", "smelter", "rancher");

    @SuppressWarnings("unchecked")
    private static Map<String, Object> load(String path) {
        try (InputStream in = DefaultFilesTest.class.getClassLoader().getResourceAsStream(path)) {
            assertNotNull(in, path + " is missing");
            return new Yaml().load(in);
        } catch (Exception ex) {
            throw new AssertionError(path + " is not valid YAML: " + ex.getMessage(), ex);
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void configFormulasCompile() {
        Map<String, Object> settings = (Map<String, Object>) load("config.yml").get("settings");
        Formula.compile((String) settings.get("xp-curve"), "level", "prestige");
        Formula.compile((String) settings.get("income-formula"), "base", "level", "prestige");
        Formula.compile((String) settings.get("xp-formula"), "base", "level", "prestige");
    }

    @Test
    @SuppressWarnings("unchecked")
    void messagesUsedInCodeExist() {
        Map<String, Object> messages = (Map<String, Object>) load("config.yml").get("messages");
        for (String key : List.of("prefix", "joined", "joined-continue", "left", "left-reset", "max-jobs",
                "level-up", "prestige-done", "earned-actionbar", "earned-actionbar-xp-only", "earned-chat", "bossbar",
                "bossbar-max", "cap-reached", "afk-warning", "booster-started", "booster-ended", "stats-line",
                "top-line", "unknown-job", "confirm-join", "confirm-leave", "reload", "migrate-done")) {
            assertTrue(messages.containsKey(key), "messages." + key + " is missing");
        }
    }

    @Test
    void loaderListsEveryShippedJob() {
        assertEquals(JOBS, List.of(JobLoaderNames.DEFAULTS));
    }

    @Test
    @SuppressWarnings("unchecked")
    void jobFilesAreValid() {
        for (String id : JOBS) {
            assertTrue(JobDefinition.validId(id));
            Map<String, Object> job = load("jobs/" + id + ".yml");
            assertNotNull(job.get("display-name"), id + ": display-name");
            Map<String, Object> actions = (Map<String, Object>) job.get("actions");
            assertNotNull(actions, id + ": actions");
            assertFalse(actions.isEmpty(), id + ": actions is empty");
            for (Map.Entry<String, Object> action : actions.entrySet()) {
                Map<String, Object> table = (Map<String, Object>) action.getValue();
                for (Map.Entry<String, Object> target : table.entrySet()) {
                    Object value = target.getValue();
                    String where = id + ".yml actions." + action.getKey() + "." + target.getKey();
                    if (value instanceof String text) {
                        String[] parts = text.trim().split("\\s+");
                        assertEquals(2, parts.length, where + " must be \"money xp\"");
                        Double.parseDouble(parts[0]);
                        Double.parseDouble(parts[1]);
                    } else if (!(value instanceof Map)) {
                        fail(where + " has an unexpected value " + value);
                    }
                    assertEquals(target.getKey().toLowerCase(), target.getKey(), where + " must be lower case");
                }
            }
            Map<String, Object> perks = (Map<String, Object>) job.getOrDefault("perks", Map.of());
            for (Map.Entry<String, Object> perk : perks.entrySet()) {
                Map<String, Object> spec = (Map<String, Object>) perk.getValue();
                if ("double-drops".equals(spec.get("type"))) {
                    Formula.compile((String) spec.get("chance"), "level", "prestige");
                } else {
                    assertEquals("effect", spec.get("type"), id + " perk " + perk.getKey());
                    assertNotNull(spec.get("effect"), id + " perk " + perk.getKey() + " needs an effect");
                }
            }
            Map<String, Object> rewards = (Map<String, Object>) job.getOrDefault("rewards", Map.of());
            for (String key : rewards.keySet()) {
                assertTrue(key.matches("\\d+|every-\\d+"), id + " reward key " + key);
            }
        }
    }
}
