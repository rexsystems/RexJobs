package me.rexsystems.rexJobs.service;

import me.rexsystems.rexJobs.RexJobs;
import me.rexsystems.rexJobs.data.StorageExecutor;
import me.rexsystems.rexJobs.data.TopEntry;
import me.rexsystems.rexJobs.job.JobDefinition;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Leaderboards read from storage every few minutes and kept in memory, so menus and placeholders never query
 * the database.
 */
public final class LeaderboardService {

    public static final String TOTAL = "total";

    private final RexJobs plugin;
    private final StorageExecutor storage;
    private volatile Map<String, List<TopEntry>> boards = Map.of();
    private volatile boolean refreshing;

    public LeaderboardService(RexJobs plugin, StorageExecutor storage) {
        this.plugin = plugin;
        this.storage = storage;
    }

    public void refresh() {
        if (refreshing) {
            return;
        }
        refreshing = true;
        // Online players' latest progress should show, so save it first (same thread, so it lands before the reads).
        plugin.players().saveChanged();
        int size = plugin.settings().leaderboardSize();
        int weight = plugin.settings().prestigeWeight();
        List<String> ids = plugin.config().jobs().stream().map(JobDefinition::id).toList();
        storage.submit("reading leaderboards", s -> {
            Map<String, List<TopEntry>> fresh = new HashMap<>();
            for (String id : ids) {
                fresh.put(id, s.top(id, size));
            }
            fresh.put(TOTAL, s.topTotal(size, weight));
            return fresh;
        }).whenComplete((fresh, failure) -> {
            refreshing = false;
            if (fresh != null) {
                boards = Map.copyOf(fresh);
            }
        });
    }

    /**
     * @param job a job id or {@link #TOTAL}
     */
    public List<TopEntry> top(String job) {
        return boards.getOrDefault(job, List.of());
    }

    /**
     * @param rank 1-based
     */
    public TopEntry at(String job, int rank) {
        List<TopEntry> list = top(job);
        return rank >= 1 && rank <= list.size() ? list.get(rank - 1) : null;
    }
}
