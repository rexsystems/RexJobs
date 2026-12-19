package me.rexsystems.rexJobs.api;

import me.rexsystems.rexJobs.RexJobs;
import me.rexsystems.rexJobs.data.JobProgress;
import me.rexsystems.rexJobs.data.PlayerData;
import me.rexsystems.rexJobs.job.ActionType;
import me.rexsystems.rexJobs.job.JobDefinition;
import org.bukkit.entity.Player;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Entry point for other plugins. Get it with {@code RexJobsAPI.get()} after RexJobs has enabled
 * (add {@code softdepend: [RexJobs]} to your plugin.yml).
 *
 * <pre>{@code
 * RexJobsAPI jobs = RexJobsAPI.get();
 * if (jobs != null) {
 *     jobs.reportAction(player, "SHOP_SELL", "diamond", amount);
 * }
 * }</pre>
 */
public final class RexJobsAPI {

    private static volatile RexJobsAPI instance;
    private final RexJobs plugin;

    private RexJobsAPI(RexJobs plugin) {
        this.plugin = plugin;
    }

    /**
     * @return the API, or {@code null} when RexJobs is not enabled
     */
    public static RexJobsAPI get() {
        return instance;
    }

    public static void init(RexJobs plugin) {
        instance = plugin == null ? null : new RexJobsAPI(plugin);
    }

    /**
     * Pays the player's jobs for an action, exactly like a built-in one. Use any action name your job files list,
     * such as SHOP_SELL, AUCTION_SELL or one of your own. Call it on the player's thread.
     *
     * @param target lower-case target, such as an item or entity key ({@code diamond}, {@code zombie})
     * @param amount how many times it happened
     * @return whether any job paid
     */
    public boolean reportAction(Player player, String action, String target, int amount) {
        return plugin.payments().handle(player, ActionType.normalize(action), target, amount, 1.0);
    }

    public Collection<JobDefinition> getJobs() {
        return plugin.config().jobs();
    }

    public JobDefinition getJob(String id) {
        return plugin.config().job(id);
    }

    /**
     * Job ids the player currently works, or an empty list if their data isn't loaded.
     */
    public List<String> getActiveJobs(UUID player) {
        PlayerData data = plugin.players().get(player);
        return data == null ? List.of() : data.activeJobs();
    }

    /**
     * @return the level in a job, or 0 if the player never had it or is offline
     */
    public int getLevel(UUID player, String job) {
        PlayerData data = plugin.players().get(player);
        return data == null ? 0 : data.level(job);
    }

    public int getPrestige(UUID player, String job) {
        PlayerData data = plugin.players().get(player);
        JobProgress progress = data == null ? null : data.progress(job);
        return progress == null ? 0 : progress.prestigeLevel();
    }

    public boolean hasJob(UUID player, String job) {
        PlayerData data = plugin.players().get(player);
        return data != null && data.isActive(job);
    }

    /**
     * Adds XP to an active job and handles level ups. Call it on the player's thread.
     *
     * @return levels gained
     */
    public int addXp(Player player, String jobId, double xp) {
        PlayerData data = plugin.players().get(player);
        JobDefinition job = plugin.config().job(jobId);
        if (data == null || job == null) {
            return 0;
        }
        int from = data.level(job.id());
        int gained = data.addXp(job, xp);
        if (gained > 0) {
            plugin.jobs().onLevelUp(player, job, from, from + gained);
        }
        return gained;
    }
}
