package me.rexsystems.rexJobs.config;

import me.rexsystems.rexJobs.RexJobs;
import me.rexsystems.rexJobs.job.JobDefinition;

import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Loads config.yml and the job files, and hands out the current snapshot. Reloading swaps the whole snapshot, so
 * code running on other threads always sees one consistent set.
 */
public final class ConfigManager {

    private final RexJobs plugin;
    private volatile Settings settings;
    private volatile Messages messages;
    private volatile Map<String, JobDefinition> jobs = Map.of();
    private volatile List<JobDefinition> ordered = List.of();
    private volatile int lastProblems;

    public ConfigManager(RexJobs plugin) {
        this.plugin = plugin;
    }

    public void load() {
        plugin.saveDefaultConfig();
        plugin.reloadConfig();
        new ConfigAutoUpdater(plugin).update();
        plugin.reloadConfig();
        this.settings = Settings.from(plugin.getConfig());
        this.messages = new Messages(plugin.getConfig().getConfigurationSection("messages"));
        loadJobs();
    }

    private void loadJobs() {
        File folder = new File(plugin.getDataFolder(), "jobs");
        if (!folder.exists()) {
            // First start: copy the default jobs. Later starts never re-add deleted job files.
            for (String id : JobLoader.DEFAULT_JOBS) {
                plugin.saveResource("jobs/" + id + ".yml", false);
            }
        }
        JobLoader loader = new JobLoader(plugin.getLogger(), settings);
        Map<String, JobDefinition> loaded = loader.load(folder);
        // Map.copyOf loses order, so the menu order is kept in its own list.
        this.ordered = List.copyOf(loaded.values());
        this.jobs = Map.copyOf(loaded);
        this.lastProblems = loader.problems();
        if (ordered.isEmpty()) {
            plugin.getLogger().warning("No jobs loaded. Add .yml files to plugins/RexJobs/jobs/.");
        }
    }

    public Settings settings() {
        return settings;
    }

    public Messages messages() {
        return messages;
    }

    public JobDefinition job(String id) {
        return id == null ? null : jobs.get(id.toLowerCase(Locale.ROOT));
    }

    /**
     * Jobs in menu order.
     */
    public List<JobDefinition> jobs() {
        return ordered;
    }

    public Collection<String> jobIds() {
        List<String> ids = new ArrayList<>();
        for (JobDefinition job : ordered) {
            ids.add(job.id());
        }
        return ids;
    }

    public int problems() {
        return lastProblems;
    }
}
